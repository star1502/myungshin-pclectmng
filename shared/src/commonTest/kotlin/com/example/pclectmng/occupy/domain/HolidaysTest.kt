package com.example.pclectmng.occupy.domain

import com.example.pclectmng.occupy.model.UsageType
import kotlinx.datetime.LocalDate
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

    @Test
    fun regularClassesCountOnlyWeekendsAsRestDays() {
        // 평일 공휴일(9/24 목)에 걸친 정규수업은 주말·공휴일 사용이 아니다.
        assertFalse(usesRestDay(UsageType.REGULAR_CLASS, listOf(d("2026-09-23"), d("2026-09-24")), holidays))
        assertTrue(usesRestDay(UsageType.REGULAR_CLASS, listOf(d("2026-09-23"), d("2026-10-17")), holidays)) // 토
    }

    @Test
    fun otherUsagesCountWeekdayHolidaysToo() {
        val days = listOf(d("2026-09-23"), d("2026-09-24"))
        UsageType.entries.filter { it != UsageType.REGULAR_CLASS }.forEach { type ->
            assertTrue(usesRestDay(type, days, holidays), "$type")
            assertFalse(usesRestDay(type, days, emptySet()), "$type")
        }
        assertFalse(usesRestDay(UsageType.EXAM_RENTAL, emptyList(), holidays))
    }
}
