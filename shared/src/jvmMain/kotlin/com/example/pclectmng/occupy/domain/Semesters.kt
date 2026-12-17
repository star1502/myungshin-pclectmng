package com.example.pclectmng.occupy.domain

import com.example.pclectmng.occupy.DTO.SemesterDTO
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number
import kotlinx.datetime.plus

/**
 * ‘학기 추가’ 의 기본값: 최근 학기 방학 다음 날부터 반년. 학기 정보가 없을 때는 [today] 가 속한 학년의 3월/9월 기준.
 * 정규학기 16주, 계절학기 3주, 나머지는 방학이다. 이름은 "2026-2" 꼴이고, 같은 이름이 있으면 "2026-2 (2)" 처럼 번호를 붙인다.
 */
fun nextSemester(semesters: List<SemesterDTO>, today: LocalDate): SemesterDTO {
    val start = semesters.maxOfOrNull { it.vacationEndDate }?.plus(1, DateTimeUnit.DAY)
        ?: when (today.month.number) {
            1, 2 -> LocalDate(today.year - 1, 9, 1)
            in 3..8 -> LocalDate(today.year, 3, 1)
            else -> LocalDate(today.year, 9, 1)
        }
    val first = start.month.number in 3..8
    val year = if (start.month.number < 3) start.year - 1 else start.year
    val label = "$year-${if (first) 1 else 2}"
    var name = label
    var n = 2
    while (semesters.any { it.name == name }) name = "$label (${n++})"
    val seasonal = start.plus(16 * 7, DateTimeUnit.DAY)
    return SemesterDTO(
        name = name, regularStartDate = start, regularEndDate = seasonal.plus(-1, DateTimeUnit.DAY),
        seasonalStartDate = seasonal, seasonalEndDate = seasonal.plus(20, DateTimeUnit.DAY),
        vacationStartDate = seasonal.plus(21, DateTimeUnit.DAY),
        vacationEndDate = start.plus(6, DateTimeUnit.MONTH).plus(-1, DateTimeUnit.DAY),
    )
}
