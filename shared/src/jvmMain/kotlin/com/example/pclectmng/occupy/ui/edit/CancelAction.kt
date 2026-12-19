package com.example.pclectmng.occupy.ui.edit

import com.example.pclectmng.occupy.DTO.RoomOccupancyDTO
import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.api.ApiException
import com.example.pclectmng.occupy.api.OccupyApi
import com.example.pclectmng.occupy.model.EditScope
import com.example.pclectmng.occupy.ui.PeekTarget
import kotlinx.datetime.LocalDate

/** 다른 창에서 일정을 지웠더라도 신청 전체 처리로 바뀌지 않도록 처음 고른 대상을 확인한다. 실패 문장은 [OccupyApi]에서 받는다. */
internal fun OccupyApi.loadCancelTarget(target: PeekTarget): Result<RoomUsageDTO> = try {
    Result.success(cancelTarget(target.usageId, target.occupancyId, target.date))
} catch (e: ApiException) {
    Result.failure(e)
}

/** 대화상자에서 확인한 범위에만 실행할 동작을 붙인다. 확인에 실패하면 실행할 동작이 없다. */
internal sealed interface CancelAction {
    data class Blocked(val message: String) : CancelAction
    class Ready(val removesUsage: Boolean = false, val submit: OccupyApi.() -> Unit) : CancelAction
}

/** [seen]은 대화상자에 보이는 일정이다. 지울 때 저장소의 일정이 이것과 다르면 거절된다. */
internal fun OccupyApi.prepareCancel(
    target: PeekTarget,
    option: Int,
    seen: RoomOccupancyDTO? = null,
    periodFrom: LocalDate? = null,
    periodTo: LocalDate? = null,
): CancelAction = try {
    val id = target.occupancyId
    val date = target.date
    if (id == null || date == null || option == 4) {
        // 신청 전체 처리(단발 일정 타일에서 기록을 남기고 취소할 때 option = 4).
        cancelTarget(target.usageId, id, date)
        CancelAction.Ready(removesUsage = false) {
            if (option == 1) deleteUsages(listOf(target.usageId)) else cancelUsages(listOf(target.usageId))
        }
    } else {
        val scope = when (option) {
            0 -> EditScope.Only(date)
            1 -> EditScope.From(date)
            2 -> EditScope.All
            3 -> {
                if (periodFrom == null || periodTo == null) return CancelAction.Blocked("기간의 시작일과 종료일을 확인하세요.")
                EditScope.Period(periodFrom, periodTo)
            }
            else -> error("알 수 없는 삭제 범위 $option")
        }
        val review = reviewDeleteOccupancy(id, scope)
        CancelAction.Ready(review.removesUsage) { deleteOccupancy(id, scope, review, seen) }
    }
} catch (e: ApiException) {
    CancelAction.Blocked(e.message)
}
