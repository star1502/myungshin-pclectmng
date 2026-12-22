package com.example.pclectmng.occupy.app

import com.example.pclectmng.occupy.api.AiLimits
import com.example.pclectmng.occupy.api.AiRequest
import com.example.pclectmng.occupy.api.BookingByEachDate
import com.example.pclectmng.occupy.api.BookingRequest
import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.model.SemesterId
import com.example.pclectmng.occupy.model.UsageType
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate

/** AI 요청 차단 스위치가 꺼진 채로 남는지, 요청 파일의 이상을 찾아내는지 */
class AiSwitchTest {
    private val dir = Files.createTempDirectory("pclectmng-switch")
    private val switch = AiSwitch(dir.resolve("state/ai-switch-off"))
    private val file = dir.resolve("강의실.sqlite")
    private val folder = dir.resolve("requests")
    private val inApp = AiRequestBox(folder).openFor(file, McpActivityLog(file))

    @AfterTest
    fun tearDown() {
        dir.toFile().deleteRecursively()
    }

    private val booking = BookingRequest(
        type = UsageType.EXAM_RENTAL, pending = true, semesterId = SemesterId(1), name = "시험", headcount = "", user = "", weekly = false,
        dates = mapOf(LocalDate(2026, 12, 23) to listOf(BookingByEachDate("09:00", "10:00", ClassroomId(1)))),
    )

    @Test
    fun staysOffUntilTurnedOn() {
        assertTrue(switch.state().on)
        switch.turnOff(AiLimits.PERIOD)
        val off = switch.state()
        assertFalse(off.on)
        assertEquals(AiLimits.PERIOD, off.reason)
        assertNotNull(off.at)

        // 이미 꺼져 있으면 처음 꺼진 까닭이 남는다.
        switch.turnOff(null)
        assertEquals(AiLimits.PERIOD, switch.state().reason)

        switch.turnOn()
        assertTrue(switch.state().on)

        // 사용자가 직접 끄면 까닭이 없다.
        switch.turnOff(null)
        assertEquals(false to null, switch.state().let { it.on to it.reason })
    }

    @Test
    fun anUnreadableStateIsOff() {
        Files.createDirectories(dir.resolve("state"))
        Files.write(dir.resolve("state/ai-switch-off"), byteArrayOf(0xC3.toByte(), 0x28))
        assertFalse(switch.state().on)
    }

    @Test
    fun requestsFromTheServerAreNormal() {
        AiRequestBox(folder).submit(file, AiRequest("a-1", booking))
        assertNull(inApp.abnormal())
        assertEquals(1, inApp.waiting().size)
        inApp.discardAll()
        assertEquals(0, inApp.waiting().size)
    }

    @Test
    fun aRequestFileNotMadeByTheServerIsAbnormal() {
        AiRequestBox(folder).submit(file, AiRequest("a-1", booking))
        val made = Files.readString(folder.resolve("a-1.request"))

        // 서버에서 적지 않는 값(수정할 신청의 번호 등)이 더 들어 있다.
        Files.writeString(folder.resolve("forged-1.request"), made + "editingId=7\n")
        assertEquals(AiLimits.FILE, inApp.abnormal())
        Files.delete(folder.resolve("forged-1.request"))
        assertNull(inApp.abnormal())

        // 있어야 할 값이 빠져 읽을 수 없다.
        Files.writeString(folder.resolve("forged-2.request"), made.lines().filterNot { it.startsWith("type=") }.joinToString("\n"))
        assertEquals(AiLimits.FILE, inApp.abnormal())
        Files.delete(folder.resolve("forged-2.request"))

        // 다른 파일에 보낸 요청은 이 파일의 것이 아니다.
        Files.writeString(folder.resolve("other-1.request"), "database=/other/file.sqlite\nwhat=1\n")
        assertNull(inApp.abnormal())
    }
}
