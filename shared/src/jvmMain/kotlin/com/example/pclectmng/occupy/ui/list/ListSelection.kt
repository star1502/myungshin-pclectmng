package com.example.pclectmng.occupy.ui.list

import com.example.pclectmng.occupy.DTO.UsageRowDTO
import com.example.pclectmng.occupy.model.RoomUsageId

/** 필터 밖의 행은 일괄 처리와 내보내기에서 모두 뺀다. 내보내기는 화면의 표시 순서를 따른다. */
internal class CheckedUsages(all: List<UsageRowDTO>, visible: List<UsageRowDTO>, checked: Set<RoomUsageId>) {
    val visibleIds = visible.mapTo(mutableSetOf()) { it.usage.id }
    val outside = checked - visibleIds
    val selectedRows = all.filter { it.usage.id in checked && it.usage.id in visibleIds }
    val cancelable = selectedRows.filterNot { it.usage.isCanceled }
    val confirmable = cancelable.filter { it.usage.isPending }
    val visibleChecked = visible.filter { it.usage.id in checked }
}

/** 행이나 체크 상자를 누를 때 함께 누르고 있던 키 */
internal enum class ClickMode {
    /** 그냥 누름 */
    Plain,

    /** Shift: 기준점부터 누른 행까지 체크한다(Ctrl을 함께 눌러도 같다). */
    Range,

    /** Ctrl(Mac은 Cmd): 누른 행의 체크만 켜고 끈다. */
    Toggle;

    companion object {
        fun of(shift: Boolean, ctrl: Boolean): ClickMode = when {
            shift -> Range
            ctrl -> Toggle
            else -> Plain
        }
    }
}

/** 현재 행을 옮기는 키 */
internal sealed interface RowMove {
    /** ↑ */
    data object Up : RowMove

    /** ↓ */
    data object Down : RowMove

    /** Home */
    data object First : RowMove

    /** End */
    data object Last : RowMove

    /** PageUp: 한 화면에 다 보이는 행 수([rows])만큼 위로 */
    data class PageUp(val rows: Int) : RowMove

    /** PageDown: 한 화면에 다 보이는 행 수([rows])만큼 아래로 */
    data class PageDown(val rows: Int) : RowMove
}

/**
 * 범위 선택(Shift)의 기준점 [id].
 * [before]는 이 기준점에서 처음 범위를 고르기 직전의 체크이고, [after]는 마지막으로 범위를 고른 직후의 체크다.
 * 그 사이 체크가 바뀌지 않았으면 다음 범위는 [before]에 더해진다. 그래서 같은 기준점에서 범위를 다시 고르면
 * 앞 범위로 켠 행은 꺼지고(엑셀처럼 범위를 줄일 수 있다), 범위를 고르기 전에 켠 체크는 그대로 남는다.
 */
internal data class RangeAnchor(
    val id: RoomUsageId,
    val before: Set<RoomUsageId>? = null,
    val after: Set<RoomUsageId>? = null,
)

/**
 * 목록의 엑셀식 선택.
 * [rows]는 지금 보이는 행의 순서, [checked]는 체크한 행(필터 밖의 행도 들어 있을 수 있다),
 * [current]는 현재 행(상세 패널이 열린 행), [anchor]는 범위 선택의 기준점이다.
 * [rows]에 없는 현재 행·기준점은 없는 것과 같다. 상세 패널 열기와 스크롤은 화면에서 한다.
 */
internal data class ListSelection(
    val rows: List<RoomUsageId>,
    val checked: Set<RoomUsageId> = emptySet(),
    val current: RoomUsageId? = null,
    val anchor: RangeAnchor? = null,
) {
    private val shownCurrent: RoomUsageId? get() = current?.takeIf { it in rows }
    private val shownAnchor: RangeAnchor? get() = anchor?.takeIf { it.id in rows }

    /**
     * 행 [id]를 누른다. 누른 행이 현재 행이 된다.
     * 그냥 누르면 체크는 그대로 두고 그 행이 기준점이 된다. Shift면 기준점부터 그 행까지 체크하고(기준점이 없으면 그 행만) 기준점은 그대로다.
     * Ctrl이면 그 행의 체크만 켜고 끄고 그 행이 기준점이 된다.
     */
    fun click(id: RoomUsageId, mode: ClickMode): ListSelection = when (mode) {
        ClickMode.Plain -> copy(current = id, anchor = RangeAnchor(id))
        ClickMode.Range -> copy(current = id).rangeTo(id, shownAnchor ?: RangeAnchor(id))
        ClickMode.Toggle -> copy(checked = checked.toggle(id), current = id, anchor = RangeAnchor(id))
    }

    /** 행 [id]의 체크 상자를 누른다. 현재 행은 그대로다. Shift면 [click]처럼 범위를 체크하고, 아니면 그 행의 체크를 켜고 끄며 그 행이 기준점이 된다. */
    fun tick(id: RoomUsageId, mode: ClickMode): ListSelection =
        if (mode == ClickMode.Range) rangeTo(id, shownAnchor ?: RangeAnchor(id))
        else copy(checked = checked.toggle(id), anchor = RangeAnchor(id))

    /**
     * 현재 행을 [by]만큼 옮긴다. 끝에서는 멈춘다. 현재 행이 없으면 목록 바로 앞(아래로 옮길 때)이나 바로 뒤(위로 옮길 때)에서 출발한다.
     * 그래서 ↓는 첫 행, ↑는 마지막 행으로 간다.
     * [extend](Shift)면 기준점부터 옮긴 행까지 체크한다. 기준점이 없으면 출발한 행이, 그것도 없으면 옮긴 행이 기준점이 된다.
     * 아니면 옮긴 행이 기준점이 된다.
     */
    fun move(by: RowMove, extend: Boolean): ListSelection {
        if (rows.isEmpty()) return this
        val from = shownCurrent?.let(rows::indexOf)
        val down = from ?: -1
        val up = from ?: rows.size
        val to = when (by) {
            RowMove.Up -> up - 1
            RowMove.Down -> down + 1
            RowMove.First -> 0
            RowMove.Last -> rows.lastIndex
            is RowMove.PageUp -> up - by.rows
            is RowMove.PageDown -> down + by.rows
        }.coerceIn(rows.indices)
        val target = rows[to]
        if (!extend) return copy(current = target, anchor = RangeAnchor(target))
        return copy(current = target).rangeTo(target, shownAnchor ?: RangeAnchor(from?.let(rows::get) ?: target))
    }

    /** Space: 현재 행의 체크를 켜고 끈다. 그 행이 기준점이 된다. 현재 행이 없으면 그대로다. */
    fun toggleCurrent(): ListSelection {
        val id = shownCurrent ?: return this
        return copy(checked = checked.toggle(id), anchor = RangeAnchor(id))
    }

    /** Ctrl+A: 보이는 행을 모두 체크한다. 필터 밖의 체크는 그대로다. */
    fun checkAll(): ListSelection = copy(checked = checked + rows)

    private fun rangeTo(target: RoomUsageId, from: RangeAnchor): ListSelection {
        val start = rows.indexOf(from.id)
        val end = rows.indexOf(target)
        // 그리는 사이에 행 목록이 바뀌어 누른 행이 없으면 그 행만 체크한다.
        if (start < 0 || end < 0) return copy(checked = checked + target, anchor = RangeAnchor(target))
        val base = from.before?.takeIf { from.after == checked } ?: checked
        val next = base + rows.subList(minOf(start, end), maxOf(start, end) + 1)
        return copy(checked = next, anchor = RangeAnchor(from.id, base, next))
    }
}

private fun Set<RoomUsageId>.toggle(id: RoomUsageId): Set<RoomUsageId> = if (id in this) this - id else this + id
