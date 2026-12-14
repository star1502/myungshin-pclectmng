package com.example.pclectmng.occupy.db.entity

import kotlinx.datetime.LocalDate

/** 학기 (semester) */
data class Semester(
    val id: Long = 0,
    /** 예: "2026-1" (UNIQUE) */
    val name: String,
    val regularStartDate: LocalDate,
    val regularEndDate: LocalDate,
    val seasonalStartDate: LocalDate? = null,
    val seasonalEndDate: LocalDate? = null,
    val vacationStartDate: LocalDate? = null,
    val vacationEndDate: LocalDate? = null,
) {
    init {
        requireNotBlank(name, "name")
        requirePeriod(regularStartDate, regularEndDate, "정규학기")
        require((seasonalStartDate == null) == (seasonalEndDate == null)) { "계절학기 시작/종료일은 함께 지정해야 합니다." }
        require((vacationStartDate == null) == (vacationEndDate == null)) { "방학 시작/종료일은 함께 지정해야 합니다." }
        if (seasonalStartDate != null && seasonalEndDate != null) requirePeriod(seasonalStartDate, seasonalEndDate, "계절학기")
        if (vacationStartDate != null && vacationEndDate != null) requirePeriod(vacationStartDate, vacationEndDate, "방학")
    }
}
