package com.example.pclectmng.occupy.DTO

import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil

/** 학기 전체 기간: 개강일부터 방학 종료일까지 */
val SemesterDTO.wholePeriod: ClosedRange<LocalDate> get() = regularStartDate..vacationEndDate

/** [date]가 속한 학기(개강일부터 방학 끝까지). 없으면 null */
fun semesterOf(semesters: List<SemesterDTO>, date: LocalDate): SemesterDTO? = semesters.firstOrNull {
    date in it.wholePeriod
}

/**
 * [date]가 정규학기 몇 주차인지. 정규학기 밖이면 null.
 * 주차는 달력의 주(월~일)가 아니라 개강일부터 7일씩 센다. 개강이 수요일이면 1주차는 수요일~다음 주 화요일.
 */
fun weekOfTerm(s: SemesterDTO, date: LocalDate): Int? =
    if (date in s.regularStartDate..s.regularEndDate) s.regularStartDate.daysUntil(date) / 7 + 1 else null
