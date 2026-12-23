package com.example.pclectmng.occupy.model

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** 일정 수정이 일정에 할 일([ruleEditOf])과 날짜별 변경의 기간 나누기([splitAt]). 2026-03-02는 월요일이다. */
class RuleEditTest {
    private fun d(s: String) = LocalDate.parse(s)
    private fun p(from: String, to: String) = d(from)..d(to)

    /** 3/2부터 매주 월요일인 일정 */
    private val first = d("2026-03-02")
    private fun mondays(date: LocalDate) = date >= first && date.dayOfWeek == kotlinx.datetime.DayOfWeek.MONDAY

    @Test
    fun splitWithoutClearingKeepsEveryDay() {
        assertEquals(PeriodSplit(p("2026-03-09", "2026-03-15"), p("2026-03-16", "2026-03-23")), p("2026-03-09", "2026-03-23").splitAt(d("2026-03-16")))
        assertEquals(PeriodSplit(p("2026-03-09", "2026-03-09"), null), p("2026-03-09", "2026-03-09").splitAt(d("2026-03-16")))
        assertEquals(PeriodSplit(null, p("2026-03-16", "2026-03-16")), p("2026-03-16", "2026-03-16").splitAt(d("2026-03-16")))
    }

    @Test
    fun clearingLeavesOutTheDayItself() {
        val day = d("2026-03-16")
        assertEquals(PeriodSplit(null, null), p("2026-03-16", "2026-03-16").splitAt(day, clearFrom = true))
        assertEquals(PeriodSplit(null, p("2026-03-17", "2026-03-23")), p("2026-03-16", "2026-03-23").splitAt(day, clearFrom = true))
        assertEquals(PeriodSplit(p("2026-03-09", "2026-03-15"), null), p("2026-03-09", "2026-03-16").splitAt(day, clearFrom = true))
        assertEquals(PeriodSplit(p("2026-03-09", "2026-03-15"), p("2026-03-17", "2026-03-23")), p("2026-03-09", "2026-03-23").splitAt(day, clearFrom = true))
    }

    @Test
    fun scopeDecidesWhatHappensToTheRule() {
        assertEquals(RuleEdit.OneDay(d("2026-03-09")), ruleEditOf(EditScope.OnlyDate(d("2026-03-09")), first, ::mondays, alignModified = true, resetFirst = true))
        assertEquals(RuleEdit.Whole(dropModified = true, clearDay = null), ruleEditOf(EditScope.All, first, ::mondays, alignModified = true, resetFirst = true))
        // 첫 사용일부터는 나누지 않는다. 그날이 사용일이면 그날의 변경을 먼저 걷는다.
        assertEquals(RuleEdit.Whole(dropModified = false, clearDay = first), ruleEditOf(EditScope.From(first), first, ::mondays, alignModified = true, resetFirst = true))
        assertEquals(RuleEdit.Whole(dropModified = false, clearDay = null), ruleEditOf(EditScope.From(first), first, ::mondays, alignModified = false, resetFirst = false))
        // 첫 사용일 뒤부터는 나눈다. 사용일이 아닌 날에는 걷을 변경이 없다.
        assertEquals(RuleEdit.SplitFrom(d("2026-03-16"), clearFrom = true), ruleEditOf(EditScope.From(d("2026-03-16")), first, ::mondays, alignModified = false, resetFirst = true))
        assertEquals(RuleEdit.SplitFrom(d("2026-03-17"), clearFrom = false), ruleEditOf(EditScope.From(d("2026-03-17")), first, ::mondays, alignModified = false, resetFirst = true))
    }

    @Test
    fun temporaryChangesSkipCanceledBoundariesAndGapsWithoutClasses() {
        val rule = object : WeeklyRule {
            override val days = setOf(first.dayOfWeek)
            override val startDate = first
            override val endDate = d("2026-03-30")
        }
        val edit = RuleEdit.Period(first, rule.endDate)
        val canceled = listOf(
            p("2026-03-29", "2026-04-01"),
            p("2026-03-16", "2026-03-16"),
            p("2026-02-26", "2026-03-02"),
            p("2026-03-18", "2026-03-20"),
        )
        assertEquals(
            listOf(p("2026-03-03", "2026-03-15"), p("2026-03-21", "2026-03-28")),
            edit.activePeriods(rule, canceled),
        )
        assertEquals(emptyList(), edit.activePeriods(rule, listOf(first..rule.endDate)))
    }

    @Test
    fun followingPartsAreWhatTakesTheNewValues() {
        val range = p("2026-03-09", "2026-03-23")
        assertEquals(emptyList(), RuleEdit.OneDay(d("2026-03-16")).followingParts(range, ExceptionType.MODIFY))
        // 일시 변경을 지우는 전체 수정에서도 취소는 남는다.
        assertEquals(emptyList(), RuleEdit.Whole(dropModified = true, clearDay = null).followingParts(range, ExceptionType.MODIFY))
        assertEquals(listOf(range), RuleEdit.Whole(dropModified = true, clearDay = null).followingParts(range, ExceptionType.CANCEL))
        assertEquals(listOf(p("2026-03-09", "2026-03-15"), p("2026-03-17", "2026-03-23")), RuleEdit.Whole(dropModified = false, clearDay = d("2026-03-16")).followingParts(range, ExceptionType.MODIFY))
        // 나누면 적용 시작일 앞부분은 원래 일정에 남아 새 값을 따르지 않는다.
        assertEquals(listOf(p("2026-03-17", "2026-03-23")), RuleEdit.SplitFrom(d("2026-03-16"), clearFrom = true).followingParts(range, ExceptionType.MODIFY))
        assertEquals(listOf(p("2026-03-16", "2026-03-23")), RuleEdit.SplitFrom(d("2026-03-16"), clearFrom = false).followingParts(range, ExceptionType.MODIFY))
    }
}
