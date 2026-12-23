package com.example.pclectmng.occupy.model

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/**
 * 날짜별 변경의 기간을 어느 날짜 앞뒤로 나눈 것([splitAt]). 없는 쪽은 null이다.
 * [before]는 원래 일정에 남는 부분, [after]는 그 날짜부터의 일정을 따르는 부분이다.
 */
data class PeriodSplit(val before: ClosedRange<LocalDate>?, val after: ClosedRange<LocalDate>?)

/**
 * 이 기간을 [from] 앞뒤로 나눈다. [clearFrom]이면 [from] 하루는 어느 쪽에도 넣지 않는다(그날의 변경을 걷음).
 * 일정을 날짜에서 나눌 때와 하루의 변경을 걷을 때 날짜별 변경의 기간을 이것으로 정한다.
 */
fun ClosedRange<LocalDate>.splitAt(from: LocalDate, clearFrom: Boolean = false): PeriodSplit {
    val lastBefore = from.minus(1, DateTimeUnit.DAY)
    val firstAfter = if (clearFrom) from.plus(1, DateTimeUnit.DAY) else from
    return PeriodSplit(
        before = if (start <= lastBefore) start..minOf(endInclusive, lastBefore) else null,
        after = if (endInclusive >= firstAfter) maxOf(start, firstAfter)..endInclusive else null,
    )
}

/**
 * 일정 수정이 일정(규칙) 하나에 할 일. [ruleEditOf]에서 정한다.
 * 저장(SqliteConnector.editOccupancy)과 저장 전 검사(일정 수정 대화상자)에 같은 결과가 쓰인다.
 */
sealed interface RuleEdit {
    /** [date] 하루만 날짜별 변경으로 바꾼다. 일정의 값은 그대로다. */
    data class OneDay(val date: LocalDate) : RuleEdit

    /** [from]부터 [to]까지의 기간만 날짜별 변경으로 바꾼다. 일정의 값은 그대로이고 기존 휴강은 남는다. */
    data class Period(val from: LocalDate, val to: LocalDate) : RuleEdit {
        /** 이 기간에서 휴강 기간([canceled])을 뺀 구간 가운데 [rule]의 사용 요일이 하나 이상 있는 구간. 일시 변경은 이 구간에만 기록된다. */
        fun activePeriods(rule: WeeklyRule, canceled: List<ClosedRange<LocalDate>>): List<ClosedRange<LocalDate>> = buildList {
            var cursor = from
            for (pause in canceled.sortedBy { it.start }) {
                if (pause.endInclusive < cursor) continue
                if (pause.start > to) break
                if (cursor < pause.start) {
                    val before = cursor..pause.start.minus(1, DateTimeUnit.DAY)
                    if (rule.hasOccurrenceIn(before)) add(before)
                }
                if (pause.endInclusive >= to) return@buildList
                cursor = pause.endInclusive.plus(1, DateTimeUnit.DAY)
            }
            val tail = cursor..to
            if (rule.hasOccurrenceIn(tail)) add(tail)
        }
    }

    /**
     * 일정 전체의 값을 바꾼다. [dropModified]면 일시 변경을 먼저 지운다(취소는 남는다).
     * [clearDay]가 있으면 그날의 변경을 먼저 걷는다.
     */
    data class Whole(val dropModified: Boolean, val clearDay: LocalDate?) : RuleEdit

    /** [from]부터 새 일정으로 나눠 바꾼다. [clearFrom]이면 [from] 하루의 변경을 먼저 걷는다. */
    data class SplitFrom(val from: LocalDate, val clearFrom: Boolean) : RuleEdit

    /**
     * 날짜별 변경([period], [type])에서 이 수정 뒤에 바뀐 일정 값을 따르게 되는 기간들.
     * 한쪽 시각만 바꿔 둔 날은 나머지 한쪽에 일정의 새 시각이 쓰이므로, 어긋나는 날을 이것으로 찾는다.
     */
    fun followingParts(period: ClosedRange<LocalDate>, type: ExceptionType): List<ClosedRange<LocalDate>> = when (this) {
        is OneDay, is Period -> emptyList()
        is Whole -> when {
            dropModified && type == ExceptionType.MODIFY -> emptyList()
            clearDay == null -> listOf(period)
            else -> period.splitAt(clearDay, clearFrom = true).let { listOfNotNull(it.before, it.after) }
        }
        is SplitFrom -> listOfNotNull(period.splitAt(from, clearFrom).after)
    }
}

/**
 * 일정 [scope] 범위의 수정이 일정 하나에 할 일. [firstOccurrence]는 일정의 첫 사용일, [occursOn]은 실제로 사용하는 날인지다.
 * 휴강한 날은 [occursOn]에서 사용일이 아닌 것으로 넘긴다. 그날의 휴강은 걷지 않는다.
 *  - 하루만: 그날의 변경으로 남긴다.
 *  - 전체: 일정 전체를 바꾼다. [alignModified]면 일시 변경을 지워 새 값으로 통일한다.
 *  - 지정한 날부터: 첫 사용일 뒤부터면 그날부터 나누고, 첫 사용일이나 그 앞부터면 나누지 않고 전체를 바꾼다.
 *    [resetFirst]이고 그날이 사용일이면 그날의 변경을 먼저 걷는다.
 */
fun ruleEditOf(
    scope: EditScope,
    firstOccurrence: LocalDate,
    occursOn: (LocalDate) -> Boolean,
    alignModified: Boolean,
    resetFirst: Boolean,
): RuleEdit = when (scope) {
    is EditScope.OnlyDate -> RuleEdit.OneDay(scope.date)
    is EditScope.Period -> RuleEdit.Period(scope.from, scope.to)
    EditScope.All -> RuleEdit.Whole(dropModified = alignModified, clearDay = null)
    is EditScope.From -> {
        val clear = resetFirst && occursOn(scope.from)
        if (scope.from <= firstOccurrence) RuleEdit.Whole(dropModified = false, clearDay = scope.from.takeIf { clear })
        else RuleEdit.SplitFrom(scope.from, clear)
    }
}
