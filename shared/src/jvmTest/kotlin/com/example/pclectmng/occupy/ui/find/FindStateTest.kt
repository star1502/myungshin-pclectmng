package com.example.pclectmng.occupy.ui.find

import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.EffectiveOccupancyDTO
import com.example.pclectmng.occupy.DTO.RoomFitDTO
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.model.Campus
import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.model.ProgramId
import com.example.pclectmng.occupy.model.RoomOccupancyId
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.ui.week.TermPart
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.plus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** 빈 강의실 찾기의 날짜·요일·기간 계산과 강의실 판정 */
class FindStateTest {
    private fun d(s: String) = LocalDate.parse(s)

    private val winter = SemesterDTO(
        name = "2026-2", regularStartDate = d("2026-09-01"), regularEndDate = d("2026-12-21"),
        seasonalStartDate = d("2026-12-22"), seasonalEndDate = d("2027-01-13"),
        vacationStartDate = d("2026-12-22"), vacationEndDate = d("2027-02-28"),
    )

    private fun room(id: Int, name: String = "강의실 $id", seats: Int = 40) = ClassroomDTO(ClassroomId(id.toLong()), Campus.CAMPUS_1, name, seats, emptyList())

    private fun busy(room: ClassroomDTO, date: String) = EffectiveOccupancyDTO(
        RoomOccupancyId(1L), RoomUsageId(1L), d(date), room.id, LocalTime(15, 0), LocalTime(16, 0), null,
        UsageType.EXAM_RENTAL, "시험", "담당", null, null, false,
    )

    private fun fit(room: ClassroomDTO, vararg busyOn: String, tooSmall: Boolean = false, missing: List<ProgramId> = emptyList()) =
        judge(RoomFitDTO(room, busyOn.map { busy(room, it) }, tooSmall, missing))

    @Test
    fun weekdayDatesKeepHolidays() {
        // 겨울 계절학기 12/22(화)~1/13(수)의 월·수: 월 3일, 수 4일
        val dates = weekdayDates(TermPart.Seasonal.of(winter), setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY))
        assertEquals(listOf("2026-12-23", "2026-12-28", "2026-12-30", "2027-01-04", "2027-01-06", "2027-01-11", "2027-01-13").map(::d), dates)
        // 공휴일도 빼지 않는다(저장된 매주 일정이 공휴일에도 있다). 1/1은 금요일이다.
        assertEquals(listOf("2027-01-01", "2027-01-08").map(::d), weekdayDates(TermPart.Seasonal.of(winter), setOf(DayOfWeek.FRIDAY)).filter { it.year == 2027 })
        assertEquals(emptyList(), weekdayDates(TermPart.Seasonal.of(winter), emptySet()))
    }

    @Test
    fun datesTitleGroupsDaysByMonth() {
        assertEquals("12월 14일·16일", datesTitle(listOf(d("2026-12-16"), d("2026-12-14"))))
        assertEquals("12월 30일·31일, 1월 4일", datesTitle(listOf(d("2026-12-30"), d("2027-01-04"), d("2026-12-31"))))
    }

    @Test
    fun periodNamesFollowTheSeasonAfterTheTerm() {
        assertEquals("겨울 계절학기", partLabel(winter, TermPart.Seasonal))
        assertEquals("겨울방학", partLabel(winter, TermPart.Vacation))
        assertEquals("정규학기", partLabel(winter, TermPart.Regular))
        assertEquals("여름 계절학기", partLabel(winter.copy(name = "2027-1"), TermPart.Seasonal))
        assertEquals("계절학기", partLabel(winter.copy(name = "특별학기"), TermPart.Seasonal))
        assertEquals(TermPart.Seasonal, partOf(winter, d("2026-12-28")))
        assertEquals(TermPart.Regular, partOf(winter, d("2026-10-01")))
        assertEquals(TermPart.Regular, partOf(winter, d("2026-08-01")))
    }

    @Test
    fun startsFromTheShownDayOnceAndKeepsAtMostSevenDates() {
        val find = FindState()
        find.start(d("2026-12-16"), winter)
        assertEquals(listOf(d("2026-12-16")), find.dates)
        assertEquals(setOf(DayOfWeek.WEDNESDAY), find.weekdays)
        assertEquals(TermPart.Regular, find.part)
        // 두 번째부터는 고른 것을 그대로 둔다.
        find.start(d("2026-12-28"), winter)
        assertEquals(listOf(d("2026-12-16")), find.dates)

        (1..10).forEach { find.addDate(d("2026-12-16").plus(it, DateTimeUnit.DAY)) }
        assertEquals(MaxFindDates, find.dates.size)
        assertEquals(find.dates.sorted(), find.dates)
        find.removeDate(d("2026-12-16"))
        assertFalse(d("2026-12-16") in find.dates)
    }

    @Test
    fun customPeriodStartsFromThePeriodThatWasShown() {
        val find = FindState()
        find.start(d("2026-12-28"), winter)
        assertEquals(TermPart.Seasonal, find.part)
        find.choosePart(null, winter)
        assertEquals(d("2026-12-22")..d("2027-01-13"), find.periodOf(winter))
        find.customTo = "2026. 12. 1."
        assertNull(find.periodOf(winter), "종료일이 시작일보다 앞이면 기간이 없다")
        find.choosePart(TermPart.Regular, null)
        assertNull(find.periodOf(null), "학기가 없으면 학기 부분 기간도 없다")
    }

    @Test
    fun verdictPrefersBusyThenSeatsThenPrograms() {
        val r = room(1, seats = 24)
        assertEquals(FitState.Busy, fit(r, "2026-12-17", tooSmall = true).state)
        assertEquals(FitState.TooSmall, fit(r, tooSmall = true, missing = listOf(ProgramId(3))).state)
        assertEquals(FitState.MissingProgram, fit(r, missing = listOf(ProgramId(3))).state)
        assertEquals(FitState.Fits, fit(r).state)
    }

    @Test
    fun statusSaysWhichDaysAreTaken() {
        val days = listOf("2026-12-16", "2026-12-17", "2026-12-18").map(::d)
        val r = room(1, "진리관 210 실습실", 36)
        // 쓰이고 있으면 겹친 날만 늘어놓는다.
        assertEquals("16일·17일·18일 사용 중", statusText(fit(r, "2026-12-16", "2026-12-17", "2026-12-18"), days, false, null))
        assertEquals("16일·17일 사용 중", statusText(fit(r, "2026-12-16", "2026-12-17"), days, false, null))
        assertEquals("17일 사용 중", statusText(fit(r, "2026-12-17"), days, false, null))
        assertEquals("정원 36석", statusText(fit(r, tooSmall = true), days, false, null))
        assertEquals("SPSS 29 없음", statusText(fit(r, missing = listOf(ProgramId(3))), days, false, "SPSS 29"))
        assertNull(statusText(fit(r), days, false, null))
        // 달이 다르면 월/일로 적는다.
        val apart = listOf(d("2026-12-30"), d("2027-01-04"))
        assertEquals("1/4 사용 중", statusText(fit(r, "2027-01-04"), apart, false, null))

        // 요일로 찾기는 학기 보기 블록과 같은 날짜 형식이다.
        val weekdays = weekdayDates(TermPart.Seasonal.of(winter), setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY))
        assertEquals("1/4·11 사용 중", statusText(fit(r, "2027-01-04", "2027-01-11"), weekdays, true, null))
        assertEquals("12/23·28·30, 1/4 외 3 사용 중", statusText(fit(r, *weekdays.map { it.toString() }.toTypedArray()), weekdays, true, null))
    }

    @Test
    fun nearMissesAreSuitableRoomsTakenOnAFewDays() {
        assertEquals(1, nearLimit(1))
        assertEquals(1, nearLimit(3))
        assertEquals(2, nearLimit(7))
        val week = listOf("2026-12-23", "2026-12-28", "2026-12-30", "2027-01-04", "2027-01-06", "2027-01-11", "2027-01-13")
        val two = fit(room(1), week[3], week[5])
        val three = fit(room(2), week[0], week[1], week[2])
        val small = fit(room(3), week[4]).let { RoomFinding(it.room, it.busyDates, it.state, suitable = false) }
        val free = fit(room(4))
        assertEquals(listOf(two.room), nearMisses(listOf(two, three, small, free), week.size).map { it.room })
        // 하루만 고르면 ‘며칠만 겹치는 곳’은 없다.
        assertTrue(nearMisses(listOf(fit(room(5), week[0])), 1).isEmpty())
    }
}
