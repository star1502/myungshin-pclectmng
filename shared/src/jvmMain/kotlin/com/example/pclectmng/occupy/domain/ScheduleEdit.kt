package com.example.pclectmng.occupy.domain

import com.example.pclectmng.occupy.DTO.effectiveOccupancies

import com.example.pclectmng.occupy.DTO.RoomOccupancyDTO
import com.example.pclectmng.occupy.DTO.RoomOccupancyDeltaDTO
import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.api.EditRange
import com.example.pclectmng.occupy.api.ScheduleEditRequest
import com.example.pclectmng.occupy.api.ScheduleEditReview
import com.example.pclectmng.occupy.model.UsageType

/**
 * 시간표 블록의 일정 수정([edit])이 [occ]에 할 수 있는 변경인지 본다. [usage]는 그 일정의 신청이다.
 *  - 하루만 수정은 규칙과 견주어 강의실이나 시간 중 한 가지만 바꿀 수 있다.
 *  - 지정한 날부터 수정의 적용 시작일은 일정 시작일부터 마지막 사용일 사이여야 한다.
 *  - 정규수업의 강의실을 그 날짜에 쓰던 곳과 다른 곳으로 바꾸면 한 번 더 묻는다.
 *  - 하루만 시작이나 종료 한쪽을 바꿔 둔 날이 새 시간과 어긋나면(시작이 종료보다 늦거나 같으면) 바꿀 수 없다.
 */
fun reviewScheduleEdit(usage: RoomUsageDTO, occ: RoomOccupancyDTO, edit: ScheduleEditRequest): ScheduleEditReview {
    val current = occ.deltas.firstOrNull { edit.date in it.startDate..it.endDate }
    val lastDate = occ.occurrenceDates().last()
    val st = edit.startTime
    val et = edit.endTime
    val from = edit.effectiveFrom
    val newRoom = edit.classroomId != occ.classroomId
    val newTime = st != occ.startTime || et != occ.endTime
    val issue = when {
        st == null || et == null -> "시작과 종료 시간을 입력하세요. 예시 09, 0930, 09:30"
        st >= et -> "종료 시간은 시작 시간보다 늦어야 합니다."
        edit.range == EditRange.ONLY && newRoom && newTime -> "하루만 변경할 때는 강의실과 시간 중 하나만 변경할 수 있습니다."
        edit.range == EditRange.ONLY && !occ.occursOn(edit.date) -> "선택한 날짜에 일정이 없습니다."
        edit.range == EditRange.FROM && (from == null || from !in occ.startDate..lastDate) -> "적용 시작일이 일정 기간을 벗어났습니다."
        else -> changesKeptBy(occ, edit).invertedBy(st, et).takeIf { it.isNotEmpty() }?.let(::invertedDaysSentence)
    }
    return ScheduleEditReview(
        issue = issue,
        changed = newTime || newRoom || current != null || edit.range == EditRange.ALL && edit.alignModified,
        needsMoveConfirm = usage.usageType == UsageType.REGULAR_CLASS && edit.classroomId != (current?.newClassroomId ?: occ.classroomId),
        affectedCount = from?.let { f -> usage.effectiveOccupancies(occ).count { it.date >= f } },
    )
}

/**
 * [edit]를 저장한 뒤에도 남아서 새 시간을 따르게 되는 날짜별 변경.
 *  - 하루만 수정은 일정의 시간을 바꾸지 않으므로 없다.
 *  - 전체 수정은 모두 남는다. 새 값으로 통일하거나 한 번뿐인 일정이면 저장할 때 지워지므로 없다.
 *  - 지정한 날부터 수정은 적용 시작일 하루의 변경이 먼저 지워지고, 그 뒤 날짜의 변경이 새 시간을 따른다.
 *    적용 시작일이 첫 사용일이거나 그보다 앞이면 일정이 나뉘지 않고 통째로 바뀌므로 앞 날짜의 변경도 포함된다.
 */
private fun changesKeptBy(occ: RoomOccupancyDTO, edit: ScheduleEditRequest): List<RoomOccupancyDeltaDTO> = when (edit.range) {
    EditRange.ONLY -> emptyList()
    EditRange.ALL -> if (edit.alignModified || occ.occurrenceDates().take(2).count() == 1) emptyList() else occ.deltas
    EditRange.FROM -> edit.effectiveFrom?.let { from ->
        val cleared = occ.occursOn(from)
        occ.deltas.filter { x ->
            val onOrAfter = x.endDate > from || (x.endDate == from && !cleared)
            if (from <= occ.firstOccurrence) x.startDate < from || onOrAfter else onOrAfter
        }
    }.orEmpty()
}
