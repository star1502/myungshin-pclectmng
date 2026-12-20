package com.example.pclectmng.occupy.ui.week

import com.example.pclectmng.occupy.DTO.ConflictDTO
import com.example.pclectmng.occupy.DTO.EffectiveOccupancyDTO
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.model.RoomOccupancyId
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.model.UsageType
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals

class TermViewTest {
    private fun d(s: String) = LocalDate.parse(s)
    private val range = d("2026-09-01")..d("2026-09-30")

    private fun on(id: Long, date: String, start: Int = 9, end: Int = 10) = EffectiveOccupancyDTO(
        occupancyId = RoomOccupancyId(id), usageId = RoomUsageId(id), date = d(date), classroomId = ClassroomId(1),
        startTime = LocalTime(start, 0), endTime = LocalTime(end, 0), exceptionId = null, usageType = UsageType.REGULAR_CLASS,
        usageName = "사용 $id", userName = "담당자", department = null, headcount = null, isPending = false,
    )

    @Test
    fun partsCoverRegularSeasonalVacationAndBoth() {
        val s = SemesterDTO(
            name = "2026-2", regularStartDate = d("2026-09-01"), regularEndDate = d("2026-12-16"),
            seasonalStartDate = d("2026-12-22"), seasonalEndDate = d("2027-01-13"),
            vacationStartDate = d("2027-01-14"), vacationEndDate = d("2027-02-28"),
        )
        assertEquals(d("2026-09-01")..d("2026-12-16"), TermPart.Regular.of(s))
        assertEquals(d("2026-12-22")..d("2027-01-13"), TermPart.Seasonal.of(s))
        assertEquals(d("2027-01-14")..d("2027-02-28"), TermPart.Vacation.of(s))
        assertEquals(d("2026-12-22")..d("2027-02-28"), TermPart.Break.of(s))
    }

    @Test
    fun weeklyItemsCarryNoDatesAndHolidaysDoNotBreakTheRun() {
        // 9월의 화요일은 1·8·15·22·29일. 22일이 공휴일이면 나머지 네 번으로 매주 있는 일정이다.
        val tuesdays = listOf("2026-09-01", "2026-09-08", "2026-09-15", "2026-09-29").map { on(1, it) }
        val twice = listOf("2026-09-08", "2026-09-22").map { on(2, it, 13, 14) }
        val items = termItems(tuesdays + twice, range, setOf(d("2026-09-22")), emptyList(), emptySet())
        assertEquals(listOf(true, false), items.map { it.weekly })
        assertEquals("9/8·22", termDates(items[1].dates))
    }

    @Test
    fun conflictIsMarkedOnlyWhereDatesActuallyOverlap() {
        val a = listOf("2026-09-02", "2026-09-09").map { on(1, it) }
        val b = listOf(on(2, "2026-09-09"))
        val c = listOf(on(3, "2026-09-16"))
        val cf = ConflictDTO(ClassroomId(1), d("2026-09-09"), RoomOccupancyId(1), RoomUsageId(1), LocalTime(9, 0), LocalTime(10, 0),
            RoomOccupancyId(2), RoomUsageId(2), LocalTime(9, 0), LocalTime(10, 0))
        val open = termItems(a + b + c, range, emptySet(), listOf(cf), emptySet()).associate { it.sample.occupancyId.value to (it.conflict to it.suppressed) }
        assertEquals(mapOf(1L to (true to false), 2L to (true to false), 3L to (false to false)), open)
        val settled = termItems(a + b + c, range, emptySet(), listOf(cf), setOf(RoomOccupancyId(2) to RoomOccupancyId(1))).associate { it.sample.occupancyId.value to (it.conflict to it.suppressed) }
        assertEquals(mapOf(1L to (false to true), 2L to (false to true), 3L to (false to false)), settled)
    }

    @Test
    fun datesAreWrittenAsOneDayARunOrAList() {
        assertEquals("12/14", termDates(listOf(d("2026-12-14"))))
        assertEquals("11/2–12/14", termDates(listOf("2026-11-02", "2026-11-09", "2026-11-16", "2026-11-23", "2026-11-30", "2026-12-07", "2026-12-14").map(::d)))
        assertEquals("10/19·26", termDates(listOf(d("2026-10-19"), d("2026-10-26"))))
        assertEquals("11/30, 12/1·8·15 외 2", termDates(listOf("2026-11-30", "2026-12-01", "2026-12-08", "2026-12-15", "2026-12-16", "2026-12-17").map(::d)))
    }
}
