package com.example.pclectmng.occupy.ui.week

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.graphics.PathEffect
import com.example.pclectmng.occupy.ui.common.fadingVerticalScroll
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import com.example.pclectmng.occupy.ui.common.tnum

import com.example.pclectmng.occupy.ui.common.of

import com.example.pclectmng.occupy.ui.common.kindTile
import com.example.pclectmng.occupy.ui.common.TileMark

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pclectmng.occupy.DTO.EffectiveOccupancyDTO
import com.example.pclectmng.occupy.model.RoomOccupancyId
import com.example.pclectmng.occupy.model.forEachDuplicate
import com.example.pclectmng.occupy.ui.PeekTarget
import com.example.pclectmng.occupy.ui.markOf
import com.example.pclectmng.occupy.ui.common.MSDivider
import com.example.pclectmng.occupy.ui.common.MSTag
import com.example.pclectmng.occupy.ui.common.MSType
import com.example.pclectmng.occupy.ui.common.GridHour
import com.example.pclectmng.occupy.model.Kind
import com.example.pclectmng.occupy.ui.common.LocalHolidays
import com.example.pclectmng.occupy.ui.common.LocalPalette
import com.example.pclectmng.occupy.ui.common.NowPill
import com.example.pclectmng.occupy.ui.common.Txt
import com.example.pclectmng.occupy.format.dayName
import com.example.pclectmng.occupy.model.kindOf
import com.example.pclectmng.occupy.ui.common.rememberNow
import com.example.pclectmng.occupy.ui.common.tilePaddingStart
import com.example.pclectmng.occupy.ui.common.tileText
import com.example.pclectmng.occupy.ui.common.timeRange
import com.example.pclectmng.occupy.format.today
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import com.example.pclectmng.occupy.ui.common.MSStroke
import com.example.pclectmng.occupy.ui.common.MSSpace
import com.example.pclectmng.occupy.ui.common.MSShape

/** 사용 유형 범례. [onToggle]이 있으면 누를 때 그 유형을 숨기거나 다시 보여 준다(범례·필터). */
@Composable
fun Legend(hidden: Set<Kind> = emptySet(), kinds: List<Kind> = LegendKinds, print: Boolean = false, onToggle: ((Kind) -> Unit)? = null) {
    Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.sm), verticalAlignment = Alignment.CenterVertically) {
        kinds.forEach { kind -> MSTag(kind, if (print && kind == Kind.NonRegular) "대여" else legendLabel(kind), off = kind in hidden, legend = true, onClick = onToggle?.let { { it(kind) } }) }
    }
}

val LegendKinds = listOf(Kind.Regular, Kind.Exam, Kind.NonRegular, Kind.Reserved, Kind.Block)

fun legendLabel(kind: Kind) = if (kind == Kind.NonRegular || kind == Kind.External) "대여 (정규 외 · 외부)" else kind.tag

// ---------------------------------------------------------------------------
//  주간 격자: 열마다 시작·끝 시간을 y로 바꿔 배치하고, 겹치는 블록은 칸을 나눈다.
// ---------------------------------------------------------------------------

/** 하루 열 안에서 자리 잡은 블록 */
class Placed(val o: EffectiveOccupancyDTO, val lane: Int, val lanes: Int, val conflict: Boolean, val suppressed: Boolean, val moved: MovedSlot? = null)

/**
 * 다른 강의실이나 다른 시간으로 옮겨 간 일정이 원래 있던 자리. [from]은 원래 시간·강의실로 되돌려 적은 발생분이고,
 * [to]는 옮겨 간 곳(`명신관 302 · 13:00–14:15`)이다.
 */
class MovedSlot(val from: EffectiveOccupancyDTO, val to: String)

fun layoutDay(
    items: List<EffectiveOccupancyDTO>,
    suppressed: Set<Pair<RoomOccupancyId, RoomOccupancyId>>,
    hidden: Set<Kind> = emptySet(),
    minMinutes: Int = 0,
    moved: List<MovedSlot> = emptyList(),
): List<Placed> {
    data class LayoutEntry(val o: EffectiveOccupancyDTO, val moved: MovedSlot? = null)
    // 숨긴 일정도 중복 판정에 포함하고, 화면의 칸만 보이는 일정끼리 나눈다.
    // 옮겨 간 자리는 칸만 차지하고 중복 판정에는 넣지 않는다.
    val visible = items.filter { kindOf(it.usageType, it.isPending) !in hidden }.map { LayoutEntry(it) }
    val ghosts = moved.filter { kindOf(it.from.usageType, it.from.isPending) !in hidden }.map { LayoutEntry(it.from, it) }
    val sorted = (visible + ghosts).sortedWith(compareBy({ it.o.startTime }, { it.o.endTime }))
    val conflict = mutableSetOf<RoomOccupancyId>()
    val suppressedIds = mutableSetOf<RoomOccupancyId>()
    items.forEachDuplicate { a, b ->
        val pair = a.occupancyId to b.occupancyId
        val target = if (pair in suppressed) suppressedIds else conflict
        target += a.occupancyId
        target += b.occupancyId
    }
    val result = mutableListOf<Placed>()
    val cluster = mutableListOf<Pair<LayoutEntry, Int>>()
    // 칸은 화면에 그려지는 끝으로 나눈다: 아주 짧은 사용은 최소 높이([minMinutes]분)만큼 차지한다.
    fun shownEnd(o: EffectiveOccupancyDTO) = maxOf(o.endTime.toSecondOfDay(), o.startTime.toSecondOfDay() + minMinutes * 60)
    val laneEnds = mutableListOf<Int>()
    var clusterEnd: Int? = null
    fun flush() {
        cluster.forEach { (entry, lane) ->
            val o = entry.o
            result += if (entry.moved != null) Placed(o, lane, laneEnds.size, conflict = false, suppressed = false, moved = entry.moved)
            else Placed(o, lane, laneEnds.size, o.occupancyId in conflict, o.occupancyId in suppressedIds && o.occupancyId !in conflict)
        }
        cluster.clear()
        laneEnds.clear()
    }
    for (entry in sorted) {
        val o = entry.o
        val start = o.startTime.toSecondOfDay()
        val end = shownEnd(o)
        if (clusterEnd != null && start >= clusterEnd) flush()
        var lane = laneEnds.indexOfFirst { it <= start }
        if (lane == -1) {
            lane = laneEnds.size
            laneEnds += end
        } else laneEnds[lane] = end
        cluster += entry to lane
        clusterEnd = if (cluster.size == 1 || end > clusterEnd!!) end else clusterEnd
    }
    flush()
    return result
}

fun hourRange(items: List<EffectiveOccupancyDTO>): IntRange {
    val from = minOf(9, items.minOfOrNull { it.startTime.hour } ?: 9)
    val to = maxOf(21, items.maxOfOrNull { if (it.endTime.minute > 0) it.endTime.hour + 1 else it.endTime.hour } ?: 21)
    return from..to
}

private val Gutter = 56.dp

/** 블록의 최소 높이. 1분짜리 사용도 제목 한 줄은 보이게 한다(월 보기의 칩 높이와 같음). */
private val MinBlock = 20.dp
private val MinBlockPrint = 16.dp

@Composable
fun WeekGrid(
    days: List<LocalDate>,
    occurrences: List<EffectiveOccupancyDTO>,
    suppressed: Set<Pair<RoomOccupancyId, RoomOccupancyId>>,
    selected: PeekTarget?,
    onSelect: ((EffectiveOccupancyDTO) -> Unit)?,
    modifier: Modifier = Modifier,
    /** 빈 칸을 눌렀을 때. 누른 자리의 날짜와 30분 단위로 내린 시각을 받는다. */
    onEmpty: ((LocalDate, LocalTime) -> Unit)? = null,
    /** 빈 칸을 세로로 드래그했을 때. 날짜, 시작 시각, 종료 시각(30분 단위)을 받는다. */
    onDragRange: ((LocalDate, LocalTime, LocalTime) -> Unit)? = null,
    /** 블록을 두 번 눌렀을 때(즉시 일정 변경 창 열기). */
    onDoubleSelect: ((EffectiveOccupancyDTO) -> Unit)? = null,
    hourHeight: Dp = GridHour,
    print: Boolean = false,
    hidden: Set<Kind> = emptySet(),
    holidays: Map<LocalDate, String> = LocalHolidays.current,
    /** 옮겨 간 일정의 원래 자리. 회색 바탕에 점선 테두리로 그린다. */
    moved: List<MovedSlot> = emptyList(),
) {
    val c = LocalPalette.current
    val minBlock = if (print) MinBlockPrint else MinBlock
    val minMinutes = kotlin.math.ceil(minBlock / hourHeight * 60).toInt()
    val movedByDay = moved.groupBy { it.from.date }
    val byDay = (occurrences.map { it.date } + movedByDay.keys).distinct().associateWith { d ->
        layoutDay(occurrences.filter { it.date == d }, suppressed, hidden, minMinutes, movedByDay[d].orEmpty())
    }
    val hours = hourRange(byDay.values.flatten().map { it.o })
    val now = if (print) null else rememberNow()
    val todayDate = today()
    // 오늘이 화면에 있고 지금이 격자 시간 안이면 빨간 선과 알약을 그린다.
    val nowMinute = now?.let { it.hour * 60 + it.minute }?.takeIf { todayDate in days && it in hours.first * 60..hours.last * 60 }
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().background(c.surface)) {
            Spacer(Modifier.width(Gutter))
            days.forEach { d ->
                val holiday = holidays[d]
                val isRed = holiday != null || d.dayOfWeek == DayOfWeek.SUNDAY
                Row(
                    Modifier.weight(1f).drawBehind { drawLine(c.lineSubtle, Offset(0f, 0f), Offset(0f, size.height), 1f) }
                        .padding(horizontal = MSSpace.md, vertical = MSSpace.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(MSSpace.sm),
                ) {
                    val isToday = d == todayDate && !print
                    Box(
                        Modifier.background(if (isToday) c.gridNow else Color.Transparent, MSShape.sm)
                            .padding(horizontal = if (isToday) MSSpace.sm else 0.dp),
                    ) {
                        Txt(
                            "${d.day}",
                            (if (print) MSType.printBlock.copy(fontSize = 12.sp) else MSType.title3).tnum(),
                            when {
                                isToday -> c.textOnAccent
                                isRed && !print -> c.danger
                                else -> c.text
                            },
                        )
                    }
                    Txt(
                        if (print) "(${dayName(d.dayOfWeek)})" else dayName(d.dayOfWeek),
                        if (print) MSType.printMeta else MSType.caption,
                        if (isRed && !print) c.danger else c.textSecondary,
                    )
                    if (holiday != null) {
                        Txt(
                            "공휴일 · $holiday",
                            if (print) MSType.printMeta else MSType.caption,
                            if (print) c.text else c.danger,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        MSDivider(color = c.line)
        val body = @Composable {
            Row(Modifier.fillMaxWidth().padding(top = MSSpace.lg, bottom = MSSpace.lg).height(hourHeight * (hours.last - hours.first))) {
                Box(Modifier.width(Gutter).fillMaxHeight()) {
                    for (h in hours.first until hours.last) {
                        // 알약과 20분 안쪽에 있는 정시 글자는 겹치지 않게 숨긴다.
                        if (nowMinute != null && kotlin.math.abs(h * 60 - nowMinute) < 20) continue
                        Txt(
                            "%02d:00".format(h),
                            (if (print) MSType.printMeta else MSType.caption).tnum(),
                            c.textSecondary,
                            Modifier.align(Alignment.TopEnd).offset(x = (-8).dp, y = hourHeight * (h - hours.first) - 8.dp),
                        )
                    }
                    if (nowMinute != null) {
                        NowPill(now, Modifier.align(Alignment.TopEnd).offset(x = (-4).dp, y = hourHeight * (nowMinute / 60f - hours.first) - 9.dp))
                    }
                }
                days.forEach { d ->
                    DayColumn(d, byDay[d].orEmpty(), hours.first, hourHeight, minBlock, selected, onSelect, onDoubleSelect, onEmpty, onDragRange, print, now.takeIf { d == todayDate && nowMinute != null }, Modifier.weight(1f))
                }
            }
        }
        if (print) body() else Box(Modifier.weight(1f).fadingVerticalScroll()) { body() }
    }
}

@Composable
private fun DayColumn(
    date: LocalDate,
    placed: List<Placed>,
    fromHour: Int,
    hourHeight: Dp,
    minBlock: Dp,
    selected: PeekTarget?,
    onSelect: ((EffectiveOccupancyDTO) -> Unit)?,
    onDoubleSelect: ((EffectiveOccupancyDTO) -> Unit)?,
    onEmpty: ((LocalDate, LocalTime) -> Unit)?,
    onDragRange: ((LocalDate, LocalTime, LocalTime) -> Unit)?,
    print: Boolean,
    now: LocalTime?,
    modifier: Modifier,
) {
    val c = LocalPalette.current
    val currentOnEmpty by rememberUpdatedState(onEmpty)
    val currentOnDragRange by rememberUpdatedState(onDragRange)
    var dragStartMinute by remember(date) { mutableStateOf<Int?>(null) }
    var dragEndMinute by remember(date) { mutableStateOf<Int?>(null) }
    fun yToMinute(y: Float, pxPerHour: Float): Int =
        (fromHour * 60 + (y / pxPerHour * 60).toInt()).coerceIn(fromHour * 60, 23 * 60 + 30) / 30 * 30
    BoxWithConstraints(
        modifier.fillMaxHeight()
            .then(
                if (onEmpty == null) Modifier else Modifier.pointerInput(date, fromHour, hourHeight) {
                    detectTapGestures { at ->
                        val minute = yToMinute(at.y, hourHeight.toPx())
                        currentOnEmpty?.invoke(date, LocalTime(minute / 60, minute % 60))
                    }
                },
            )
            .then(
                if (onDragRange == null) Modifier else Modifier.pointerInput(date, fromHour, hourHeight) {
                    detectDragGestures(
                        onDragStart = { at ->
                            val px = hourHeight.toPx()
                            val m = yToMinute(at.y, px)
                            dragStartMinute = m
                            dragEndMinute = (m + 30).coerceAtMost(24 * 60 - 1)
                        },
                        onDrag = { change, _ ->
                            val px = hourHeight.toPx()
                            dragEndMinute = yToMinute(change.position.y, px)
                        },
                        onDragEnd = {
                            val a = dragStartMinute
                            val b = dragEndMinute
                            dragStartMinute = null
                            dragEndMinute = null
                            if (a != null && b != null) {
                                val lo = minOf(a, b)
                                val hi = maxOf(maxOf(a, b) + 30, lo + 30).coerceAtMost(24 * 60 - 1)
                                currentOnDragRange?.invoke(date, LocalTime(lo / 60, lo % 60), LocalTime(hi / 60, hi % 60))
                            }
                        },
                        onDragCancel = {
                            dragStartMinute = null
                            dragEndMinute = null
                        },
                    )
                },
            ).drawBehind {
                val hourPx = hourHeight.toPx()
                drawLine(c.lineSubtle, Offset(0f, -12.dp.toPx()), Offset(0f, size.height + 12.dp.toPx()), 1f)
                var y = 0f
                while (y <= size.height + 0.5f) {
                    drawLine(c.gridLineHour, Offset(0f, y), Offset(size.width, y), 1f)
                    if (y + hourPx / 2 < size.height) drawLine(c.gridLineHalf, Offset(0f, y + hourPx / 2), Offset(size.width, y + hourPx / 2), 1f)
                    y += hourPx
                }
            },
    ) {
        val colWidth = maxWidth - 6.dp
        placed.forEach { p ->
            // 너무 짧아 보이지 않을 사용은 최소 높이로 그리고, 격자 아래로 넘치면 위로 당긴다.
            val height = maxOf(hourHeight * ((p.o.endTime.toSecondOfDay() - p.o.startTime.toSecondOfDay()) / 3600f), minBlock + 1.dp)
            val top = minOf(hourHeight * ((p.o.startTime.toSecondOfDay() / 3600f) - fromHour), maxHeight - height)
            val laneWidth = colWidth / p.lanes
            if (p.moved != null) MovedBlock(
                p.moved, mark = selected.markOf(p.o), onClick = onSelect?.let { { it(p.o) } },
                modifier = Modifier.offset(x = 3.dp + laneWidth * p.lane, y = top).size(laneWidth - 3.dp, height - 1.dp),
            ) else Block(
                p,
                mark = if (print) TileMark.None else selected.markOf(p.o),
                print = print,
                onClick = onSelect?.let { { it(p.o) } },
                onDoubleClick = onDoubleSelect?.let { { it(p.o) } },
                modifier = Modifier.offset(x = 3.dp + laneWidth * p.lane, y = top).size(laneWidth - 3.dp, height - 1.dp),
            )
        }
        if (dragStartMinute != null && dragEndMinute != null) {
            val lo = minOf(dragStartMinute!!, dragEndMinute!!)
            val hi = maxOf(maxOf(dragStartMinute!!, dragEndMinute!!) + 30, lo + 30).coerceAtMost(24 * 60 - 1)
            val st = LocalTime(lo / 60, lo % 60)
            val et = LocalTime(hi / 60, hi % 60)
            val top = hourHeight * (lo / 60f - fromHour)
            val height = hourHeight * ((hi - lo) / 60f)
            Box(
                Modifier.offset(x = 3.dp, y = top).size(colWidth - 3.dp, maxOf(height, minBlock))
                    .background(c.surfaceSelectedMuted.copy(alpha = 0.85f), MSShape.sm)
                    .border(MSStroke.thin, c.accent, MSShape.sm)
                    .padding(horizontal = MSSpace.sm, vertical = MSSpace.xxs),
            ) {
                Txt(timeRange(st, et), MSType.blockTitle.tnum(), c.textLink, maxLines = 1)
            }
        }
        if (now != null) {
            val y = hourHeight * ((now.toSecondOfDay() / 3600f) - fromHour)
            if (y >= 0.dp && y <= maxHeight) {
                Box(Modifier.offset(y = y - 1.dp).fillMaxWidth().height(2.dp).background(c.gridNow))
                Box(Modifier.offset(x = (-4).dp, y = y - 4.dp).size(8.dp).background(c.gridNow, CircleShape))
            }
        }
    }
}

/** 옮겨 간 일정이 원래 있던 자리: 회색 바탕, 검은 글씨, 점선 테두리. 누르면 그 일정의 상세가 열린다. */
@Composable
private fun MovedBlock(slot: MovedSlot, mark: TileMark, onClick: (() -> Unit)?, modifier: Modifier) {
    val c = LocalPalette.current
    val o = slot.from
    Column(
        modifier.background(c.surfaceWindow, MSShape.sm)
            .drawBehind {
                val w = (if (mark == TileMark.Picked) MSStroke.thick else MSStroke.thin).toPx()
                drawRoundRect(
                    if (mark == TileMark.None) c.textSecondary else c.brand, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), CornerRadius(4.dp.toPx()),
                    style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
                )
            }
            .then(if (onClick != null) Modifier.pointerHoverIcon(PointerIcon.Hand).clickable(remember { MutableInteractionSource() }, null, onClick = onClick) else Modifier)
            .padding(horizontal = MSSpace.md, vertical = 3.dp),
    ) {
        Text("(이동됨) ${o.usageName}", style = MSType.blockTitle.copy(color = c.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("${timeRange(o.startTime, o.endTime)} → ${slot.to}", style = MSType.blockMeta.tnum().copy(color = c.text), maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Block(p: Placed, mark: TileMark, print: Boolean, onClick: (() -> Unit)?, onDoubleClick: (() -> Unit)? = null, modifier: Modifier) {
    val c = LocalPalette.current
    val o = p.o
    val kind = kindOf(o.usageType, o.isPending)
    val k = c.of(kind)
    val fg = tileText(k, mark)
    val compact = o.startTime.toSecondOfDay() + 30 * 60 >= o.endTime.toSecondOfDay()
    Box(
        modifier.drawWithContent {
            drawContent()
            // 중복: 거의 검정 2dp 외곽선을 1dp 띄워서(정규수업 주황 막대와 섞이지 않게)
            if (p.conflict) {
                val d = 2.dp.toPx()
                drawRoundRect(c.conflictLine, Offset(-d, -d), Size(size.width + 2 * d, size.height + 2 * d), CornerRadius(4.dp.toPx() + d), style = Stroke(2.dp.toPx()))
            }
        }.kindTile(k, mark, onClick, onDoubleClick = onDoubleClick).padding(start = tilePaddingStart(MSSpace.md, MSSpace.sm), end = MSSpace.sm, top = if (compact) 0.dp else 3.dp, bottom = if (compact) 0.dp else 3.dp),
    ) {
        val titleStyle = (if (print) MSType.printBlock else MSType.blockTitle).copy(
            color = fg,
            fontWeight = if (kind == Kind.Regular) FontWeight.Bold else FontWeight.SemiBold,
        )
        val metaStyle = (if (print) MSType.printMeta else MSType.blockMeta).tnum().copy(color = fg)
        val title = buildAnnotatedString {
            if (print && p.conflict) append("[중복] ")
            if (print && p.suppressed) append("[무시] ")
            if (print && o.isModified) append("(일시적으로 변경됨) ")
            withStyle(SpanStyle(fontSize = if (print) 10.sp else 11.sp, fontWeight = FontWeight.Bold)) { if (!(print && kind == Kind.NonRegular)) append(kind.prefix) }
            append(o.usageName)
        }
        val meta = "${timeRange(o.startTime, o.endTime)} · ${who(o)}"
        if (compact) {
            Row(Modifier.fillMaxHeight(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
                if (!print) Flags(p)
                Text(title, style = titleStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(meta, style = metaStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                if (!print) Flags(p)
                Text(title, style = titleStyle, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(meta, style = metaStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** 블록에 쓰는 사람: 정규수업은 담당자, 대여는 부서(기관) */
fun who(o: EffectiveOccupancyDTO): String = if (kindOf(o.usageType, o.isPending) == Kind.Regular) o.userName else o.department ?: o.userName

@Composable
private fun Flags(p: Placed) {
    if (!p.conflict && !p.suppressed && !p.o.isModified) return
    Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.xxs)) {
        if (p.conflict) Flag("중복", warning = true)
        if (p.suppressed) Flag("무시")
        if (p.o.isModified) Flag("(일시적으로 변경됨)")
    }
}

@Composable
private fun Flag(text: String, warning: Boolean = false) {
    val c = LocalPalette.current
    Box(
        Modifier.height(16.dp).background(if (warning) c.warning else c.surface, MSShape.xs)
            .border(MSStroke.thin, if (warning) c.warningStrong else c.lineStrong, MSShape.xs).padding(horizontal = MSSpace.xs),
        contentAlignment = Alignment.Center,
    ) { Txt(text, MSType.micro.copy(fontWeight = FontWeight.Bold), if (warning) c.onWarning else c.text) }
}
