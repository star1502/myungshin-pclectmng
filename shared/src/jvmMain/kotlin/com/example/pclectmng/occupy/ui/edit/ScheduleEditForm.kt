package com.example.pclectmng.occupy.ui.edit

import com.example.pclectmng.occupy.DTO.ConflictDTO
import com.example.pclectmng.occupy.DTO.RoomOccupancyDTO
import com.example.pclectmng.occupy.api.EditRange
import com.example.pclectmng.occupy.api.ScheduleEditRequest
import com.example.pclectmng.occupy.api.ScheduleEditReview
import com.example.pclectmng.occupy.format.hm
import com.example.pclectmng.occupy.format.parseDate
import com.example.pclectmng.occupy.format.parseTime
import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.model.ExceptionType
import com.example.pclectmng.occupy.ui.common.input
import kotlinx.datetime.LocalDate

/** 일정 수정 대화상자에 적힌 값. 날짜와 시간은 적힌 글자 그대로다. */
internal data class ScheduleEditInput(
    val start: String,
    val end: String,
    val roomId: ClassroomId,
    /** 옮길 날짜(날짜 칸) */
    val targetDate: String,
    val scope: EditRange,
    /** 지정한 날부터 수정의 적용 시작일 */
    val effective: String,
    val periodFrom: String,
    val periodTo: String,
    val align: Boolean,
    val note: String,
) {
    /** 이 값이 바뀌면 저장할 때 받은 중복 표시가 사라진다. 변경 사유는 들어 있지 않다. */
    fun conflictKey(): List<Any?> = listOf(scope, parseTime(start), parseTime(end), roomId, targetDate, effective, periodFrom, periodTo, align)
}

/**
 * 일정 수정 대화상자에서 [date]의 [occ]를 고칠 때의 처음 값과 판단.
 * 화면과 시나리오 드라이버에서 함께 쓴다. 고른 값과 그리기는 화면에 둔다.
 */
internal class ScheduleEditForm(val occ: RoomOccupancyDTO, val date: LocalDate) {
    /** [date]에 걸린 날짜별 변경 */
    val current = occ.deltas.firstOrNull { date in it.startDate..it.endDate }
    val dates = occ.occurrenceDates().toList()

    /** 한 번뿐인 일정이면 범위 선택지가 없다. */
    val single = dates.size == 1

    /** [date]가 여러 날에 걸친 일시 변경 안에 있으면 기간 수정이 펼쳐진 채로 열린다. */
    val hasPeriodDelta = current != null && current.startDate != current.endDate

    /** 대화상자를 열 때의 값 */
    val initial = ScheduleEditInput(
        start = (current?.newStartTime ?: occ.startTime).hm(),
        end = (current?.newEndTime ?: occ.endTime).hm(),
        roomId = current?.newClassroomId ?: occ.classroomId,
        targetDate = date.input(),
        scope = if (single) EditRange.ALL else if (hasPeriodDelta) EditRange.PERIOD else EditRange.ONLY,
        effective = date.input(),
        periodFrom = (current?.startDate ?: date).input(),
        periodTo = (current?.endDate ?: date).input(),
        align = false,
        note = current?.reason.orEmpty(),
    )

    /** 날짜 칸이 보이는지. 한 번뿐인 일정이거나 하루만 고칠 때만 날짜를 옮길 수 있다. */
    /** 날짜를 옮길 수 있는지. 한 번뿐인 일정만 옮길 수 있다(반복 일정의 하루를 다른 날짜로 옮기는 보강은 없다). */
    @Suppress("UNUSED_PARAMETER")
    fun canMoveDate(scope: EditRange) = single

    /** 적용 시작일. 기간 수정이면 기간의 시작일이다. */
    fun from(input: ScheduleEditInput): LocalDate? = parseDate(if (input.scope == EditRange.PERIOD) input.periodFrom else input.effective)

    /** ‘일시 변경된 일정도 새 값으로 통일’ 체크 상자가 보이는지 */
    fun alignShown(scope: EditRange) = !single && scope == EditRange.ALL && occ.deltas.any { it.type == ExceptionType.MODIFY }

    /** 저장 전 확인과 저장에 보내는 요청 */
    fun request(input: ScheduleEditInput): ScheduleEditRequest {
        val scope = input.scope
        return ScheduleEditRequest(
            occ.id, date, scope, parseTime(input.start), parseTime(input.end), input.roomId,
            effectiveFrom = from(input).takeIf { scope == EditRange.FROM || scope == EditRange.PERIOD },
            effectiveTo = parseDate(input.periodTo).takeIf { scope == EditRange.PERIOD },
            alignModified = input.align, reason = input.note.takeIf { scope == EditRange.ONLY || scope == EditRange.PERIOD }, seen = occ,
            targetDate = if (canMoveDate(scope)) parseDate(input.targetDate) else date,
        )
    }

    /** 저장한 뒤 시간표에 보일 날짜. null이면 보던 날짜가 그대로 유지된다. */
    fun dayAfterSave(input: ScheduleEditInput): LocalDate? {
        val targetDate = parseDate(input.targetDate)
        return when {
            canMoveDate(input.scope) && targetDate != null -> targetDate
            input.scope == EditRange.FROM || input.scope == EditRange.PERIOD -> dates.firstOrNull { it >= from(input)!! }
            else -> null
        }
    }
}

/** 변경 확인 버튼이 켜지는지. 확인 결과에 문제가 없고, 바뀐 것이 있고, 저장할 때 받은 중복이 보이지 않아야 한다. */
internal fun ScheduleEditReview.canSave(shownConflicts: List<ConflictDTO>) = issue == null && shownConflicts.isEmpty() && changed
