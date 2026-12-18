package com.example.pclectmng.occupy.db.entity

import com.example.pclectmng.occupy.model.requireNotBlank
import kotlinx.datetime.LocalDate

/** 공휴일(holiday). PK = holidayDate. 날짜 하나에 한 행이다. */
data class HolidayEntity(
    val holidayDate: LocalDate,
    /** 예: "어린이날", "대체공휴일(광복절)" */
    val name: String,
) {
    init {
        requireNotBlank(name, "name")
    }
}
