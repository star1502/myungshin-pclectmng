package com.example.pclectmng.occupy.ui.week

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.example.pclectmng.occupy.DTO.*
import com.example.pclectmng.occupy.api.*
import com.example.pclectmng.occupy.format.*
import com.example.pclectmng.occupy.model.*
import com.example.pclectmng.occupy.ui.*
import com.example.pclectmng.occupy.ui.common.*
import kotlinx.datetime.*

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
class TermItem(val sample: EffectiveOccupancyDTO, val dates: List<LocalDate>, val weekly: Boolean, val conflict: Boolean, val suppressed: Boolean) {
    val day: DayOfWeek get() = sample.date.dayOfWeek
    val start: LocalTime get() = sample.startTime
    val end: LocalTime get() = sample.endTime
}

/** [occurrences]를 일정·요일·시간이 같은 것끼리 묶는다. 요일순, 시작 시간순으로 돌려준다. */
fun termItems(
    occurrences: List<EffectiveOccupancyDTO>, range: ClosedRange<LocalDate>, holidays: Set<LocalDate>,
    conflicts: List<ConflictDTO>, suppressedPairs: Set<Pair<RoomOccupancyId, RoomOccupancyId>>,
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
        TermItem(group.minBy { it.date }, dates, expected.size >= 2 && dates.containsAll(expected), hasOpen, !hasOpen && dates.any { (id to it) in settled })
    }.sortedWith(compareBy({ it.day.isoDayNumber }, { it.start }, { it.end }, { it.dates.first() }))
}

/** 블록에 적는 날짜: 하루는 `12/14`, 매주 이어지면 `11/2–12/14`, 띄엄띄엄이면 `12/1·8·15`(다섯 번째부터는 `외 n`). */
fun termDates(dates: List<LocalDate>): String {
    fun md(d: LocalDate) = "${d.month.number}/${d.day}"
    if (dates.size == 1) return md(dates.single())
    if (dates.size >= 3 && dates.zipWithNext().all { (a, b) -> a.daysUntil(b) == 7 }) return "${md(dates.first())}–${md(dates.last())}"
    val shown = dates.take(4)
    val text = shown.groupBy { it.year to it.month.number }.values.joinToString(", ") { m -> md(m.first()) + m.drop(1).joinToString("") { "·${it.day}" } }
    return if (dates.size > shown.size) "$text 외 ${dates.size - shown.size}" else text
}

/**
 * 시간이 겹치는 블록을 옆으로 나눈다. 시간이 이어져 겹치는 블록끼리 한 묶음이고, 묶음마다 (블록, 칸 번호)를 돌려준다.
 * 시작이 같으면 처리하지 않은 중복, 매주 있는 일정 순으로 앞 칸에 둔다(칸이 모자라 뒤 칸이 접힐 때 남도록).
 */
private fun lanes(items: List<TermItem>): List<List<Pair<TermItem, Int>>> = packLanes(
    items.sortedWith(compareBy({ it.start }, { !it.conflict }, { !it.weekly }, { it.end })),
    startOf = { it.start.toSecondOfDay() },
    endOf = { it.end.toSecondOfDay() },
)

/** 블록 하나가 글자를 읽을 수 있으려면 필요한 폭. 이보다 좁아질 만큼 겹치면 뒤 칸을 ‘+n건’으로 접는다. */
private val TermMinLane = 76.dp
private val TermHour = 64.dp

/** 학기 보기 한 장에 쓰는 자료: 그 기간의 발생분과 중복, 무시한 중복 쌍 */
class TermData(val occurrences: List<EffectiveOccupancyDTO>, val conflicts: List<ConflictDTO>, val suppressed: Set<Pair<RoomOccupancyId, RoomOccupancyId>>)

/** 학기 보기 머리에 적는 기간과 주 수 */
fun termSubtitle(s: SemesterDTO, part: TermPart): String =
    part.of(s).let { "${s.name} · ${(it.start.daysUntil(it.endInclusive) + 7) / 7}주" }

/** 그 강의실의 [range] 기간 자료를 읽는다. */
fun loadTerm(api: OccupyApi, room: ClassroomDTO, range: ClosedRange<LocalDate>) = TermData(
    api.effectiveOccupancies(room.id, range.start, range.endInclusive),
    api.conflicts(room.id, range.start, range.endInclusive),
    api.suppressDuplicateOccupancies().map { it.occupancyId1 to it.occupancyId2 }.toSet(),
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
 * 위에서부터:
 *  1. 기간 일정: 대여불가와 공휴일, 오른쪽에 ‘지난 일정 숨기기’(화면에서만)
 *  2. 요일별 격자: 요일 열마다 [TermColumn], 아래에 안내([TermFooter], 화면에서만). 사용이 없으면 빈 화면
 */
@Composable
fun TermBody(
    appState: AppState, data: TermData, range: ClosedRange<LocalDate>, partLabel: String, hidden: Set<Kind>, modifier: Modifier = Modifier,
    print: Boolean = false, hourHeight: Dp? = null,
) {
    val c = LocalPalette.current
    val holidays = LocalHolidays.current
    var hidePast by remember { mutableStateOf(false) }
    val todayDate = today()
    val shown = data.occurrences.filter { kindOf(it.usageType, it.isPending) !in hidden }
    // 대여불가는 하루 종일 여러 날을 막는 일이 많아 격자에 그리지 않고 위쪽 ‘기간 일정’에 모은다.
    val blocks = shown.filter { it.usageType == UsageType.BLOCK }.groupBy { it.usageId }.values
        .map { g -> Triple(g.first(), g.minOf { it.date }, g.maxOf { it.date }) }.sortedBy { it.second }
    val items = termItems(shown.filter { it.usageType != UsageType.BLOCK }, range, holidays.keys, data.conflicts, data.suppressed)
        .filter { !hidePast || it.weekly || it.dates.last() >= todayDate }
    val closedDays = holidays.filterKeys { it in range }.toSortedMap()

    /**
     * 기간 일정. 왼쪽부터:
     *  1. 대여불가: 신청마다 타일 하나(기간과 이름)
     *  2. 휴관·공휴일: 그 기간의 공휴일 수와 이름들
     *  3. 둘 다 없으면 ‘없음’
     *  4. 오른쪽 끝에 ‘지난 일정 숨기기’(화면에서만)
     */
    @Composable
    fun firstRow() {
        FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = MSSpace.xxxl, vertical = MSSpace.md),
            horizontalArrangement = Arrangement.spacedBy(MSSpace.md), verticalArrangement = Arrangement.spacedBy(MSSpace.sm), itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Txt("기간 일정", MSType.tableStrong, c.textSecondary)
            // 1. 대여불가
            blocks.forEach { (o, from, to) ->
                // 한 타일이 신청 전체를 나타내므로 같은 신청이면 누른 타일과 같이 진하게 칠한다.
                val mark = if (!print && appState.peekWhat?.usageId == o.usageId) TileMark.Picked else TileMark.None
                val tile = resolveTileStyle(o.usageType, o.isPending, mark)
                Column(
                    Modifier.kindTile(tile.colors, mark, if (print) null else ({ appState.peekWhat = PeekTarget(o.usageId) }))
                        .padding(start = tilePaddingStart(), end = MSSpace.md, top = MSSpace.xs, bottom = MSSpace.xs),
                ) {
                    Txt("대여불가 · ${period(from, to)}", MSType.blockTitle.tnum(), tile.textColor, maxLines = 1)
                    Txt(o.usageName, MSType.caption, tile.textColor, maxLines = 1)
                }
            }
            // 2. 휴관·공휴일
            if (closedDays.isNotEmpty()) Column(
                Modifier.background(c.surfaceWindow, MSShape.sm).border(MSStroke.thin, c.line, MSShape.sm).padding(horizontal = MSSpace.md, vertical = MSSpace.xs),
            ) {
                Txt("휴관 · 공휴일 ${closedDays.size}일", MSType.blockTitle.tnum(), c.danger, maxLines = 1)
                Txt(closedDays.values.distinct().joinToString(" · "), MSType.caption, c.textSecondary, maxLines = 1)
            }
            // 3. 없음
            if (blocks.isEmpty() && closedDays.isEmpty()) Txt("없음", MSType.table, c.textSecondary)
            // 4. 지난 일정 숨기기
            if (!print) {
                Spacer(Modifier.weight(1f))
                MSCheckbox(hidePast, { hidePast = !hidePast }, "지난 일정 숨기기")
            }
        }
    }

    Column(modifier.fillMaxSize()) {
        firstRow()
        MSDivider(color = c.line)
        if (items.isEmpty()) {
            MSEmpty("이 기간에는 사용이 없습니다", "$partLabel ${period(range.start, range.endInclusive)}에 등록된 사용이 없습니다.", Modifier.fillMaxWidth())
            return@Column
        }
        val days = DayOfWeek.entries.filter { d -> d != DayOfWeek.SUNDAY || items.any { it.day == d } }
        val fromHour = items.minOf { it.start.hour }
        val toHour = items.maxOf { if (it.end.minute == 0 && it.end.second == 0) it.end.hour else it.end.hour + 1 }.coerceAtLeast(fromHour + 1)
        val gridHourHeight = hourHeight ?: TermHour
        TimeGridShell(
            columns = days, hours = fromHour..toHour, hourHeight = gridHourHeight, print = print, modifier = Modifier.weight(1f),
            fadeScroll = false, drawHalfHours = false, hourLabelStyle = MSType.caption.tnum(),
            // 요일 머리: 요일과 그 요일의 블록 수
            columnHeader = { d ->
                Txt(dayName(d), MSType.title3, if (d == DayOfWeek.SUNDAY) c.danger else c.text)
                Txt("${items.count { it.day == d }}건", MSType.caption.tnum(), c.textSecondary)
            },
            footer = if (print) null else ({ TermFooter(fromHour, toHour) }),
        ) { d -> TermColumn(appState, lanes(items.filter { it.day == d }), fromHour, todayDate, gridHourHeight, print) }
    }
}

/** 학기 격자 아래 안내 세 줄: 날짜가 없는 블록의 뜻, 겹치는 일정을 나눠 그리는 방법, 보이는 시간대([fromHour]~[toHour]) */
@Composable
private fun TermFooter(fromHour: Int, toHour: Int) {
    val c = LocalPalette.current
    Column(Modifier.padding(horizontal = MSSpace.xxxl, vertical = MSSpace.md), verticalArrangement = Arrangement.spacedBy(MSSpace.xxs)) {
        Txt("날짜가 없는 블록은 이 기간 내내 매주 있는 일정입니다.", MSType.caption, c.textSecondary)
        Txt("같은 시간대에 날짜가 다른 일정은 옆으로 나뉘어 표시됩니다. 자리가 모자라면 ‘+n건’으로 묶여 표시되고, 누르면 목록이 열립니다. 같은 날짜에 실제로 겹칠 때만 ‘중복’이 표시됩니다.", MSType.caption, c.textSecondary)
        Txt("%02d:00–%02d:00 · 이 기간에 사용한 시간대만 표시됩니다.".format(fromHour, toHour), MSType.caption.tnum(), c.textSecondary)
    }
}

/**
 * 학기 격자의 요일 열 하나. [clusters]는 시간이 겹치는 블록 묶음이고, 묶음마다 블록을 칸으로 나눠 [TermBlock]으로 그린다.
 * 칸이 모자라면 마지막 칸부터 뒤의 블록은 접고, 그 자리에 ‘+n건’ 상자([FoldedBlocks])를 그린다.
 */
@Composable
private fun BoxWithConstraintsScope.TermColumn(
    appState: AppState, clusters: List<List<Pair<TermItem, Int>>>, fromHour: Int, todayDate: LocalDate, hourHeight: Dp, print: Boolean,
) {
    val colWidth = maxWidth - 6.dp
    // 종이에서는 눌러서 펼 수 없으므로 더 좁은 칸까지 그려 접히는 일정을 줄인다.
    val maxLanes = maxOf(2, (colWidth / if (print) 44.dp else TermMinLane).toInt())
    // 누르면 다가오는 날짜(없으면 마지막 날짜)의 상세가 열린다.
    fun open(item: TermItem) { appState.peekWhat = PeekTarget(item.sample.usageId, item.sample.occupancyId, item.dates.firstOrNull { it >= todayDate } ?: item.dates.last()) }
    fun top(t: LocalTime) = hourHeight * (t.toSecondOfDay() / 3600f - fromHour)
    clusters.forEach { cluster ->
        val laneCount = cluster.maxOf { it.second } + 1
        // 칸이 모자라면 마지막 칸을 ‘+n건’ 자리로 쓰고, 그 칸부터 뒤의 블록은 접는다.
        val folded = if (laneCount > maxLanes) cluster.filter { it.second >= maxLanes - 1 }.map { it.first } else emptyList()
        val laneWidth = colWidth / minOf(laneCount, maxLanes)
        cluster.filter { it.first !in folded }.forEach { (item, lane) ->
            val height = maxOf(hourHeight * ((item.end.toSecondOfDay() - item.start.toSecondOfDay()) / 3600f), 20.dp)
            TermBlock(appState, item, height, print, { open(item) }, Modifier.offset(x = 3.dp + laneWidth * lane, y = top(item.start)).size(laneWidth - 3.dp, height - 1.dp))
        }
        if (folded.isNotEmpty()) {
            var listing by remember(cluster) { mutableStateOf(false) }
            val from = folded.minOf { it.start }
            val height = maxOf(top(folded.maxOf { it.end }) - top(from), 20.dp)
            FoldedBlocks(
                folded, height, print, listing, { listing = it }, ::open,
                Modifier.offset(x = 3.dp + laneWidth * (maxLanes - 1), y = top(from)).size(laneWidth - 3.dp, height - 1.dp),
            )
        }
    }
}

/**
 * 학기 격자의 블록 하나. 위에서부터:
 *  1. ‘중복’ 또는 ‘무시’ 배지
 *  2. 날짜: 매주 있는 일정이 아닐 때만
 *  3. 사용 이름: 매주 있는 일정은 굵게, 블록이 60dp보다 높으면 두 줄까지
 *  4. 시간 범위: 블록이 44dp보다 높을 때만
 * 처리하지 않은 중복이면 블록 둘레에 굵은 테두리를 두른다. 누르면 [onOpen]이 실행된다(화면에서만).
 */
@Composable
private fun TermBlock(appState: AppState, item: TermItem, height: Dp, print: Boolean, onOpen: () -> Unit, modifier: Modifier) {
    val c = LocalPalette.current
    val o = item.sample
    val mark = if (print) TileMark.None else appState.peekWhat.markOf(o.usageId) { id, day -> id == o.occupancyId && day in item.dates }
    val tile = resolveTileStyle(o.usageType, o.isPending, mark)
    val fg = tile.textColor
    Column(
        modifier
            .thenIf(item.conflict) { border(MSStroke.thick, c.conflictLine, MSShape.sm) }
            .kindTile(tile.colors, mark, if (print) null else onOpen)
            .padding(start = tilePaddingStart(), end = MSSpace.xs, top = MSSpace.xxs),
    ) {
        // 1. 배지
        if (item.conflict) MSBadge("중복", Badge.Warning) else if (item.suppressed) MSBadge("사유 있음", Badge.Muted)
        // 2. 날짜
        if (!item.weekly) Txt(termDates(item.dates), MSType.micro.tnum(), fg, maxLines = 1)
        // 3. 사용 이름
        Txt(o.usageName, MSType.blockTitle.copy(fontWeight = if (item.weekly) FontWeight.Bold else FontWeight.SemiBold), fg, maxLines = if (height > 60.dp) 2 else 1)
        // 4. 시간 범위
        if (height > 44.dp) Txt(timeRange(item.start, item.end), MSType.micro.tnum(), fg, maxLines = 1)
    }
}

/**
 * 칸이 모자라 접힌 블록들([folded]) 자리의 ‘+n건’ 상자. 위에서부터:
 *  1. ‘+n건’
 *  2. ‘중복’ 배지: 접힌 블록 중 처리하지 않은 중복이 있을 때만(상자 테두리도 굵어진다)
 *  3. ‘눌러서 보기’: 화면에서, 상자가 44dp보다 높을 때만
 * 누르면 접힌 일정의 목록이 메뉴로 열리고([listing]), 목록에서 누른 일정은 [onOpen]에 전달된다.
 */
@Composable
private fun FoldedBlocks(
    folded: List<TermItem>, height: Dp, print: Boolean,
    listing: Boolean, onListing: (Boolean) -> Unit, onOpen: (TermItem) -> Unit, modifier: Modifier,
) {
    val c = LocalPalette.current
    val warn = folded.any { it.conflict }
    Box(modifier) {
        Column(
            Modifier.fillMaxSize().interactive({ onListing(true) }, MSShape.sm, c.surfaceWindow)
                .border(if (warn) MSStroke.thick else MSStroke.thin, if (warn) c.conflictLine else c.lineStrong, MSShape.sm)
                .padding(horizontal = MSSpace.sm, vertical = MSSpace.xxs),
        ) {
            // 1. 건수
            Txt("+${folded.size}건", MSType.blockTitle.tnum(), c.text, maxLines = 1)
            // 2. 중복
            if (warn) MSBadge("중복", Badge.Warning)
            // 3. 안내
            if (height > 44.dp && !print) Txt("눌러서 보기", MSType.micro, c.textSecondary, maxLines = 1)
        }
        // 접힌 일정 목록: 시작 시간순. 중복이면 앞에 ‘중복 · ’을 붙이고, 매주 있는 일정은 ‘매주’, 아니면 날짜를 적는다.
        MSMenu(listing, { onListing(false) }, Alignment.TopEnd, offsetY = 0.dp, width = 340.dp) {
            folded.sortedWith(compareBy({ it.start }, { it.dates.first() })).forEach { item ->
                val conflictPrefix = if (item.conflict) "중복 · " else ""
                MSMenuItem(
                    "$conflictPrefix${if (item.weekly) "매주" else termDates(item.dates)} · ${item.sample.usageName}",
                    {
                        onListing(false)
                        onOpen(item)
                    },
                    trailing = timeRange(item.start, item.end),
                )
            }
        }
    }
}
