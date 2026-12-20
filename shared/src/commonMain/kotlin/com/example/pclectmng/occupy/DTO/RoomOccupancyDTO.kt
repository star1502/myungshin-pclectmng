package com.example.pclectmng.occupy.DTO

import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.model.ExceptionType
import com.example.pclectmng.occupy.model.RoomOccupancyDeltaId
import com.example.pclectmng.occupy.model.RoomOccupancyId
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.model.WeeklyRule
import com.example.pclectmng.occupy.model.requireDelta
import com.example.pclectmng.occupy.model.requireRule
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/**
 * 장소점유 세부내역(room_occupancy): 하나의 주 단위 반복 규칙.
 *
 * [startDate]~[endDate] 사이의 [days] 요일마다 [classroomId] 강의실을 [startTime]~[endTime] 동안 점유한다.
 * 시간·강의실이 같은 요일은 한 규칙에 모은다(예: 매주 화·목 12:00~13:15).
 * 단발성 사용은 startDate == endDate로 표현한다. 기간은 소속 [RoomUsageDTO] 기간 안에 있어야 한다(트리거).
 */
data class RoomOccupancyDTO(
    val id: RoomOccupancyId = RoomOccupancyId(0),
    val usageId: RoomUsageId,
    /** 반복요일(하나 이상) */
    override val days: Set<DayOfWeek>,
    override val startDate: LocalDate,
    override val endDate: LocalDate,
    /** 사용강의실 */
    val classroomId: ClassroomId,
    val startTime: LocalTime,
    val endTime: LocalTime,
    val deltas: List<RoomOccupancyDeltaDTO>,
    /** 이 강의실에 배정한 인원. null이면 신청의 사용인원을 쓴다(여러 강의실에 나눠 쓰는 분산 시험 등에서 적는다). */
    val headcount: Int? = null,
) : WeeklyRule {
    init {
        requireRule(days, startDate, endDate, startTime, endTime)
        require(headcount == null || headcount > 0) { "headcount 는 1 이상이어야 합니다: $headcount" }
    }

    /** [date]에 이 일정이 실제로 있는지. 규칙상 사용 날짜이고 그날을 덮는 휴강([ExceptionType.CANCEL])이 없는 날이다. */
    fun heldOn(date: LocalDate): Boolean =
        occursOn(date) && deltas.none { it.type == ExceptionType.CANCEL && date in it.startDate..it.endDate }
}

/**
 * 장소점유 세부내역의 예외적 변경(room_occupancy_delta).
 *
 * [startDate]~[endDate]에 해당하는 [occupancyId]의 사용분을
 *  - [ExceptionType.CANCEL]: 취소
 *  - [ExceptionType.MODIFY]: 지정한 값(new*)으로 변경. null인 값은 원래 값을 유지한다.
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
        requireDelta(type, startDate, endDate, newStartTime, newEndTime, newClassroomId, reason)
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
