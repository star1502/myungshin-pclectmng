package com.example.pclectmng.occupy.DTO

import com.example.pclectmng.occupy.model.rule

import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.model.ExceptionType
import com.example.pclectmng.occupy.model.RoomOccupancyDeltaId
import com.example.pclectmng.occupy.model.RoomOccupancyId
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.model.firstOnOrAfter
import com.example.pclectmng.occupy.model.requireMinutePrecision
import com.example.pclectmng.occupy.model.requirePeriod
import com.example.pclectmng.occupy.model.requireRule
import com.example.pclectmng.occupy.model.ruleDates
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/**
 * 장소점유 세부내역 (room_occupancy) — 하나의 주 단위 반복 규칙.
 *
 * [startDate]~[endDate] 사이의 [days] 요일마다 [classroomId] 강의실을 [startTime]~[endTime] 동안 점유한다.
 * 시간·강의실이 같은 요일은 한 규칙에 모은다 (예: 매주 화·목 12:00–13:15).
 * 단발성 사용은 startDate == endDate 로 표현한다. 기간은 소속 [RoomUsageDTO] 기간 안에 있어야 한다(트리거).
 */
data class RoomOccupancyDTO(
    val id: RoomOccupancyId = RoomOccupancyId(0),
    val usageId: RoomUsageId,
    /** 반복요일 (하나 이상) */
    val days: Set<DayOfWeek>,
    val startDate: LocalDate,
    val endDate: LocalDate,
    /** 사용강의실 */
    val classroomId: ClassroomId,
    val startTime: LocalTime,
    val endTime: LocalTime,

    val deltas: List<RoomOccupancyDeltaDTO>
) {
    init {
        requireRule(days, startDate, endDate, startTime, endTime)
    }

    /** 규칙상 첫 번째 사용 날짜. */
    val firstOccurrence: LocalDate get() = firstOnOrAfter(startDate, days)

    /** 규칙상 모든 사용 날짜 (예외 미적용). */
    fun occurrenceDates(): Sequence<LocalDate> = ruleDates(days, startDate, endDate)

    /** [date] 가 이 규칙의 사용 날짜인지. */
    fun occursOn(date: LocalDate): Boolean = date.dayOfWeek in days && date >= startDate && date <= endDate

    /**
     * 예외를 적용한 실제 사용 날짜들 (날짜순). CANCEL 예외가 걸린 날짜는 빠지고, MODIFY 예외가 걸린 날짜는 그 값으로 바뀐다.
     * [month] 를 주면 그 달(연·월)의 날짜만. 같은 세부내역의 예외 기간은 겹치지 않는다(트리거).
     * 장소사용의 취소 여부는 보지 않는다 — 취소된 사용의 날짜도 나온다.
     */
    fun effectiveOccurrences(month: LocalDate? = null): Sequence<Occurrence> = occurrenceDates()
        .filter { month == null || it.year == month.year && it.month == month.month }
        .mapNotNull { date ->
            val delta = deltas.find { date in it.startDate..it.endDate }
            if (delta?.type == ExceptionType.CANCEL) null
            else Occurrence(date, delta?.newStartTime ?: startTime, delta?.newEndTime ?: endTime, delta?.newClassroomId ?: classroomId, delta)
        }
}

/** 세부내역의 실제 사용 1회 ([RoomOccupancyDTO.effectiveOccurrences]). [delta] 는 그 날짜에 적용된 MODIFY 예외, 없으면 null. */
data class Occurrence(
    val date: LocalDate,
    val startTime: LocalTime,
    val endTime: LocalTime,
    val classroomId: ClassroomId,
    val delta: RoomOccupancyDeltaDTO?,
)

/**
 * 장소점유 세부내역의 예외적 변경 (room_occupancy_delta).
 *
 * [startDate]~[endDate] 에 해당하는 [occupancyId] 의 사용분을
 *  - [ExceptionType.CANCEL]: 취소
 *  - [ExceptionType.MODIFY]: 지정한 값(new*)으로 변경. null 인 값은 원래 값을 유지한다.
 * 같은 세부내역의 예외 기간끼리는 겹칠 수 없다(트리거).
 */
data class RoomOccupancyDeltaDTO(
    val id: RoomOccupancyDeltaId = RoomOccupancyDeltaId(0),
    val type: ExceptionType,
    val startDate: LocalDate,
    val endDate: LocalDate,
    val newStartTime: LocalTime? = null,
    val newEndTime: LocalTime? = null,
    val newClassroomId: ClassroomId? = null,
    val reason: String? = null,
) {
    init {
        requirePeriod(startDate, endDate, "예외")
        rule(reason == null || reason.isNotBlank()) { "변경 사유를 입력하세요." }
        requireMinutePrecision(newStartTime, "newStartTime")
        requireMinutePrecision(newEndTime, "newEndTime")
        val hasChange = newStartTime != null || newEndTime != null || newClassroomId != null
        when (type) {
            ExceptionType.CANCEL -> require(!hasChange) { "취소 예외에는 변경값을 지정할 수 없습니다." }
            ExceptionType.MODIFY -> require(hasChange) { "변경 예외에는 변경값이 하나 이상 필요합니다." }
        }
        if (newStartTime != null && newEndTime != null) {
            rule(newStartTime < newEndTime) { "변경 시작시각($newStartTime)이 종료시각($newEndTime)보다 빨라야 합니다." }
        }
    }

    companion object {
        fun cancel(occupancyId: RoomOccupancyId, startDate: LocalDate, endDate: LocalDate = startDate) =
            RoomOccupancyDeltaDTO(type = ExceptionType.CANCEL, startDate = startDate, endDate = endDate)

        fun modify(
            occupancyId: RoomOccupancyId,
            startDate: LocalDate,
            endDate: LocalDate = startDate,
            newStartTime: LocalTime? = null,
            newEndTime: LocalTime? = null,
            newClassroomId: ClassroomId? = null,
        ) = RoomOccupancyDeltaDTO(
            type = ExceptionType.MODIFY,
            startDate = startDate,
            endDate = endDate,
            newStartTime = newStartTime,
            newEndTime = newEndTime,
            newClassroomId = newClassroomId,
        )
    }
}
