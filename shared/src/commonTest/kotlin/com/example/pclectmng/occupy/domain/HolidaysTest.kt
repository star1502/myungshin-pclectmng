package com.example.pclectmng.occupy.domain

import com.example.pclectmng.occupy.DTO.RoomOccupancyDTO
import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.model.SemesterId
import com.example.pclectmng.occupy.model.UsageType
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HolidaysTest {

    private fun d(s: String) = LocalDate.parse(s)

    /** 등록된 공휴일: 추석 연휴(목), 대체공휴일(월), 토요일과 겹친 개천절 */
    private val holidays = setOf(d("2026-09-24"), d("2026-10-05"), d("2026-10-03"))

    @Test
    fun weekendsAreRestDaysWithoutAnyHolidayList() {
        assertTrue(d("2026-10-17").isWeekendOrHoliday(emptySet())) // 토
        assertTrue(d("2026-10-18").isWeekendOrHoliday(emptySet())) // 일
        assertTrue(d("2030-01-05").isWeekend())
        assertFalse(d("2026-10-16").isWeekendOrHoliday(emptySet())) // 금
    }

    @Test
    fun onlyRegisteredHolidaysAreRestDaysOnWeekdays() {
        assertTrue(d("2026-09-24").isWeekendOrHoliday(holidays))
        assertTrue(d("2026-10-05").isWeekendOrHoliday(holidays))
        assertFalse(d("2026-09-24").isWeekend())
        assertFalse(d("2026-09-23").isWeekendOrHoliday(holidays))
        // 등록하지 않은 공휴일(9/25 추석)은 평일로 본다.
        assertFalse(d("2026-09-25").isWeekendOrHoliday(holidays))
        assertFalse(d("2026-09-24").isWeekendOrHoliday(emptySet()))
    }

    /** [dates]마다 하루짜리 일정을 둔 일자 지정 신청 */
    private fun dated(type: UsageType, vararg dates: String) = usage(type, dates.map { d(it) }.map { occupancy(setOf(it.dayOfWeek), it, it) })

    private fun usage(type: UsageType, rules: List<RoomOccupancyDTO>) = RoomUsageDTO(
        usageType = type, semesterId = SemesterId(1), appliedOn = d("2026-09-01"), headcount = null,
        usageName = "실습", userName = "담당자", startDate = rules.minOf { it.startDate }, endDate = rules.maxOf { it.endDate },
        roomOccupancies = rules, usingPrograms = emptyList(),
    )

    private fun occupancy(days: Set<DayOfWeek>, from: LocalDate, to: LocalDate) = RoomOccupancyDTO(
        usageId = RoomUsageId(0), days = days, startDate = from, endDate = to, classroomId = ClassroomId(1),
        startTime = LocalTime(9, 0), endTime = LocalTime(10, 0), deltas = emptyList(),
    )

    private fun RoomUsageDTO.usesRestDay(vararg days: String) = usesRestDay(days.map { d(it) }, holidays)

    @Test
    fun regularClassesAndBlocksAreNeverMarked() {
        // 정규수업과 대여불가는 평일 공휴일(9/24 목)이나 토요일(10/17)에 있어도 표시하지 않는다.
        listOf(UsageType.REGULAR_CLASS, UsageType.BLOCK).forEach { type ->
            assertFalse(dated(type, "2026-09-23", "2026-09-24").usesRestDay("2026-09-23", "2026-09-24"), "$type")
            assertFalse(dated(type, "2026-09-23", "2026-10-17").usesRestDay("2026-09-23", "2026-10-17"), "$type")
        }
    }

    @Test
    fun rentalsCountWeekendsAndWeekdayHolidays() {
        listOf(UsageType.NON_REGULAR_CLASS, UsageType.EXAM_RENTAL, UsageType.EXTERNAL_RENTAL).forEach { type ->
            assertTrue(dated(type, "2026-10-17").usesRestDay("2026-10-17"), "$type") // 토
            val usage = dated(type, "2026-09-23", "2026-09-24")
            assertTrue(usage.usesRestDay("2026-09-23", "2026-09-24"), "$type")
            assertFalse(usage.usesRestDay(listOf(d("2026-09-23"), d("2026-09-24")), emptySet()), "$type")
            // 공휴일 하루를 휴강해 실제 사용일에서 빠지면 포함되지 않는다.
            assertFalse(usage.usesRestDay("2026-09-23"), "$type")
        }
    }

    @Test
    fun weeklyBookingsAreNeverMarked() {
        // 매주 토요일 반복: 주말에 쓰지만 일자 지정 신청이 아니므로 표시하지 않는다.
        val weekly = usage(UsageType.NON_REGULAR_CLASS, listOf(occupancy(setOf(DayOfWeek.SATURDAY), d("2026-10-03"), d("2026-10-31"))))
        assertFalse(weekly.isDatedBooking)
        assertFalse(weekly.usesRestDay("2026-10-03", "2026-10-10"))
        // 일자 지정과 매주 반복이 섞여 있어도 일자 지정 신청이 아니다.
        val mixed = usage(UsageType.EXAM_RENTAL, weekly.roomOccupancies + occupancy(setOf(DayOfWeek.WEDNESDAY), d("2026-09-23"), d("2026-09-23")))
        assertFalse(mixed.isDatedBooking)
        assertTrue(dated(UsageType.EXAM_RENTAL, "2026-09-23").isDatedBooking)
    }
}
