package com.example.pclectmng.occupy.DTO

import com.example.pclectmng.occupy.model.requireNotBlank
import kotlinx.datetime.LocalDate

/** 공휴일(holiday). 날짜 하나에 하나만 있다. 토·일요일과 겹치는 공휴일도 담는다. */
data class HolidayDTO(
    val date: LocalDate,
    /** 예: "어린이날", "대체공휴일(광복절)" */
    val name: String,
) {
    init {
        requireNotBlank(name, "name")
    }
}
