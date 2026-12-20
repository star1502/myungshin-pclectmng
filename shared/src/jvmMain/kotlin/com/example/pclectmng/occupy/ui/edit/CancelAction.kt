package com.example.pclectmng.occupy.ui.edit

import com.example.pclectmng.occupy.DTO.RoomOccupancyDTO
import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.DTO.cancelLabel
import com.example.pclectmng.occupy.api.ApiException
import com.example.pclectmng.occupy.api.OccupyApi
import com.example.pclectmng.occupy.model.EditScope
import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.ui.PeekTarget
import com.example.pclectmng.occupy.ui.common.Btn
import kotlinx.datetime.LocalDate

/** 다른 창에서 일정을 지웠더라도 신청 전체 처리로 바뀌지 않도록 처음 고른 대상을 확인한다. 실패 문장은 [OccupyApi]에서 받는다. */
internal fun OccupyApi.loadCancelTarget(target: PeekTarget): Result<RoomUsageDTO> = try {
    Result.success(cancelTarget(target.usageId, target.occupancyId, target.date))
} catch (e: ApiException) {
    Result.failure(e)
}

/**
 * 삭제·신청 처리 대화상자의 선택지.
 * [ONLY]부터 [PERIOD]까지는 타일(일정과 날짜를 고른 경우)에서 그 일정만 지우는 선택지이고, [CANCEL_USAGE]와 [DELETE_USAGE]는 신청 전체를 처리하는 선택지다.
 */
internal enum class CancelOption {
    /** 이 날만 */
    ONLY,

    /** 이 날부터 */
    FROM,

    /** 이 반복 일정 전체(한 번뿐인 일정이면 그 일정) */
    ALL,

    /** 기간 지정 */
    PERIOD,

    /** 신청 취소(기록 보존). 정규수업이면 폐강이다. */
    CANCEL_USAGE,

    /** 신청 영구 삭제 */
    DELETE_USAGE,
}

/** 대화상자에서 확인한 범위에만 실행할 동작을 붙인다. 확인에 실패하면 실행할 동작이 없다. */
internal sealed interface CancelAction {
    data class Blocked(val message: String) : CancelAction
    class Ready(val removesUsage: Boolean = false, val submit: OccupyApi.() -> Unit) : CancelAction
}

/** [seen]은 대화상자에 보이는 일정이다. 지울 때 저장소의 일정이 이것과 다르면 거절된다. */
internal fun OccupyApi.prepareCancel(
    target: PeekTarget,
    option: CancelOption,
    seen: RoomOccupancyDTO? = null,
    periodFrom: LocalDate? = null,
    periodTo: LocalDate? = null,
): CancelAction = try {
    val id = target.occupancyId
    val date = target.date
    if (id == null || date == null || option == CancelOption.CANCEL_USAGE || option == CancelOption.DELETE_USAGE) {
        // 신청 전체 처리(단발 일정 타일에서 기록을 남기고 취소할 때도 CANCEL_USAGE).
        cancelTarget(target.usageId, id, date)
        CancelAction.Ready(removesUsage = false) {
            if (option == CancelOption.DELETE_USAGE) deleteUsages(listOf(target.usageId)) else cancelUsages(listOf(target.usageId))
        }
    } else {
        val scope = when (option) {
            CancelOption.ONLY -> EditScope.Only(date)
            CancelOption.FROM -> EditScope.From(date)
            CancelOption.ALL -> EditScope.All
            CancelOption.PERIOD -> {
                if (periodFrom == null || periodTo == null) return CancelAction.Blocked("기간의 시작일과 종료일을 확인하세요.")
                EditScope.Period(periodFrom, periodTo)
            }
        }
        val review = reviewDeleteOccupancy(id, scope)
        CancelAction.Ready(review.removesUsage) { deleteOccupancy(id, scope, review, seen) }
    }
} catch (e: ApiException) {
    CancelAction.Blocked(e.message)
}

/**
 * 삭제·신청 처리 대화상자에서 [target]을 처리할 때의 선택지와 문구.
 * 화면과 시나리오 드라이버에서 함께 쓴다. 고른 값과 그리기는 화면에 둔다.
 */
internal class CancelChoices(usage: RoomUsageDTO, target: PeekTarget) {
    val rule = usage.roomOccupancies.firstOrNull { it.id == target.occupancyId }
    val date = target.date

    /** 시간표의 타일(일정과 날짜)에서 열었는지. 아니면 신청 전체가 처리 대상이다. */
    val tile = rule != null && date != null
    val repeated = rule != null && rule.occurrenceDates().take(2).count() > 1

    /** 기록을 남기는 취소 없이 영구 삭제만 할 수 있는 신청 */
    val permanent = usage.onlyDeletable

    /** ‘사용 취소’ 또는 ‘폐강’ */
    val status = usage.cancelLabel

    /** 한 번뿐인 일정의 타일에서 기록을 남기고 신청을 취소할 수 있는지 */
    val singleSoftCancel = tile && !repeated && !permanent

    /** 반복 일정에서 날짜를 빼는 것을 휴강이라고 부르는지. 대여불가는 휴강이 아니라 삭제다. */
    val suspendDay = repeated && usage.usageType != UsageType.BLOCK

    /** 기간 지정을 고를 수 있는지. 접혀 있으면 펼치는 버튼이 대신 보인다. */
    val hasPeriod = tile && repeated

    /** 처음 선택된 선택지 */
    val initial: CancelOption = when {
        singleSoftCancel -> CancelOption.CANCEL_USAGE
        tile && !repeated -> CancelOption.ALL
        tile -> CancelOption.ONLY
        permanent -> CancelOption.DELETE_USAGE
        else -> CancelOption.CANCEL_USAGE
    }

    /** 대화상자 제목 */
    val title: String = if (tile && suspendDay) "휴강·삭제" else if (singleSoftCancel) "취소·삭제" else if (tile) "일정 삭제" else "신청 처리"

    /** 보이는 선택지(위에서부터). 기간 지정은 [periodShown]일 때만 들어 있다. */
    fun options(periodShown: Boolean): List<CancelOption> = when {
        hasPeriod -> listOfNotNull(CancelOption.ONLY, CancelOption.FROM, CancelOption.ALL, CancelOption.PERIOD.takeIf { periodShown })
        tile -> listOfNotNull(CancelOption.CANCEL_USAGE.takeIf { singleSoftCancel }, CancelOption.ALL)
        else -> listOfNotNull(CancelOption.CANCEL_USAGE.takeIf { !permanent }, CancelOption.DELETE_USAGE)
    }

    /** 선택지 제목 */
    fun label(option: CancelOption): String = when (option) {
        CancelOption.ONLY -> if (suspendDay) "이 날만 휴강" else "이 날만 삭제"
        CancelOption.FROM -> "이 날부터 이후 일정 모두 삭제"
        CancelOption.ALL -> if (repeated) "이 반복 일정 전체 삭제" else if (singleSoftCancel) "이 일정 영구 삭제" else "이 일정 삭제"
        CancelOption.PERIOD -> if (suspendDay) "기간 지정 휴강" else "기간 지정 삭제"
        CancelOption.CANCEL_USAGE -> if (tile) "$status 처리 (기록 보존)" else "$status 처리"
        CancelOption.DELETE_USAGE -> "데이터베이스에서 영구 삭제"
    }

    /** 확인 버튼과 완료 알림에 쓰는 동작 이름: ‘휴강’, ‘삭제’ 또는 [status] */
    fun action(option: CancelOption): String = when (option) {
        CancelOption.CANCEL_USAGE -> status
        CancelOption.ONLY, CancelOption.PERIOD -> if (tile && suspendDay) "휴강" else "삭제"
        else -> "삭제"
    }

    /** 확인 버튼 종류. 기록을 남기는 취소에만 위험 표시가 붙지 않는다. */
    fun buttonKind(option: CancelOption): Btn = if (option == CancelOption.CANCEL_USAGE) Btn.Primary else Btn.Danger
}
