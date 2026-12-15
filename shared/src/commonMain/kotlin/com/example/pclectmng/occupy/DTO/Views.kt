package com.example.pclectmng.occupy.DTO

import com.example.pclectmng.occupy.db.entity.ClassroomId
import com.example.pclectmng.occupy.db.entity.RoomOccupancyDeltaId
import com.example.pclectmng.occupy.db.entity.RoomOccupancyId
import com.example.pclectmng.occupy.db.entity.RoomUsageId
import com.example.pclectmng.occupy.db.entity.UsageType
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/**
 * 실제 점유 발생분 1건 (뷰 v_effective_occupancy 의 1행, 읽기 전용).
 * 반복 규칙을 날짜별로 펼치고 예외(취소/변경)를 적용한 결과이며, 취소된 장소사용은 포함하지 않는다.
 * 주간/전체 사용현황표는 이 목록으로 그린다.
 */
data class EffectiveOccupancyDTO(
    val occupancyId: RoomOccupancyId,
    val usageId: RoomUsageId,
    val date: LocalDate,
    val classroomId: ClassroomId,
    val startTime: LocalTime,
    val endTime: LocalTime,
    /** 이 날짜에 적용된 MODIFY 예외. 없으면 null. */
    val exceptionId: RoomOccupancyDeltaId?,
    val usageType: UsageType,
    val usageName: String,
    val userName: String,
    val department: String?,
    val headcount: Int,
    val isPending: Boolean,
) {
    val dayOfWeek: DayOfWeek get() = date.dayOfWeek
    val isModified: Boolean get() = exceptionId != null
}

/**
 * 같은 강의실·같은 날짜에 시간이 겹치는 발생분 쌍 (뷰 v_conflict 의 1행, 읽기 전용).
 * [SuppressDuplicateOccupancyDTO] 로 무시 처리된 쌍은 나오지 않는다. 항상 occupancyId1 < occupancyId2.
 */
data class ConflictDTO(
    val classroomId: ClassroomId,
    val date: LocalDate,
    val occupancyId1: RoomOccupancyId,
    val usageId1: RoomUsageId,
    val startTime1: LocalTime,
    val endTime1: LocalTime,
    val occupancyId2: RoomOccupancyId,
    val usageId2: RoomUsageId,
    val startTime2: LocalTime,
    val endTime2: LocalTime,
)
