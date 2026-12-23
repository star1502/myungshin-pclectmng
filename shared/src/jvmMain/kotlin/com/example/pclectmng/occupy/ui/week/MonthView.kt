package com.example.pclectmng.occupy.ui.week

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*
import com.example.pclectmng.occupy.DTO.*
import com.example.pclectmng.occupy.api.*
import com.example.pclectmng.occupy.format.*
import com.example.pclectmng.occupy.model.*
import com.example.pclectmng.occupy.ui.*
import com.example.pclectmng.occupy.ui.common.*
import kotlinx.datetime.*

// ---------------------------------------------------------------------------
//  월 보기: 한 강의실의 한 달 대여 일정(정규수업은 빼고)
// ---------------------------------------------------------------------------

/** 한 달 그리기에 쓰는 자료. [items]는 대여 일정만(정규수업·사용 블록 제외). */
class MonthData(
    val first: LocalDate,
    val rows: List<List<LocalDate>>,
    val items: List<EffectiveOccupancyDTO>,
    /** 중복인 (일정, 날짜). 정규수업과 겹친 대여도 여기 든다. */
    val conflicts: Set<Pair<RoomOccupancyId, LocalDate>>,
    val semesters: List<SemesterDTO>,
    val holidays: Map<LocalDate, String> = emptyMap(),
) {
    /** 그 달 안의 대여 횟수(툴바 ‘대여 n회’) */
    val countInMonth: Int get() = items.count { it.date.year == first.year && it.date.month == first.month }
}

fun loadMonth(api: OccupyApi, room: ClassroomDTO, day: LocalDate): MonthData {
    val first = LocalDate(day.year, day.month, 1)
    val rows = gridDays(first, trimTrailingWeeks = true)
    val start = rows.first().first()
    val end = rows.last().last()
    return MonthData(
        first, rows,
        // 정규수업만 빼고 대여와 대여불가를 모두 그린다. 대여불가가 빠지면 막힌 날이 비어 있는 날로 보인다.
        api.effectiveOccupancies(room.id, start, end).filter { kindOf(it.usageType, it.isPending) != Kind.Regular },
        api.conflicts(room.id, start, end).flatMap { listOf(it.occupancyId1 to it.date, it.occupancyId2 to it.date) }.toSet(),
        api.semesters(), api.holidays().associate { it.date to it.name },
    )
}

/** 여러 날 이어지는 대여 하나: 같은 사용·같은 시간이 하루도 빠지지 않고 이어진 날짜들 */
private class Span(val items: List<EffectiveOccupancyDTO>) {
    val first get() = items.first()
    val from: LocalDate get() = items.first().date
    val to: LocalDate get() = items.last().date
    val dates get() = items.map { it.date }.toSet()
}

/** 한 주 줄 안에 그리는 여러 날 띠 조각 */
private class Segment(val span: Span, val startCol: Int, val len: Int, val lane: Int)

/** 대여를 여러 날 띠와 하루짜리로 나눈다. */
private fun splitSpans(items: List<EffectiveOccupancyDTO>): Pair<List<Span>, List<EffectiveOccupancyDTO>> {
    val spans = mutableListOf<Span>()
    val singles = items.filter { it.isModified }.toMutableList()
    items.filterNot { it.isModified }.groupBy { Triple(it.usageId, it.startTime, it.endTime) }.values.forEach { group ->
        val run = mutableListOf<EffectiveOccupancyDTO>()
        fun flush() {
            if (run.size >= 2) spans += Span(run.toList()) else singles += run
            run.clear()
        }
        group.sortedBy { it.date }.forEach { o ->
            if (run.isNotEmpty() && run.last().date.plus(1, DateTimeUnit.DAY) != o.date) flush()
            if (run.isEmpty() || run.last().date != o.date) run += o
        }
        flush()
    }
    return spans.sortedWith(compareBy({ it.from }, { -it.items.size })) to singles.sortedWith(compareBy({ it.date }, { it.startTime }))
}

private val Lane = 22.dp
private val NumberRow = 24.dp

/**
 * 월 보기 격자. 위에서부터:
 *  1. 요일 머리(일~토)
 *  2. 주 줄: 그 달에 걸친 주마다 한 줄. 남은 높이를 줄 수대로 똑같이 나눈다.
 */
@Composable
fun MonthGrid(appState: AppState, data: MonthData, modifier: Modifier = Modifier) {
    val c = LocalPalette.current
    val (spans, singles) = remember(data) { splitSpans(data.items) }
    val byDate = remember(singles) { singles.groupBy { it.date } }
    val notes = remember(data) { semesterNotes(data.semesters) }
    val ambientHolidays = LocalHolidays.current
    val holidays = if (data.holidays.isNotEmpty()) data.holidays else ambientHolidays

    /**
     * 한 주 줄(일~토). 그리는 순서대로:
     *  1. 날짜 칸 일곱 개([DayCell]): 위로 지나가는 띠의 줄만큼 비워 두고, 그 아래에 하루짜리 대여를 쌓는다.
     *  2. 여러 날 띠([SpanBar]): 날짜 칸 위에 겹쳐 그린다. 칸 높이에 들어가는 줄까지만 그리고, 넘친 띠는 날짜 칸의 ‘+n개 더’에 센다.
     */
    @Composable
    fun ColumnScope.weekRow(week: List<LocalDate>) {
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val cellWidth = maxWidth / 7
            // 칸 안에 들어가는 20dp 줄 수(날짜 숫자 줄 아래)
            val slots = ((maxHeight - 4.dp - NumberRow - 2.dp) / Lane).toInt().coerceAtLeast(0)
            val segments = remember(spans, week) { segmentsFor(spans, week) }
            val lanesShown = minOf(slots, (segments.maxOfOrNull { it.lane } ?: -1) + 1)
            // 1. 날짜 칸
            Row(Modifier.fillMaxSize()) {
                week.forEachIndexed { col, d ->
                    val covering = segments.filter { col in it.startCol until it.startCol + it.len }
                    // 이 칸 위로 그려지는 띠의 줄 수. 그만큼 비워 둔다.
                    val spanLines = (covering.filter { it.lane < lanesShown }.maxOfOrNull { it.lane } ?: -1) + 1
                    DayCell(
                        appState, d, col, data.first, notes[d], holidays[d], byDate[d].orEmpty(), covering.map { it.span },
                        spanLines, covering.count { it.lane >= lanesShown }, slots - spanLines, data.conflicts, Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            }
            // 2. 여러 날 띠
            segments.filter { it.lane < lanesShown }.forEach { seg ->
                SpanBar(
                    appState, seg.span, data.conflicts,
                    Modifier.offset(x = cellWidth * seg.startCol + 4.dp, y = 4.dp + NumberRow + 2.dp + Lane * seg.lane).width(cellWidth * seg.len - 8.dp).height(20.dp),
                )
            }
        }
    }

    Column(modifier.fillMaxSize().background(c.surface)) {
        // 1. 요일 머리
        WeekdayHeader(
            Modifier.fillMaxWidth().height(28.dp).drawBehind { drawLine(c.line, Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1f) },
            style = MSType.caption.copy(fontWeight = FontWeight.SemiBold), sundayDanger = true,
            cellModifier = { Modifier.weight(1f).padding(horizontal = MSSpace.md, vertical = MSSpace.sm) }, align = TextAlign.End,
        )
        // 2. 주 줄
        data.rows.forEach { week -> weekRow(week) }
    }
}

/** 한 주 줄(일~토)에 걸친 띠 조각에 줄(lane)을 매긴다. 먼저 시작하고 긴 띠가 위로. */
private fun segmentsFor(spans: List<Span>, week: List<LocalDate>): List<Segment> {
    val laneEnds = mutableListOf<Int>()
    return spans.mapNotNull { sp ->
        val cols = week.indices.filter { week[it] in sp.from..sp.to && week[it] in sp.dates }
        if (cols.isEmpty()) return@mapNotNull null
        val startCol = cols.first()
        val endCol = cols.last()
        var lane = laneEnds.indexOfFirst { it < startCol }
        if (lane == -1) {
            lane = laneEnds.size
            laneEnds += endCol
        } else laneEnds[lane] = endCol
        Segment(sp, startCol, endCol - startCol + 1, lane)
    }
}

/** 학기 경계 표시: 개강·정규학기 끝·계절학기 시작·계절학기 끝 */
private fun semesterNotes(semesters: List<SemesterDTO>): Map<LocalDate, String> = buildMap {
    semesters.forEach {
        put(it.regularStartDate, "개강")
        put(it.regularEndDate, "정규학기 끝")
        put(it.seasonalStartDate, "계절학기 시작")
        put(it.seasonalEndDate, "계절학기 끝")
    }
}

/**
 * 월 격자의 날짜 칸 하나. 위에서부터:
 *  1. 날짜 줄: 왼쪽에 공휴일·학기 경계 글자, 오른쪽에 날짜 숫자([DayNumber])
 *  2. 빈 줄 [spanLines]개: 이 칸 위로 지나가는 여러 날 띠([SpanBar])의 자리
 *  3. 하루짜리 대여([MonthEvent]): 남은 [freeLines]줄에 들어가는 만큼
 *  4. ‘+n개 더’([MoreButton]): 넘친 대여나 그리지 못한 띠([hiddenSpans]개)가 있을 때만
 * 주말·공휴일 칸은 바탕색을 달리한다.
 */
@Composable
private fun DayCell(
    appState: AppState, d: LocalDate, col: Int, first: LocalDate, note: String?, holiday: String?,
    events: List<EffectiveOccupancyDTO>, spansHere: List<Span>, spanLines: Int, hiddenSpans: Int, freeLines: Int,
    conflicts: Set<Pair<RoomOccupancyId, LocalDate>>, modifier: Modifier,
) {
    val c = LocalPalette.current
    val out = d.month != first.month
    val restDay = d.dayOfWeek == DayOfWeek.SATURDAY || d.dayOfWeek == DayOfWeek.SUNDAY || holiday != null
    val total = events.size + hiddenSpans
    // 다 들어가면 모두, 넘치면 앞의 몇 건 + ‘+n개 더’
    val shown = if (total <= freeLines) events.size else (freeLines - 1).coerceAtLeast(0).coerceAtMost(events.size)
    val more = total - shown
    val label = listOfNotNull(holiday?.let { "공휴일 · $it" }, note).joinToString(" · ").ifEmpty { null }
    Column(
        modifier.background(if (restDay) c.surfaceRowAlt else c.surface)
            .drawBehind {
                if (col > 0) drawLine(c.lineSubtle, Offset(0.5f, 0f), Offset(0.5f, size.height), 1f)
                drawLine(c.lineSubtle, Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1f)
            }.padding(start = MSSpace.xs, end = MSSpace.xs, top = MSSpace.xs, bottom = MSSpace.xxs),
        verticalArrangement = Arrangement.spacedBy(MSSpace.xxs),
    ) {
        // 1. 날짜 줄
        Box(Modifier.fillMaxWidth().height(NumberRow)) {
            if (label != null) Txt(label, MSType.micro, if (holiday != null && !out) c.danger else c.textSecondary, Modifier.align(Alignment.TopStart).padding(start = MSSpace.xs, top = MSSpace.xs, end = 48.dp), maxLines = 1)
            DayNumber(d, out, holiday != null, Modifier.align(Alignment.CenterEnd)) {
                // 날짜 숫자를 누르면 그 주의 주간 시간표로
                if (appState.moveTo(d)) appState.timetableMode = TimetableMode.WEEK
            }
        }
        // 2. 띠 자리
        repeat(spanLines) { Spacer(Modifier.height(MSSpace.xxl)) }
        // 3. 하루짜리 대여
        events.take(shown).forEach { o -> MonthEvent(appState, o, (o.occupancyId to o.date) in conflicts) }
        // 4. ‘+n개 더’
        if (more > 0) MoreButton(appState, d, holiday, more, events, spansHere, conflicts)
    }
}

@Composable
private fun DayNumber(d: LocalDate, out: Boolean, isHoliday: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = LocalPalette.current
    val isToday = d == today()
    val style = MSType.title3.copy(lineHeight = 20.sp, fontWeight = if (out && !isToday) FontWeight.Medium else FontWeight.SemiBold).tnum()
    // 선택된 학기 밖의 날은 흐리게 표시되고 눌리지 않는다.
    val limit = LocalDayLimit.current
    val enabled = limit == null || d in limit
    val color = dayTextColor(d, inMonth = !out && enabled, isHoliday = isHoliday)
    // 오늘은 숫자에만 빨간 동그라미(Apple 캘린더처럼). ‘일’과 ‘12월’은 동그라미 밖에 둔다.
    if (!enabled) WithTooltip(OutOfTermTip) { DayNumberRow(d, out, isToday, style, color, modifier, enabled, onClick) }
    else DayNumberRow(d, out, isToday, style, color, modifier, enabled, onClick)
}

@Composable
private fun DayNumberRow(d: LocalDate, out: Boolean, isToday: Boolean, style: androidx.compose.ui.text.TextStyle, color: Color, modifier: Modifier, enabled: Boolean, onClick: () -> Unit) {
    val c = LocalPalette.current
    Row(modifier.height(24.dp).interactive(onClick, MSShape.xl, enabled = enabled).padding(horizontal = MSSpace.xs), verticalAlignment = Alignment.CenterVertically) {
        if (d.day == 1) Txt("${d.month.number}월 ", style, color, maxLines = 1)
        if (isToday) Box(Modifier.widthIn(min = 24.dp).height(24.dp).background(c.gridNow, CircleShape).padding(horizontal = 3.dp), contentAlignment = Alignment.Center) {
            Txt("${d.day}", style.copy(fontWeight = FontWeight.Bold), c.textOnAccent, maxLines = 1)
        } else Txt("${d.day}", style, color, maxLines = 1)
        Txt("일", style, color, Modifier.padding(start = if (isToday) MSSpace.xxs else 0.dp), maxLines = 1)
    }
}

private fun monthItemStyle(kind: Kind, color: Color) =
    MSType.caption.copy(fontWeight = FontWeight.SemiBold, fontStyle = if (kind == Kind.Reserved) FontStyle.Italic else FontStyle.Normal, color = color)

/** 하루짜리 대여 띠(cr-month__ev): 유형 표기 · 이름 + 시작 시간. 중복이면 시간 앞에 경고 표. */
@Composable
private fun MonthEvent(appState: AppState, o: EffectiveOccupancyDTO, conflict: Boolean, withRange: Boolean = false, onOpen: () -> Unit = {}) {
    val tile = resolveTileStyle(o, appState.peekWhat, static = LocalStaticSheet.current)
    val kind = tile.kind
    val fg = tile.textColor
    val time = if (withRange || appState.monthEndTime) timeRange(o.startTime, o.endTime) else o.startTime.hm()
    WithTooltip("${kind.prefix}${o.usageName} ${timeRange(o.startTime, o.endTime)}") {
        Row(
            Modifier.fillMaxWidth().height(20.dp)
                .kindTile(tile.colors, tile.mark, {
                    appState.peekWhat = PeekTarget(o.usageId, o.occupancyId, o.date)
                    onOpen()
                })
                .padding(start = tilePaddingStart(), end = MSSpace.xs),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.sm),
        ) {
            Text((if (o.isModified) "(일시적으로 변경됨) " else "") + kind.prefix + o.usageName, Modifier.weight(1f), style = monthItemStyle(kind, fg), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (conflict) WarnMark()
            Txt(time, MSType.micro.copy(fontWeight = FontWeight.Normal).tnum(), fg, Modifier.padding(end = MSSpace.xxs), maxLines = 1)
        }
    }
}

/** 여러 날 이어지는 대여 띠(cr-month__span). 주가 바뀌면 다음 줄에서 이어 그린다. */
@Composable
private fun SpanBar(appState: AppState, span: Span, conflicts: Set<Pair<RoomOccupancyId, LocalDate>>, modifier: Modifier) {
    val o = span.first
    val mark = if (LocalStaticSheet.current) TileMark.None else appState.peekWhat.markOf(o.usageId) { id, day -> span.items.any { it.occupancyId == id && it.date == day } }
    val tile = resolveTileStyle(o.usageType, o.isPending, mark)
    val detail = "${shortSpan(span.from, span.to)} 매일 ${timeRange(o.startTime, o.endTime)}"
    WithTooltip("${tile.kind.prefix}${o.usageName} $detail", modifier = modifier) {
        Row(
            Modifier.fillMaxSize().kindTile(tile.colors, mark, { appState.peekWhat = PeekTarget(o.usageId, o.occupancyId, o.date) })
                .padding(start = tilePaddingStart(), end = MSSpace.sm),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.sm),
        ) {
            Text(
                buildAnnotatedString {
                    append(tile.kind.prefix + o.usageName)
                    withStyle(SpanStyle(fontWeight = FontWeight.Normal, fontFeatureSettings = "tnum")) { append(" · $detail") }
                },
                Modifier.weight(1f, fill = false), style = monthItemStyle(tile.kind, tile.textColor), maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (span.items.any { (it.occupancyId to it.date) in conflicts }) WarnMark()
        }
    }
}

/** 중복 경고 표: 주황 바탕 16dp 상자 + 경고 아이콘(주간 블록의 ‘중복’ 깃발과 같은 색) */
@Composable
private fun WarnMark() = LocalPalette.current.let { c ->
    Box(Modifier.size(16.dp).background(c.warning, MSShape.xs).border(MSStroke.thin, c.warningStrong, MSShape.xs), contentAlignment = Alignment.Center) {
        Ic(Lucide.triangleAlert, c.onWarning, size = 12.dp)
    }
}

/** ‘+n개 더’: 누르면 그날의 대여 목록이 팝오버로 열린다. */
@Composable
private fun MoreButton(
    appState: AppState, d: LocalDate, holiday: String?, more: Int,
    events: List<EffectiveOccupancyDTO>, spans: List<Span>, conflicts: Set<Pair<RoomOccupancyId, LocalDate>>,
) {
    val c = LocalPalette.current
    var open by remember { mutableStateOf(false) }
    Box {
        Box(Modifier.height(18.dp).interactive({ open = true }, MSShape.sm).padding(horizontal = MSSpace.sm), contentAlignment = Alignment.CenterStart) {
            Txt("+${more}개 더", MSType.caption.copy(fontWeight = FontWeight.SemiBold), c.textSecondary, maxLines = 1)
        }
        if (open) Popup(alignment = Alignment.TopStart, offset = IntOffset(0, with(LocalDensity.current) { 22.dp.roundToPx() }), onDismissRequest = { open = false }, properties = PopupProperties(focusable = true)) {
            Column(
                Modifier.width(280.dp).heightIn(max = 360.dp).shadow(8.dp, MSShape.lg).background(c.surface, MSShape.lg)
                    .border(MSStroke.thin, c.line, MSShape.lg).fadingVerticalScroll().padding(MSSpace.lg),
                verticalArrangement = Arrangement.spacedBy(MSSpace.xs),
            ) {
                Txt(d.label(), MSType.title3, modifier = Modifier.padding(bottom = if (holiday == null) MSSpace.xs else 0.dp))
                if (holiday != null) Txt("공휴일 · $holiday", MSType.caption, c.danger, Modifier.padding(bottom = MSSpace.xs))
                val all = (spans.mapNotNull { sp -> sp.items.firstOrNull { it.date == d } } + events).sortedBy { it.startTime }
                all.forEach { o -> MonthEvent(appState, o, (o.occupancyId to o.date) in conflicts, withRange = true) { open = false } }
            }
        }
    }
}

/** 내보내기처럼 그림으로만 쓰는 화면이면 true. 고른 일정의 강조를 그리지 않는다. */
val LocalStaticSheet = compositionLocalOf { false }

/** 월 보기 툴바의 범례: 대여 세 유형 + ‘정규수업 숨김’ 배지(정규수업이 숨겨졌다는 걸 늘 보여 준다) */
@Composable
fun MonthLegend() {
    val c = LocalPalette.current
    Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.sm), verticalAlignment = Alignment.CenterVertically) {
        Legend(kinds = listOf(Kind.Exam, Kind.NonRegular, Kind.Reserved, Kind.Block))
        WithTooltip("월 보기에는 정규수업을 뺀 사용만 표시됩니다") {
            Row(Modifier.height(20.dp).background(c.surface, MSShape.sm).border(MSStroke.thin, c.lineStrong, MSShape.sm).padding(horizontal = MSSpace.sm), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.xs)) {
                Ic(Lucide.eyeOff, c.textSecondary, size = 12.dp)
                Txt("정규수업 숨김", MSType.caption.copy(fontWeight = FontWeight.SemiBold), c.textSecondary, maxLines = 1)
            }
        }
    }
}
