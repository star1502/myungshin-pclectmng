package com.example.pclectmng.occupy.domain

import com.example.pclectmng.occupy.api.BookingRequest

import com.example.pclectmng.occupy.api.BookingByEachDate

import com.example.pclectmng.occupy.api.BookingByWeeklyPeriodicalRule

import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.ProgramDTO
import com.example.pclectmng.occupy.DTO.RoomOccupancyDTO
import com.example.pclectmng.occupy.DTO.RoomOccupancyDeltaDTO
import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.model.Campus
import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.model.ProgramId
import com.example.pclectmng.occupy.model.RoomOccupancyId
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.model.SemesterId
import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.format.label
import com.example.pclectmng.occupy.format.period
import com.example.pclectmng.occupy.format.short
import kotlinx.datetime.DayOfWeek.MONDAY
import kotlinx.datetime.DayOfWeek.THURSDAY
import kotlinx.datetime.DayOfWeek.TUESDAY
import kotlinx.datetime.DayOfWeek.WEDNESDAY
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** 사용 등록 양식의 입력 → 일정·입력 오류·확인 사항(화면 없이) */
class BookingFormTest {
    private fun d(s: String) = LocalDate.parse(s)
    private fun t(s: String) = LocalTime.parse(s)

    private val python = ProgramDTO(ProgramId(1), "Python")
    private val office = ProgramDTO(ProgramId(2), "오피스")
    private val programs = listOf(python, office)
    private val room301 = ClassroomDTO(ClassroomId(1), Campus.CAMPUS_1, "301", 40, listOf(python))
    private val room302 = ClassroomDTO(ClassroomId(2), Campus.CAMPUS_1, "302", 20, emptyList())
    private val room303 = ClassroomDTO(ClassroomId(3), Campus.CAMPUS_1, "303", 40, emptyList())
    private val rooms = listOf(room301, room302, room303)
    private val semester = SemesterDTO(
        SemesterId(1), "2026-1",
        regularStartDate = d("2026-03-02"), regularEndDate = d("2026-06-19"),
        seasonalStartDate = d("2026-06-25"), seasonalEndDate = d("2026-07-15"),
        vacationStartDate = d("2026-07-16"), vacationEndDate = d("2026-08-31"),
    )

    private fun weekly(vararg rules: BookingByWeeklyPeriodicalRule, from: String = "2026-03-02", to: String = "2026-06-19", editing: RoomUsageDTO? = null) =
        BookingForm(
            BookingRequest(
                editingId = editing?.id, type = UsageType.REGULAR_CLASS, semesterId = semester.id, name = "자료구조", headcount = "30", user = "김교수",
                weekly = true, from = from, to = to, rules = rules.toList(),
            ),
            semester, editing,
        )

    private fun dated(perDate: Map<LocalDate, List<BookingByEachDate>>) =
        BookingForm(
            BookingRequest(type = UsageType.EXAM_RENTAL, semesterId = semester.id, name = "중간고사", headcount = "30", user = "김교수", weekly = false, dates = perDate),
            semester,
        )

    /** 정규수업 1건: 월 09:00~10:30, 301호, id 7 */
    private val original = RoomOccupancyDTO(
        RoomOccupancyId(7), RoomUsageId(3), setOf(MONDAY), d("2026-03-02"), d("2026-06-19"), room301.id, t("09:00"), t("10:30"), emptyList(),
    )
    private val editing = RoomUsageDTO(
        id = RoomUsageId(3), usageType = UsageType.REGULAR_CLASS, semesterId = semester.id, appliedOn = d("2026-02-10"), headcount = 30,
        usageName = "자료구조", userName = "김교수", startDate = original.startDate, endDate = original.endDate,
        roomOccupancies = listOf(original), usingPrograms = emptyList(),
    )

    private fun editRule(vararg rooms: ClassroomDTO, original: RoomOccupancyDTO? = this.original) =
        BookingByWeeklyPeriodicalRule(setOf(MONDAY), "09:00", "10:30", rooms.map { it.id }, original?.id, "2026-03-02", "2026-06-19")

    @Test
    fun movingOnlyTheSplitPartOfAClassRequiresConfirmation() {
        val before = editRule(room301).copy(untilDate = "2026-03-08")
        val after = editRule(room302, original = null).copy(sinceDate = "2026-03-09", splitFromId = original.id)
        fun checkSplit(part: BookingByWeeklyPeriodicalRule) = weekly(before, part, editing = editing).check(rooms, programs)
        assertTrue(checkSplit(after).movingClass)
        assertFalse(checkSplit(after.copy(rooms = listOf(room301.id, room302.id))).movingClass)
        assertFalse(checkSplit(after.copy(rooms = listOf(room301.id), startDate = "08:00")).movingClass)
    }

    @Test
    fun retainedTemporaryRoomsUseTheNewHeadcountAndRequiredPrograms() {
        val move = RoomOccupancyDeltaDTO.modify(original.id, d("2026-03-09"), newClassroomId = room302.id)
        val old = editing.copy(headcount = 5, roomOccupancies = listOf(original.copy(deltas = listOf(move))))
        val available = listOf(room301, room302.copy(brokenSeats = 2))
        fun review(vararg rules: BookingByWeeklyPeriodicalRule): BookingCheck {
            val form = weekly(*rules, editing = old)
            return form.copy(request = form.request.copy(requiredPrograms = setOf(python.id))).check(available, programs)
        }
        val base = editRule(room301)
        val check = review(base)
        assertEquals(emptyList(), check.problems)
        assertEquals(available, check.usedRooms)
        assertTrue(check.notes.any { "302" in it && "18석" in it })
        assertTrue(check.notes.any { "302" in it && "Python" in it })
        assertFalse(check.movingClass)

        val before = base.copy(untilDate = "2026-03-08")
        val after = base.copy(originalId = null, splitFromId = original.id, sinceDate = "2026-03-09")
        assertTrue(review(before, after).notes.any { "18석" in it })
        assertFalse(review(before, after.copy(people = mapOf(room301.id to "18"))).notes.any { "초과" in it })
        assertEquals(listOf(room301), review(before).usedRooms)
        assertEquals(listOf(room301), review(base.copy(days = setOf(TUESDAY))).usedRooms)
    }

    @Test
    fun weeklyRulePutsAllChosenDaysIntoOneOccupancyPerRoom() {
        val check = weekly(BookingByWeeklyPeriodicalRule(setOf(TUESDAY, THURSDAY), "12", "1315", listOf(room301.id, room302.id))).check(rooms, programs)

        assertEquals(emptyList(), check.problems)
        assertEquals(listOf(room301.id, room302.id), check.occupancies.map { it.classroomId })
        assertTrue(check.occupancies.all { it.days == setOf(TUESDAY, THURSDAY) && it.startTime == t("12:00") && it.endTime == t("13:15") })
        assertTrue(check.occupancies.all { it.id == RoomOccupancyId(0) && it.startDate == d("2026-03-02") && it.endDate == d("2026-06-19") })
        assertEquals(listOf("일정 1", "일정 1"), check.labels)
        assertEquals(listOf(room301, room302), check.usedRooms)
        assertEquals(d("2026-03-02"), check.start)
        assertEquals(d("2026-06-19"), check.end)
        assertEquals(2 * check.occupancies.first().occurrenceDates().count(), check.total)
        assertFalse(check.movingClass)
    }

    @Test
    fun weeklyProblemsComeInRuleOrderThenBasicInfo() {
        val form = weekly(
            BookingByWeeklyPeriodicalRule(emptySet(), rooms = listOf(room301.id)),
            BookingByWeeklyPeriodicalRule(setOf(MONDAY), "25", "10", listOf(room301.id)),
            BookingByWeeklyPeriodicalRule(setOf(MONDAY), "10", "0930", listOf(room301.id)),
            BookingByWeeklyPeriodicalRule(setOf(MONDAY), "09", "10"),
            BookingByWeeklyPeriodicalRule(setOf(MONDAY), "09", "10", listOf(room301.id), sinceDate = "2026-04-01", untilDate = "2026-03-01"),
        ).let { it.copy(request = it.request.copy(name = " ", headcount = "0", user = ""), semester = null) }
        assertEquals(
            listOf(
                "일정 1의 요일을 선택하세요.",
                "일정 2의 시작·종료 시간을 입력하세요. 예시 09, 0930",
                "일정 3의 종료 시간은 시작 시간(10:00) 이후여야 합니다.",
                "일정 4의 강의실을 선택하세요.",
                "일정 5의 시작일과 종료일을 확인하세요.",
                "설정에서 학기를 먼저 추가하세요.",
                "사용 이름을 입력하세요.",
                "사용 인원은 1명 이상이어야 합니다.",
                "사용자를 입력하세요.",
            ),
            form.check(rooms, programs).problems,
        )
    }

    @Test
    fun newRegistrationChecksTheFormPeriod() {
        val rule = BookingByWeeklyPeriodicalRule(setOf(MONDAY), rooms = listOf(room301.id))
        assertEquals(
            listOf("시작일과 종료일을 입력하세요.", "일정 1의 시작일과 종료일을 확인하세요."),
            weekly(rule, from = "", to = "2026-06-19").check(rooms, programs).problems,
        )
        assertEquals(
            listOf("기간의 끝은 시작(${d("2026-04-01").short()}) 이후여야 합니다.", "일정 1의 시작일과 종료일을 확인하세요."),
            weekly(rule, from = "2026. 4. 1.", to = "2026/3/1").check(rooms, programs).problems,
        )
    }

    @Test
    fun missingWeekdayIsAnErrorWhenRegisteringButOnlyWhenAllAreMissingWhenEditing() {
        // 3/2(월)~3/3(화): 수요일이 없다.
        val monWed = BookingByWeeklyPeriodicalRule(setOf(MONDAY, WEDNESDAY), rooms = listOf(room301.id))
        val missing = "${period(d("2026-03-02"), d("2026-03-03"))}에 수요일이 없습니다. 기간을 늘리거나 요일을 변경하세요."
        val created = weekly(monWed, from = "2026-03-02", to = "2026-03-03").check(rooms, programs)
        assertEquals(listOf(missing), created.problems)
        assertEquals(emptyList(), created.occupancies)

        val edited = weekly(monWed.copy(sinceDate = "2026-03-02", untilDate = "2026-03-03"), editing = editing).check(rooms, programs)
        assertEquals(emptyList(), edited.problems)
        assertEquals(listOf(setOf(MONDAY, WEDNESDAY)), edited.occupancies.map { it.days })

        val wedThu = BookingByWeeklyPeriodicalRule(setOf(THURSDAY, WEDNESDAY), rooms = listOf(room301.id), sinceDate = "2026-03-02", untilDate = "2026-03-03")
        assertEquals(
            listOf("${period(d("2026-03-02"), d("2026-03-03"))}에 수·목요일이 없습니다. 기간을 늘리거나 요일을 변경하세요."),
            weekly(wedThu, editing = editing).check(rooms, programs).problems,
        )
    }

    @Test
    fun editingKeepsTheOriginalIdOnTheOriginalRoomOrTheFirstRoom() {
        fun ids(vararg rooms: ClassroomDTO, original: RoomOccupancyDTO? = this.original) =
            weekly(editRule(*rooms, original = original), editing = editing).check(this.rooms, programs).occupancies.map { it.classroomId.value to it.id.value }

        assertEquals(listOf(1L to 7L), ids(room301))
        // 원래 강의실이 남아 있으면 그 강의실에 이어진다.
        assertEquals(listOf(2L to 0L, 1L to 7L), ids(room302, room301))
        // 원래 강의실을 뺐으면 첫 강의실에 이어진다.
        assertEquals(listOf(2L to 7L, 3L to 0L), ids(room302, room303))
        // 새로 추가한 일정
        assertEquals(listOf(2L to 0L), ids(room302, original = null))
    }

    @Test
    fun movingARegularClassIsReported() {
        assertFalse(weekly(editRule(room301), editing = editing).check(rooms, programs).movingClass)
        assertFalse(weekly(editRule(room302, room301), editing = editing).check(rooms, programs).movingClass)
        assertTrue(weekly(editRule(room302), editing = editing).check(rooms, programs).movingClass)
        // 원래 일정을 뺐다.
        assertTrue(weekly(editRule(room302, original = null), editing = editing).check(rooms, programs).movingClass)
        // 정규수업이 아니면 묻지 않는다.
        val rental = editing.copy(usageType = UsageType.EXTERNAL_RENTAL)
        assertFalse(weekly(editRule(room302), editing = rental).check(rooms, programs).movingClass)
    }

    @Test
    fun byDateMakesOneOccupancyPerLineInDateOrder() {
        val check = dated(
            mapOf(
                d("2026-03-04") to listOf(BookingByEachDate("10", "12", room301.id), BookingByEachDate("13:00", "1400", room302.id)),
                d("2026-03-02") to listOf(BookingByEachDate("09", "10", room301.id, RoomOccupancyId(5))),
            ),
        ).check(rooms, programs)

        assertEquals(emptyList(), check.problems)
        assertEquals(listOf(d("2026-03-02"), d("2026-03-04"), d("2026-03-04")), check.occupancies.map { it.startDate })
        assertTrue(check.occupancies.all { it.startDate == it.endDate && it.days == setOf(it.startDate.dayOfWeek) })
        assertEquals(listOf(5L, 0L, 0L), check.occupancies.map { it.id.value })
        assertEquals(listOf(t("09:00"), t("10:00"), t("13:00")), check.occupancies.map { it.startTime })
        assertEquals(listOf(d("2026-03-02").label(), d("2026-03-04").label(), d("2026-03-04").label()), check.labels)
        assertEquals(3, check.total)
    }

    @Test
    fun byDateProblems() {
        assertEquals(listOf("사용 날짜를 선택하세요."), dated(emptyMap()).check(rooms, programs).problems)
        val day = d("2026-03-04")
        assertEquals(
            listOf(
                "${day.label()}의 시작·종료 시간을 입력하세요. 예시 09, 0930",
                "${day.label()}의 종료 시간은 시작 시간(12:00) 이후여야 합니다.",
                "${day.label()}의 강의실을 선택하세요.",
            ),
            dated(mapOf(day to listOf(BookingByEachDate("", "12", room301.id), BookingByEachDate("12", "11", room301.id), BookingByEachDate("10", "12", null))))
                .check(rooms, programs).problems,
        )
    }

    @Test
    fun notesWarnAboutCapacityProgramsAndTermPeriod() {
        val both = BookingByWeeklyPeriodicalRule(setOf(MONDAY), rooms = listOf(room301.id, room302.id))
        val form = weekly(both, from = "2026-03-02", to = "2026-07-20").let { it.copy(request = it.request.copy(requiredPrograms = setOf(python.id, office.id))) }
        assertEquals(
            listOf(
                "사용 인원이 302 정원 (20)명을 초과합니다.",
                "301에는 오피스가 설치되지 않았습니다.",
                "302에는 Python이 설치되지 않았습니다.",
                "302에는 오피스가 설치되지 않았습니다.",
                "정규수업이 정규학기·계절학기 기간을 벗어납니다.",
            ),
            form.check(rooms, programs).notes,
        )
        // 확인 사항은 저장을 막지 않는다. 학기 전체(개강일~방학 종료일) 안이라 입력 오류도 없다.
        assertEquals(emptyList(), form.check(rooms, programs).problems)

        val in301 = BookingByWeeklyPeriodicalRule(setOf(MONDAY), rooms = listOf(room301.id))
        // 정규학기 안, 계절학기 안이면 학기 기간 경고가 없다.
        assertEquals(emptyList(), weekly(in301).check(rooms, programs).notes)
        assertEquals(emptyList(), weekly(in301, from = "2026-06-25", to = "2026-07-15").check(rooms, programs).notes)
        // 정규수업이 아니면 학기 기간을 보지 않는다.
        assertEquals(emptyList(), weekly(in301, to = "2026-07-20").let { it.copy(request = it.request.copy(type = UsageType.EXTERNAL_RENTAL)) }.check(rooms, programs).notes)
        // 학기 전체를 벗어나면 유형과 관계없이 입력 오류다.
        val outside = weekly(in301, to = "2026-09-07").let { it.copy(request = it.request.copy(type = UsageType.EXTERNAL_RENTAL)) }.check(rooms, programs)
        assertEquals(listOf("사용 기간이 ${semester.name} 학기의 범위(3월 2일 – 8월 31일)를 벗어납니다. 학기를 바꾸거나 기간을 고치세요."), outside.problems)
    }
}
