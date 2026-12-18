package com.example.pclectmng.occupy.db.entity

import com.example.pclectmng.occupy.model.*

import kotlinx.datetime.LocalDate

/** 학기 (semester). 정규학기·계절학기·방학 기간이 모두 있어야 한다. */
data class SemesterEntity(
    val id: SemesterId = SemesterId(0),
    /** 예: "2026-1" (UNIQUE) */
    val name: String,
    val regularStartDate: LocalDate,
    val regularEndDate: LocalDate,
    val seasonalStartDate: LocalDate,
    val seasonalEndDate: LocalDate,
    val vacationStartDate: LocalDate,
    val vacationEndDate: LocalDate,
) {
    init {
        requireNotBlank(name, "name")
        requirePeriod(regularStartDate, regularEndDate, "정규학기")
        requirePeriod(seasonalStartDate, seasonalEndDate, "계절학기")
        requirePeriod(vacationStartDate, vacationEndDate, "방학")
    }
}
