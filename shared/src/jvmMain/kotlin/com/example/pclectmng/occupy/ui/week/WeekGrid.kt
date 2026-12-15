package com.example.pclectmng.occupy.ui.week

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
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
import com.example.pclectmng.occupy.db.entity.RoomOccupancyId
import com.example.pclectmng.occupy.ui.PeekTarget
import com.example.pclectmng.occupy.ui.common.BtnSize
import com.example.pclectmng.occupy.ui.common.CrButton
import com.example.pclectmng.occupy.ui.common.CrDivider
import com.example.pclectmng.occupy.ui.common.CrType
import com.example.pclectmng.occupy.ui.common.GridHour
import com.example.pclectmng.occupy.ui.common.Kind
import com.example.pclectmng.occupy.ui.common.LocalPalette
import com.example.pclectmng.occupy.ui.common.Lucide
import com.example.pclectmng.occupy.ui.common.Txt
import com.example.pclectmng.occupy.ui.common.dayName
import com.example.pclectmng.occupy.ui.common.interactive
import com.example.pclectmng.occupy.ui.common.kindOf
import com.example.pclectmng.occupy.ui.common.nowTime
import com.example.pclectmng.occupy.ui.common.of
import com.example.pclectmng.occupy.ui.common.timeRange
import com.example.pclectmng.occupy.ui.common.tnum
import com.example.pclectmng.occupy.ui.common.today
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

@Composable
fun WeekNav(onPrev: () -> Unit, onToday: () -> Unit, onNext: () -> Unit, prevLabel: String = "이전", nextLabel: String = "다음") {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        CrButton(null, onPrev, size = BtnSize.Sm, icon = Lucide.chevronLeft, tooltip = prevLabel)
        CrButton("오늘", onToday, size = BtnSize.Sm)
        CrButton(null, onNext, size = BtnSize.Sm, icon = Lucide.chevronRight, tooltip = nextLabel)
    }
}

/** 사용 유형 범례. 누르면 그 유형을 숨기거나 다시 보여 준다. */
@Composable
fun Legend(hidden: Set<Kind> = emptySet(), onToggle: ((Kind) -> Unit)? = null) {
    val p = LocalPalette.current
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(Kind.Regular to "정규수업", Kind.Exam to "시험 대여", Kind.NonRegular to "대여 (정규 외 · 외부)", Kind.Reserved to "대여 예약", Kind.Block to "사용 블락").forEach { (kind, label) ->
            val k = p.of(kind)
            val off = kind in hidden
            Box(
                Modifier.height(20.dp).alpha(if (off) 0.4f else 1f)
                    .interactive(onToggle?.let { { it(kind) } }, RoundedCornerShape(4.dp), k.bg, k.bg, k.bg)
                    .border(1.dp, k.line, RoundedCornerShape(4.dp)).padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Txt(label, CrType.caption.copy(fontWeight = FontWeight.SemiBold), k.fg, maxLines = 1, decoration = if (off) androidx.compose.ui.text.style.TextDecoration.LineThrough else null)
            }
        }
    }
}

// ---------------------------------------------------------------------------
//  주간 격자 — 열마다 시작·끝 시간을 y 로 바꿔 배치하고, 겹치는 블록은 칸을 나눈다
// ---------------------------------------------------------------------------

/** 하루 열 안에서 자리 잡은 블록 */
class Placed(val o: EffectiveOccupancyDTO, val lane: Int, val lanes: Int, val conflict: Boolean, val ignored: Boolean)

fun layoutDay(items: List<EffectiveOccupancyDTO>, ignored: Set<Pair<RoomOccupancyId, RoomOccupancyId>>): List<Placed> {
    val sorted = items.sortedWith(compareBy({ it.startTime }, { it.endTime }))
    val conflict = mutableSetOf<RoomOccupancyId>()
    val ignoredIds = mutableSetOf<RoomOccupancyId>()
    for (i in sorted.indices) for (j in i + 1 until sorted.size) {
        val a = sorted[i]
        val b = sorted[j]
        if (a.occupancyId == b.occupancyId || !(b.startTime < a.endTime && a.startTime < b.endTime)) continue
        val pair = minOf(a.occupancyId, b.occupancyId) to maxOf(a.occupancyId, b.occupancyId)
        val target = if (pair in ignored) ignoredIds else conflict
        target += a.occupancyId
        target += b.occupancyId
    }
    val result = mutableListOf<Placed>()
    val cluster = mutableListOf<Pair<EffectiveOccupancyDTO, Int>>()
    val laneEnds = mutableListOf<LocalTime>()
    var clusterEnd: LocalTime? = null
    fun flush() {
        cluster.forEach { (o, lane) -> result += Placed(o, lane, laneEnds.size, o.occupancyId in conflict, o.occupancyId in ignoredIds && o.occupancyId !in conflict) }
        cluster.clear()
        laneEnds.clear()
    }
    for (o in sorted) {
        if (clusterEnd != null && o.startTime >= clusterEnd) flush()
        var lane = laneEnds.indexOfFirst { it <= o.startTime }
        if (lane == -1) {
            lane = laneEnds.size
            laneEnds += o.endTime
        } else laneEnds[lane] = o.endTime
        cluster += o to lane
        clusterEnd = if (cluster.size == 1 || o.endTime > clusterEnd!!) o.endTime else clusterEnd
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

@Composable
fun WeekGrid(
    days: List<LocalDate>,
    occurrences: List<EffectiveOccupancyDTO>,
    ignored: Set<Pair<RoomOccupancyId, RoomOccupancyId>>,
    selected: PeekTarget?,
    onSelect: ((EffectiveOccupancyDTO) -> Unit)?,
    modifier: Modifier = Modifier,
    hourHeight: Dp = GridHour,
    print: Boolean = false,
) {
    val c = LocalPalette.current
    val hours = hourRange(occurrences)
    val byDay = occurrences.groupBy { it.date }
    val todayDate = today()
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().background(c.surface)) {
            Spacer(Modifier.width(Gutter))
            days.forEach { d ->
                Row(
                    Modifier.weight(1f).drawBehind { drawLine(c.lineSubtle, Offset(0f, 0f), Offset(0f, size.height), 1f) }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val isToday = d == todayDate && !print
                    Box(
                        Modifier.background(if (isToday) c.accent else Color.Transparent, RoundedCornerShape(4.dp))
                            .padding(horizontal = if (isToday) 6.dp else 0.dp),
                    ) {
                        Txt("${d.day}", (if (print) CrType.printBlock.copy(fontSize = 12.sp) else CrType.title3).tnum(), if (isToday) c.textOnAccent else c.text)
                    }
                    Txt(if (print) "(${dayName(d.dayOfWeek)})" else dayName(d.dayOfWeek), if (print) CrType.printMeta else CrType.caption, c.textSecondary)
                }
            }
        }
        CrDivider(color = c.line)
        val body = @Composable {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 12.dp).height(hourHeight * (hours.last - hours.first))) {
                Box(Modifier.width(Gutter).fillMaxHeight()) {
                    for (h in hours.first until hours.last) {
                        Txt(
                            "%02d:00".format(h),
                            (if (print) CrType.printMeta else CrType.caption).tnum(),
                            c.textSecondary,
                            Modifier.align(Alignment.TopEnd).offset(x = (-8).dp, y = hourHeight * (h - hours.first) - 8.dp),
                        )
                    }
                }
                days.forEach { d ->
                    DayColumn(d, layoutDay(byDay[d].orEmpty(), ignored), hours.first, hourHeight, selected, onSelect, print, d == todayDate && !print, Modifier.weight(1f))
                }
            }
        }
        if (print) body() else Box(Modifier.weight(1f).verticalScroll(rememberScrollState())) { body() }
    }
}

@Composable
private fun DayColumn(
    date: LocalDate,
    placed: List<Placed>,
    fromHour: Int,
    hourHeight: Dp,
    selected: PeekTarget?,
    onSelect: ((EffectiveOccupancyDTO) -> Unit)?,
    print: Boolean,
    isToday: Boolean,
    modifier: Modifier,
) {
    val c = LocalPalette.current
    BoxWithConstraints(
        modifier.fillMaxHeight().drawBehind {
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
            val top = hourHeight * ((p.o.startTime.toSecondOfDay() / 3600f) - fromHour)
            val height = hourHeight * ((p.o.endTime.toSecondOfDay() - p.o.startTime.toSecondOfDay()) / 3600f)
            val laneWidth = colWidth / p.lanes
            Block(
                p,
                selected = selected?.occupancyId == p.o.occupancyId && selected.date == date,
                print = print,
                onClick = onSelect?.let { { it(p.o) } },
                modifier = Modifier.offset(x = 3.dp + laneWidth * p.lane, y = top).size(laneWidth - 3.dp, height - 1.dp),
            )
        }
        if (isToday) {
            val now = nowTime()
            val y = hourHeight * ((now.toSecondOfDay() / 3600f) - fromHour)
            if (y >= 0.dp && y <= maxHeight) {
                Box(Modifier.offset(y = y - 1.dp).fillMaxWidth().height(2.dp).background(c.gridNow))
                Box(Modifier.offset(x = (-4).dp, y = y - 4.dp).size(8.dp).background(c.gridNow, CircleShape))
            }
        }
    }
}

@Composable
private fun Block(p: Placed, selected: Boolean, print: Boolean, onClick: (() -> Unit)?, modifier: Modifier) {
    val c = LocalPalette.current
    val o = p.o
    val kind = kindOf(o.usageType, o.isPending)
    val k = c.of(kind)
    val shape = RoundedCornerShape(4.dp)
    val compact = o.startTime.toSecondOfDay() + 30 * 60 >= o.endTime.toSecondOfDay()
    Box(
        modifier.drawWithContent {
            drawContent()
            fun ring(inflate: Dp, color: Color) {
                val d = inflate.toPx()
                drawRoundRect(color, Offset(-d, -d), Size(size.width + 2 * d, size.height + 2 * d), CornerRadius(4.dp.toPx() + d), style = Stroke(2.dp.toPx()))
            }
            if (p.conflict) ring(2.dp, c.conflictLine)
            if (selected) {
                ring(if (p.conflict) 4.dp else 1.dp, c.surface)
                ring(if (p.conflict) 6.dp else 3.dp, c.accent)
            }
        }.interactive(onClick, shape, k.bg, k.bg, k.bg).border(1.dp, k.line, shape).padding(horizontal = 6.dp, vertical = if (compact) 0.dp else 3.dp),
    ) {
        val titleStyle = (if (print) CrType.printBlock else CrType.blockTitle).copy(
            color = k.fg,
            fontWeight = if (kind == Kind.Regular) FontWeight.Bold else FontWeight.SemiBold,
        )
        val metaStyle = (if (print) CrType.printMeta else CrType.blockMeta).tnum().copy(color = k.fg)
        val title = buildAnnotatedString {
            if (print && p.conflict) append("[중복] ")
            if (print && p.ignored) append("[무시] ")
            withStyle(SpanStyle(fontSize = if (print) 10.sp else 11.sp, fontWeight = FontWeight.Bold)) { append(kind.prefix) }
            append(o.usageName)
        }
        val meta = "${timeRange(o.startTime, o.endTime)} · ${who(o)}"
        if (compact) {
            Row(Modifier.fillMaxHeight(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
    if (!p.conflict && !p.ignored && !p.o.isModified) return
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        if (p.conflict) Flag("중복", warning = true)
        if (p.ignored) Flag("무시")
        if (p.o.isModified) Flag("변경")
    }
}

@Composable
private fun Flag(text: String, warning: Boolean = false) {
    val c = LocalPalette.current
    Box(
        Modifier.height(16.dp).background(if (warning) c.warning else c.surface, RoundedCornerShape(3.dp))
            .border(1.dp, if (warning) c.warningStrong else c.lineStrong, RoundedCornerShape(3.dp)).padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) { Txt(text, CrType.caption.copy(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold), if (warning) c.onWarning else c.text) }
}
