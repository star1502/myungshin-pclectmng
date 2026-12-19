package com.example.pclectmng.occupy.db.entity

import com.example.pclectmng.occupy.model.*

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/**
 * 장소점유 세부내역(room_occupancy): 하나의 주 단위 반복 규칙.
 *
 * [startDate]~[endDate] 사이의 [days] 요일마다 [classroomId] 강의실을 [startTime]~[endTime] 동안 점유한다.
 * 시간·강의실이 같은 요일은 한 규칙에 모은다(예: 매주 화·목 12:00~13:15).
 * 단발성 사용은 startDate == endDate로 표현한다. 기간은 소속 [RoomUsageEntity] 기간 안에 있어야 한다(트리거).
 */
data class RoomOccupancyEntity(
    val id: RoomOccupancyId = RoomOccupancyId(0),
    val usageId: RoomUsageId,
    /** 반복요일(하나 이상). DB에는 "0101000" 꼴로 저장한다([toDayBits]). */
    override val days: Set<DayOfWeek>,
    override val startDate: LocalDate,
    override val endDate: LocalDate,
    /** 사용강의실 */
    val classroomId: ClassroomId,
    val startTime: LocalTime,
    val endTime: LocalTime,
    /** 이 강의실에 배정한 인원. null이면 신청의 사용인원 */
    val headcount: Int? = null,
) : WeeklyRule {
    init {
        requireRule(days, startDate, endDate, startTime, endTime)
        require(headcount == null || headcount > 0) { "headcount 는 1 이상이어야 합니다: $headcount" }
    }
}

/**
 * 장소점유 세부내역의 예외적 변경(room_occupancy_delta).
 *
 * [startDate]~[endDate]에 해당하는 [occupancyId]의 사용분을
 *  - [ExceptionType.CANCEL]: 취소
 *  - [ExceptionType.MODIFY]: 지정한 값(new*)으로 변경. null인 값은 원래 값을 유지한다.
 * 같은 세부내역의 예외 기간끼리는 겹칠 수 없다(트리거).
 */
data class RoomOccupancyDeltaEntity(
    val id: RoomOccupancyDeltaId = RoomOccupancyDeltaId(0),
    /** target_ID */
    val occupancyId: RoomOccupancyId,
    val type: ExceptionType,
    val startDate: LocalDate,
    val endDate: LocalDate,
    val newStartTime: LocalTime? = null,
    val newEndTime: LocalTime? = null,
    val newClassroomId: ClassroomId? = null,
    val reason: String? = null,
) {
    init {
        requireDelta(type, startDate, endDate, newStartTime, newEndTime, newClassroomId, reason)
    }

    companion object {
        fun cancel(occupancyId: RoomOccupancyId, startDate: LocalDate, endDate: LocalDate = startDate) =
            RoomOccupancyDeltaEntity(occupancyId = occupancyId, type = ExceptionType.CANCEL, startDate = startDate, endDate = endDate)

        fun modify(
            occupancyId: RoomOccupancyId,
            startDate: LocalDate,
            endDate: LocalDate = startDate,
            newStartTime: LocalTime? = null,
            newEndTime: LocalTime? = null,
            newClassroomId: ClassroomId? = null,
        ) = RoomOccupancyDeltaEntity(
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
