package com.example.pclectmng.occupy.db.entity

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.plus

/**
 * 장소점유 세부내역 (room_occupancy) — 하나의 주 단위 반복 규칙.
 *
 * [startDate]~[endDate] 사이의 모든 [dayOfWeek] 에 [classroomId] 강의실을 [startTime]~[endTime] 동안 점유한다.
 * 단발성 사용은 startDate == endDate 로 표현한다. 기간은 소속 [RoomUsage] 기간 안에 있어야 한다(트리거).
 */
data class RoomOccupancy(
    val id: Long = 0,
    val usageId: Long,
    /** 반복요일 */
    val dayOfWeek: DayOfWeek,
    val startDate: LocalDate,
    val endDate: LocalDate,
    /** 사용강의실 */
    val classroomId: Long,
    val startTime: LocalTime,
    val endTime: LocalTime,
) {
    init {
        requirePeriod(startDate, endDate, "세부내역")
        requireMinutePrecision(startTime, "startTime")
        requireMinutePrecision(endTime, "endTime")
        require(startTime < endTime) { "시작시각($startTime)이 종료시각($endTime)보다 빨라야 합니다." }
        require(firstOccurrence <= endDate) { "$startDate~$endDate 기간에 $dayOfWeek 이(가) 없습니다." }
    }

    /** 규칙상 첫 번째 사용 날짜. */
    val firstOccurrence: LocalDate get() = firstOnOrAfter(startDate, dayOfWeek)

    /** 규칙상 모든 사용 날짜 (예외 미적용). */
    fun occurrenceDates(): Sequence<LocalDate> =
        generateSequence(firstOccurrence) { it.plus(7, DateTimeUnit.DAY) }.takeWhile { it <= endDate }

    /** [date] 가 이 규칙의 사용 날짜인지. */
    fun occursOn(date: LocalDate): Boolean = date.dayOfWeek == dayOfWeek && date >= startDate && date <= endDate
}

/**
 * 장소점유 세부내역의 예외적 변경 (occupancy_exception).
 *
 * [startDate]~[endDate] 에 해당하는 [occupancyId] 의 사용분을
 *  - [ExceptionType.CANCEL]: 취소
 *  - [ExceptionType.MODIFY]: 지정한 값(new*)으로 변경. null 인 값은 원래 값을 유지한다.
 * 같은 세부내역의 예외 기간끼리는 겹칠 수 없다(트리거).
 */
data class OccupancyException(
    val id: Long = 0,
    /** target_ID */
    val occupancyId: Long,
    val type: ExceptionType,
    val startDate: LocalDate,
    val endDate: LocalDate,
    val newStartTime: LocalTime? = null,
    val newEndTime: LocalTime? = null,
    val newClassroomId: Long? = null,
) {
    init {
        requirePeriod(startDate, endDate, "예외")
        requireMinutePrecision(newStartTime, "newStartTime")
        requireMinutePrecision(newEndTime, "newEndTime")
        val hasChange = newStartTime != null || newEndTime != null || newClassroomId != null
        when (type) {
            ExceptionType.CANCEL -> require(!hasChange) { "취소 예외에는 변경값을 지정할 수 없습니다." }
            ExceptionType.MODIFY -> require(hasChange) { "변경 예외에는 변경값이 하나 이상 필요합니다." }
        }
        if (newStartTime != null && newEndTime != null) {
            require(newStartTime < newEndTime) { "변경 시작시각($newStartTime)이 종료시각($newEndTime)보다 빨라야 합니다." }
        }
    }

    companion object {
        fun cancel(occupancyId: Long, startDate: LocalDate, endDate: LocalDate = startDate) =
            OccupancyException(occupancyId = occupancyId, type = ExceptionType.CANCEL, startDate = startDate, endDate = endDate)

        fun modify(
            occupancyId: Long,
            startDate: LocalDate,
            endDate: LocalDate = startDate,
            newStartTime: LocalTime? = null,
            newEndTime: LocalTime? = null,
            newClassroomId: Long? = null,
        ) = OccupancyException(
            occupancyId = occupancyId,
            type = ExceptionType.MODIFY,
            startDate = startDate,
            endDate = endDate,
            newStartTime = newStartTime,
            newEndTime = newEndTime,
            newClassroomId = newClassroomId,
        )
    }
}

/**
 * 겹치는 장소사용 무시 Case (overlap_ignore).
 * 같은 쌍이 두 번 저장되지 않도록 항상 occupancyId1 < occupancyId2 이다. [of] 로 만들면 순서를 맞춰 준다.
 */
data class OverlapIgnore(
    val occupancyId1: Long,
    val occupancyId2: Long,
    /** 사유메모 (필수) */
    val reason: String,
) {
    init {
        require(occupancyId1 < occupancyId2) { "occupancyId1 < occupancyId2 여야 합니다: $occupancyId1, $occupancyId2" }
        require(reason.isNotBlank()) { "무시 사유를 입력해야 합니다." }
    }

    companion object {
        fun of(occupancyIdA: Long, occupancyIdB: Long, reason: String) =
            OverlapIgnore(minOf(occupancyIdA, occupancyIdB), maxOf(occupancyIdA, occupancyIdB), reason)
    }
}
