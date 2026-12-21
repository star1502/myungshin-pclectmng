package com.example.pclectmng.occupy.domain

import com.example.pclectmng.occupy.model.UsageType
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

/**
 * 주말·공휴일 사용 포함 여부. [days]는 실제 사용일(하루 휴강한 날을 뺀 날)이다.
 * 정규수업은 공휴일에 수업하지 않으므로 토·일만 보고, 그 밖의 사용은 매주 반복이 평일 공휴일에 걸치는 것도 포함한다.
 * 사용 목록의 표시와 신청서 목록 Excel의 ‘주말·공휴일 사용 포함’ 칸에서 함께 쓴다.
 */
fun usesRestDay(type: UsageType, days: Iterable<LocalDate>, holidays: Set<LocalDate>): Boolean = days.any { day ->
    when (type) {
        UsageType.REGULAR_CLASS -> day.isWeekend()
        UsageType.NON_REGULAR_CLASS,
        UsageType.EXAM_RENTAL,
        UsageType.EXTERNAL_RENTAL,
        UsageType.BLOCK -> day.isWeekendOrHoliday(holidays)
    }
}
