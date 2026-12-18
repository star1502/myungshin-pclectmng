package com.example.pclectmng.occupy.domain

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HolidaysTest {

    private fun d(s: String) = LocalDate.parse(s)

    @Test
    fun weekendsAreRestDaysInAnyYear() {
        assertTrue(d("2026-10-17").isWeekendOrHoliday()) // 토
        assertTrue(d("2026-10-18").isWeekendOrHoliday()) // 일
        assertTrue(d("2030-01-05").isWeekendOrHoliday()) // 목록 밖의 해도 주말은 구별된다.
        assertFalse(d("2026-10-16").isWeekendOrHoliday()) // 금
    }

    @Test
    fun weekdayHolidaysIncludingSubstituteAndNewOnes() {
        assertEquals("추석 연휴", holidayName(d("2026-09-24")))
        assertEquals("대체공휴일(개천절)", holidayName(d("2026-10-05")))
        assertEquals("노동절", holidayName(d("2026-05-01")))
        assertEquals("제헌절", holidayName(d("2026-07-17")))
        assertEquals("대체공휴일(설날)", holidayName(d("2027-02-09")))
        assertTrue(d("2027-02-09").isWeekendOrHoliday())
        assertTrue(d("2026-09-24").isHoliday())
        assertFalse(d("2026-09-24").isWeekend())
        assertFalse(d("2026-10-17").isHoliday()) // 그냥 토요일
        assertFalse(d("2026-09-23").isWeekendOrHoliday())
        assertNull(holidayName(d("2026-06-05")))
    }

    @Test
    fun listedYearsMatchTheList() {
        assertEquals(2026..2027, HOLIDAY_YEARS)
        for (year in HOLIDAY_YEARS) {
            assertEquals("신정", holidayName(LocalDate(year, 1, 1)))
            assertEquals("기독탄신일", holidayName(LocalDate(year, 12, 25)))
        }
    }
}
