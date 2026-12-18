package com.example.pclectmng.occupy.db

import com.example.pclectmng.occupy.db.entity.RoomOccupancyEntity
import com.example.pclectmng.occupy.model.EditScope
import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.model.violation
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

/**
 * 일정(규칙) 하나를 지울 때 그 규칙에 할 일. [deletionOf]에서 정한다.
 * 실제 삭제([SqliteConnector.deleteOccupancy])와 삭제 전 경고([SqliteConnector.deleteOccupancyRemovesUsage])에 같은 결과가 쓰인다.
 */
internal sealed interface RuleDeletion {
    /** 그 날짜 하루를 취소로 남긴다. 규칙은 그대로다. */
    data class CancelDay(val date: LocalDate) : RuleDeletion

    /**
     * 대여불가의 그 날짜 하루를 규칙에서 뺀다. 취소를 남기지 않고, 다음 날부터는 새 규칙으로 나눈다.
     * 원래 규칙은 전날까지로 줄이고, 그 날짜가 첫 사용일이면 지운다.
     */
    data class CutDay(val date: LocalDate) : RuleDeletion

    /** 규칙을 [last]까지로 줄인다. */
    data class ShortenTo(val last: LocalDate) : RuleDeletion

    /** 규칙을 통째로 지운다. 신청의 마지막 규칙이면 신청도 함께 지워진다. */
    data object Remove : RuleDeletion
}

/**
 * 규칙 [rule]을 [scope] 범위에서 지울 때 할 일. [type]은 그 규칙이 속한 신청의 유형이다.
 * 범위에 지울 사용일이 없으면 거절한다.
 *  - 하루만: 사용일이 하루뿐인 규칙은 통째로 지운다. 아니면 그 날짜를 취소로 남기고, 대여불가는 규칙에서 뺀다.
 *  - 지정한 날부터: 첫 사용일 이후부터면 그 전날까지로 줄이고, 첫 사용일이나 그 앞부터면 통째로 지운다.
 *  - 전체: 통째로 지운다.
 */
internal fun deletionOf(rule: RoomOccupancyEntity, scope: EditScope, type: UsageType): RuleDeletion {
    val first = rule.firstOccurrence
    val last = rule.occurrenceDates().last()
    return when {
        scope is EditScope.Only && !rule.occursOn(scope.date) -> violation("선택한 날짜에 일정이 없습니다.")
        scope is EditScope.From && scope.from > last -> violation("삭제할 일정이 없습니다.")
        scope is EditScope.Only && first != last ->
            if (type == UsageType.BLOCK) RuleDeletion.CutDay(scope.date) else RuleDeletion.CancelDay(scope.date)
        scope is EditScope.From && scope.from > first -> RuleDeletion.ShortenTo(scope.from.minus(1, DateTimeUnit.DAY))
        else -> RuleDeletion.Remove
    }
}
