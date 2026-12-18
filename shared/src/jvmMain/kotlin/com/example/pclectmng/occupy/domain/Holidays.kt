package com.example.pclectmng.occupy.domain

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate

/*
 * 쉬는 날 판정.
 *
 * 공휴일 목록은 파일(holiday 테이블)에 저장된다. 설정의 ‘공휴일’ 화면에서 해마다 넣고,
 * 임시공휴일은 지정되는 대로 더한다. 넣지 않은 해에는 공휴일 목록이 없으므로 주말만 구별된다.
 */

/** 토·일요일인지. */
fun LocalDate.isWeekend(): Boolean = dayOfWeek == DayOfWeek.SATURDAY || dayOfWeek == DayOfWeek.SUNDAY

/** 토·일요일이거나 등록된 공휴일([holidays])인지. */
fun LocalDate.isWeekendOrHoliday(holidays: Set<LocalDate>): Boolean = isWeekend() || this in holidays
