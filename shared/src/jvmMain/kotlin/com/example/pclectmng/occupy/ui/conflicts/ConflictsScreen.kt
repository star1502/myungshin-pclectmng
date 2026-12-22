package com.example.pclectmng.occupy.ui.conflicts

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.pclectmng.occupy.DTO.*
import com.example.pclectmng.occupy.api.OccupyApi
import com.example.pclectmng.occupy.format.*
import com.example.pclectmng.occupy.model.*
import com.example.pclectmng.occupy.ui.*
import com.example.pclectmng.occupy.ui.common.*
import kotlinx.datetime.*

/** 일정 쌍 하나의 중복(여러 날짜에 걸칠 수 있다) */
private class ConflictPair(val ids: Pair<RoomOccupancyId, RoomOccupancyId>, val dates: List<ConflictDTO>)

/**
 * 겹친 두 일정 중 한쪽. [start]·[end]는 겹친 날짜의 실제 시간이다. 그 날짜에 변경이 걸려 있으면 규칙의 시간과 다르다.
 * [days]는 이 일정이 상대 사용([other])의 어느 일정과든 겹친 날짜 모두다. 상대가 요일마다 줄을 나눈 신청이면 쌍 하나의 날짜보다 많다.
 */
private class Side(val rule: RoomOccupancyDTO, val usage: RoomUsageDTO, val start: LocalTime, val end: LocalTime, val other: RoomUsageDTO, val days: List<LocalDate>)

/** 선택된 학기의 전체 기간. 학기가 없으면 null */
private fun OccupyApi.periodOf(id: SemesterId?) = semesters().firstOrNull { it.id == id }?.wholePeriod

/**
 * 중복: 처리할 것·무시한 것. [conflicts]는 선택된 학기의 처리할 중복이다.
 * 무시한 것도 그 학기에 겹친 날짜가 있는 쌍만 나온다. 더는 겹치지 않는 쌍은 어느 한쪽 신청의 학기로 정한다.
 */
@Composable
fun ConflictsScreen(appState: AppState, rooms: List<ClassroomDTO>, conflicts: List<ConflictDTO>) {
    val c = LocalPalette.current
    val semesterId = appState.semesterId
    val (suppressions, rules, usages) = appState.screenData(conflicts, semesterId) {
        val suppressions = suppressDuplicateOccupancies()
        val rules = allOccupancies().associateBy { it.id }
        val ids = (conflicts.flatMap { listOf(it.usageId1, it.usageId2) } + suppressions.flatMap { listOf(it.occupancyId1, it.occupancyId2) }.mapNotNull { rules[it]?.usageId }).distinct()
        val usages = if (ids.isEmpty()) emptyMap() else selectedUsages(ids).associateBy { it.id }
        val period = periodOf(semesterId)
        val overlaps = if (suppressions.isEmpty()) emptyMap() else allDuplicates().groupBy({ it.occupancyId1 to it.occupancyId2 }) { it.date }
        val inSemester = suppressions.filter { s ->
            val dates = overlaps[s.occupancyId1 to s.occupancyId2]
            if (dates != null) period != null && dates.any { it in period }
            else listOf(s.occupancyId1, s.occupancyId2).any { id -> usages[rules[id]?.usageId]?.semesterId == semesterId }
        }
        Triple(inSemester, rules, usages)
    } ?: return
    fun usageOf(occupancyId: RoomOccupancyId) = rules[occupancyId]?.let { usages[it.usageId] }
    var tab by remember { mutableStateOf(0) }
    // 목록을 이름으로 좁히고, 체크한 쌍을 한꺼번에 처리한다. 탭이나 학기를 바꾸면 체크가 풀린다.
    var query by remember { mutableStateOf("") }
    var checked by remember(semesterId) { mutableStateOf(setOf<Pair<RoomOccupancyId, RoomOccupancyId>>()) }
    val roomName = rooms.associate { it.id to it.name }
    fun matches(ids: Pair<RoomOccupancyId, RoomOccupancyId>, conflictRooms: List<ClassroomId> = emptyList()): Boolean {
        val q = query.trim()
        if (q.isEmpty()) return true
        val roomIds = (conflictRooms + listOfNotNull(ids.first, ids.second).flatMap { id ->
            val r = rules[id] ?: return@flatMap emptyList()
            listOf(r.classroomId) + r.deltas.mapNotNull { it.newClassroomId }
        }).distinct()
        return (listOfNotNull(usageOf(ids.first)?.usageName, usageOf(ids.second)?.usageName) + roomIds.mapNotNull { roomName[it] }).any { it.contains(q, ignoreCase = true) }
    }

    val allOpen = conflicts.groupBy { it.occupancyId1 to it.occupancyId2 }.map { (k, v) -> ConflictPair(k, v.sortedBy { it.date }) }.sortedBy { it.dates.first().date }
    val open = allOpen.filter { matches(it.ids, it.dates.map { d -> d.classroomId }) }
    val shownSuppressions = suppressions.filter { matches(it.occupancyId1 to it.occupancyId2) }
    val shown = if (tab == 0) open.map { it.ids } else shownSuppressions.map { it.occupancyId1 to it.occupancyId2 }
    // 목록에서 사라졌거나 찾기로 가려진 쌍은 처리하지 않는다.
    val chosen = shown.filter { it in checked }
    fun toggle(ids: Pair<RoomOccupancyId, RoomOccupancyId>) { checked = if (ids in checked) checked - ids else checked + ids }
    val selected = appState.conflictPair

    /** 머리: 제목과 처리할 중복|무시한 중복 탭(건수 포함). 탭을 바꾸면 고른 쌍과 체크가 풀린다. */
    @Composable
    fun firstRow() {
        ScreenHeader("중복", horizontalSpacing = MSSpace.xl) {
            MSSegmented(
                listOf("처리할 중복 ${allOpen.size}", "무시한 중복 ${suppressions.size}"),
                tab,
                {
                    tab = it
                    appState.conflictPair = null
                    checked = emptySet()
                },
                large = true,
            )
        }
    }

    /** 목록 위: 사용 이름·강의실로 찾는 칸과 보이는 쌍 모두 고르기. 중복이 하나도 없으면 그리지 않는다. */
    @Composable
    fun searchBox() {
        if (allOpen.isNotEmpty() || suppressions.isNotEmpty()) Column(Modifier.fillMaxWidth().padding(start = MSSpace.lg, end = MSSpace.lg, top = MSSpace.lg), verticalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
            MSInput(query, { query = it }, Modifier.fillMaxWidth(), placeholder = "사용 이름·강의실로 찾기", leading = Lucide.search)
            if (shown.isNotEmpty()) {
                // 보이는 쌍 중 일부만 골랐으면 체크 상자가 중간 상태(null)로 표시된다.
                val allChosen = chosen.size == shown.size
                MSCheckbox(if (chosen.isEmpty()) false else if (allChosen) true else null, { checked = if (allChosen) checked - shown.toSet() else checked + shown }, "보이는 ${shown.size}쌍 모두 고르기")
            }
        }
    }

    /**
     * 쌍 카드 목록. 고른 쌍(고르지 않았으면 맨 위 쌍)의 카드가 강조된다.
     *  - 처리할 중복: 정렬 안내, 비었을 때의 안내, 가까운 날짜순 카드(강의실, 겹친 횟수, 두 사용, 날짜 세 개까지와 시간)
     *  - 무시한 중복: 비었을 때의 안내, 카드(강의실, 두 사용, 무시 사유)
     */
    @Composable
    fun pairCards(modifier: Modifier) {
        Column(modifier.fillMaxWidth().fadingVerticalScroll().padding(MSSpace.lg), verticalArrangement = Arrangement.spacedBy(MSSpace.md)) {
            if (tab == 0) {
                Txt("가까운 날짜순으로 정렬됨/정원 초과 및 프로그램 없음 안내는 등록 시 표출됨", MSType.caption, c.textSecondary)
                if (allOpen.isEmpty()) MSEmpty("처리할 중복이 없음", "겹치는 일정이 생기면 여기에 표시됩니다.", icon = Lucide.circleCheck)
                else if (open.isEmpty()) MSEmpty("찾는 중복이 없음", "다른 이름으로 찾아보세요.", icon = Lucide.search)
                open.forEach { pair ->
                    val first = pair.dates.first()
                    PairCard(
                        on = selected == pair.ids || (selected == null && pair == open.first()), checked = pair.ids in checked, onCheck = { toggle(pair.ids) },
                        room = roomName[first.classroomId].orEmpty(), count = "${pair.dates.size}회",
                        a = usageOf(pair.ids.first)?.usageName.orEmpty(), b = usageOf(pair.ids.second)?.usageName.orEmpty(),
                        sub = "${pair.dates.take(3).joinToString(", ") { it.date.short() }}${if (pair.dates.size > 3) " 외" else ""} · ${timeRange(first.startTime1, first.endTime1)}",
                    ) { appState.conflictPair = pair.ids }
                }
            } else {
                if (suppressions.isEmpty()) MSEmpty("무시한 중복이 없음", "사유를 쓰고 무시한 중복이 표시됩니다.", icon = Lucide.eyeOff)
                else if (shownSuppressions.isEmpty()) MSEmpty("찾는 중복이 없음", "다른 이름으로 찾아보세요.", icon = Lucide.search)
                shownSuppressions.forEach { suppression ->
                    val ids = suppression.occupancyId1 to suppression.occupancyId2
                    PairCard(
                        on = selected == ids || (selected == null && suppression == shownSuppressions.first()), checked = ids in checked, onCheck = { toggle(ids) },
                        room = rules[suppression.occupancyId1]?.let { roomName[it.classroomId] }.orEmpty(), count = null,
                        a = usageOf(suppression.occupancyId1)?.usageName.orEmpty(), b = usageOf(suppression.occupancyId2)?.usageName.orEmpty(), sub = "사유: ${suppression.reason}",
                    ) { appState.conflictPair = ids }
                }
            }
        }
    }

    /**
     * 오른쪽 상세: 목록에서 고른 쌍, 고르지 않았으면 맨 위 쌍.
     *  - 처리할 중복: 겹친 날짜, 시간 막대, 양쪽 일정의 옮기기·삭제, 무시 칸([OpenDetail])
     *  - 무시한 중복: 겹친 날짜와 두 일정이 남아 있으면 무시 사유가 붙은 [OpenDetail], 아니면 무시 사유만([SuppressedDetail])
     */
    @Composable
    fun detailPane() {
        if (tab == 0) {
            val pair = open.firstOrNull { it.ids == selected } ?: open.firstOrNull()
            val a = pair?.let { rules[it.ids.first] }
            val b = pair?.let { rules[it.ids.second] }
            val ua = pair?.let { usageOf(it.ids.first) }
            val ub = pair?.let { usageOf(it.ids.second) }
            if (pair != null && a != null && b != null && ua != null && ub != null) OpenDetail(appState, rooms, pair, a, b, ua, ub, related = conflicts)
        } else {
            val suppression = shownSuppressions.firstOrNull { (it.occupancyId1 to it.occupancyId2) == selected } ?: shownSuppressions.firstOrNull()
            if (suppression != null) {
                val ids = suppression.occupancyId1 to suppression.occupancyId2
                val dates = appState.screenData(ids, semesterId) {
                    val period = periodOf(semesterId)
                    allDuplicates().filter { it.occupancyId1 == ids.first && it.occupancyId2 == ids.second && period != null && it.date in period }.sortedBy { it.date }
                } ?: return
                val a = rules[ids.first]
                val b = rules[ids.second]
                val ua = usageOf(ids.first)
                val ub = usageOf(ids.second)
                if (dates.isNotEmpty() && a != null && b != null && ua != null && ub != null) OpenDetail(appState, rooms, ConflictPair(ids, dates), a, b, ua, ub, suppression)
                else SuppressedDetail(appState, suppression, ua, ub)
            }
        }
    }

    Column(Modifier.fillMaxSize().background(c.surface)) {
        firstRow()
        MasterDetailSplit(
            modifier = Modifier.weight(1f), listWidth = 320.dp, listBackground = c.surfaceWindow,
            list = {
                // 왼쪽: 쌍 목록
                searchBox()
                pairCards(Modifier.weight(1f))
                // 체크한 쌍이 있으면 한꺼번에 처리하는 칸
                if (chosen.isNotEmpty()) BulkBar(appState, tab == 0, chosen, if (tab == 0) open.filter { it.ids in chosen }.sumOf { it.dates.size } else null) { checked = emptySet() }
            },
            detail = {
                // 오른쪽: 상세
                detailPane()
            },
        )
    }
}

private fun confirmUnsuppress(appState: AppState, message: String, toast: String, pairs: List<Pair<RoomOccupancyId, RoomOccupancyId>>, onDone: () -> Unit = {}) {
    appState.sheet = Sheet.Confirm("중복 무시 해제", message) {
        appState.write(
            toast,
            then = {
                onDone()
                appState.conflictPair = null
            },
        ) { unsuppressDuplicates(pairs) }
    }
}

/**
 * 목록에서 고른 쌍을 한꺼번에 처리하는 칸. [open]이면 처리할 중복(사유를 적고 모두 무시), 아니면 무시한 중복(모두 무시 풀기)이다.
 * [times]는 고른 처리할 중복의 겹친 횟수 합이다.
 */
@Composable
private fun BulkBar(appState: AppState, open: Boolean, chosen: List<Pair<RoomOccupancyId, RoomOccupancyId>>, times: Int?, clear: () -> Unit) {
    val c = LocalPalette.current
    var reason by remember { mutableStateOf("") }
    Column(
        Modifier.fillMaxWidth().background(c.surface).drawBehind { drawLine(c.line, Offset(0f, 0f), Offset(size.width, 0f), 1f) }.padding(MSSpace.lg),
        verticalArrangement = Arrangement.spacedBy(MSSpace.sm),
    ) {
        Txt(if (times != null) "고른 중복 ${chosen.size}쌍 · ${times}회" else "고른 무시 ${chosen.size}쌍", MSType.tableStrong)
        if (open) SuppressReasonInput(reason, { reason = it }, placeholder = "고른 중복 모두에 남길 사유")
        else Txt("무시를 풀면 아직 겹치는 일정이 ‘처리할 중복’에 나타납니다.", MSType.caption, c.textSecondary)
        Row(verticalAlignment = Alignment.CenterVertically) {
            MSButton("고르기 해제", clear, kind = Btn.Plain, size = BtnSize.Sm)
            Spacer(Modifier.weight(1f))
            if (open) MSButton("${chosen.size}쌍 무시", {
                appState.write(
                    "중복 ${chosen.size}쌍이 무시됨",
                    then = {
                        clear()
                        appState.conflictPair = null
                    },
                ) { suppressDuplicates(chosen, reason) }
            }, kind = Btn.Primary, size = BtnSize.Sm, enabled = reason.isNotBlank())
            else MSButton("${chosen.size}쌍 무시 풀기", {
                confirmUnsuppress(appState, "고른 ${chosen.size}쌍의 중복 경고를 다시 표시하시겠습니까?", "중복 ${chosen.size}쌍 무시 해제 완료", chosen, clear)
            }, kind = Btn.Primary, size = BtnSize.Sm)
        }
    }
}

@Composable
private fun PairCard(on: Boolean, checked: Boolean, onCheck: () -> Unit, room: String, count: String?, a: String, b: String, sub: String, onClick: () -> Unit) {
    val c = LocalPalette.current
    val shape = MSShape.lg
    Column(
        Modifier.fillMaxWidth().interactive(onClick, shape, if (on) c.surfaceSelectedMuted else c.surface)
            .border(if (on) 2.dp else 1.dp, if (on) c.accent else c.line, shape).padding(MSSpace.lg),
        verticalArrangement = Arrangement.spacedBy(MSSpace.xxs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
            MSCheckbox(checked, onCheck)
            Txt(room, MSType.caption, c.textSecondary, Modifier.weight(1f), 1)
            if (count != null) MSBadge(count, Badge.Warning)
        }
        Txt(a, MSType.bodyStrong, maxLines = 1)
        Txt("↔ $b", MSType.bodyStrong, maxLines = 1)
        Txt(sub, MSType.caption, c.textSecondary, maxLines = 2)
    }
}

@Composable
private fun OpenDetail(
    appState: AppState, rooms: List<ClassroomDTO>, p: ConflictPair, a: RoomOccupancyDTO, b: RoomOccupancyDTO, ua: RoomUsageDTO, ub: RoomUsageDTO,
    suppressed: SuppressDuplicateOccupancyDTO? = null,
    /** ‘겹친 날짜 모두’를 셀 때 보는 중복. 처리할 중복이면 그 전부, 무시한 중복이면 이 쌍의 겹침이다. */
    related: List<ConflictDTO> = p.dates,
) {
    val c = LocalPalette.current
    var index by remember(p.ids, p.dates) { mutableStateOf(0) }
    val first = p.dates[index]
    val date = first.date
    val room = rooms.firstOrNull { it.id == first.classroomId }
    val overlapMinutes = (minOf(first.endTime1, first.endTime2).toSecondOfDay() - maxOf(first.startTime1, first.startTime2).toSecondOfDay()) / 60
    // 상대 사용과 여러 날 겹친 일정은 그 날짜 모두를 한꺼번에 옮기거나 휴강할 수 있다.
    fun daysOf(rule: RoomOccupancyDTO, other: RoomUsageDTO) = related.filter {
        it.occupancyId1 == rule.id && it.usageId2 == other.id || it.occupancyId2 == rule.id && it.usageId1 == other.id
    }.map { it.date }.plus(p.dates.map { it.date }).distinct().sorted()
    val sides = listOf(Side(a, ua, first.startTime1, first.endTime1, ub, daysOf(a, ub)), Side(b, ub, first.startTime2, first.endTime2, ua, daysOf(b, ua)))
    var allDays by remember(p.ids) { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().fadingVerticalScroll().padding(MSSpace.xxxl), verticalArrangement = Arrangement.spacedBy(MSSpace.xxl)) {
        Column(verticalArrangement = Arrangement.spacedBy(MSSpace.xs)) {
            Txt("${room?.name.orEmpty()} · ${date.label()}", MSType.caption, c.textSecondary)
            Txt("${quoted(ua.usageName, "과", "와")} ${quoted(ub.usageName, "이", "가")} 겹침", MSType.title2)
            Txt("겹치는 날짜 및 시간 · ${p.dates.size}회", MSType.tableStrong)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(MSSpace.sm), verticalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
                p.dates.forEachIndexed { i, item ->
                    val overlap = timeRange(maxOf(item.startTime1, item.startTime2), minOf(item.endTime1, item.endTime2))
                    MSChip("${item.date.short()} $overlap · ${rooms.find { it.id == item.classroomId }?.name}", index == i, { index = i })
                }
            }
        }
        if (suppressed != null) SuppressedDetail(appState, suppressed, ua, ub)
        Timeline(first, ua, ub, overlapMinutes)
        if (sides.any { it.days.size > 1 }) Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.md), verticalAlignment = Alignment.CenterVertically) {
            Txt("옮기기·삭제 범위", MSType.tableStrong)
            MSSegmented(listOf("고른 날짜만(${date.short()})", "상대와 겹친 날짜 모두"), if (allDays) 1 else 0, { allDays = it == 1 })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.xl)) { sides.forEach { SideCard(appState, it, first, allDays, Modifier.weight(1f)) } }
        if (suppressed == null) SuppressPanel(appState, p.ids)
    }
}

/**
 * 겹친 두 일정 중 한쪽([side])의 카드: 신청 정보와, 그 일정을 다른 강의실로 옮기거나 휴강·삭제하는 칸.
 * [allDays]이고 상대와 여러 날 겹쳤으면 겹친 날짜 모두가, 아니면 [first]의 날짜만 대상이다.
 */
@Composable
private fun SideCard(appState: AppState, side: Side, first: ConflictDTO, allDays: Boolean, modifier: Modifier) {
    val c = LocalPalette.current
    val date = first.date
    val rule = side.rule
    val u = side.usage
    val days = side.days
    val every = allDays && days.size > 1
    val daysText = days.take(3).joinToString(", ") { it.short() } + if (days.size > 3) " 외 ${days.size - 3}일" else ""
    MSPanel(modifier) {
        Column(Modifier.padding(MSSpace.xl), verticalArrangement = Arrangement.spacedBy(MSSpace.ml)) details@{
            // 1. 신청 정보: 유형, 이름, 일정(규칙과 기간·횟수), 그 밖의 정보
            MSTag(kindOf(u.usageType, u.isPending))
            Txt(u.usageName, MSType.title3)
            DlRow("일정") {
                Column {
                    Txt(rule.ruleLabel(), MSType.table.tnum())
                    Txt("${period(rule.startDate, rule.endDate)} · ${rule.occurrenceDates().count()}회", MSType.table.tnum(), c.textSecondary)
                }
            }
            UsageMetaRows(u, rule)
            // 2. 옮기거나 지울 날짜: 상대와 겹친 날짜 모두, 또는 고른 날짜와 그 시간
            Txt(if (every) "${quoted(side.other.usageName, "과", "와")} 겹친 ${days.size}회 · $daysText" else "${date.label()} · ${timeRange(side.start, side.end)}", MSType.tableStrong)
            // 3. 빈 강의실로 옮기기와 이 날짜 삭제 또는 겹친 날짜 모두 휴강. 대여불가 신청에는 이 칸이 없다([MoveBlock.BLOCK_USAGE]).
            val options = appState.screenData(rule.id, if (every) days else date) { if (every) moveOptions(rule.id, days) else moveOptions(rule.id, date) } ?: return@details
            if (options.blocked != MoveBlock.BLOCK_USAGE) key(rule.id, first, every) {
                val free = options.free
                val suitable = free.filter { it.id in options.suitable }
                Txt((if (every) "겹친 날짜 모두 비어 있는 강의실" else "이 일정 시간에 빈 강의실") + " ${free.size}곳 · 정원과 프로그램 충족 ${suitable.size}곳", MSType.caption, c.textSecondary)
                if (free.isNotEmpty()) MovePanel(appState, side, date, every, daysText, free, suitable, options.needsConfirm)
                if (!every) MSButton("이 날짜 삭제…", { appState.sheet = Sheet.Cancel(PeekTarget(u.id, rule.id, date)) }, size = BtnSize.Sm)
                else {
                    // 여러 날 겹치면 반복 일정이다. 그 날짜들만 휴강하고 다른 날짜는 그대로 둔다.
                    MSButton("겹친 ${days.size}회 모두 휴강…", {
                        appState.sheet = Sheet.Confirm("겹친 날짜를 모두 휴강하시겠습니까?", "${u.usageName} · $daysText\n다른 날짜의 일정은 그대로 유지됩니다.") {
                            appState.write("${u.usageName} · ${days.size}회 휴강 완료", then = { appState.conflictPair = null }) { cancelOccurrences(rule.id, days) }
                        }
                    }, size = BtnSize.Sm)
                }
            }
        }
    }
}

/**
 * 빈 강의실([free]) 중 하나로 일정을 옮기는 칸. 사유를 적어야 옮길 수 있다. [every]면 상대와 겹친 날짜 모두를, 아니면 [date]만 옮긴다.
 * [suitable]은 정원과 프로그램을 충족하는 강의실이다. [needsConfirm]이면 옮기기 전에 확인 창이 뜬다.
 */
@Composable
private fun MovePanel(
    appState: AppState, side: Side, date: LocalDate, every: Boolean, daysText: String,
    free: List<ClassroomDTO>, suitable: List<ClassroomDTO>, needsConfirm: Boolean,
) {
    val rule = side.rule
    val u = side.usage
    val days = side.days
    // 신청 인원: 일정에 적힌 인원, 없으면 신청의 인원
    val need = rule.headcount ?: u.headcount ?: 0
    var destination by remember { mutableStateOf<ClassroomId?>(null) }
    var note by remember { mutableStateOf("") }
    val target = free.find { it.id == destination }
    fun formatConflicts(errors: List<ConflictDTO>) = errors.joinToString("\n") { "${it.date.label()} · ${timeRange(it.startTime1, it.endTime1)} / ${timeRange(it.startTime2, it.endTime2)} 중복" }
    fun applyMove() {
        val r = target ?: return
        if (every) {
            appState.save("${u.usageName} ${days.size}회 → ${r.name}", then = { errors ->
                if (errors.isEmpty()) appState.conflictPair = null
                else appState.error = "겹치는 날짜가 있어 아무 날짜도 옮기지 않았습니다.\n" + formatConflicts(errors)
            }) { moveOccurrences(rule.id, days, r.id, note) }
        } else appState.save("${date.label()} · ${u.usageName} → ${r.name}", then = { errors ->
            if (errors.isEmpty()) {
                appState.day = date
                appState.go(View.Week, r.id)
                appState.monthView = false
                appState.peekWhat = PeekTarget(u.id, rule.id, date)
            } else appState.error = formatConflicts(errors)
        }) { moveOccurrence(rule.id, date, r.id, note) }
    }
    // 적용 단추: 정규수업([needsConfirm])이면 확인 창을 거쳐 옮긴다.
    fun confirmAndMove() {
        if (needsConfirm && target != null) appState.sheet = Sheet.Confirm(
            "정규수업을 이동하시겠습니까?",
            if (every) "${u.usageName} · ${quoted(side.other.usageName, "과", "와")} 겹친 ${days.size}회($daysText) → ${target.name}"
            else "${u.usageName} · ${date.label()} · ${timeRange(side.start, side.end)} → ${target.name}",
            ::applyMove,
        ) else applyMove()
    }
    // 강의실 목록의 한 줄: 이름·캠퍼스, 자리 수와 추천·정원 초과·프로그램 부족
    val roomOptions = free.map {
        val tag = when {
            it in suitable -> "추천"
            it.usableSeats < need -> "정원 초과"
            else -> "프로그램 부족"
        }
        classroomOptionLabel(it, "${it.seatsLabel} · $tag")
    }

    MSInput(note, { note = it }, Modifier.fillMaxWidth(), placeholder = if (every) "겹친 날짜를 모두 옮기는 사유" else "이 날짜만 이동하는 사유")
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
        MSSelect(target?.name ?: "강의실 옮기기", roomOptions, { destination = free[it].id }, Modifier.weight(1f))
        MSButton(if (every) "${days.size}회 적용" else "적용", ::confirmAndMove, enabled = target != null && note.isNotBlank(), kind = Btn.Primary, size = BtnSize.Sm)
    }
    if (target != null && target !in suitable) UnsuitableRoomNotes(target, need, u.usingPrograms)
}

/**
 * 옮길 강의실([target])이 정원이나 프로그램을 충족하지 않을 때의 안내. 위에서부터:
 *  1. 정원 초과: 신청 인원([need])이 쓸 수 있는 자리보다 많을 때. 고장 PC가 있으면 그 수와 쓸 수 있는 자리가 붙는다.
 *  2. 그 강의실의 운영 메모
 *  3. 미설치 프로그램: 신청에 필요한 프로그램([programs]) 중 그 강의실에 없는 것
 */
@Composable
private fun UnsuitableRoomNotes(target: ClassroomDTO, need: Int, programs: List<ProgramDTO>) {
    val c = LocalPalette.current
    if (need > target.usableSeats) {
        val broken = if (target.brokenSeats > 0) "(고장 PC ${target.brokenSeats}대 제외 ${target.usableSeats}명)" else ""
        Txt("정원 초과 · 신청 ${need}명 / 정원 ${target.capacity}명$broken", MSType.tableStrong, c.warningText)
    }
    target.note?.let { Txt("${target.name} 운영 메모: $it", MSType.table, c.warningText) }
    val missing = programs.filter { required -> target.programs.none { it.id == required.id } }
    if (missing.isNotEmpty()) Txt("미설치 프로그램 · ${missing.joinToString { it.name }}", MSType.table, c.warningText)
}

/** 처리할 중복 한 쌍([ids])을 사유와 함께 무시하는 칸. [ids]가 바뀌면 적던 사유가 비워진다. */
@Composable
private fun SuppressPanel(appState: AppState, ids: Pair<RoomOccupancyId, RoomOccupancyId>) {
    var reason by remember(ids) { mutableStateOf("") }
    MSPanel(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(MSSpace.xl), verticalArrangement = Arrangement.spacedBy(MSSpace.ml)) {
            Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.md), verticalAlignment = Alignment.CenterVertically) { Txt("사유 입력 후 무시", MSType.title3) }
            SuppressReasonInput(reason, { reason = it }, placeholder = "사유 (예: 기말고사 대체로 이날 자료구조 수업 없음)", spacing = MSSpace.ml) {
                MSButton("무시 확인", {
                    appState.write("두 일정의 중복이 무시됨", then = { appState.conflictPair = null }) { suppressDuplicate(ids.first, ids.second, reason) }
                }, kind = Btn.Primary, enabled = reason.isNotBlank())
            }
        }
    }
}

/** 두 일정의 시간 막대와 겹친 구간 */
@Composable
private fun Timeline(cf: ConflictDTO, ua: RoomUsageDTO, ub: RoomUsageDTO, overlapMinutes: Int) {
    val c = LocalPalette.current
    val startH = maxOf(0, minOf(cf.startTime1.hour, cf.startTime2.hour) - 1)
    val endH = minOf(24, maxOf(cf.endTime1.hour, cf.endTime2.hour) + 2)
    MSPanel(Modifier.fillMaxWidth()) {
        HorizontalTimeAxis(startH..endH, Modifier.fillMaxWidth().height(120.dp).padding(horizontal = MSSpace.xl, vertical = MSSpace.lg)) { axis ->
            val os = maxOf(cf.startTime1, cf.startTime2)
            val oe = minOf(cf.endTime1, cf.endTime2)
            // 겹친 구간: 대각선 줄무늬 바탕에 양옆으로만 굵은 선(디자인 ‘Conflicts’의 겹침 띠)
            Box(Modifier.offset(x = axis.x(os), y = 20.dp).width(axis.widthOf(os, oe)).height(60.dp).drawBehind {
                drawRect(c.surface)
                val stripe = 4.dp.toPx()
                // 줄무늬 한 벌(색 4 + 바탕 4)의 가로 간격. 45도로 기울어 있어 √2배가 된다.
                val step = stripe * 2 * 1.4142135f
                clipRect {
                    var from = -size.height
                    while (from < size.width) {
                        drawLine(c.warningTint, Offset(from, size.height), Offset(from + size.height, 0f), stripe)
                        from += step
                    }
                }
                val edge = 2.dp.toPx()
                drawRect(c.warningStrong, Offset.Zero, Size(edge, size.height))
                drawRect(c.warningStrong, Offset(size.width - edge, 0f), Size(edge, size.height))
            })
            listOf(Triple(cf.startTime1, cf.endTime1, ua), Triple(cf.startTime2, cf.endTime2, ub)).forEachIndexed { i, (st, et, u) ->
                val k = c.of(kindOf(u.usageType, u.isPending))
                Box(Modifier.offset(x = axis.x(st), y = 26.dp + 26.dp * i).size(axis.widthOf(st, et), 22.dp).kindTile(k).padding(start = tilePaddingStart(), end = MSSpace.sm), contentAlignment = Alignment.CenterStart) {
                    Txt("${u.usageName}  ${timeRange(st, et)}", MSType.blockTitle.tnum(), k.fg, maxLines = 1)
                }
            }
            Txt("${overlapMinutes}분 겹침", MSType.caption.copy(fontWeight = FontWeight.Bold), c.warningText, Modifier.offset(x = axis.x(os), y = 84.dp))
        }
    }
}

@Composable
private fun SuppressedDetail(appState: AppState, suppression: SuppressDuplicateOccupancyDTO, ua: RoomUsageDTO?, ub: RoomUsageDTO?) {
    val c = LocalPalette.current
    Column(Modifier.fillMaxWidth().padding(MSSpace.xl), verticalArrangement = Arrangement.spacedBy(MSSpace.ml)) {
        Txt("${quoted(ua?.usageName.orEmpty(), "과", "와")} ‘${ub?.usageName.orEmpty()}’의 중복이 무시됨", MSType.title2)
        var reason by remember(suppression) { mutableStateOf(suppression.reason) }
        MSInput(reason, { reason = it }, Modifier.fillMaxWidth(), placeholder = "중복 무시 사유")
        MSButton("사유 변경 확인", {
            appState.write("무시 사유 변경 완료") { suppressDuplicate(suppression.occupancyId1, suppression.occupancyId2, reason) }
        }, kind = Btn.Primary, enabled = reason.isNotBlank() && reason.trim() != suppression.reason)
        Row {
            Spacer(Modifier.weight(1f))
            MSButton("무시 풀기", {
                confirmUnsuppress(appState, "이 두 일정의 중복 경고를 다시 표시하시겠습니까?", "중복 무시 해제 완료", listOf(suppression.occupancyId1 to suppression.occupancyId2))
            })
        }
        Txt("무시를 해제하면 아직 겹치는 일정이 ‘처리할 중복’에 나타납니다.", MSType.table, c.textSecondary)
    }
}