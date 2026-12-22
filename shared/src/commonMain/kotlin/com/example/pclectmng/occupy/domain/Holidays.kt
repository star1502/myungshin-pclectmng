package com.example.pclectmng.occupy.domain

import com.example.pclectmng.occupy.DTO.RoomUsageDTO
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

/** 일자 지정 신청인지: 모든 일정이 하루짜리다. 신청 수정 양식이 ‘날짜 지정’으로 열리는 조건과 같다. */
val RoomUsageDTO.isDatedBooking: Boolean
    get() = roomOccupancies.isNotEmpty() && roomOccupancies.all { it.startDate == it.endDate }

/**
 * 주말·공휴일 사용 포함 여부. 일자 지정 신청만 판정하고, 매주 반복 신청은 늘 false다.
 * [days]는 실제 사용일(하루 휴강한 날을 뺀 날)이다.
 * 정규 외 사용·시험 대여·외부 대여만 토·일요일과 공휴일을 보고, 정규수업과 대여불가는 주말·공휴일에 있어도 늘 false다.
 * 사용 목록의 ‘주말·공휴일’ 칸과 신청서 목록 Excel의 ‘주말·공휴일 사용 포함’ 칸에서 함께 쓴다.
 */
fun RoomUsageDTO.usesRestDay(days: Iterable<LocalDate>, holidays: Set<LocalDate>): Boolean =
    isDatedBooking && days.any { day ->
        when (usageType) {
            UsageType.REGULAR_CLASS -> false
            UsageType.NON_REGULAR_CLASS,
            UsageType.EXAM_RENTAL,
            UsageType.EXTERNAL_RENTAL -> day.isWeekendOrHoliday(holidays)
            UsageType.BLOCK -> false
        }
    }
