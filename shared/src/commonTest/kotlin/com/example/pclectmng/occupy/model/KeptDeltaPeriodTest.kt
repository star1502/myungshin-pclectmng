package com.example.pclectmng.occupy.model

import kotlinx.datetime.DayOfWeek.MONDAY
import kotlinx.datetime.DayOfWeek.TUESDAY
import kotlinx.datetime.DayOfWeek.WEDNESDAY
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** 신청을 수정할 때 날짜별 변경에서 남는 기간([keptDeltaPeriod]). 2026-03-02는 월요일이다. */
class KeptDeltaPeriodTest {
    private fun d(s: String) = LocalDate.parse(s)
    private fun p(from: String, to: String) = d(from)..d(to)

    @Test
    fun deltaInsideNewPeriodIsKeptAsIs() {
        assertEquals(p("2026-03-09", "2026-03-09"), keptDeltaPeriod(p("2026-03-09", "2026-03-09"), p("2026-03-02", "2026-06-19"), setOf(MONDAY), setOf(MONDAY)))
    }

    @Test
    fun deltaIsTrimmedToNewPeriod() {
        assertEquals(p("2026-03-09", "2026-03-16"), keptDeltaPeriod(p("2026-03-09", "2026-03-23"), p("2026-03-02", "2026-03-16"), setOf(MONDAY), setOf(MONDAY)))
    }

    @Test
    fun deltaOutsideNewPeriodIsDropped() {
        assertNull(keptDeltaPeriod(p("2026-03-09", "2026-03-09"), p("2026-03-02", "2026-03-05"), setOf(MONDAY), setOf(MONDAY)))
    }

    @Test
    fun deltaOnRemovedWeekdayIsDropped() {
        assertNull(keptDeltaPeriod(p("2026-03-09", "2026-03-09"), p("2026-03-02", "2026-06-19"), setOf(MONDAY), setOf(TUESDAY)))
        assertNull(keptDeltaPeriod(p("2026-03-09", "2026-03-09"), p("2026-03-02", "2026-06-19"), setOf(MONDAY, WEDNESDAY), setOf(WEDNESDAY)))
    }

    @Test
    fun deltaIsKeptWhenAnyDayStaysOnSharedWeekday() {
        assertEquals(p("2026-03-09", "2026-03-11"), keptDeltaPeriod(p("2026-03-09", "2026-03-11"), p("2026-03-02", "2026-06-19"), setOf(MONDAY, WEDNESDAY), setOf(WEDNESDAY)))
    }
}
