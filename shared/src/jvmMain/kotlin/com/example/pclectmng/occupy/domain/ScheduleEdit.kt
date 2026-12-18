package com.example.pclectmng.occupy.domain

import com.example.pclectmng.occupy.DTO.effectiveOccupancies

import com.example.pclectmng.occupy.DTO.RoomOccupancyDTO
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
        edit.range == EditRange.FROM && (from == null || from !in occ.startDate..lastDate) -> "적용 시작일이 일정 기간을 벗어났습니다."
        else -> null
    }
    return ScheduleEditReview(
        issue = issue,
        changed = newTime || newRoom || current != null || edit.range == EditRange.ALL && edit.alignModified,
        needsMoveConfirm = usage.usageType == UsageType.REGULAR_CLASS && edit.classroomId != (current?.newClassroomId ?: occ.classroomId),
        affectedCount = from?.let { f -> usage.effectiveOccupancies(occ).count { it.date >= f } },
    )
}
