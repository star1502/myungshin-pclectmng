package com.example.pclectmng.occupy.ui.list

import com.example.pclectmng.occupy.model.RoomUsageId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * 목록의 엑셀식 선택: 누르기·Shift·Ctrl, 화살표·Home·End·PageUp·PageDown, Space, Ctrl+A.
 * 행 이름은 a~j(보이는 순서)이고, 체크는 이름 묶음으로 비교한다.
 */
class ListSelectionTest {
    private val names = ('a'..'j').map { it.toString() }
    private val ids = names.mapIndexed { i, _ -> RoomUsageId(100L + i) }
    private fun id(name: String) = ids[names.indexOf(name)]
    private fun name(id: RoomUsageId?) = id?.let { names[ids.indexOf(it)] }
    private val ListSelection.checkedNames: String get() = checked.map { name(it) }.sortedBy { it }.joinToString("")

    private fun start(checked: String = "") = ListSelection(ids, checked.map { id(it.toString()) }.toSet())

    @Test
    fun plainClickOpensTheRowAndKeepsChecks() {
        val s = start("bh").click(id("d"), ClickMode.Plain)
        assertEquals("d", name(s.current))
        assertEquals("d", name(s.anchor?.id))
        assertEquals("bh", s.checkedNames, "엑셀과 달리 그냥 눌러도 체크는 풀지 않는다")
    }

    @Test
    fun shiftClickChecksFromTheAnchorInBothDirections() {
        val down = start().click(id("c"), ClickMode.Plain).click(id("f"), ClickMode.Range)
        assertEquals("cdef", down.checkedNames)
        assertEquals("f", name(down.current), "Shift로 누른 행이 현재 행이 된다")
        assertEquals("c", name(down.anchor?.id), "기준점은 그대로다")

        val up = start().click(id("f"), ClickMode.Plain).click(id("c"), ClickMode.Range)
        assertEquals("cdef", up.checkedNames)
    }

    @Test
    fun shiftClickAddsToEarlierChecksAndCanShrinkItsOwnRange() {
        val s = start("i").click(id("c"), ClickMode.Plain).click(id("f"), ClickMode.Range)
        assertEquals("cdefi", s.checkedNames, "기존 체크에 더한다")
        val shrunk = s.click(id("d"), ClickMode.Range)
        assertEquals("cdi", shrunk.checkedNames, "같은 기준점에서 다시 고르면 앞 범위로 켠 행만 빠진다")
        val flipped = shrunk.click(id("a"), ClickMode.Range)
        assertEquals("abci", flipped.checkedNames, "기준점 반대쪽으로도 고른다")
    }

    @Test
    fun shiftClickWithoutAnAnchorChecksOnlyThatRow() {
        val s = start().click(id("e"), ClickMode.Range)
        assertEquals("e", s.checkedNames)
        assertEquals("e", name(s.anchor?.id), "그 행이 다음 범위의 기준점이 된다")
        assertEquals("efg", s.click(id("g"), ClickMode.Range).checkedNames)
    }

    @Test
    fun ctrlClickTogglesOnlyThatRowAndBecomesTheAnchor() {
        val on = start("b").click(id("e"), ClickMode.Toggle)
        assertEquals("be", on.checkedNames)
        assertEquals("e", name(on.current))
        assertEquals("e", name(on.anchor?.id))
        val off = on.click(id("b"), ClickMode.Toggle)
        assertEquals("e", off.checkedNames)
        assertEquals("bcde", off.click(id("d"), ClickMode.Range).checkedNames, "Ctrl로 누른 행부터 범위를 고른다")
    }

    @Test
    fun checkboxTogglesWithoutMovingTheCurrentRow() {
        val opened = start().click(id("a"), ClickMode.Plain)
        val ticked = opened.tick(id("c"), ClickMode.Plain)
        assertEquals("c", ticked.checkedNames)
        assertEquals("a", name(ticked.current), "체크 상자는 상세 패널을 옮기지 않는다")
        assertEquals("c", name(ticked.anchor?.id))
        val ranged = ticked.tick(id("f"), ClickMode.Range)
        assertEquals("cdef", ranged.checkedNames, "Shift를 누른 채 체크 상자를 눌러도 범위로 체크한다")
        assertEquals("a", name(ranged.current))
        assertEquals("cef", ranged.tick(id("d"), ClickMode.Toggle).checkedNames)
    }

    @Test
    fun arrowsStartFromTheEdgesAndStopAtTheEnds() {
        assertEquals("a", name(start().move(RowMove.Down, extend = false).current), "현재 행이 없으면 ↓는 첫 행")
        assertEquals("j", name(start().move(RowMove.Up, extend = false).current), "현재 행이 없으면 ↑는 마지막 행")

        val top = start().click(id("a"), ClickMode.Plain)
        assertEquals("a", name(top.move(RowMove.Up, extend = false).current), "첫 행에서 ↑는 멈춘다")
        val bottom = start().click(id("j"), ClickMode.Plain)
        assertEquals("j", name(bottom.move(RowMove.Down, extend = false).current), "마지막 행에서 ↓는 멈춘다")

        val moved = start("h").click(id("c"), ClickMode.Plain).move(RowMove.Down, extend = false)
        assertEquals("d", name(moved.current))
        assertEquals("d", name(moved.anchor?.id), "그냥 옮기면 옮긴 행이 기준점이 된다")
        assertEquals("h", moved.checkedNames, "그냥 옮기면 체크는 그대로다")
    }

    @Test
    fun shiftArrowsCheckFromTheAnchorAndShrinkBack() {
        var s = start().click(id("c"), ClickMode.Plain)
        repeat(3) { s = s.move(RowMove.Down, extend = true) }
        assertEquals("f", name(s.current))
        assertEquals("cdef", s.checkedNames)
        s = s.move(RowMove.Up, extend = true)
        assertEquals("cde", s.checkedNames, "Shift+↑로 되돌아오면 범위가 줄어든다")
        repeat(4) { s = s.move(RowMove.Up, extend = true) }
        assertEquals("a", name(s.current))
        assertEquals("abc", s.checkedNames, "기준점을 지나 반대쪽으로 넘어간다")
    }

    @Test
    fun shiftArrowWithoutAnchorStartsFromTheCurrentRowOrTheFirstRow() {
        val fromCurrent = start().copy(current = id("e")).move(RowMove.Down, extend = true)
        assertEquals("ef", fromCurrent.checkedNames)
        val fromNothing = start().move(RowMove.Down, extend = true)
        assertEquals("a", fromNothing.checkedNames)
    }

    @Test
    fun homeEndAndPages() {
        val s = start().click(id("e"), ClickMode.Plain)
        assertEquals("a", name(s.move(RowMove.First, extend = false).current))
        assertEquals("j", name(s.move(RowMove.Last, extend = false).current))
        assertEquals("h", name(s.move(RowMove.PageDown(3), extend = false).current))
        assertEquals("b", name(s.move(RowMove.PageUp(3), extend = false).current))
        assertEquals("j", name(s.move(RowMove.PageDown(30), extend = false).current), "끝을 넘지 않는다")
        assertEquals("a", name(s.move(RowMove.PageUp(30), extend = false).current))
        assertEquals("efghij", s.move(RowMove.Last, extend = true).checkedNames, "Shift+End는 끝까지 체크")
        assertEquals("abcde", s.move(RowMove.First, extend = true).checkedNames, "Shift+Home은 처음까지 체크")
        assertEquals("efgh", s.move(RowMove.PageDown(3), extend = true).checkedNames)
        assertEquals("c", name(start().move(RowMove.PageDown(3), extend = false).current), "현재 행이 없으면 목록 앞에서 한 화면")
    }

    @Test
    fun spaceTogglesTheCurrentRow() {
        val s = start().click(id("d"), ClickMode.Plain)
        val on = s.toggleCurrent()
        assertEquals("d", on.checkedNames)
        assertEquals("", on.toggleCurrent().checkedNames)
        assertEquals(start("b"), start("b").toggleCurrent(), "현재 행이 없으면 그대로")
    }

    @Test
    fun selectAllChecksVisibleRowsAndKeepsChecksOutsideTheFilter() {
        val outside = RoomUsageId(999)
        val s = start("b").copy(checked = setOf(id("b"), outside)).checkAll()
        assertEquals(ids.toSet() + outside, s.checked)
        assertEquals(s, s.checkAll(), "다시 눌러도 그대로(토글하지 않는다)")
    }

    @Test
    fun changingChecksElsewhereStartsANewRangeBase() {
        // 범위를 고른 뒤 머리 체크 상자로 모두 체크했으면, 다음 범위 선택이 그 체크를 지우지 않는다.
        val ranged = start().click(id("c"), ClickMode.Plain).click(id("f"), ClickMode.Range)
        val all = ranged.copy(checked = ids.toSet())
        assertEquals(ids.toSet(), all.click(id("d"), ClickMode.Range).checked)
        // Space로 끈 행도 다음 범위 선택에서 되살리지 않는다.
        val spaced = ranged.toggleCurrent()
        assertEquals("cde", spaced.checkedNames)
        assertEquals("f", name(spaced.anchor?.id))
    }

    @Test
    fun afterTheRowsChangeHiddenAnchorAndCurrentRowCountAsNone() {
        val s = start().click(id("c"), ClickMode.Plain).move(RowMove.Down, extend = true)
        assertEquals("cd", s.checkedNames)
        // 필터를 바꿔 c·d가 빠졌다: 기준점과 현재 행이 보이지 않는다.
        val filtered = s.copy(rows = ids.filter { name(it) !in setOf("c", "d") })
        assertEquals("a", name(filtered.move(RowMove.Down, extend = false).current), "현재 행이 없으니 ↓는 첫 행")
        val shifted = filtered.click(id("g"), ClickMode.Range)
        assertEquals("cdg", shifted.checkedNames, "기준점이 없으니 누른 행만 더한다(필터 밖 체크는 그대로)")
        assertEquals("g", name(shifted.anchor?.id))
        assertEquals("cdg", filtered.tick(id("g"), ClickMode.Range).checkedNames)
        assertEquals(filtered, filtered.toggleCurrent(), "보이지 않는 현재 행은 Space로 바꾸지 않는다")

        // 행이 하나도 없으면 아무것도 바뀌지 않는다.
        val empty = s.copy(rows = emptyList())
        assertEquals(empty, empty.move(RowMove.Down, extend = true))
        assertEquals(empty, empty.move(RowMove.PageUp(5), extend = false))
        assertEquals(empty.checked, empty.checkAll().checked)
    }

    @Test
    fun aClickOnARowThatIsNoLongerListedDoesNotThrow() {
        val s = start().click(id("c"), ClickMode.Plain)
        val gone = RoomUsageId(555)
        val r = s.click(gone, ClickMode.Range)
        assertEquals(setOf(gone), r.checked)
        assertNull(start().copy(rows = emptyList()).move(RowMove.Down, extend = false).current)
    }

    @Test
    fun clickModeFollowsTheHeldKeys() {
        assertEquals(ClickMode.Plain, ClickMode.of(shift = false, ctrl = false))
        assertEquals(ClickMode.Range, ClickMode.of(shift = true, ctrl = false))
        assertEquals(ClickMode.Toggle, ClickMode.of(shift = false, ctrl = true))
        assertEquals(ClickMode.Range, ClickMode.of(shift = true, ctrl = true))
    }
}
