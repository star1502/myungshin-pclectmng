package com.example.pclectmng.occupy.app

import com.example.pclectmng.occupy.DTO.McpOutcome
import com.example.pclectmng.occupy.api.AiAnswer
import com.example.pclectmng.occupy.api.AiRequest
import com.example.pclectmng.occupy.api.BookingByEachDate
import com.example.pclectmng.occupy.api.BookingByWeeklyPeriodicalRule
import com.example.pclectmng.occupy.api.BookingRequest
import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.model.ProgramId
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.model.SemesterId
import com.example.pclectmng.occupy.model.UsageType
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate

/** AI의 등록 요청이 적힌 그대로 앱에 전해지고, 결과가 돌아가는지 */
class AiRequestBoxTest {
    private val dir = Files.createTempDirectory("pclectmng-requests")
    private val file = dir.resolve("강의실.sqlite")
    private val box = AiRequestBox(dir.resolve("requests"))
    private val log = McpActivityLog(file)

    @AfterTest
    fun tearDown() {
        dir.toFile().deleteRecursively()
    }

    private val dated = BookingRequest(
        type = UsageType.EXAM_RENTAL, pending = true, semesterId = SemesterId(3), name = "시험 = 1\n둘째 줄 \\ #", headcount = "", user = "홍길동", applicant = " 앞뒤 빈칸 ",
        department = "교무팀", contact = "02-000-0000", memo = "메모: a,b;\t탭", appliedOn = "2026-12-01", weekly = false,
        dates = mapOf(
            LocalDate(2026, 12, 23) to listOf(BookingByEachDate("09:00", "10:00", ClassroomId(1)), BookingByEachDate("11:00", "12:00", ClassroomId(2))),
            LocalDate(2026, 12, 24) to listOf(BookingByEachDate("09:00", "10:00", ClassroomId(1))),
        ),
        requiredPrograms = setOf(ProgramId(4), ProgramId(5)),
    )
    private val weekly = BookingRequest(
        type = UsageType.REGULAR_CLASS, semesterId = SemesterId(3), name = "반복", headcount = "30", user = "김", weekly = true,
        rules = listOf(BookingByWeeklyPeriodicalRule(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY), "09:00", "10:15", listOf(ClassroomId(1), ClassroomId(2)), sinceDate = "2027-03-02", untilDate = "2027-06-21")),
    )

    @Test
    fun requestsArriveUnchangedAndInOrder() {
        val inApp = box.openFor(file, log)
        val sent = listOf(AiRequest("b", dated), AiRequest("a", weekly))
        sent.forEach { box.submit(file, it) }
        assertEquals(sent, inApp.waiting())
        // 전하지 못하는 값은 빠진 채로 보내지 않는다.
        val assigned = weekly.copy(rules = weekly.rules.map { it.copy(people = mapOf(ClassroomId(1) to "10")) })
        assertFailsWith<IllegalStateException> { box.submit(file, AiRequest("c", assigned)) }
        assertFailsWith<IllegalArgumentException> { box.submit(file, AiRequest("../c", weekly)) }
        assertEquals(2, inApp.waiting().size)
    }

    @Test
    fun answersGoBackAndAreRecorded() {
        val inApp = box.openFor(file, log)
        val answers = listOf(AiAnswer.Registered(RoomUsageId(9), 3, 2), AiAnswer.Declined, AiAnswer.Blocked("‘특강’과 겹칩니다."))
        answers.forEachIndexed { i, answer ->
            val request = AiRequest("r$i", weekly)
            box.submit(file, request)
            assertTrue(box.isWaiting("r$i"))
            assertNull(box.answerOf("r$i"))
            inApp.answer(request, answer)
            assertFalse(box.isWaiting("r$i"))
            assertEquals(answer, box.answerOf("r$i"))
        }
        val records = log.readIfChanged()!!
        assertEquals(listOf(McpOutcome.REGISTERED, McpOutcome.DECLINED, McpOutcome.REJECTED), records.map { it.outcome })
        assertEquals("‘반복’ 사용 3회가 등록됨 (처리할 중복 2건)" to RoomUsageId(9), records[0].summary to records[0].usageId)
    }

    @Test
    fun oldRequestsAreDroppedWhenAFileIsOpened() {
        box.submit(file, AiRequest("old", weekly))
        val other = Files.writeString(dir.resolve("requests/note.txt"), "그대로")
        val inApp = box.openFor(file, log)
        assertEquals(emptyList(), inApp.waiting())
        assertFalse(box.isWaiting("old"))
        assertTrue(Files.exists(other))
        box.submit(dir.resolve("다른 파일.sqlite"), AiRequest("other", weekly))
        assertEquals(emptyList(), inApp.waiting())
    }
}
