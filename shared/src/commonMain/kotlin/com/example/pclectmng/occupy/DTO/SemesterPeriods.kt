package com.example.pclectmng.occupy.DTO

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus

/** 학기 전체 기간: 개강일부터 방학 종료일까지 */
val SemesterDTO.wholePeriod: ClosedRange<LocalDate> get() = regularStartDate..vacationEndDate

/**
 * 이 학기로 저장할 수 있는 사용 기간: 직전 방학의 시작일부터 이 학기 방학 종료일까지.
 * 개강 전 방학에 시작하는 사용(예: 2학기 신청인데 8월 말에 시작)을 이 학기로 받는다.
 * 앞 학기가 등록되어 있지 않으면 개강일 두 달 전부터로 본다. [semesters]는 등록된 학기 모두다.
 */
fun SemesterDTO.allowedPeriod(semesters: List<SemesterDTO>): ClosedRange<LocalDate> {
    val previous = semesters.filter { it.id != id && it.vacationEndDate < regularStartDate }.maxByOrNull { it.vacationEndDate }
    return (previous?.vacationStartDate ?: regularStartDate.minus(2, DateTimeUnit.MONTH))..vacationEndDate
}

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
