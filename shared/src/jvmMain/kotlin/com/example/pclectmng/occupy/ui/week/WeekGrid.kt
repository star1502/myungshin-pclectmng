package com.example.pclectmng.occupy.ui.week

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.example.pclectmng.occupy.DTO.*
import com.example.pclectmng.occupy.format.*
import com.example.pclectmng.occupy.model.*
import com.example.pclectmng.occupy.ui.*
import com.example.pclectmng.occupy.ui.common.*
import kotlinx.datetime.*

/** 사용 유형 범례. [onToggle]이 있으면 누를 때 그 유형을 숨기거나 다시 보여 준다(범례·필터). */
@Composable
fun Legend(hidden: Set<Kind> = emptySet(), kinds: List<Kind> = LegendKinds, print: Boolean = false, onToggle: ((Kind) -> Unit)? = null) {
    Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.sm), verticalAlignment = Alignment.CenterVertically) {
        kinds.forEach { kind -> MSTag(kind, if (print && kind == Kind.NonRegular) "정규 외 · 외부" else legendLabel(kind), off = kind in hidden, legend = true, onClick = onToggle?.let { { it(kind) } }) }
    }
}

val LegendKinds = listOf(Kind.Regular, Kind.Exam, Kind.NonRegular, Kind.Reserved, Kind.Block)

fun legendLabel(kind: Kind) = if (kind == Kind.NonRegular || kind == Kind.External) "정규 외 · 외부 대여" else kind.tag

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
    items: List<EffectiveOccupancyDTO>, suppressed: Set<Pair<RoomOccupancyId, RoomOccupancyId>>,
    hidden: Set<Kind> = emptySet(), minMinutes: Int = 0, moved: List<MovedSlot> = emptyList(),
): List<Placed> {
    data class Entry(val o: EffectiveOccupancyDTO, val moved: MovedSlot? = null)
    // 숨긴 일정도 중복 판정에 포함하고, 화면의 칸만 보이는 일정끼리 나눈다.
    // 옮겨 간 자리는 칸만 차지하고 중복 판정에는 넣지 않는다.
    val sorted = (items.map { Entry(it) } + moved.map { Entry(it.from, it) })
        .filter { kindOf(it.o.usageType, it.o.isPending) !in hidden }.sortedWith(compareBy({ it.o.startTime }, { it.o.endTime }))
    val conflict = mutableSetOf<RoomOccupancyId>()
    val suppressedIds = mutableSetOf<RoomOccupancyId>()
    items.forEachDuplicate { a, b ->
        val target = if ((a.occupancyId to b.occupancyId) in suppressed) suppressedIds else conflict
        target += a.occupancyId
        target += b.occupancyId
    }
    // 칸은 화면에 그려지는 끝으로 나눈다: 아주 짧은 사용은 최소 높이([minMinutes]분)만큼 차지한다.
    return packLanes(sorted, { it.o.startTime.toSecondOfDay() }, { maxOf(it.o.endTime.toSecondOfDay(), it.o.startTime.toSecondOfDay() + minMinutes * 60) }).flatMap { cluster ->
        val lanes = cluster.maxOf { it.second } + 1
        cluster.map { (e, lane) ->
            if (e.moved != null) Placed(e.o, lane, lanes, conflict = false, suppressed = false, moved = e.moved)
            else Placed(e.o, lane, lanes, e.o.occupancyId in conflict, e.o.occupancyId in suppressedIds && e.o.occupancyId !in conflict)
        }
    }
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
internal fun <T> TimeGridShell(
    columns: List<T>, hours: IntRange, hourHeight: Dp, print: Boolean, modifier: Modifier = Modifier,
    fadeScroll: Boolean = true, drawHalfHours: Boolean = false,
    hourLabelStyle: TextStyle = (if (print) MSType.printMeta else MSType.caption).tnum(),
    nowMinute: Int? = null, now: LocalTime? = null,
    columnHeader: @Composable RowScope.(T) -> Unit, footer: (@Composable ColumnScope.() -> Unit)? = null,
    columnContent: @Composable BoxWithConstraintsScope.(T) -> Unit,
) {
    val c = LocalPalette.current
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().background(c.surface)) {
            Spacer(Modifier.width(Gutter))
            columns.forEach { col ->
                Row(
                    Modifier.weight(1f).drawBehind { drawLine(c.lineSubtle, Offset(0f, 0f), Offset(0f, size.height), 1f) }.padding(horizontal = MSSpace.md, vertical = MSSpace.sm),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.sm),
                ) { columnHeader(col) }
            }
        }
        MSDivider(color = c.line)
        val scrollMod = when {
            print -> Modifier.fillMaxWidth()
            fadeScroll -> Modifier.weight(1f).fadingVerticalScroll()
            else -> Modifier.weight(1f).verticalScroll(rememberScrollState())
        }
        Column(scrollMod) {
            Row(Modifier.fillMaxWidth().padding(vertical = MSSpace.lg).height(hourHeight * (hours.last - hours.first))) {
                Box(Modifier.width(Gutter).fillMaxHeight()) {
                    for (h in hours.first until hours.last) {
                        // 알약과 20분 안쪽에 있는 정시 글자는 겹치지 않게 숨긴다.
                        if (nowMinute != null && kotlin.math.abs(h * 60 - nowMinute) < 20) continue
                        Txt("%02d:00".format(h), hourLabelStyle, c.textSecondary, Modifier.align(Alignment.TopEnd).offset(x = (-8).dp, y = hourHeight * (h - hours.first) - 8.dp))
                    }
                    if (now != null && nowMinute != null) NowPill(now, Modifier.align(Alignment.TopEnd).offset(x = (-4).dp, y = hourHeight * (nowMinute / 60f - hours.first) - 9.dp))
                }
                columns.forEach { col ->
                    BoxWithConstraints(
                        Modifier.weight(1f).fillMaxHeight().drawBehind {
                            val hourPx = hourHeight.toPx()
                            drawLine(c.lineSubtle, Offset(0f, -12.dp.toPx()), Offset(0f, size.height + 12.dp.toPx()), 1f)
                            var y = 0f
                            while (y <= size.height + 0.5f) {
                                drawLine(c.gridLineHour, Offset(0f, y), Offset(size.width, y), 1f)
                                if (drawHalfHours && y + hourPx / 2 < size.height) drawLine(c.gridLineHalf, Offset(0f, y + hourPx / 2), Offset(size.width, y + hourPx / 2), 1f)
                                y += hourPx
                            }
                        },
                    ) { columnContent(col) }
                }
            }
            footer?.invoke(this)
        }
    }
}

/**
 * 주간 시간표 격자. [TimeGridShell]의 열 머리에는 [DayHeader]를, 열마다 [DayColumnContent]를 넣는다.
 * [print]면 내보내기용으로 그리고, 지금 선과 오늘 표시를 넣지 않는다.
 */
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
    TimeGridShell(
        columns = days, hours = hours, hourHeight = hourHeight, print = print, modifier = modifier,
        fadeScroll = true, drawHalfHours = true, nowMinute = nowMinute, now = now,
        columnHeader = { d -> DayHeader(d, holidays[d], isToday = d == todayDate && !print, print) },
    ) { d ->
        DayColumnContent(d, byDay[d].orEmpty(), hours.first, hourHeight, minBlock, selected, onSelect, onDoubleSelect, onEmpty, onDragRange, print, now.takeIf { d == todayDate && nowMinute != null })
    }
}

/**
 * 주간 격자의 요일 머리. 왼쪽부터:
 *  1. 날짜 숫자: 오늘이면 빨간 바탕에 흰 글자
 *  2. 요일: 종이에서는 괄호로 감싼다.
 *  3. 공휴일 이름: 공휴일일 때만
 * 일요일·공휴일은 화면에서만 빨간 글자로 쓴다.
 */
@Composable
private fun DayHeader(d: LocalDate, holiday: String?, isToday: Boolean, print: Boolean) {
    val c = LocalPalette.current
    val isRed = holiday != null || d.dayOfWeek == DayOfWeek.SUNDAY
    // 1. 날짜 숫자
    Box(Modifier.background(if (isToday) c.gridNow else Color.Transparent, MSShape.sm).padding(horizontal = if (isToday) MSSpace.sm else 0.dp)) {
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
    // 2. 요일
    Txt(if (print) "(${dayName(d.dayOfWeek)})" else dayName(d.dayOfWeek), if (print) MSType.printMeta else MSType.caption, if (isRed && !print) c.danger else c.textSecondary)
    // 3. 공휴일 이름
    if (holiday != null) Txt("공휴일 · $holiday", if (print) MSType.printMeta else MSType.caption, if (print) c.text else c.danger, maxLines = 1)
}

/**
 * 주간 격자의 하루 열. 그리는 순서대로(뒤에 그린 것이 위에 놓인다):
 *  1. 빈 칸 입력: 누르면 [onEmpty], 세로로 드래그하면 [onDragRange]
 *  2. 블록: 일정마다 [Block], 옮겨 간 일정의 원래 자리는 [MovedBlock]
 *  3. 드래그 중인 범위([DragPreview])
 *  4. 지금 선([NowLine]): [now]가 있을 때(오늘 열)만
 */
@Composable
private fun BoxWithConstraintsScope.DayColumnContent(
    date: LocalDate, placed: List<Placed>, fromHour: Int, hourHeight: Dp, minBlock: Dp,
    selected: PeekTarget?, onSelect: ((EffectiveOccupancyDTO) -> Unit)?, onDoubleSelect: ((EffectiveOccupancyDTO) -> Unit)?,
    onEmpty: ((LocalDate, LocalTime) -> Unit)?, onDragRange: ((LocalDate, LocalTime, LocalTime) -> Unit)?,
    print: Boolean, now: LocalTime?,
) {
    val currentOnEmpty by rememberUpdatedState(onEmpty)
    val currentOnDragRange by rememberUpdatedState(onDragRange)
    // 드래그 중인 범위의 처음과 지금 자리(자정부터 센 분). 드래그하지 않을 때는 둘 다 null이다.
    var dragStart by remember(date) { mutableStateOf<Int?>(null) }
    var dragEnd by remember(date) { mutableStateOf<Int?>(null) }
    fun yToMinute(y: Float, pxPerHour: Float) = (fromHour * 60 + (y / pxPerHour * 60).toInt()).coerceIn(fromHour * 60, 23 * 60 + 30) / 30 * 30
    fun clearDrag() {
        dragStart = null
        dragEnd = null
    }

    /** 1. 빈 칸 입력: 열 전체를 덮는 투명한 상자로, 블록 아래에 깔린다. */
    @Composable
    fun emptyCellInput() {
        Box(
            Modifier.fillMaxSize()
                .thenIf(onEmpty != null) { pointerInput(date, fromHour, hourHeight) { detectTapGestures { at -> currentOnEmpty?.invoke(date, minuteToTime(yToMinute(at.y, hourHeight.toPx()))) } } }
                .thenIf(onDragRange != null) {
                    pointerInput(date, fromHour, hourHeight) {
                        detectDragGestures(
                            onDragStart = { at ->
                                val m = yToMinute(at.y, hourHeight.toPx())
                                dragStart = m
                                dragEnd = (m + 30).coerceAtMost(24 * 60 - 1)
                            },
                            onDrag = { change, _ -> dragEnd = yToMinute(change.position.y, hourHeight.toPx()) },
                            onDragEnd = {
                                val (a, b) = dragStart to dragEnd
                                clearDrag()
                                if (a != null && b != null) {
                                    val (lo, hi) = dragMinutes(a, b)
                                    currentOnDragRange?.invoke(date, minuteToTime(lo), minuteToTime(hi))
                                }
                            },
                            onDragCancel = { clearDrag() },
                        )
                    }
                },
        )
    }

    val colWidth = maxWidth - 6.dp
    // 1. 빈 칸 입력
    if (onEmpty != null || onDragRange != null) emptyCellInput()
    // 2. 블록
    placed.forEach { p ->
        // 너무 짧아 보이지 않을 사용은 최소 높이로 그리고, 격자 아래로 넘치면 위로 당긴다.
        val height = maxOf(hourHeight * ((p.o.endTime.toSecondOfDay() - p.o.startTime.toSecondOfDay()) / 3600f), minBlock + 1.dp)
        val top = minOf(hourHeight * ((p.o.startTime.toSecondOfDay() / 3600f) - fromHour), maxHeight - height)
        val laneWidth = colWidth / p.lanes
        val boxMod = Modifier.offset(x = 3.dp + laneWidth * p.lane, y = top).size(laneWidth - 3.dp, height - 1.dp)
        if (p.moved != null) MovedBlock(p.moved, selected.markOf(p.o), onSelect?.let { { it(p.o) } }, boxMod)
        else Block(p, if (print) TileMark.None else selected.markOf(p.o), print, onSelect?.let { { it(p.o) } }, onDoubleSelect?.let { { it(p.o) } }, boxMod)
    }
    // 3. 드래그 중인 범위
    if (dragStart != null && dragEnd != null) {
        val (lo, hi) = dragMinutes(dragStart!!, dragEnd!!)
        DragPreview(lo, hi, fromHour, hourHeight, colWidth, minBlock)
    }
    // 4. 지금 선
    if (now != null) NowLine(now, fromHour, hourHeight)
}

/** 자정부터 센 분을 시각으로 바꾼다. */
private fun minuteToTime(m: Int) = LocalTime(m / 60, m % 60)

/** 드래그한 두 자리(분)를 (시작, 끝)으로 정리한다. 적어도 30분이고, 끝은 23:59를 넘지 않는다. */
private fun dragMinutes(a: Int, b: Int): Pair<Int, Int> {
    val lo = minOf(a, b)
    val hi = maxOf(maxOf(a, b) + 30, lo + 30).coerceAtMost(24 * 60 - 1)
    return lo to hi
}

/** 빈 칸을 드래그하는 동안 [fromMinute]~[toMinute]을 짚는 상자: 옅은 파란 바탕, 파란 테두리, 시간 범위 */
@Composable
private fun DragPreview(fromMinute: Int, toMinute: Int, fromHour: Int, hourHeight: Dp, colWidth: Dp, minBlock: Dp) {
    val c = LocalPalette.current
    Box(
        Modifier.offset(x = 3.dp, y = hourHeight * (fromMinute / 60f - fromHour)).size(colWidth - 3.dp, maxOf(hourHeight * ((toMinute - fromMinute) / 60f), minBlock))
            .background(c.surfaceSelectedMuted.copy(alpha = 0.85f), MSShape.sm).border(MSStroke.thin, c.accent, MSShape.sm).padding(horizontal = MSSpace.sm, vertical = MSSpace.xxs),
    ) { Txt(timeRange(minuteToTime(fromMinute), minuteToTime(toMinute)), MSType.blockTitle.tnum(), c.textLink, maxLines = 1) }
}

/** 오늘 열의 지금 선: 열을 가로지르는 2dp 빨간 선과 왼쪽 끝의 점. 지금이 격자 밖이면 그리지 않는다. */
@Composable
private fun BoxWithConstraintsScope.NowLine(now: LocalTime, fromHour: Int, hourHeight: Dp) {
    val c = LocalPalette.current
    val y = hourHeight * ((now.toSecondOfDay() / 3600f) - fromHour)
    if (y in 0.dp..maxHeight) {
        Box(Modifier.offset(y = y - 1.dp).fillMaxWidth().height(2.dp).background(c.gridNow))
        Box(Modifier.offset(x = (-4).dp, y = y - 4.dp).size(8.dp).background(c.gridNow, CircleShape))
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
            .thenIf(onClick != null) { pointerHoverIcon(PointerIcon.Hand).clickable(remember { MutableInteractionSource() }, null, onClick = onClick!!) }
            .padding(horizontal = MSSpace.md, vertical = 3.dp),
    ) {
        Text("(이동됨) ${o.usageName}", style = MSType.blockTitle.copy(color = c.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("${timeRange(o.startTime, o.endTime)} → ${slot.to}", style = MSType.blockMeta.tnum().copy(color = c.text), maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * 주간 격자의 일정 블록. 30분 이하인 블록은 한 줄에 이어 쓰고, 그보다 길면 위에서부터 쌓는다.
 *  1. 깃발: 중복·무시·일시 변경([Flags]). 화면에서만 그리고, 종이에서는 제목 앞에 글자로 적는다.
 *  2. 제목: 유형 표기와 사용 이름
 *  3. 시간 범위와 사람(담당자나 부서)
 * 처리하지 않은 중복이면 블록 둘레에 외곽선을 두른다.
 */
@Composable
private fun Block(p: Placed, mark: TileMark, print: Boolean, onClick: (() -> Unit)?, onDoubleClick: (() -> Unit)? = null, modifier: Modifier) {
    val c = LocalPalette.current
    val o = p.o
    val tile = resolveTileStyle(o.usageType, o.isPending, mark)
    val fg = tile.textColor
    val compact = o.startTime.toSecondOfDay() + 30 * 60 >= o.endTime.toSecondOfDay()
    Box(
        modifier.thenIf(p.conflict) { conflictOutline(c.conflictLine) }
            .kindTile(tile.colors, mark, onClick, onDoubleClick = onDoubleClick)
            .padding(start = tilePaddingStart(MSSpace.md, MSSpace.sm), end = MSSpace.sm, top = if (compact) 0.dp else 3.dp, bottom = if (compact) 0.dp else 3.dp),
    ) {
        val titleStyle = (if (print) MSType.printBlock else MSType.blockTitle).copy(color = fg, fontWeight = if (tile.kind == Kind.Regular) FontWeight.Bold else FontWeight.SemiBold)
        val metaStyle = (if (print) MSType.printMeta else MSType.blockMeta).tnum().copy(color = fg)
        // 제목: 종이에서는 깃발 대신 [중복]·[무시]·(일시적으로 변경됨)을 앞에 적고, 대여의 유형 표기는 뺀다.
        val title = buildAnnotatedString {
            if (print && p.conflict) append("[중복] ")
            if (print && p.suppressed) append("[사유 있음] ")
            if (print && o.isModified) append("(일시적으로 변경됨) ")
            withStyle(SpanStyle(fontSize = if (print) 10.sp else 11.sp, fontWeight = FontWeight.Bold)) { if (!(print && tile.kind == Kind.NonRegular)) append(tile.kind.prefix) }
            append(o.usageName)
        }
        val meta = "${timeRange(o.startTime, o.endTime)} · ${who(o)}"

        @Composable
        fun lines() {
            // 1. 깃발
            if (!print) Flags(p)
            // 2. 제목
            Text(title, style = titleStyle, maxLines = if (compact) 1 else 2, overflow = TextOverflow.Ellipsis)
            // 3. 시간 범위·사람
            Text(meta, style = metaStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (compact) Row(Modifier.fillMaxHeight(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.sm)) { lines() }
        else Column(verticalArrangement = Arrangement.spacedBy(1.dp)) { lines() }
    }
}

/** 처리하지 않은 중복의 외곽선: 거의 검정 2dp 외곽선을 1dp 띄워서(정규수업 주황 막대와 섞이지 않게) 내용 위에 그린다. */
internal fun Modifier.conflictOutline(color: Color) = drawWithContent {
    drawContent()
    val d = 2.dp.toPx()
    drawRoundRect(color, Offset(-d, -d), Size(size.width + 2 * d, size.height + 2 * d), CornerRadius(4.dp.toPx() + d), style = Stroke(2.dp.toPx()))
}

/** 블록에 쓰는 사람: 정규수업은 담당자, 대여는 부서(기관) */
fun who(o: EffectiveOccupancyDTO): String = if (kindOf(o.usageType, o.isPending) == Kind.Regular) o.userName else o.department ?: o.userName

@Composable
private fun Flags(p: Placed) {
    if (!p.conflict && !p.suppressed && !p.o.isModified) return
    Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.xxs)) {
        if (p.conflict) Flag("중복", warning = true)
        if (p.suppressed) Flag("사유 있음")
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
