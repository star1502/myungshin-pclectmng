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

    /** [from]부터 [to]까지 기간을 취소로 남긴다. 규칙은 그대로다. */
    data class CancelPeriod(val from: LocalDate, val to: LocalDate) : RuleDeletion

    /**
     * 대여불가의 그 날짜 하루를 규칙에서 뺀다. 취소를 남기지 않고, 다음 날부터는 새 규칙으로 나눈다.
     * 원래 규칙은 전날까지로 줄이고, 그 날짜가 첫 사용일이면 지운다.
     */
    data class CutDay(val date: LocalDate) : RuleDeletion

    /** 대여불가의 [from]~[to] 기간을 규칙에서 뺀다. 남는 앞뒤 기간으로 줄이거나 나눈다. */
    data class CutPeriod(val from: LocalDate, val to: LocalDate) : RuleDeletion

    /** 규칙을 [last]까지로 줄인다. */
    data class ShortenTo(val last: LocalDate) : RuleDeletion

    /** 규칙을 통째로 지운다. 신청의 마지막 규칙이면 신청도 함께 지워진다. */
    data object Remove : RuleDeletion
}

/**
 * 규칙 [rule]을 [scope] 범위에서 지울 때 할 일. [type]은 그 규칙이 속한 신청의 유형이다.
 * 범위에 지울 사용일이 없으면 거절한다.
 *  - 하루만: 사용일이 하루뿐인 규칙은 통째로 지운다. 아니면 그 날짜를 취소로 남기고, 대여불가는 규칙에서 뺀다.
 *  - 기간 지정: 사용일이 하루뿐이면 통째로 지운다. 아니면 그 기간을 취소로 남기고, 대여불가는 기간을 빼거나 남은 사용일이 없으면 지운다.
 *  - 지정한 날부터: 첫 사용일 이후부터면 그 전날까지로 줄이고, 첫 사용일이나 그 앞부터면 통째로 지운다.
 *  - 전체: 통째로 지운다.
 */
internal fun deletionOf(rule: RoomOccupancyEntity, scope: EditScope, type: UsageType): RuleDeletion {
    val first = rule.firstOccurrence
    val last = rule.occurrenceDates().last()
    return when {
        scope is EditScope.OnlyDate && !rule.occursOn(scope.date) -> violation("선택한 날짜에 일정이 없습니다.")
        scope is EditScope.Period -> {
            if (scope.from > scope.to) violation("기간의 시작일과 종료일을 확인하세요.")
            if (scope.from < rule.startDate || scope.to > last) violation("선택한 기간이 일정 기간을 벗어났습니다.")
            val dates = rule.occurrenceDates().toList()
            if (dates.none { it in scope.from..scope.to }) violation("선택한 기간에 일정이 없습니다.")
            when {
                first == last -> RuleDeletion.Remove
                type != UsageType.BLOCK -> RuleDeletion.CancelPeriod(scope.from, scope.to)
                dates.all { it in scope.from..scope.to } -> RuleDeletion.Remove
                else -> RuleDeletion.CutPeriod(scope.from, scope.to)
            }
        }
        scope is EditScope.From && scope.from > last -> violation("삭제할 일정이 없습니다.")
        scope is EditScope.OnlyDate && first != last ->
            if (type == UsageType.BLOCK) RuleDeletion.CutDay(scope.date) else RuleDeletion.CancelDay(scope.date)
        scope is EditScope.From && scope.from > first -> RuleDeletion.ShortenTo(scope.from.minus(1, DateTimeUnit.DAY))
        else -> RuleDeletion.Remove
    }
}
