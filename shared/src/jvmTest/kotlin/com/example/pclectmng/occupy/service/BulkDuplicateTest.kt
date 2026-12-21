package com.example.pclectmng.occupy.service

import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.ConflictDTO
import com.example.pclectmng.occupy.DTO.MoveBlock
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.DTO.effectiveOccupancies
import com.example.pclectmng.occupy.api.ApiError
import com.example.pclectmng.occupy.api.ApiException
import com.example.pclectmng.occupy.api.BookingByEachDate
import com.example.pclectmng.occupy.api.BookingRequest
import com.example.pclectmng.occupy.api.BookingByWeeklyPeriodicalRule
import com.example.pclectmng.occupy.api.ConflictApproval
import com.example.pclectmng.occupy.api.SaveResult
import com.example.pclectmng.occupy.format.label
import com.example.pclectmng.occupy.model.Campus
import com.example.pclectmng.occupy.model.ExceptionType
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.model.UsageType
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * 중복을 한꺼번에 처리하는 호출: 겹친 날짜 모두 옮기기·휴강, 여러 쌍 무시·무시 풀기, 등록하면서 일부 중복만 사유로 무시하기.
 * 화요일 정규수업(A 09:00~10:15)과 12월 화요일 세 번(12/1·8·15) A를 쓰는 시험 대여가 겹친 상태에서 시작한다.
 */
class BulkDuplicateTest {
    private lateinit var service: OccupyService
    private lateinit var api: LocalOccupyApi
    private lateinit var a: ClassroomDTO
    private lateinit var b: ClassroomDTO
    private lateinit var c: ClassroomDTO
    private lateinit var sem: SemesterDTO
    private var lecture = RoomUsageId(0)
    private var exam = RoomUsageId(0)

    private fun d(s: String) = LocalDate.parse(s)
    private val examDays = listOf("2026-12-01", "2026-12-08", "2026-12-15").map(::d)

    private fun room(name: String) = api.saveClassroom(ClassroomDTO(campus = Campus.CAMPUS_1, name = name, capacity = 40, programs = emptyList()), emptyList())

    private fun weekly(type: UsageType, name: String, room: ClassroomDTO, from: String, to: String, start: String, end: String) = BookingRequest(
        type = type, semesterId = sem.id, name = name, headcount = "10", user = "담당자", weekly = true, from = from, to = to,
        rules = listOf(BookingByWeeklyPeriodicalRule(days = setOf(DayOfWeek.TUESDAY), startDate = start, endDate = end, rooms = listOf(room.id))),
    )

    private fun saveLeaving(request: BookingRequest): RoomUsageId {
        val conflicts = api.reviewBooking(request).conflicts
        return assertIs<SaveResult.Saved<RoomUsageId>>(api.saveBooking(request, ConflictApproval(conflicts, "", leaveUnresolved = true))).value
    }

    @BeforeTest
    fun setUp() {
        service = OccupyService.openInMemory()
        api = LocalOccupyApi(service, today = { d("2026-11-20") })
        sem = api.saveSemester(
            SemesterDTO(
                name = "2026-2", regularStartDate = d("2026-09-01"), regularEndDate = d("2026-12-21"),
                seasonalStartDate = d("2026-12-22"), seasonalEndDate = d("2027-01-13"),
                vacationStartDate = d("2027-01-14"), vacationEndDate = d("2027-02-28"),
            ),
        )
        a = room("A")
        b = room("B")
        c = room("C")
        lecture = saveLeaving(weekly(UsageType.REGULAR_CLASS, "자료구조", a, "2026-09-01", "2026-12-21", "09:00", "10:15"))
        exam = saveLeaving(weekly(UsageType.EXAM_RENTAL, "기말 시험", a, "2026-12-01", "2026-12-15", "09:00", "12:00"))
        assertEquals(examDays, api.conflicts().map { it.date }.sorted())
    }

    @AfterTest
    fun tearDown() = service.close()

    private val lectureRule get() = api.findUsage(lecture)!!.roomOccupancies.single()
    private fun roomsOn(days: List<LocalDate>) = api.findUsage(lecture)!!.let { u ->
        u.effectiveOccupancies().filter { it.date in days }.map { it.date to it.classroomId }.toList()
    }

    @Test
    fun allDuplicateDaysMoveTogether() {
        assertEquals(listOf(b.id, c.id), api.moveOptions(lectureRule.id, examDays).free.map { it.id })
        val result = api.moveOccurrences(lectureRule.id, examDays, b.id, "기말 시험 기간")
        assertIs<SaveResult.Saved<Unit>>(result)
        assertEquals(emptyList(), api.conflicts())
        assertEquals(examDays.map { it to b.id }, roomsOn(examDays))
        assertEquals(listOf("기말 시험 기간"), lectureRule.deltas.map { it.reason }.distinct())
    }

    @Test
    fun oneBusyDayKeepsEveryDayWhereItWas() {
        // B는 12/8에만 다른 대여가 있다. 셋 다 비어 있는 곳은 C뿐이다.
        saveLeaving(
            BookingRequest(
                type = UsageType.NON_REGULAR_CLASS, semesterId = sem.id, name = "특강", headcount = "5", user = "담당자", weekly = false,
                dates = mapOf(d("2026-12-08") to listOf(BookingByEachDate("09:30", "11:00", b.id))),
            ),
        )
        assertEquals(listOf(c.id), api.moveOptions(lectureRule.id, examDays).free.map { it.id })
        assertEquals(listOf(b.id, c.id), api.moveOptions(lectureRule.id, d("2026-12-01")).free.map { it.id })

        val result = assertIs<SaveResult.Conflicted>(api.moveOccurrences(lectureRule.id, examDays, b.id, "기말 시험 기간"))
        assertEquals(listOf(d("2026-12-08") to b.id), result.conflicts.map { it.date to it.classroomId })
        assertEquals(examDays.map { it to a.id }, roomsOn(examDays), "한 날짜라도 겹치면 아무 날짜도 옮기지 않는다")
        assertEquals(emptyList(), lectureRule.deltas)
    }

    @Test
    fun allDuplicateDaysCanBeCanceledTogether() {
        api.cancelOccurrences(lectureRule.id, examDays)
        assertEquals(emptyList(), api.conflicts())
        assertEquals(emptyList(), roomsOn(examDays))
        assertEquals(examDays, lectureRule.deltas.filter { it.type == ExceptionType.CANCEL }.map { it.startDate })

        // 일정이 없는 날짜가 섞이면 하나도 휴강하지 않는다.
        val again = assertFailsWith<ApiException> { api.cancelOccurrences(lectureRule.id, listOf(d("2026-11-24"), d("2026-12-01"))) }
        assertEquals(ApiError.INVALID to "${d("2026-12-01").label()}에 일정이 없습니다.", again.error to again.message)
        assertEquals(1, roomsOn(listOf(d("2026-11-24"))).size)
    }

    @Test
    fun blocksAreNeitherMovedNorCanceled() {
        val block = saveLeaving(
            BookingRequest(
                type = UsageType.BLOCK, semesterId = sem.id, name = "입학시험", headcount = "", user = "미기재", weekly = true,
                from = "2026-11-24", to = "2026-12-08",
                rules = listOf(BookingByWeeklyPeriodicalRule(days = setOf(DayOfWeek.TUESDAY), startDate = "08:00", endDate = "22:00", rooms = listOf(a.id))),
            ),
        )
        val rule = api.findUsage(block)!!.roomOccupancies.single()
        assertEquals(MoveBlock.BLOCK_USAGE, api.moveOptions(rule.id, examDays.take(2)).blocked)
        val move = assertFailsWith<ApiException> { api.moveOccurrences(rule.id, examDays.take(2), b.id, "사유") }
        assertEquals("대여불가는 다른 강의실로 옮길 수 없습니다.", move.message)
        val cancel = assertFailsWith<ApiException> { api.cancelOccurrences(rule.id, examDays.take(2)) }
        assertEquals("대여불가는 휴강할 수 없습니다.", cancel.message)
    }

    @Test
    fun manyPairsAreSuppressedAndUnsuppressedInOneGo() {
        // 12/15 11시에 A를 쓰는 세미나를 둔다. 시험과 한 쌍이 더 겹쳐, 수업×시험(3일)과 합쳐 두 쌍이다.
        saveLeaving(weekly(UsageType.NON_REGULAR_CLASS, "세미나", a, "2026-12-15", "2026-12-15", "11:00", "12:00"))
        val pairs = api.conflicts().map { it.occupancyId1 to it.occupancyId2 }.distinct()
        assertEquals(2, pairs.size)
        api.suppressDuplicates(pairs, " 협의 완료 ")
        assertEquals(emptyList(), api.conflicts())
        assertEquals(listOf("협의 완료"), api.suppressDuplicateOccupancies().map { it.reason }.distinct())

        // 하나라도 없는 쌍이 섞이면 아무것도 풀지 않는다.
        api.unsuppressDuplicate(pairs[0].first, pairs[0].second)
        val e = assertFailsWith<ApiException> { api.unsuppressDuplicates(pairs) }
        assertEquals(ApiError.NOT_FOUND, e.error)
        assertEquals(1, api.suppressDuplicateOccupancies().size)
        api.unsuppressDuplicates(pairs.drop(1))
        assertEquals(emptyList(), api.suppressDuplicateOccupancies())
        assertEquals(4, api.conflicts().size)

        assertEquals(ApiError.INVALID, assertFailsWith<ApiException> { api.suppressDuplicates(emptyList(), "사유") }.error)
        assertEquals(ApiError.INVALID, assertFailsWith<ApiException> { api.suppressDuplicates(pairs, " ") }.error)
    }

    @Test
    fun aReasonCanCoverOnlyTheChosenConflicts() {
        // 12/15에 A를 통째로 막는 대여불가는 수업·시험과 모두 겹친다. 시험과의 중복만 사유로 무시하고 수업과의 중복은 남긴다.
        val request = BookingRequest(
            type = UsageType.BLOCK, semesterId = sem.id, name = "입학시험", headcount = "", user = "미기재", weekly = false,
            dates = mapOf(d("2026-12-15") to listOf(BookingByEachDate("08:00", "22:00", a.id))),
        )
        val seen = api.reviewBooking(request).conflicts
        // 미리 본 중복에서 새 신청 쪽 번호는 저장할 때 정해지므로, 상대 쪽 번호로만 견준다.
        assertEquals(setOf(lecture, exam), seen.flatMap { listOf(it.usageId1, it.usageId2) }.filter { it == lecture || it == exam }.toSet())
        val withLecture: (ConflictDTO) -> Boolean = { it.usageId1 == lecture || it.usageId2 == lecture }
        val result = api.saveBooking(request, ConflictApproval(seen, "시험 감독 협의", leave = seen.filter(withLecture)))
        val saved = assertIs<SaveResult.Saved<RoomUsageId>>(result)

        val open = api.conflicts().filter { it.usageId1 == saved.value || it.usageId2 == saved.value }
        assertEquals(listOf(lecture), open.map { if (it.usageId1 == saved.value) it.usageId2 else it.usageId1 })
        val suppressed = api.suppressDuplicateOccupancies().single()
        assertEquals("시험 감독 협의", suppressed.reason)
        assertEquals(listOf(exam), saved.suppressedConflicts.map { if (it.usageId1 == saved.value) it.usageId2 else it.usageId1 })
        assertTrue(api.findUsage(exam)!!.roomOccupancies.any { it.id == suppressed.occupancyId1 || it.id == suppressed.occupancyId2 })
    }
}
