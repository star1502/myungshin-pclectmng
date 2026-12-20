package com.example.pclectmng.occupy.ui.week

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.ConflictDTO
import com.example.pclectmng.occupy.DTO.EffectiveOccupancyDTO
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.format.dayName
import com.example.pclectmng.occupy.format.period
import com.example.pclectmng.occupy.format.today
import com.example.pclectmng.occupy.model.Kind
import com.example.pclectmng.occupy.model.RoomOccupancyId
import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.model.kindOf
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.PeekTarget
import com.example.pclectmng.occupy.ui.common.Badge
import com.example.pclectmng.occupy.ui.common.LocalHolidays
import com.example.pclectmng.occupy.ui.common.LocalPalette
import com.example.pclectmng.occupy.ui.common.MSBadge
import com.example.pclectmng.occupy.ui.common.MSCheckbox
import com.example.pclectmng.occupy.ui.common.MSDivider
import com.example.pclectmng.occupy.ui.common.MSEmpty
import com.example.pclectmng.occupy.ui.common.MSMenu
import com.example.pclectmng.occupy.ui.common.MSMenuItem
import com.example.pclectmng.occupy.ui.common.interactive
import com.example.pclectmng.occupy.ui.common.MSShape
import com.example.pclectmng.occupy.ui.common.MSSpace
import com.example.pclectmng.occupy.ui.common.MSStroke
import com.example.pclectmng.occupy.ui.common.MSType
import com.example.pclectmng.occupy.ui.common.Txt
import com.example.pclectmng.occupy.ui.common.kindTile
import com.example.pclectmng.occupy.ui.common.TileMark
import com.example.pclectmng.occupy.ui.markOf
import com.example.pclectmng.occupy.ui.common.of
import com.example.pclectmng.occupy.ui.common.screenData
import com.example.pclectmng.occupy.ui.common.tilePaddingStart
import com.example.pclectmng.occupy.ui.common.tileText
import com.example.pclectmng.occupy.ui.common.timeRange
import com.example.pclectmng.occupy.ui.common.tnum
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.daysUntil
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number
import kotlinx.datetime.plus

// ---------------------------------------------------------------------------
//  학기 보기: 한 강의실의 한 학기 사용을 요일 열 하나씩에 모두 모아 보여 준다(디자인 ‘RoomTerm’).
// ---------------------------------------------------------------------------

/** 학기 보기에서 고르는 기간. 방학+계절학기는 계절학기 시작부터 방학 끝까지다. */
enum class TermPart(val label: String) {
    Regular("정규학기"), Seasonal("계절학기"), Vacation("방학"), Break("방학+계절학기");

    fun of(s: SemesterDTO): ClosedRange<LocalDate> = when (this) {
        Regular -> s.regularStartDate..s.regularEndDate
        Seasonal -> s.seasonalStartDate..s.seasonalEndDate
        Vacation -> s.vacationStartDate..s.vacationEndDate
        Break -> minOf(s.seasonalStartDate, s.vacationStartDate)..maxOf(s.seasonalEndDate, s.vacationEndDate)
    }
}

/**
 * 학기 보기의 블록 하나: 한 일정이 한 요일의 같은 시간에 쓰이는 날짜들.
 * [weekly]면 기간 내내 매주(공휴일 제외) 있어 날짜를 적지 않는다.
 * [conflict]는 처리하지 않은 중복이 있는 날짜가 있는지, [suppressed]는 무시한 중복만 있는지다.
 */
class TermItem(
    val sample: EffectiveOccupancyDTO,
    val dates: List<LocalDate>,
    val weekly: Boolean,
    val conflict: Boolean,
    val suppressed: Boolean,
) {
    val day: DayOfWeek get() = sample.date.dayOfWeek
    val start: LocalTime get() = sample.startTime
    val end: LocalTime get() = sample.endTime
}

/** [occurrences]를 일정·요일·시간이 같은 것끼리 묶는다. 요일순, 시작 시간순으로 돌려준다. */
fun termItems(
    occurrences: List<EffectiveOccupancyDTO>,
    range: ClosedRange<LocalDate>,
    holidays: Set<LocalDate>,
    conflicts: List<ConflictDTO>,
    suppressedPairs: Set<Pair<RoomOccupancyId, RoomOccupancyId>>,
): List<TermItem> {
    val open = mutableSetOf<Pair<RoomOccupancyId, LocalDate>>()
    val settled = mutableSetOf<Pair<RoomOccupancyId, LocalDate>>()
    conflicts.forEach { cf ->
        val target = if ((cf.occupancyId1 to cf.occupancyId2) in suppressedPairs || (cf.occupancyId2 to cf.occupancyId1) in suppressedPairs) settled else open
        target += cf.occupancyId1 to cf.date
        target += cf.occupancyId2 to cf.date
    }
    return occurrences.groupBy { listOf(it.occupancyId, it.date.dayOfWeek, it.startTime, it.endTime) }.values.map { group ->
        val dates = group.map { it.date }.sorted()
        val day = dates.first().dayOfWeek
        // 기간 안에서 이 요일인 날짜 가운데 공휴일이 아닌 날이 모두 들어 있으면 매주 있는 일정이다.
        val first = range.start.plus((day.isoDayNumber - range.start.dayOfWeek.isoDayNumber + 7) % 7, DateTimeUnit.DAY)
        val expected = generateSequence(first) { it.plus(7, DateTimeUnit.DAY) }.takeWhile { it <= range.endInclusive }.filter { it !in holidays }.toList()
        val id = group.first().occupancyId
        val hasOpen = dates.any { (id to it) in open }
        TermItem(
            sample = group.minBy { it.date },
            dates = dates,
            weekly = expected.size >= 2 && dates.containsAll(expected),
            conflict = hasOpen,
            suppressed = !hasOpen && dates.any { (id to it) in settled },
        )
    }.sortedWith(compareBy({ it.day.isoDayNumber }, { it.start }, { it.end }, { it.dates.first() }))
}

/** 블록에 적는 날짜: 하루는 `12/14`, 매주 이어지면 `11/2–12/14`, 띄엄띄엄이면 `12/1·8·15`(다섯 번째부터는 `외 n`). */
fun termDates(dates: List<LocalDate>): String {
    fun md(d: LocalDate) = "${d.month.number}/${d.day}"
    if (dates.size == 1) return md(dates.single())
    if (dates.size >= 3 && dates.zipWithNext().all { (a, b) -> a.daysUntil(b) == 7 }) return "${md(dates.first())}–${md(dates.last())}"
    val shown = dates.take(4)
    val text = shown.groupBy { it.year to it.month.number }.values.joinToString(", ") { inMonth ->
        md(inMonth.first()) + inMonth.drop(1).joinToString("") { "·${it.day}" }
    }
    return if (dates.size > shown.size) "$text 외 ${dates.size - shown.size}" else text
}

/**
 * 시간이 겹치는 블록을 옆으로 나눈다. 시간이 이어져 겹치는 블록끼리 한 묶음이고, 묶음마다 (블록, 칸 번호)를 돌려준다.
 * 시작이 같으면 처리하지 않은 중복, 매주 있는 일정 순으로 앞 칸에 둔다(칸이 모자라 뒤 칸이 접힐 때 남도록).
 */
private fun lanes(items: List<TermItem>): List<List<Pair<TermItem, Int>>> {
    val result = mutableListOf<List<Pair<TermItem, Int>>>()
    val cluster = mutableListOf<Pair<TermItem, Int>>()
    val laneEnds = mutableListOf<LocalTime>()
    var clusterEnd: LocalTime? = null
    fun flush() {
        if (cluster.isNotEmpty()) result += cluster.toList()
        cluster.clear()
        laneEnds.clear()
    }
    items.sortedWith(compareBy({ it.start }, { !it.conflict }, { !it.weekly }, { it.end })).forEach { item ->
        val last = clusterEnd
        if (last != null && item.start >= last) flush()
        var lane = laneEnds.indexOfFirst { it <= item.start }
        if (lane == -1) {
            lane = laneEnds.size
            laneEnds += item.end
        } else laneEnds[lane] = item.end
        cluster += item to lane
        clusterEnd = if (cluster.size == 1) item.end else maxOf(clusterEnd!!, item.end)
    }
    flush()
    return result
}

/** 블록 하나가 글자를 읽을 수 있으려면 필요한 폭. 이보다 좁아질 만큼 겹치면 뒤 칸을 ‘+n건’으로 접는다. */
private val TermMinLane = 76.dp

/** 학기 보기 한 장에 쓰는 자료: 그 기간의 발생분과 중복, 무시한 중복 쌍 */
class TermData(
    val occurrences: List<EffectiveOccupancyDTO>,
    val conflicts: List<ConflictDTO>,
    val suppressed: Set<Pair<RoomOccupancyId, RoomOccupancyId>>,
)

private val TermHour = 64.dp
private val TermGutter = 56.dp

/** 학기 보기 머리에 적는 기간과 주 수 */
fun termSubtitle(s: SemesterDTO, part: TermPart): String {
    val range = part.of(s)
    return "${s.name} · ${(range.start.daysUntil(range.endInclusive) + 7) / 7}주"
}

/** 그 강의실의 [range] 기간 자료를 읽는다. */
fun loadTerm(api: com.example.pclectmng.occupy.api.OccupyApi, room: ClassroomDTO, range: ClosedRange<LocalDate>) = TermData(
    occurrences = api.effectiveOccupancies(room.id, range.start, range.endInclusive),
    conflicts = api.conflicts(room.id, range.start, range.endInclusive),
    suppressed = api.suppressDuplicateOccupancies().map { it.occupancyId1 to it.occupancyId2 }.toSet(),
)

@Composable
fun TermView(appState: AppState, room: ClassroomDTO, semester: SemesterDTO, part: TermPart, hidden: Set<Kind>, modifier: Modifier = Modifier) {
    val range = part.of(semester)
    val data = appState.screenData(room.id, semester, part) { loadTerm(this, room, range) } ?: return
    TermBody(appState, data, range, part.label, hidden, modifier)
}

/**
 * 학기 보기의 본문. [print]면 내보내기용으로 그린다: 스크롤과 ‘지난 일정 숨기기’ 없이 [hourHeight]로 한 장에 맞추고,
 * 고른 일정의 강조를 그리지 않는다.
 */
@Composable
fun TermBody(
    appState: AppState, data: TermData, range: ClosedRange<LocalDate>, partLabel: String, hidden: Set<Kind>, modifier: Modifier = Modifier,
    print: Boolean = false, hourHeight: androidx.compose.ui.unit.Dp? = null,
) {
    val c = LocalPalette.current
    val holidays = LocalHolidays.current
    var hidePast by remember { mutableStateOf(false) }
    val todayDate = today()
    val shown = data.occurrences.filter { kindOf(it.usageType, it.isPending) !in hidden }
    // 대여불가는 하루 종일 여러 날을 막는 일이 많아 격자에 그리지 않고 위쪽 ‘기간 일정’에 모은다.
    val blocks = shown.filter { it.usageType == UsageType.BLOCK }.groupBy { it.usageId }.values
        .map { group -> Triple(group.first(), group.minOf { it.date }, group.maxOf { it.date }) }.sortedBy { it.second }
    val items = termItems(shown.filter { it.usageType != UsageType.BLOCK }, range, holidays.keys, data.conflicts, data.suppressed)
        .filter { !hidePast || it.weekly || it.dates.last() >= todayDate }
    val closed = holidays.filterKeys { it in range }.toSortedMap()

    Column(modifier.fillMaxSize()) {
        // 기간 일정: 대여불가와 공휴일
        FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = MSSpace.xxxl, vertical = MSSpace.md),
            horizontalArrangement = Arrangement.spacedBy(MSSpace.md),
            verticalArrangement = Arrangement.spacedBy(MSSpace.sm),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Txt("기간 일정", MSType.tableStrong, c.textSecondary)
            blocks.forEach { (o, from, to) ->
                val k = c.of(Kind.Block)
                // 한 타일이 신청 전체를 나타내므로 같은 신청이면 누른 타일과 같이 진하게 칠한다.
                val mark = if (!print && appState.peekWhat?.usageId == o.usageId) TileMark.Picked else TileMark.None
                Column(
                    Modifier.kindTile(k, mark, if (print) null else ({ appState.peekWhat = PeekTarget(o.usageId) }))
                        .padding(start = tilePaddingStart(), end = MSSpace.md, top = MSSpace.xs, bottom = MSSpace.xs),
                ) {
                    Txt("대여불가 · ${period(from, to)}", MSType.blockTitle.tnum(), tileText(k, mark), maxLines = 1)
                    Txt(o.usageName, MSType.caption, tileText(k, mark), maxLines = 1)
                }
            }
            if (closed.isNotEmpty()) Column(
                Modifier.background(c.surfaceWindow, MSShape.sm).border(MSStroke.thin, c.line, MSShape.sm).padding(horizontal = MSSpace.md, vertical = MSSpace.xs),
            ) {
                Txt("휴관 · 공휴일 ${closed.size}일", MSType.blockTitle.tnum(), c.danger, maxLines = 1)
                Txt(closed.values.distinct().joinToString(" · "), MSType.caption, c.textSecondary, maxLines = 1)
            }
            if (blocks.isEmpty() && closed.isEmpty()) Txt("없음", MSType.table, c.textSecondary)
            if (!print) {
                Spacer(Modifier.weight(1f))
                MSCheckbox(hidePast, { hidePast = !hidePast }, "지난 일정 숨기기")
            }
        }
        MSDivider(color = c.line)
        if (items.isEmpty()) {
            MSEmpty("이 기간에는 사용이 없어요", "$partLabel ${period(range.start, range.endInclusive)}에 등록된 사용이 없어요.", Modifier.fillMaxWidth())
            return@Column
        }
        val days = DayOfWeek.entries.filter { d -> d != DayOfWeek.SUNDAY || items.any { it.day == d } }
        val fromHour = items.minOf { it.start.hour }
        val toHour = items.maxOf { if (it.end.minute == 0 && it.end.second == 0) it.end.hour else it.end.hour + 1 }.coerceAtLeast(fromHour + 1)
        // 요일 머리: 요일과 그 요일의 블록 수
        Row(Modifier.fillMaxWidth()) {
            Spacer(Modifier.width(TermGutter))
            days.forEach { d ->
                Row(
                    Modifier.weight(1f).drawBehind { drawLine(c.lineSubtle, Offset(0f, 0f), Offset(0f, size.height), 1f) }
                        .padding(horizontal = MSSpace.md, vertical = MSSpace.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(MSSpace.sm),
                ) {
                    Txt(dayName(d), MSType.title3, if (d == DayOfWeek.SUNDAY) c.danger else c.text)
                    Txt("${items.count { it.day == d }}건", MSType.caption.tnum(), c.textSecondary)
                }
            }
        }
        MSDivider(color = c.line)
        val hour = hourHeight ?: TermHour
        Column(if (print) Modifier.fillMaxWidth() else Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Row(Modifier.fillMaxWidth().padding(vertical = MSSpace.lg).height(hour * (toHour - fromHour))) {
                Box(Modifier.width(TermGutter).fillMaxHeight()) {
                    for (h in fromHour until toHour) {
                        Txt("%02d:00".format(h), MSType.caption.tnum(), c.textSecondary, Modifier.align(Alignment.TopEnd).offset(x = (-8).dp, y = hour * (h - fromHour) - 8.dp))
                    }
                }
                days.forEach { d -> TermColumn(appState, lanes(items.filter { it.day == d }), fromHour, todayDate, hour, print, Modifier.weight(1f)) }
            }
            if (!print) Column(Modifier.padding(horizontal = MSSpace.xxxl, vertical = MSSpace.md), verticalArrangement = Arrangement.spacedBy(MSSpace.xxs)) {
                Txt("날짜가 없는 블록은 이 기간 내내 매주 있는 일정이에요.", MSType.caption, c.textSecondary)
                Txt("같은 시간대에 날짜가 다른 일정은 옆으로 나눠 그려요. 자리가 모자라면 ‘+n건’으로 묶고, 누르면 목록이 나와요. 같은 날짜에 실제로 겹칠 때만 ‘중복’을 붙여요.", MSType.caption, c.textSecondary)
                Txt("%02d:00–%02d:00 · 이 기간에 쓴 시간대만 보여요.".format(fromHour, toHour), MSType.caption.tnum(), c.textSecondary)
            }
        }
    }
}

@Composable
private fun TermColumn(appState: AppState, clusters: List<List<Pair<TermItem, Int>>>, fromHour: Int, todayDate: LocalDate, hour: androidx.compose.ui.unit.Dp, print: Boolean, modifier: Modifier) {
    val c = LocalPalette.current
    BoxWithConstraints(
        modifier.fillMaxHeight().drawBehind {
            val hourPx = hour.toPx()
            drawLine(c.lineSubtle, Offset(0f, -12.dp.toPx()), Offset(0f, size.height + 12.dp.toPx()), 1f)
            var y = 0f
            while (y <= size.height + 0.5f) {
                drawLine(c.gridLineHour, Offset(0f, y), Offset(size.width, y), 1f)
                y += hourPx
            }
        },
    ) {
        val colWidth = maxWidth - 6.dp
        // 종이에서는 눌러서 펼 수 없으므로 더 좁은 칸까지 그려 접히는 일정을 줄인다.
        val maxLanes = maxOf(2, (colWidth / if (print) 44.dp else TermMinLane).toInt())
        // 누르면 다가오는 날짜(없으면 마지막 날짜)의 상세가 열린다.
        fun open(item: TermItem) {
            val date = item.dates.firstOrNull { it >= todayDate } ?: item.dates.last()
            appState.peekWhat = PeekTarget(item.sample.usageId, item.sample.occupancyId, date)
        }
        fun top(t: LocalTime) = hour * (t.toSecondOfDay() / 3600f - fromHour)
        clusters.forEach { cluster ->
            val laneCount = cluster.maxOf { it.second } + 1
            // 칸이 모자라면 마지막 칸을 ‘+n건’ 자리로 쓰고, 그 칸부터 뒤의 블록은 접는다.
            val folded = if (laneCount > maxLanes) cluster.filter { it.second >= maxLanes - 1 }.map { it.first } else emptyList()
            val laneWidth = colWidth / minOf(laneCount, maxLanes)
            cluster.filter { it.first !in folded }.forEach { (item, lane) ->
                val o = item.sample
                val k = c.of(kindOf(o.usageType, o.isPending))
                val mark = if (print) TileMark.None else appState.peekWhat.markOf(o.usageId) { id, day -> id == o.occupancyId && day in item.dates }
                val fg = tileText(k, mark)
                val height = maxOf(hour * ((item.end.toSecondOfDay() - item.start.toSecondOfDay()) / 3600f), 20.dp)
                Column(
                    Modifier.offset(x = 3.dp + laneWidth * lane, y = top(item.start)).size(laneWidth - 3.dp, height - 1.dp)
                        .then(if (item.conflict) Modifier.border(MSStroke.thick, c.conflictLine, MSShape.sm) else Modifier)
                        .kindTile(k, mark, if (print) null else ({ open(item) }))
                        .padding(start = tilePaddingStart(), end = MSSpace.xs, top = MSSpace.xxs),
                ) {
                    if (item.conflict) MSBadge("중복", Badge.Warning) else if (item.suppressed) MSBadge("무시", Badge.Muted)
                    if (!item.weekly) Txt(termDates(item.dates), MSType.micro.tnum(), fg, maxLines = 1)
                    Txt(o.usageName, MSType.blockTitle.copy(fontWeight = if (item.weekly) FontWeight.Bold else FontWeight.SemiBold), fg, maxLines = if (height > 60.dp) 2 else 1)
                    if (height > 44.dp) Txt(timeRange(item.start, item.end), MSType.micro.tnum(), fg, maxLines = 1)
                }
            }
            if (folded.isNotEmpty()) {
                var listing by remember(cluster) { mutableStateOf(false) }
                val from = folded.minOf { it.start }
                val height = maxOf(top(folded.maxOf { it.end }) - top(from), 20.dp)
                val warn = folded.any { it.conflict }
                Box(Modifier.offset(x = 3.dp + laneWidth * (maxLanes - 1), y = top(from)).size(laneWidth - 3.dp, height - 1.dp)) {
                    Column(
                        Modifier.fillMaxSize().interactive({ listing = true }, MSShape.sm, c.surfaceWindow)
                            .border(if (warn) MSStroke.thick else MSStroke.thin, if (warn) c.conflictLine else c.lineStrong, MSShape.sm)
                            .padding(horizontal = MSSpace.sm, vertical = MSSpace.xxs),
                    ) {
                        Txt("+${folded.size}건", MSType.blockTitle.tnum(), c.text, maxLines = 1)
                        if (warn) MSBadge("중복", Badge.Warning)
                        if (height > 44.dp && !print) Txt("눌러서 보기", MSType.micro, c.textSecondary, maxLines = 1)
                    }
                    MSMenu(listing, { listing = false }, Alignment.TopEnd, offsetY = 0.dp, width = 340.dp) {
                        folded.sortedWith(compareBy({ it.start }, { it.dates.first() })).forEach { item ->
                            val mark = if (item.conflict) "중복 · " else ""
                            val dates = if (item.weekly) "매주" else termDates(item.dates)
                            MSMenuItem("$mark$dates · ${item.sample.usageName}", { listing = false; open(item) }, trailing = timeRange(item.start, item.end))
                        }
                    }
                }
            }
        }
    }
}
