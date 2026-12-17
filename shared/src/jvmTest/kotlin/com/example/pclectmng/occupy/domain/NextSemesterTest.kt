package com.example.pclectmng.occupy.domain

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** ‘학기 추가’ 의 기본값 (윤년·최근 학기 다음 날 시작은 TermWeekTest 에서 본다) */
class NextSemesterTest {
    private fun d(s: String) = LocalDate.parse(s)

    @Test
    fun periodsAndNameFollowTheStartDate() {
        val fall = nextSemester(emptyList(), d("2026-12-17"))
        assertEquals("2026-2", fall.name)
        assertEquals(d("2026-09-01"), fall.regularStartDate)
        assertEquals(d("2026-12-21"), fall.regularEndDate)
        assertEquals(d("2026-12-22"), fall.seasonalStartDate)
        assertEquals(d("2027-01-11"), fall.seasonalEndDate)
        assertEquals(d("2027-01-12"), fall.vacationStartDate)
        assertEquals(d("2027-02-28"), fall.vacationEndDate)
        assertEquals("2026-1", nextSemester(emptyList(), d("2026-05-10")).name)
    }

    @Test
    fun duplicateNamesGetANumber() {
        val fall = nextSemester(emptyList(), d("2026-12-17"))
        assertEquals("2027-1", nextSemester(listOf(fall), d("2026-12-17")).name)
        assertEquals("2027-1 (2)", nextSemester(listOf(fall.copy(name = "2027-1")), d("2026-12-17")).name)
        assertEquals("2027-1 (3)", nextSemester(listOf(fall.copy(name = "2027-1"), fall.copy(name = "2027-1 (2)")), d("2026-12-17")).name)
    }
}
