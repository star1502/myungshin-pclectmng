package com.example.pclectmng.occupy.ui.week

import com.example.pclectmng.occupy.ui.common.fadingVerticalScroll
import com.example.pclectmng.occupy.ui.common.of

import com.example.pclectmng.occupy.format.label

import com.example.pclectmng.occupy.ui.common.kindTile
import com.example.pclectmng.occupy.ui.common.TileMark
import com.example.pclectmng.occupy.ui.markOf

import com.example.pclectmng.occupy.model.isRental

import com.example.pclectmng.occupy.ui.common.interactive

import com.example.pclectmng.occupy.format.hm

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.TooltipArea
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.material3.Text
import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.EffectiveOccupancyDTO
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.api.OccupyApi
import com.example.pclectmng.occupy.model.RoomOccupancyId
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.PeekTarget
import com.example.pclectmng.occupy.ui.common.MSType
import com.example.pclectmng.occupy.ui.common.Ic
import com.example.pclectmng.occupy.model.Kind
import com.example.pclectmng.occupy.ui.common.LocalHolidays
import com.example.pclectmng.occupy.ui.common.LocalPalette
import com.example.pclectmng.occupy.ui.common.Lucide
import com.example.pclectmng.occupy.ui.common.Tooltip
import com.example.pclectmng.occupy.ui.common.Txt
import com.example.pclectmng.occupy.model.kindOf
import com.example.pclectmng.occupy.ui.common.shortSpan
import com.example.pclectmng.occupy.ui.common.tilePaddingStart
import com.example.pclectmng.occupy.ui.common.tileText
import com.example.pclectmng.occupy.ui.common.timeRange
import com.example.pclectmng.occupy.ui.common.tnum
import com.example.pclectmng.occupy.format.today
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.number
import kotlinx.datetime.plus
import com.example.pclectmng.occupy.ui.common.MSStroke
import com.example.pclectmng.occupy.ui.common.MSSpace
import com.example.pclectmng.occupy.ui.common.MSShape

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
    val last = first.plus(1, DateTimeUnit.MONTH).minus(1, DateTimeUnit.DAY)
    val start = first.minus(first.dayOfWeek.isoDayNumber % 7, DateTimeUnit.DAY)
    val end = last.plus(6 - last.dayOfWeek.isoDayNumber % 7, DateTimeUnit.DAY)
    val rows = (0..start.daysUntil(end) / 7).map { w -> (0 until 7).map { start.plus(w * 7 + it, DateTimeUnit.DAY) } }
    val items = api.effectiveOccupancies(room.id, start, end).filter { kindOf(it.usageType, it.isPending).isRental }
    val conflicts = api.conflicts(room.id, start, end).flatMap { listOf(it.occupancyId1 to it.date, it.occupancyId2 to it.date) }.toSet()
    val holidays = api.holidays().associate { it.date to it.name }
    return MonthData(first, rows, items, conflicts, api.semesters(), holidays)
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
    val singles = mutableListOf<EffectiveOccupancyDTO>()
    singles += items.filter { it.isModified }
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

@Composable
fun MonthGrid(appState: AppState, data: MonthData, modifier: Modifier = Modifier) {
    val c = LocalPalette.current
    val (spans, singles) = remember(data) { splitSpans(data.items) }
    val byDate = remember(singles) { singles.groupBy { it.date } }
    val notes = remember(data) { semesterNotes(data.semesters) }
    val ambientHolidays = LocalHolidays.current
    val holidays = if (data.holidays.isNotEmpty()) data.holidays else ambientHolidays
    Column(modifier.fillMaxSize().background(c.surface)) {
        Row(Modifier.fillMaxWidth().height(28.dp).drawBehind { drawLine(c.line, Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1f) }) {
            listOf("일", "월", "화", "수", "목", "금", "토").forEachIndexed { i, w ->
                Txt(
                    w,
                    MSType.caption.copy(fontWeight = FontWeight.SemiBold),
                    if (i == 0) c.danger else c.textSecondary,
                    Modifier.weight(1f).padding(horizontal = MSSpace.md, vertical = MSSpace.sm),
                    align = TextAlign.End,
                )
            }
        }
        data.rows.forEach { week ->
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                val cellW = maxWidth / 7
                // 칸 안에 들어가는 20dp 줄 수(날짜 숫자 줄 아래)
                val slots = ((maxHeight - 4.dp - NumberRow - 2.dp) / Lane).toInt().coerceAtLeast(0)
                val segments = remember(spans, week) { segmentsFor(spans, week) }
                val lanesShown = minOf(slots, (segments.maxOfOrNull { it.lane } ?: -1) + 1)
                Row(Modifier.fillMaxSize()) {
                    week.forEachIndexed { col, d ->
                        val covering = segments.filter { col in it.startCol until it.startCol + it.len }
                        val reserve = (covering.filter { it.lane < lanesShown }.maxOfOrNull { it.lane } ?: -1) + 1
                        val hiddenSpans = covering.count { it.lane >= lanesShown }
                        DayCell(
                            appState, d, col, data.first, notes[d], holidays[d], byDate[d].orEmpty(), covering.map { it.span },
                            reserve, hiddenSpans, slots - reserve, data.conflicts,
                            Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }
                segments.filter { it.lane < lanesShown }.forEach { seg ->
                    SpanBar(
                        appState, seg.span, data.conflicts,
                        Modifier.offset(x = cellW * seg.startCol + 4.dp, y = 4.dp + NumberRow + 2.dp + Lane * seg.lane)
                            .width(cellW * seg.len - 8.dp).height(20.dp),
                    )
                }
            }
        }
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

@Composable
private fun DayCell(
    appState: AppState,
    d: LocalDate,
    col: Int,
    first: LocalDate,
    note: String?,
    holiday: String?,
    events: List<EffectiveOccupancyDTO>,
    spansHere: List<Span>,
    reserve: Int,
    hiddenSpans: Int,
    room: Int,
    conflicts: Set<Pair<RoomOccupancyId, LocalDate>>,
    modifier: Modifier,
) {
    val c = LocalPalette.current
    val out = d.month != first.month
    val restDay = d.dayOfWeek == DayOfWeek.SATURDAY || d.dayOfWeek == DayOfWeek.SUNDAY || holiday != null
    val total = events.size + hiddenSpans
    // 다 들어가면 모두, 넘치면 앞의 몇 건 + ‘+n개 더’
    val shown = if (total <= room) events.size else (room - 1).coerceAtLeast(0).coerceAtMost(events.size)
    val more = total - shown
    val label = listOfNotNull(holiday?.let { "공휴일 · $it" }, note).joinToString(" · ").ifEmpty { null }
    Column(
        modifier.background(if (restDay) c.surfaceRowAlt else c.surface)
            .drawBehind {
                if (col > 0) drawLine(c.lineSubtle, Offset(0.5f, 0f), Offset(0.5f, size.height), 1f)
                drawLine(c.lineSubtle, Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1f)
            }
            .padding(start = MSSpace.xs, end = MSSpace.xs, top = MSSpace.xs, bottom = MSSpace.xxs),
        verticalArrangement = Arrangement.spacedBy(MSSpace.xxs),
    ) {
        Box(Modifier.fillMaxWidth().height(NumberRow)) {
            if (label != null) {
                Txt(
                    label,
                    MSType.micro,
                    if (holiday != null && !out) c.danger else c.textSecondary,
                    Modifier.align(Alignment.TopStart).padding(start = MSSpace.xs, top = MSSpace.xs, end = 48.dp),
                    maxLines = 1,
                )
            }
            DayNumber(d, out, isHoliday = holiday != null, Modifier.align(Alignment.CenterEnd)) {
                // 날짜 숫자를 누르면 그 주의 주간 시간표로
                appState.day = d
                appState.monthView = false
            }
        }
        repeat(reserve) { Spacer(Modifier.height(MSSpace.xxl)) }
        events.take(shown).forEach { o -> MonthEvent(appState, o, (o.occupancyId to o.date) in conflicts) }
        if (more > 0) MoreButton(appState, d, holiday, more, events, spansHere, conflicts)
    }
}

@Composable
private fun DayNumber(d: LocalDate, out: Boolean, isHoliday: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = LocalPalette.current
    val isToday = d == today()
    val style = MSType.title3.copy(lineHeight = 20.sp, fontWeight = if (out && !isToday) FontWeight.Medium else FontWeight.SemiBold).tnum()
    val color = when {
        out -> c.textDisabled
        isHoliday || d.dayOfWeek == DayOfWeek.SUNDAY -> c.danger
        else -> c.text
    }
    // 오늘은 숫자에만 빨간 동그라미(Apple 캘린더처럼). ‘일’과 ‘12월’은 동그라미 밖에 둔다.
    Row(
        modifier.height(24.dp).interactive(onClick, MSShape.xl).padding(horizontal = MSSpace.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (d.day == 1) Txt("${d.month.number}월 ", style, color, maxLines = 1)
        if (isToday) {
            Box(
                Modifier.widthIn(min = 24.dp).height(24.dp).background(c.gridNow, CircleShape).padding(horizontal = 3.dp),
                contentAlignment = Alignment.Center,
            ) { Txt("${d.day}", style.copy(fontWeight = FontWeight.Bold), c.textOnAccent, maxLines = 1) }
        } else {
            Txt("${d.day}", style, color, maxLines = 1)
        }
        Txt("일", style, color, Modifier.padding(start = if (isToday) MSSpace.xxs else 0.dp), maxLines = 1)
    }
}

/** 하루짜리 대여 띠(cr-month__ev): 유형 표기 · 이름 + 시작 시간. 중복이면 시간 앞에 경고 표. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MonthEvent(appState: AppState, o: EffectiveOccupancyDTO, conflict: Boolean, withRange: Boolean = false, onOpen: () -> Unit = {}) {
    val c = LocalPalette.current
    val kind = kindOf(o.usageType, o.isPending)
    val k = c.of(kind)
    val mark = if (LocalStaticSheet.current) TileMark.None else appState.peekWhat.markOf(o)
    val fg = tileText(k, mark)
    val time = if (withRange || appState.monthEndTime) timeRange(o.startTime, o.endTime) else o.startTime.hm()
    TooltipArea(tooltip = { Tooltip("${kind.prefix}${o.usageName} ${timeRange(o.startTime, o.endTime)}") }, delayMillis = 500) {
        Row(
            Modifier.fillMaxWidth().height(20.dp)
                .kindTile(k, mark, { appState.peekWhat = PeekTarget(o.usageId, o.occupancyId, o.date); onOpen() })
                .padding(start = tilePaddingStart(), end = MSSpace.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MSSpace.sm),
        ) {
            Text(
                (if (o.isModified) "(일시적으로 변경됨) " else "") + kind.prefix + o.usageName,
                Modifier.weight(1f),
                style = MSType.caption.copy(fontWeight = FontWeight.SemiBold, fontStyle = if (kind == Kind.Reserved) FontStyle.Italic else FontStyle.Normal, color = fg),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (conflict) WarnMark()
            Txt(time, MSType.micro.copy(fontWeight = FontWeight.Normal).tnum(), fg, Modifier.padding(end = MSSpace.xxs), maxLines = 1)
        }
    }
}

/** 여러 날 이어지는 대여 띠(cr-month__span). 주가 바뀌면 다음 줄에서 이어 그린다. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SpanBar(appState: AppState, span: Span, conflicts: Set<Pair<RoomOccupancyId, LocalDate>>, modifier: Modifier) {
    val c = LocalPalette.current
    val o = span.first
    val kind = kindOf(o.usageType, o.isPending)
    val k = c.of(kind)
    val mark = if (LocalStaticSheet.current) TileMark.None
    else appState.peekWhat.markOf(o.usageId) { id, day -> span.items.any { it.occupancyId == id && it.date == day } }
    val fg = tileText(k, mark)
    val conflict = span.items.any { (it.occupancyId to it.date) in conflicts }
    val detail = "${shortSpan(span.from, span.to)} 매일 ${timeRange(o.startTime, o.endTime)}"
    TooltipArea(tooltip = { Tooltip("${kind.prefix}${o.usageName} $detail") }, delayMillis = 500, modifier = modifier) {
        Row(
            Modifier.fillMaxSize().kindTile(k, mark, { appState.peekWhat = PeekTarget(o.usageId, o.occupancyId, o.date) })
                .padding(start = tilePaddingStart(), end = MSSpace.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MSSpace.sm),
        ) {
            Text(
                buildAnnotatedString {
                    append(kind.prefix + o.usageName)
                    withStyle(SpanStyle(fontWeight = FontWeight.Normal, fontFeatureSettings = "tnum")) { append(" · $detail") }
                },
                Modifier.weight(1f, fill = false),
                style = MSType.caption.copy(fontWeight = FontWeight.SemiBold, fontStyle = if (kind == Kind.Reserved) FontStyle.Italic else FontStyle.Normal, color = fg),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (conflict) WarnMark()
        }
    }
}

/** 중복 경고 표: 주황 바탕 16dp 상자 + 경고 아이콘(주간 블록의 ‘중복’ 깃발과 같은 색) */
@Composable
private fun WarnMark() {
    val c = LocalPalette.current
    Box(
        Modifier.size(16.dp).background(c.warning, MSShape.xs).border(MSStroke.thin, c.warningStrong, MSShape.xs),
        contentAlignment = Alignment.Center,
    ) { Ic(Lucide.triangleAlert, c.onWarning, size = 12.dp) }
}

/** ‘+n개 더’: 누르면 그날의 대여 목록이 팝오버로 열린다. */
@Composable
private fun MoreButton(
    appState: AppState,
    d: LocalDate,
    holiday: String?,
    more: Int,
    events: List<EffectiveOccupancyDTO>,
    spans: List<Span>,
    conflicts: Set<Pair<RoomOccupancyId, LocalDate>>,
) {
    val c = LocalPalette.current
    var open by remember { mutableStateOf(false) }
    Box {
        Box(
            Modifier.height(18.dp).interactive({ open = true }, MSShape.sm).padding(horizontal = MSSpace.sm),
            contentAlignment = Alignment.CenterStart,
        ) { Txt("+${more}개 더", MSType.caption.copy(fontWeight = FontWeight.SemiBold), c.textSecondary, maxLines = 1) }
        if (open) {
            val y = with(LocalDensity.current) { 22.dp.roundToPx() }
            Popup(alignment = Alignment.TopStart, offset = IntOffset(0, y), onDismissRequest = { open = false }, properties = PopupProperties(focusable = true)) {
                Column(
                    Modifier.width(280.dp).heightIn(max = 360.dp).shadow(8.dp, MSShape.lg)
                        .background(c.surface, MSShape.lg).border(MSStroke.thin, c.line, MSShape.lg)
                        .fadingVerticalScroll().padding(MSSpace.lg),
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
}

/** 내보내기처럼 그림으로만 쓰는 화면이면 true. 고른 일정의 강조를 그리지 않는다. */
val LocalStaticSheet = androidx.compose.runtime.compositionLocalOf { false }

/** 월 보기 툴바의 범례: 대여 세 유형 + ‘정규수업 숨김’ 배지(정규수업이 숨겨졌다는 걸 늘 보여 준다) */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MonthLegend() {
    val c = LocalPalette.current
    Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.sm), verticalAlignment = Alignment.CenterVertically) {
        Legend(kinds = listOf(Kind.Exam, Kind.NonRegular, Kind.Reserved))
        TooltipArea(tooltip = { Tooltip("월 보기에서는 정규수업을 빼고 대여 일정만 보여요") }, delayMillis = 500) {
            Row(
                Modifier.height(20.dp).background(c.surface, MSShape.sm).border(MSStroke.thin, c.lineStrong, MSShape.sm).padding(horizontal = MSSpace.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MSSpace.xs),
            ) {
                Ic(Lucide.eyeOff, c.textSecondary, size = 12.dp)
                Txt("정규수업 숨김", MSType.caption.copy(fontWeight = FontWeight.SemiBold), c.textSecondary, maxLines = 1)
            }
        }
    }
}
