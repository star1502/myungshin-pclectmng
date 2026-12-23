package com.example.pclectmng.occupy.ui.common

import com.example.pclectmng.occupy.DTO.weekOfTerm

import com.example.pclectmng.occupy.DTO.semesterOf

import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.format.hm
import com.example.pclectmng.occupy.format.parseTime
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlin.test.Test
import com.example.pclectmng.occupy.domain.nextSemester
import kotlin.test.assertEquals

/** 주차는 개강일부터 7일씩 센다(달력의 월~일 주가 아니다). */
class TermWeekTest {
    private fun d(s: String) = LocalDate.parse(s)
    private fun week(monday: String, days: Int = 6) = (0 until days).map { d(monday).plus(it, DateTimeUnit.DAY) }

    /** 2026-2: 9/1(화) 개강 */
    private val fall = SemesterDTO(
        name = "2026-2",
        regularStartDate = d("2026-09-01"), regularEndDate = d("2026-12-21"),
        seasonalStartDate = d("2026-12-22"), seasonalEndDate = d("2027-01-13"),
        vacationStartDate = d("2027-01-14"), vacationEndDate = d("2027-02-28"),
    )

    /** 수요일 개강 학기 */
    private val wednesday = SemesterDTO(
        name = "2027-1",
        regularStartDate = d("2027-03-03"), regularEndDate = d("2027-06-22"),
        seasonalStartDate = d("2027-06-23"), seasonalEndDate = d("2027-07-14"),
        vacationStartDate = d("2027-07-15"), vacationEndDate = d("2027-08-31"),
    )

    @Test
    fun weekStartsOnTheFirstDayOfTerm() {
        // 수요일 개강: 1주차는 수요일~다음 주 화요일
        assertEquals(1, weekOfTerm(wednesday, d("2027-03-03")))
        assertEquals(1, weekOfTerm(wednesday, d("2027-03-09")))
        assertEquals(2, weekOfTerm(wednesday, d("2027-03-10")))

        // 2026-2(화요일 개강): 12/14(월)는 15주차, 12/15(화)~12/21(월)이 16주차. 신청서의 '12/21(월) 16주차'와 같다.
        assertEquals(1, weekOfTerm(fall, d("2026-09-01")))
        assertEquals(1, weekOfTerm(fall, d("2026-09-07")))
        assertEquals(2, weekOfTerm(fall, d("2026-09-08")))
        assertEquals(15, weekOfTerm(fall, d("2026-12-14")))
        assertEquals(16, weekOfTerm(fall, d("2026-12-15")))
        assertEquals(16, weekOfTerm(fall, d("2026-12-21")))
        // 정규학기 밖
        assertEquals(null, weekOfTerm(fall, d("2026-08-31")))
        assertEquals(null, weekOfTerm(fall, d("2026-12-22")))

        assertEquals("2026-2 · 16주차", termLabel(fall, d("2026-12-21")))
        assertEquals("2026-2 · 계절학기", termLabel(fall, d("2026-12-22")))
        assertEquals("2026-2 · 방학", termLabel(fall, d("2027-01-20")))
        assertEquals("학기 범위 밖", termLabel(null, d("2026-08-31")))
    }

    @Test
    fun calendarWeekShowsEveryTermWeekItCovers() {
        val semesters = listOf(fall, wednesday)
        // 월~토 화면: 월요일은 앞 주차, 화요일부터 다음 주차
        assertEquals("2026-2 · 15–16주차", termLabel(semesters, week("2026-12-14")))
        // 개강 주: 8/31(월)은 학기 밖이라 빼고 1주차만
        assertEquals("2026-2 · 1주차", termLabel(semesters, week("2026-08-31")))
        assertEquals("2026-2 · 1–2주차", termLabel(semesters, week("2026-09-07")))
        // 정규학기 마지막 날 뒤로 계절학기가 이어지는 주
        assertEquals("2026-2 · 16주차 · 계절학기", termLabel(semesters, week("2026-12-21", 7)))
        assertEquals("2026-2 · 계절학기 · 방학", termLabel(semesters, week("2027-01-11")))
        // 수요일 개강 학기의 둘째 주(월~토): 월·화는 1주차, 수~토는 2주차
        assertEquals("2027-1 · 1–2주차", termLabel(semesters, week("2027-03-08")))
        // 어느 학기에도 없는 주
        assertEquals("학기 범위 밖", termLabel(semesters, week("2026-08-17")))
    }

    @Test
    fun weeksAlignWithCalendarWhenTermStartsOnMonday() {
        val monday = fall.copy(name = "월요일 개강", regularStartDate = d("2026-08-31"))
        assertEquals("월요일 개강 · 16주차", termLabel(listOf(monday), week("2026-12-14")))
        assertEquals(17, weekOfTerm(monday, d("2026-12-21")))
    }

    @Test
    fun automaticSemesterCrossesLeapDayAndStartsAfterLatestVacation() {
        val fall = nextSemester(emptyList(), d("2024-01-20"))
        assertEquals(d("2023-09-01"), fall.regularStartDate)
        assertEquals(d("2024-02-29"), fall.vacationEndDate)
        assertEquals("계절학기", termKind(fall, fall.seasonalEndDate))
        assertEquals("방학", termKind(fall, fall.vacationStartDate))
        val spring = nextSemester(listOf(fall), d("2024-01-20"))
        assertEquals(d("2024-03-01"), spring.regularStartDate)
        assertEquals(d("2024-08-31"), spring.vacationEndDate)
        assertEquals(d("2024-09-01"), nextSemester(listOf(fall, spring), d("2024-01-20")).regularStartDate)
    }

    @Test
    fun timeEntryRecognizesHoursAndFourDigits() {
        assertEquals("09:00", parseTime("09")?.hm())
        assertEquals("18:30", parseTime("1830")?.hm())
        assertEquals("18:30", parseTime("18:30")?.hm())
        listOf("", "2400", "10:60", "931", "aa09").forEach { assertEquals(null, parseTime(it)) }
    }
}
