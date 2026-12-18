package com.example.pclectmng.occupy.ui.edit

import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.api.ApiException
import com.example.pclectmng.occupy.api.OccupyApi
import com.example.pclectmng.occupy.model.EditScope
import com.example.pclectmng.occupy.ui.PeekTarget

/** 다른 창에서 일정을 지웠더라도 신청 전체 처리로 바뀌지 않도록 처음 고른 대상을 확인한다. */
internal fun OccupyApi.loadCancelTarget(target: PeekTarget): Result<RoomUsageDTO> {
    val usage = try {
        findUsage(target.usageId)
    } catch (e: ApiException) {
        return Result.failure(e)
    } ?: return Result.failure(IllegalStateException("신청이 없습니다. 다른 곳에서 먼저 지웠을 수 있습니다."))
    if (target.occupancyId != null || target.date != null) {
        if (target.date == null || usage.roomOccupancies.none { it.id == target.occupancyId }) {
            return Result.failure(IllegalStateException("삭제할 일정을 다시 선택하세요."))
        }
    }
    return Result.success(usage)
}

/** 대화상자에서 확인한 범위에만 실행할 동작을 붙인다. 확인에 실패하면 실행할 동작이 없다. */
internal sealed interface CancelAction {
    data class Blocked(val message: String) : CancelAction
    class Ready(val removesUsage: Boolean = false, val submit: OccupyApi.() -> Unit) : CancelAction
}

internal fun OccupyApi.prepareCancel(target: PeekTarget, option: Int): CancelAction {
    val id = target.occupancyId
    val date = target.date
    if (id == null && date == null) {
        return CancelAction.Ready {
            if (option == 1) deleteUsages(listOf(target.usageId)) else cancelUsages(listOf(target.usageId))
        }
    }
    if (id == null || date == null) return CancelAction.Blocked("삭제할 일정을 다시 선택하세요.")
    val scope = when (option) {
        0 -> EditScope.Only(date)
        1 -> EditScope.From(date)
        2 -> EditScope.All
        else -> error("알 수 없는 삭제 범위 $option")
    }
    return try {
        val review = reviewDeleteOccupancy(id, scope)
        CancelAction.Ready(review.removesUsage) { deleteOccupancy(id, scope, review) }
    } catch (e: ApiException) {
        CancelAction.Blocked(e.message)
    }
}
