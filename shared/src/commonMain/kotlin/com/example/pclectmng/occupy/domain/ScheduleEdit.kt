package com.example.pclectmng.occupy.domain

import com.example.pclectmng.occupy.DTO.effectiveOccupancies
import com.example.pclectmng.occupy.DTO.RoomOccupancyDTO
import com.example.pclectmng.occupy.DTO.RoomOccupancyDeltaDTO
import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.api.EditRange
import com.example.pclectmng.occupy.api.ScheduleEditRequest
import com.example.pclectmng.occupy.api.ScheduleEditReview
import com.example.pclectmng.occupy.model.EditScope
import com.example.pclectmng.occupy.model.ExceptionType
import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.model.ruleEditOf
import kotlinx.datetime.LocalDate

/**
 * 시간표 블록의 일정 수정([edit])이 [occ]에 할 수 있는 변경인지 본다. [usage]는 그 일정의 신청이다.
 *  - 지정한 날부터 수정의 적용 시작일은 일정 시작일부터 마지막 사용일 사이여야 한다.
 *  - 변경 범위 중 하루라도 정규수업의 실제 강의실이 바뀌면 한 번 더 묻는다.
 *  - 하루만 시작이나 종료 한쪽을 바꿔 둔 날이 새 시간과 어긋나면(시작이 종료보다 늦거나 같으면) 바꿀 수 없다.
 */
fun reviewScheduleEdit(usage: RoomUsageDTO, occ: RoomOccupancyDTO, edit: ScheduleEditRequest): ScheduleEditReview {
    val current = occ.deltas.firstOrNull { edit.date in it.startDate..it.endDate }
    val lastDate = occ.occurrenceDates().last()
    val st = edit.startTime
    val et = edit.endTime
    val from = edit.effectiveFrom
    val to = edit.effectiveTo
    val newRoom = edit.classroomId != occ.classroomId
    val newTime = st != occ.startTime || et != occ.endTime
    val single = !occ.isRepeated
    val canMoveDate = edit.range == EditRange.ONLY || single
    val movingDate = canMoveDate && edit.targetDate != null && edit.targetDate != edit.date
    val active = usage.effectiveOccupancies(occ)
    val scope = edit.scope()
    val kept = changesKeptBy(occ, edit)
    val periodHasModify = from != null && to != null && from <= to &&
        occ.deltas.any { it.type == ExceptionType.MODIFY && it.startDate <= to && from <= it.endDate }
    val issue = when {
        st == null || et == null -> "시작과 종료 시간을 입력하세요. 예시 09, 0930, 09:30"
        st >= et -> "종료 시간은 시작 시간보다 늦어야 합니다."
        canMoveDate && edit.targetDate == null -> "변경할 날짜를 확인하세요."
        edit.range == EditRange.ONLY && !occ.occursOn(edit.date) -> "선택한 날짜에 일정이 없습니다."
        edit.range == EditRange.FROM && (from == null || from !in occ.startDate..lastDate) -> "적용 시작일이 일정 기간을 벗어났습니다."
        edit.range == EditRange.PERIOD && (from == null || to == null || from > to) -> "적용 기간의 시작일과 종료일을 확인하세요."
        edit.range == EditRange.PERIOD && (from!! < occ.startDate || to!! > lastDate) -> "적용 기간이 일정 기간을 벗어났습니다."
        edit.range == EditRange.PERIOD && active.none { it.date in from!!..to!! } -> "선택한 기간에 일정이 없습니다."
        else -> kept.invertedBy(st, et).takeIf { it.isNotEmpty() }?.let(::invertedDaysSentence)
    }
    // 지정일 이후·전체 수정에서 유지되는 방 이동은 새 기본 강의실을 따르지 않는다.
    val needsMoveConfirm = usage.usageType == UsageType.REGULAR_CLASS && (movingDate || active.any { day ->
        scope != null && day.date in scope && day.classroomId != edit.classroomId &&
            kept.none { it.newClassroomId != null && day.date in it.startDate..it.endDate }
    })
    val affectedCount = when (edit.range) {
        EditRange.PERIOD -> if (from != null && to != null && from <= to) active.count { it.date in from..to } else null
        else -> from?.let { f -> active.count { it.date >= f } }
    }
    return ScheduleEditReview(
        issue = issue,
        changed = movingDate || newTime || newRoom || (if (edit.range == EditRange.PERIOD) periodHasModify else current != null) || edit.range == EditRange.ALL && edit.alignModified,
        needsMoveConfirm = needsMoveConfirm,
        affectedCount = affectedCount,
    )
}

/** 저장할 범위로 강의실 이동 확인과 빈 강의실 검색 대상을 함께 정한다. */
private operator fun EditScope.contains(date: LocalDate): Boolean = when (this) {
    EditScope.All -> true
    is EditScope.OnlyDate -> date == this.date
    is EditScope.From -> date >= from
    is EditScope.Period -> date in from..to
}

internal fun ScheduleEditRequest.roomCheckDates(usage: RoomUsageDTO, occ: RoomOccupancyDTO): List<LocalDate> {
    val scope = scope() ?: return emptyList()
    // 날짜도 바꾸는 단발 일정은 옮겨 갈 날의 강의실을 확인한다.
    if (scope is EditScope.OnlyDate || (scope == EditScope.All && !occ.isRepeated)) return listOf(targetDate ?: date)
    return usage.effectiveOccupancies(occ).map { it.date }.filter { it in scope }.toList()
}

/** 요청의 수정 범위. 지정한 날부터·기간 지정인데 날짜가 없으면 null이다. */
fun ScheduleEditRequest.scope(): EditScope? = when (range) {
    EditRange.ONLY -> EditScope.OnlyDate(date)
    EditRange.FROM -> effectiveFrom?.let { EditScope.From(it) }
    EditRange.ALL -> EditScope.All
    EditRange.PERIOD -> if (effectiveFrom != null && effectiveTo != null) EditScope.Period(effectiveFrom, effectiveTo) else null
}

/**
 * 전체 수정에서 일시 변경을 지우는지: 새 값으로 통일하기를 골랐거나, 한 번뿐인 일정일 때다.
 * 한 번뿐인 일정은 날짜별 변경을 남기지 않고 일정 자체를 바꾼다.
 */
fun ScheduleEditRequest.dropsModified(occ: RoomOccupancyDTO): Boolean =
    alignModified || !occ.isRepeated

/**
 * [edit]를 저장한 뒤에도 남아서 새 시간을 따르게 되는 날짜별 변경. 기간은 저장한 뒤의 기간이다.
 * 저장할 때와 같은 [ruleEditOf]로 정한다. 저장(OccupyService.saveScheduleEdit)에서는 적용 시작일 하루의 변경을 늘 먼저 걷는다.
 */
private fun changesKeptBy(occ: RoomOccupancyDTO, edit: ScheduleEditRequest): List<RoomOccupancyDeltaDTO> {
    val scope = edit.scope() ?: return emptyList()
    // 휴강한 날의 휴강은 걷지 않는다(저장할 때와 같다).
    val plan = ruleEditOf(scope, occ.firstOccurrence, occ::heldOn, alignModified = edit.dropsModified(occ), resetFirst = true)
    return occ.deltas.flatMap { x ->
        plan.followingParts(x.startDate..x.endDate, x.type).filter(occ::hasOccurrenceIn)
            .map { x.copy(startDate = it.start, endDate = it.endInclusive) }
    }
}
