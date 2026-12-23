package com.example.pclectmng.occupy.ui

import com.example.pclectmng.occupy.DTO.AiSwitchState
import com.example.pclectmng.occupy.api.AiAnswer
import com.example.pclectmng.occupy.api.AiLimits
import com.example.pclectmng.occupy.api.AiRequest
import com.example.pclectmng.occupy.api.AiRequests
import com.example.pclectmng.occupy.api.BookingByEachDate
import com.example.pclectmng.occupy.api.BookingRequest
import com.example.pclectmng.occupy.app.AiSwitch
import com.example.pclectmng.occupy.db.SqliteConnector
import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.service.LocalOccupyApi
import com.example.pclectmng.occupy.service.OccupyService
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate
import org.junit.Rule

/** AI 요청 차단 스위치가 꺼지면 등록 요청을 받지 않고, 화면에서 켜야만 다시 받는지 */
class AiSwitchScreenTest {
    @get:Rule val ui = OnUiThread()

    private lateinit var dir: Path
    private lateinit var service: OccupyService
    private lateinit var switch: AiSwitch
    private lateinit var state: AppState
    private val asked = Asked()

    private class Asked : AiRequests {
        var waiting = emptyList<AiRequest>()
        var abnormal: String? = null
        var discarded = 0
        override fun waiting() = waiting
        override fun answer(request: AiRequest, answer: AiAnswer) = Unit
        override fun abnormal() = abnormal
        override fun discardAll() {
            discarded++
            waiting = emptyList()
        }
    }

    @BeforeTest
    fun setUp() {
        dir = Files.createTempDirectory("pclectmng-switch-ui")
        val file = dir.resolve("a.sqlite")
        SqliteConnector.open(file).use { UiSmokeTest().seed(it) }
        service = OccupyService.openInteractive(file)
        switch = AiSwitch(dir.resolve("ai-switch-off"))
        state = AppState(LocalOccupyApi(service), file, aiRequests = asked, aiSwitch = switch)
    }

    @AfterTest
    fun tearDown() {
        service.close()
        dir.toFile().deleteRecursively()
    }

    private fun request(id: String): AiRequest {
        val api = LocalOccupyApi(service)
        return AiRequest(
            id,
            BookingRequest(
                type = UsageType.NON_REGULAR_CLASS, semesterId = api.semesters().first().id, name = "특강", headcount = "", user = "", weekly = false,
                dates = mapOf(LocalDate(2026, 12, 19) to listOf(BookingByEachDate("09:00", "10:00", api.classrooms().first().id))),
            ),
        )
    }

    private fun poll() = state.receiveMcp(state.inbox.pollMcp())

    @Test
    fun aTripInTheServerClosesTheRequestWindow() {
        asked.waiting = listOf(request("a-1"))
        poll()
        poll()
        assertIs<Sheet.AiRequests>(state.sheet)

        // MCP 서버에서 정책에 해당하는 요청을 받아 스위치를 껐다.
        switch.turnOff(AiLimits.PERIOD)
        poll()
        assertEquals(false, state.inbox.aiSwitchState?.on)
        assertEquals(AiLimits.PERIOD, state.inbox.aiSwitchState?.reason)
        assertNull(state.sheet)
        assertEquals(1, asked.discarded)
        assertTrue(AiLimits.PERIOD in state.error.orEmpty())
    }

    @Test
    fun anAbnormalRequestFileTurnsTheSwitchOff() {
        asked.abnormal = AiLimits.FILE
        asked.waiting = listOf(request("forged-1"))
        poll()
        poll()
        assertNull(state.sheet)
        assertEquals(AiSwitchState(on = false, reason = AiLimits.FILE), state.inbox.aiSwitchState?.copy(at = null))
        assertEquals(AiLimits.FILE, switch.state().reason)
    }

    @Test
    fun onlyTheScreenTurnsItOn() {
        state.inbox.switchAi(on = false)
        assertEquals(false, switch.state().on)

        // 화면 밖에서 스위치의 파일을 지워도 켜지지 않고, 들어온 요청은 버려진다.
        Files.delete(dir.resolve("ai-switch-off"))
        asked.waiting = listOf(request("a-1"))
        poll()
        poll()
        assertEquals(false, state.inbox.aiSwitchState?.on)
        assertEquals(false, switch.state().on)
        assertNull(state.sheet)
        assertTrue(asked.waiting.isEmpty())

        state.inbox.switchAi(on = true)
        assertEquals(true, switch.state().on)
        asked.waiting = listOf(request("a-2"))
        poll()
        poll()
        assertNotNull(state.sheet)
    }
}
