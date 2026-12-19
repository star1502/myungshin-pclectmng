package com.example.pclectmng.occupy.DTO

import com.example.pclectmng.occupy.model.ExceptionType

import com.example.pclectmng.occupy.model.effectiveDates

import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.model.OccupancySlot
import com.example.pclectmng.occupy.model.RoomOccupancyDeltaId
import com.example.pclectmng.occupy.model.RoomOccupancyId
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.model.UsageType
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/**
 * 실제 사용 1회: 반복 규칙을 날짜별로 펼치고 날짜별 예외(취소·변경)를 적용한 결과의 한 날짜(읽기 전용).
 * 시간표·전체 현황·중복 판정과 목록의 횟수가 모두 이 자료로 계산된다.
 *
 * 저장소에서 읽은 목록에는 취소된 신청이 들어 있지 않다. 신청 하나에서 직접 계산하는
 * [effectiveOccupancies]에서는 신청의 취소 여부를 보지 않는다.
 */
data class EffectiveOccupancyDTO(
    override val occupancyId: RoomOccupancyId,
    val usageId: RoomUsageId,
    override val date: LocalDate,
    override val classroomId: ClassroomId,
    override val startTime: LocalTime,
    override val endTime: LocalTime,
    /** 이 날짜에 적용된 MODIFY 예외. 없으면 null. */
    val exceptionId: RoomOccupancyDeltaId?,
    val usageType: UsageType,
    val usageName: String,
    val userName: String,
    val department: String?,
    /** 이 강의실에 배정한 인원. 없으면 신청의 사용인원, 그것도 적지 않았으면 null */
    val headcount: Int?,
    val isPending: Boolean,
) : OccupancySlot {
    val dayOfWeek: DayOfWeek get() = date.dayOfWeek
    val isModified: Boolean get() = exceptionId != null
}

/**
 * 같은 강의실·같은 날짜에 시간이 겹치는 발생분 쌍(뷰 v_conflict의 1행, 읽기 전용).
 * [SuppressDuplicateOccupancyDTO]로 무시 처리된 쌍은 나오지 않는다. 항상 occupancyId1 < occupancyId2.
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

/**
 * 이 신청의 일정 [rule]의 실제 사용(날짜순): 휴강한 날은 빠지고 일시 변경한 날은 그 값으로 나온다.
 * [month]를 주면 그 달(연·월)의 날짜만. 신청의 취소 여부는 보지 않는다. 취소된 신청의 날짜도 나온다.
 */
fun RoomUsageDTO.effectiveOccupancies(rule: RoomOccupancyDTO, month: LocalDate? = null): Sequence<EffectiveOccupancyDTO> =
    effectiveDates(
        rule.occurrenceDates().filter { month == null || it.year == month.year && it.month == month.month },
        rule.deltas, { it.startDate..it.endDate }, { it.type == ExceptionType.CANCEL },
    ).map { (date, x) ->
        EffectiveOccupancyDTO(
            occupancyId = rule.id, usageId = id, date = date,
            classroomId = x?.newClassroomId ?: rule.classroomId, startTime = x?.newStartTime ?: rule.startTime, endTime = x?.newEndTime ?: rule.endTime,
            exceptionId = x?.id, usageType = usageType, usageName = usageName, userName = userName,
            department = department, headcount = rule.headcount ?: headcount, isPending = isPending,
        )
    }

/** 이 신청의 모든 일정의 실제 사용(일정 순서대로, 일정 안에서는 날짜순). */
fun RoomUsageDTO.effectiveOccupancies(month: LocalDate? = null): Sequence<EffectiveOccupancyDTO> =
    roomOccupancies.asSequence().flatMap { effectiveOccupancies(it, month) }

