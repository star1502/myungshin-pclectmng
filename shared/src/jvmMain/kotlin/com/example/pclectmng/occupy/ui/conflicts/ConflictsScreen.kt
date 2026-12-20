package com.example.pclectmng.occupy.ui.conflicts

import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.geometry.Size
import com.example.pclectmng.occupy.ui.common.fadingVerticalScroll
import com.example.pclectmng.occupy.ui.common.tnum

import com.example.pclectmng.occupy.format.short

import com.example.pclectmng.occupy.ui.common.ruleLabel

import com.example.pclectmng.occupy.ui.common.of

import com.example.pclectmng.occupy.format.label

import com.example.pclectmng.occupy.ui.common.kindTile

import com.example.pclectmng.occupy.ui.common.interactive

import com.example.pclectmng.occupy.ui.common.screenData

import com.example.pclectmng.occupy.DTO.MoveBlock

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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.ui.common.MSSelect
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.key
import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.ConflictDTO
import com.example.pclectmng.occupy.DTO.RoomOccupancyDTO
import com.example.pclectmng.occupy.model.RoomOccupancyId
import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.DTO.SuppressDuplicateOccupancyDTO
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.common.Badge
import com.example.pclectmng.occupy.ui.common.Btn
import com.example.pclectmng.occupy.ui.common.BtnSize
import com.example.pclectmng.occupy.ui.common.MSBadge
import com.example.pclectmng.occupy.ui.common.MSButton
import com.example.pclectmng.occupy.ui.common.MSChip
import com.example.pclectmng.occupy.ui.common.MSCheckbox
import com.example.pclectmng.occupy.ui.common.MSDivider
import com.example.pclectmng.occupy.ui.common.MSEmpty
import com.example.pclectmng.occupy.ui.common.MSInput
import com.example.pclectmng.occupy.ui.common.MSPanel
import com.example.pclectmng.occupy.ui.common.MSSegmented
import com.example.pclectmng.occupy.ui.common.MSTag
import com.example.pclectmng.occupy.ui.common.MSType
import com.example.pclectmng.occupy.ui.common.DlRow
import com.example.pclectmng.occupy.ui.common.LocalPalette
import com.example.pclectmng.occupy.ui.common.Txt
import com.example.pclectmng.occupy.model.kindOf
import com.example.pclectmng.occupy.ui.common.tilePaddingStart
import com.example.pclectmng.occupy.format.period
import com.example.pclectmng.occupy.ui.common.phone
import com.example.pclectmng.occupy.ui.common.quoted
import com.example.pclectmng.occupy.ui.common.timeRange
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import com.example.pclectmng.occupy.ui.common.MSStroke
import com.example.pclectmng.occupy.ui.common.MSSpace
import com.example.pclectmng.occupy.ui.common.MSShape

/** 일정 쌍 하나의 중복(여러 날짜에 걸칠 수 있다) */
private class ConflictPair(val ids: Pair<RoomOccupancyId, RoomOccupancyId>, val dates: List<ConflictDTO>)

/**
 * 겹친 두 일정 중 한쪽. [start]·[end]는 겹친 날짜의 실제 시간이다. 그 날짜에 변경이 걸려 있으면 규칙의 시간과 다르다.
 * [days]는 이 일정이 상대 사용([other])의 어느 일정과든 겹친 날짜 모두다. 상대가 요일마다 줄을 나눈 신청이면 쌍 하나의 날짜보다 많다.
 */
private class Side(val rule: RoomOccupancyDTO, val usage: RoomUsageDTO, val start: LocalTime, val end: LocalTime, val other: RoomUsageDTO, val days: List<LocalDate>)

/** 중복을 무시할 때 고를 수 있는 사유 예시. 여러 쌍을 한꺼번에 무시할 때와 한 쌍을 무시할 때 같은 목록을 쓴다. */
private val IgnoreReasonPresets = listOf("해당일 휴강", "조기 종강", "합반 수업", "공동 시험")

/** 중복: 처리할 것·무시한 것 */
@Composable
fun ConflictsScreen(appState: AppState, rooms: List<ClassroomDTO>, conflicts: List<ConflictDTO>) {
    val c = LocalPalette.current
    val (ignores, rules, usages) = appState.screenData(conflicts) {
        val ignores = overlapIgnores()
        val rules = allOccupancies().associateBy { it.id }
        val ids = (conflicts.flatMap { listOf(it.usageId1, it.usageId2) } +
            ignores.flatMap { listOf(it.occupancyId1, it.occupancyId2) }.mapNotNull { rules[it]?.usageId }).distinct()
        val usages = if (ids.isEmpty()) emptyMap() else selectedUsages(ids).associateBy { it.id }
        Triple(ignores, rules, usages)
    } ?: return
    fun usageOf(occupancyId: RoomOccupancyId) = rules[occupancyId]?.let { usages[it.usageId] }
    var tab by remember { mutableStateOf(0) }
    // 목록을 이름으로 좁히고, 체크한 쌍을 한꺼번에 처리한다. 탭을 바꾸면 둘 다 비운다.
    var query by remember { mutableStateOf("") }
    var checked by remember { mutableStateOf(setOf<Pair<RoomOccupancyId, RoomOccupancyId>>()) }
    val roomName = rooms.associate { it.id to it.name }
    fun matches(ids: Pair<RoomOccupancyId, RoomOccupancyId>, conflictRooms: List<ClassroomId> = emptyList()): Boolean {
        val q = query.trim()
        if (q.isEmpty()) return true
        val roomIds = (conflictRooms + listOfNotNull(ids.first, ids.second).flatMap { id ->
            val r = rules[id] ?: return@flatMap emptyList()
            listOf(r.classroomId) + r.deltas.mapNotNull { it.newClassroomId }
        }).distinct()
        val roomNames = roomIds.mapNotNull { roomName[it] }
        return (listOfNotNull(usageOf(ids.first)?.usageName, usageOf(ids.second)?.usageName) + roomNames)
            .any { it.contains(q, ignoreCase = true) }
    }

    val allOpen = conflicts.groupBy { it.occupancyId1 to it.occupancyId2 }.map { (k, v) -> ConflictPair(k, v.sortedBy { it.date }) }
        .sortedBy { it.dates.first().date }
    val open = allOpen.filter { matches(it.ids, it.dates.map { d -> d.classroomId }) }
    val shownIgnores = ignores.filter { matches(it.occupancyId1 to it.occupancyId2) }
    val shown = if (tab == 0) open.map { it.ids } else shownIgnores.map { it.occupancyId1 to it.occupancyId2 }
    // 목록에서 사라졌거나 찾기로 가려진 쌍은 처리하지 않는다.
    val chosen = shown.filter { it in checked }
    fun toggle(ids: Pair<RoomOccupancyId, RoomOccupancyId>) { checked = if (ids in checked) checked - ids else checked + ids }
    val selected = appState.conflictPair

    Column(Modifier.fillMaxSize().background(c.surface)) {
        Row(Modifier.fillMaxWidth().padding(start = MSSpace.xxxl, end = MSSpace.xxxl, top = MSSpace.xs, bottom = MSSpace.lg), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.xl)) {
            Txt("중복", MSType.title1)
            MSSegmented(listOf("처리할 중복 ${allOpen.size}", "무시한 중복 ${ignores.size}"), tab, {
                tab = it
                appState.conflictPair = null
                checked = emptySet()
            }, large = true)
        }
        MSDivider(color = c.line)
        Row(Modifier.weight(1f)) {
            // 왼쪽: 쌍 목록
            Column(
                Modifier.width(320.dp).fillMaxHeight().background(c.surfaceWindow)
                    .drawBehind { drawLine(c.line, Offset(size.width, 0f), Offset(size.width, size.height), 1f) },
            ) {
                if (allOpen.isNotEmpty() || ignores.isNotEmpty()) {
                    Column(Modifier.fillMaxWidth().padding(start = MSSpace.lg, end = MSSpace.lg, top = MSSpace.lg), verticalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
                        MSInput(query, { query = it }, Modifier.fillMaxWidth(), placeholder = "사용 이름·강의실로 찾기", leading = com.example.pclectmng.occupy.ui.common.Lucide.search)
                        if (shown.isNotEmpty()) {
                            val all = chosen.size == shown.size
                            MSCheckbox(if (chosen.isEmpty()) false else if (all) true else null, {
                                checked = if (all) checked - shown.toSet() else checked + shown
                            }, "보이는 ${shown.size}쌍 모두 고르기")
                        }
                    }
                }
                Column(
                    Modifier.weight(1f).fillMaxWidth().fadingVerticalScroll().padding(MSSpace.lg),
                    verticalArrangement = Arrangement.spacedBy(MSSpace.md),
                ) {
                    if (tab == 0) {
                        Txt("가까운 날짜순으로 정렬됨/정원 초과 및 프로그램 없음 안내는 등록 시 표출됨", MSType.caption, c.textSecondary)
                        if (allOpen.isEmpty()) MSEmpty("처리할 중복이 없음", "겹치는 일정이 생기면 여기에 표시됩니다.", icon = com.example.pclectmng.occupy.ui.common.Lucide.circleCheck)
                        else if (open.isEmpty()) MSEmpty("찾는 중복이 없음", "다른 이름으로 찾아보세요.", icon = com.example.pclectmng.occupy.ui.common.Lucide.search)
                        open.forEach { p ->
                            val first = p.dates.first()
                            PairCard(
                                on = selected == p.ids || (selected == null && p == open.first()),
                                checked = p.ids in checked,
                                onCheck = { toggle(p.ids) },
                                room = roomName[first.classroomId].orEmpty(),
                                count = "${p.dates.size}회",
                                a = usageOf(p.ids.first)?.usageName.orEmpty(),
                                b = usageOf(p.ids.second)?.usageName.orEmpty(),
                                sub = "${p.dates.take(3).joinToString(", ") { it.date.short() }}${if (p.dates.size > 3) " 외" else ""} · ${timeRange(first.startTime1, first.endTime1)}",
                            ) { appState.conflictPair = p.ids }
                        }
                    } else {
                        if (ignores.isEmpty()) MSEmpty("무시한 중복이 없음", "사유를 쓰고 무시한 중복이 표시됩니다.", icon = com.example.pclectmng.occupy.ui.common.Lucide.eyeOff)
                        else if (shownIgnores.isEmpty()) MSEmpty("찾는 중복이 없음", "다른 이름으로 찾아보세요.", icon = com.example.pclectmng.occupy.ui.common.Lucide.search)
                        shownIgnores.forEach { ig ->
                            val ids = ig.occupancyId1 to ig.occupancyId2
                            PairCard(
                                on = selected == ids || (selected == null && ig == shownIgnores.first()),
                                checked = ids in checked,
                                onCheck = { toggle(ids) },
                                room = rules[ig.occupancyId1]?.let { roomName[it.classroomId] }.orEmpty(),
                                count = null,
                                a = usageOf(ig.occupancyId1)?.usageName.orEmpty(),
                                b = usageOf(ig.occupancyId2)?.usageName.orEmpty(),
                                sub = "사유: ${ig.reason}",
                            ) { appState.conflictPair = ids }
                        }
                    }
                }
                if (chosen.isNotEmpty()) {
                    val times = if (tab == 0) open.filter { it.ids in chosen }.sumOf { it.dates.size } else null
                    BulkBar(appState, tab == 0, chosen, times) { checked = emptySet() }
                }
            }
            // 오른쪽: 상세
            Box(Modifier.weight(1f).fillMaxHeight()) {
                if (tab == 0) {
                    val p = open.firstOrNull { it.ids == selected } ?: open.firstOrNull()
                    val a = p?.let { rules[it.ids.first] }
                    val b = p?.let { rules[it.ids.second] }
                    val ua = p?.let { usageOf(it.ids.first) }
                    val ub = p?.let { usageOf(it.ids.second) }
                    if (p != null && a != null && b != null && ua != null && ub != null) {
                        OpenDetail(appState, rooms, p, a, b, ua, ub, related = conflicts)
                    }
                } else {
                    val ig = shownIgnores.firstOrNull { (it.occupancyId1 to it.occupancyId2) == selected } ?: shownIgnores.firstOrNull()
                    if (ig != null) {
                        val ids = ig.occupancyId1 to ig.occupancyId2
                        val dates = appState.screenData(ids) {
                            allOverlaps().filter { it.occupancyId1 == ids.first && it.occupancyId2 == ids.second }.sortedBy { it.date }
                        } ?: return@Box
                        val a = rules[ids.first]
                        val b = rules[ids.second]
                        val ua = usageOf(ids.first)
                        val ub = usageOf(ids.second)
                        if (dates.isNotEmpty() && a != null && b != null && ua != null && ub != null) {
                            OpenDetail(appState, rooms, ConflictPair(ids, dates), a, b, ua, ub, ig)
                        } else IgnoredDetail(appState, ig, ua, ub)
                    }
                }
            }
        }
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
        Modifier.fillMaxWidth().background(c.surface)
            .drawBehind { drawLine(c.line, Offset(0f, 0f), Offset(size.width, 0f), 1f) }
            .padding(MSSpace.lg),
        verticalArrangement = Arrangement.spacedBy(MSSpace.sm),
    ) {
        Txt(if (times != null) "고른 중복 ${chosen.size}쌍 · ${times}회" else "고른 무시 ${chosen.size}쌍", MSType.tableStrong)
        if (open) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(MSSpace.sm), verticalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
                IgnoreReasonPresets.forEach { preset ->
                    MSChip(preset, reason == preset, { reason = if (reason == preset) "" else preset })
                }
            }
            MSInput(reason, { reason = it }, Modifier.fillMaxWidth(), placeholder = "고른 중복 모두에 남길 사유")
        } else {
            Txt("무시를 풀면 아직 겹치는 일정이 ‘처리할 중복’에 나타납니다.", MSType.caption, c.textSecondary)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            MSButton("고르기 해제", clear, kind = Btn.Plain, size = BtnSize.Sm)
            Spacer(Modifier.weight(1f))
            if (open) {
                MSButton("${chosen.size}쌍 무시", {
                    appState.write("중복 ${chosen.size}쌍이 무시됨", then = { clear(); appState.conflictPair = null }) { ignoreOverlaps(chosen, reason) }
                }, kind = Btn.Primary, size = BtnSize.Sm, enabled = reason.isNotBlank())
            } else {
                MSButton("${chosen.size}쌍 무시 풀기", {
                    appState.sheet = com.example.pclectmng.occupy.ui.Sheet.Confirm("중복 무시 해제", "고른 ${chosen.size}쌍의 중복 경고를 다시 표시하시겠습니까?") {
                        appState.write("중복 ${chosen.size}쌍 무시 해제 완료", then = { clear(); appState.conflictPair = null }) { unignoreOverlaps(chosen) }
                    }
                }, kind = Btn.Primary, size = BtnSize.Sm)
            }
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
    ignored: SuppressDuplicateOccupancyDTO? = null,
    /** ‘겹친 날짜 모두’를 셀 때 보는 중복. 처리할 중복이면 그 전부, 무시한 중복이면 이 쌍의 겹침이다. */
    related: List<ConflictDTO> = p.dates,
) {
    val c = LocalPalette.current
    var index by remember(p.ids, p.dates) { mutableStateOf(0) }
    val first = p.dates[index]
    val date = first.date
    var reason by remember(p.ids) { mutableStateOf("") }
    val room = rooms.firstOrNull { it.id == first.classroomId }
    val overlapMinutes = (minOf(first.endTime1, first.endTime2).toSecondOfDay() - maxOf(first.startTime1, first.startTime2).toSecondOfDay()) / 60
    // 상대 사용과 여러 날 겹친 일정은 그 날짜 모두를 한꺼번에 옮기거나 휴강할 수 있다.
    fun daysOf(rule: RoomOccupancyDTO, other: RoomUsageDTO) = related.filter {
        it.occupancyId1 == rule.id && it.usageId2 == other.id || it.occupancyId2 == rule.id && it.usageId1 == other.id
    }.map { it.date }.plus(p.dates.map { it.date }).distinct().sorted()
    val sides = listOf(
        Side(a, ua, first.startTime1, first.endTime1, ub, daysOf(a, ub)),
        Side(b, ub, first.startTime2, first.endTime2, ua, daysOf(b, ua)),
    )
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
        if (ignored != null) IgnoredDetail(appState, ignored, ua, ub)
        Timeline(first, ua, ub, overlapMinutes)
        if (sides.any { it.days.size > 1 }) Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.md), verticalAlignment = Alignment.CenterVertically) {
            Txt("옮기기·삭제 범위", MSType.tableStrong)
            MSSegmented(listOf("고른 날짜만(${date.short()})", "상대와 겹친 날짜 모두"), if (allDays) 1 else 0, { allDays = it == 1 })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.xl)) {
            sides.forEach { side ->
                val rule = side.rule
                val u = side.usage
                val days = side.days
                val every = allDays && days.size > 1
                val daysText = days.take(3).joinToString(", ") { it.short() } + if (days.size > 3) " 외 ${days.size - 3}일" else ""
                MSPanel(Modifier.weight(1f)) {
                    Column(Modifier.padding(MSSpace.xl), verticalArrangement = Arrangement.spacedBy(MSSpace.ml)) details@{
                        MSTag(kindOf(u.usageType, u.isPending))
                        Txt(u.usageName, MSType.title3)
                        DlRow("일정") {
                            Column {
                                Txt(rule.ruleLabel(), MSType.table.tnum())
                                Txt("${period(rule.startDate, rule.endDate)} · ${rule.occurrenceDates().count()}회", MSType.table.tnum(), c.textSecondary)
                            }
                        }
                        DlRow("사용자", listOfNotNull(u.userName, u.department).joinToString(" · "))
                        u.applicantName?.let { DlRow("신청서 작성자", it) }
                        DlRow("연락처", phone(u.userContact))
                        DlRow("인원", (rule.headcount ?: u.headcount)?.let { "${it}명" } ?: "미기재")
                        Txt(
                            if (every) "${quoted(side.other.usageName, "과", "와")} 겹친 ${days.size}회 · $daysText" else "${date.label()} · ${timeRange(side.start, side.end)}",
                            MSType.tableStrong,
                        )
                        val options = appState.screenData(rule.id, if (every) days else date) {
                            if (every) moveOptions(rule.id, days) else moveOptions(rule.id, date)
                        } ?: return@details
                        if (options.blocked != MoveBlock.BLOCK_USAGE) key(rule.id, first, every) {
                            val free = options.free
                            val suitable = free.filter { it.id in options.suitable }
                            Txt(
                                (if (every) "겹친 날짜 모두 비어 있는 강의실" else "이 일정 시간에 빈 강의실") + " ${free.size}곳 · 정원과 프로그램 충족 ${suitable.size}곳",
                                MSType.caption, c.textSecondary,
                            )
                            if (free.isNotEmpty()) {
                                var destination by remember { mutableStateOf<ClassroomId?>(null) }
                                var note by remember { mutableStateOf("") }
                                val target = free.find { it.id == destination }
                                fun applyMove() {
                                    val r = target ?: return
                                    if (every) {
                                        appState.save("${u.usageName} ${days.size}회 → ${r.name}", then = { errors ->
                                            if (errors.isEmpty()) appState.conflictPair = null
                                            else appState.error = "겹치는 날짜가 있어 아무 날짜도 옮기지 않았습니다.\n" + errors.joinToString("\n") {
                                                "${it.date.label()} · ${timeRange(it.startTime1, it.endTime1)} / ${timeRange(it.startTime2, it.endTime2)} 중복"
                                            }
                                        }) {
                                            moveOccurrences(rule.id, days, r.id, note)
                                        }
                                        return
                                    }
                                    appState.save("${date.label()} · ${u.usageName} → ${r.name}", then = { errors ->
                                        if (errors.isEmpty()) {
                                            appState.day = date
                                            appState.go(com.example.pclectmng.occupy.ui.View.Week, r.id)
                                            appState.monthView = false
                                            appState.peekWhat = com.example.pclectmng.occupy.ui.PeekTarget(u.id, rule.id, date)
                                        } else appState.error = errors.joinToString("\n") {
                                            "${it.date.label()} · ${timeRange(it.startTime1, it.endTime1)} / ${timeRange(it.startTime2, it.endTime2)} 중복"
                                        }
                                    }) {
                                        moveOccurrence(rule.id, date, r.id, note)
                                    }
                                }
                                MSInput(note, { note = it }, Modifier.fillMaxWidth(), placeholder = if (every) "겹친 날짜를 모두 옮기는 사유" else "이 날짜만 이동하는 사유")
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
                                    MSSelect(target?.name ?: "강의실 옮기기", free.map {
                                        "${it.name} · ${it.campus.label} · ${it.seatsLabel}" + when {
                                            it in suitable -> " · 추천"
                                            it.usableSeats < (rule.headcount ?: u.headcount ?: 0) -> " · 정원 초과"
                                            else -> " · 프로그램 부족"
                                        }
                                    }, { destination = free[it].id }, Modifier.weight(1f))
                                    MSButton(if (every) "${days.size}회 적용" else "적용", {
                                        if (options.needsConfirm && target != null) {
                                            appState.sheet = com.example.pclectmng.occupy.ui.Sheet.Confirm(
                                                "정규수업을 이동하시겠습니까?",
                                                if (every) "${u.usageName} · ${quoted(side.other.usageName, "과", "와")} 겹친 ${days.size}회($daysText) → ${target.name}"
                                                else "${u.usageName} · ${date.label()} · ${timeRange(side.start, side.end)} → ${target.name}",
                                                ::applyMove,
                                            )
                                        } else applyMove()
                                    }, enabled = target != null && note.isNotBlank(), kind = Btn.Primary, size = BtnSize.Sm)
                                }
                                if (target != null && target !in suitable) {
                                    val need = rule.headcount ?: u.headcount ?: 0
                                    if (need > target.usableSeats) {
                                        val broken = if (target.brokenSeats > 0) "(고장 PC ${target.brokenSeats}대 제외 ${target.usableSeats}명)" else ""
                                        Txt("정원 초과 · 신청 ${need}명 / 정원 ${target.capacity}명$broken", MSType.tableStrong, c.warningText)
                                    }
                                    target.note?.let { Txt("${target.name} 운영 메모: $it", MSType.table, c.warningText) }
                                    val missing = u.usingPrograms.filter { required -> target.programs.none { it.id == required.id } }
                                    if (missing.isNotEmpty()) {
                                        Txt("미설치 프로그램 · ${missing.joinToString { it.name }}", MSType.table, c.warningText)
                                    }
                                }
                            }
                            if (!every) {
                                MSButton("이 날짜 삭제…", {
                                    appState.sheet = com.example.pclectmng.occupy.ui.Sheet.Cancel(com.example.pclectmng.occupy.ui.PeekTarget(u.id, rule.id, date))
                                }, size = BtnSize.Sm)
                            } else {
                                // 여러 날 겹치면 반복 일정이다. 그 날짜들만 휴강하고 다른 날짜는 그대로 둔다.
                                MSButton("겹친 ${days.size}회 모두 휴강…", {
                                    appState.sheet = com.example.pclectmng.occupy.ui.Sheet.Confirm(
                                        "겹친 날짜를 모두 휴강하시겠습니까?",
                                        "${u.usageName} · $daysText\n다른 날짜의 일정은 그대로 유지됩니다.",
                                    ) {
                                        appState.write("${u.usageName} · ${days.size}회 휴강 완료", then = { appState.conflictPair = null }) {
                                            cancelOccurrences(rule.id, days)
                                        }
                                    }
                                }, size = BtnSize.Sm)
                            }
                        }
                    }
                }
            }
        }
        if (ignored == null) MSPanel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(MSSpace.xl), verticalArrangement = Arrangement.spacedBy(MSSpace.ml)) {
                Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.md), verticalAlignment = Alignment.CenterVertically) {
                    Txt("사유 입력 후 무시", MSType.title3)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
                    IgnoreReasonPresets.forEach { preset ->
                        MSChip(preset, reason == preset, { reason = if (reason == preset) "" else preset })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.md), verticalAlignment = Alignment.CenterVertically) {
                    MSInput(reason, { reason = it }, Modifier.weight(1f), placeholder = "사유 (예: 기말고사 대체로 이날 자료구조 수업 없음)")
                    MSButton("무시 확인", {
                        appState.write("두 일정의 중복이 무시됨", then = { appState.conflictPair = null }) { ignoreOverlap(p.ids.first, p.ids.second, reason) }
                    }, kind = Btn.Primary, enabled = reason.isNotBlank())
                }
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
    val span = (endH - startH).toFloat()
    MSPanel(Modifier.fillMaxWidth()) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(120.dp).padding(horizontal = MSSpace.xl, vertical = MSSpace.lg)) {
            fun x(t: kotlinx.datetime.LocalTime) = maxWidth * ((t.toSecondOfDay() / 3600f - startH) / span)
            for (h in startH until endH) {
                Box(Modifier.offset(x = maxWidth * ((h - startH) / span)).width(1.dp).fillMaxHeight().background(c.lineSubtle))
                Txt("%02d:00".format(h), MSType.caption.tnum(), c.textSecondary, Modifier.offset(x = maxWidth * ((h - startH) / span) + 4.dp))
            }
            val os = maxOf(cf.startTime1, cf.startTime2)
            val oe = minOf(cf.endTime1, cf.endTime2)
            // 겹친 구간: 대각선 줄무늬 바탕에 양옆으로만 굵은 선(디자인 ‘Conflicts’의 겹침 띠)
            Box(Modifier.offset(x = x(os), y = 20.dp).width(x(oe) - x(os)).height(60.dp).drawBehind {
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
                Box(
                    Modifier.offset(x = x(st), y = 26.dp + 26.dp * i).size(x(et) - x(st), 22.dp)
                        .kindTile(k).padding(start = tilePaddingStart(), end = MSSpace.sm),
                    contentAlignment = Alignment.CenterStart,
                ) { Txt("${u.usageName}  ${timeRange(st, et)}", MSType.blockTitle.tnum(), k.fg, maxLines = 1) }
            }
            Txt("${overlapMinutes}분 겹침", MSType.caption.copy(fontWeight = FontWeight.Bold), c.warningText, Modifier.offset(x = x(os), y = 84.dp))
        }
    }
}

@Composable
private fun IgnoredDetail(appState: AppState, ig: SuppressDuplicateOccupancyDTO, ua: RoomUsageDTO?, ub: RoomUsageDTO?) {
    val c = LocalPalette.current
    Column(Modifier.fillMaxWidth().padding(MSSpace.xl), verticalArrangement = Arrangement.spacedBy(MSSpace.ml)) {
        Txt("${quoted(ua?.usageName.orEmpty(), "과", "와")} ‘${ub?.usageName.orEmpty()}’의 중복이 무시됨", MSType.title2)
        var reason by remember(ig) { mutableStateOf(ig.reason) }
        MSInput(reason, { reason = it }, Modifier.fillMaxWidth(), placeholder = "중복 무시 사유")
        MSButton("사유 변경 확인", {
            appState.write("무시 사유 변경 완료") { ignoreOverlap(ig.occupancyId1, ig.occupancyId2, reason) }
        }, kind = Btn.Primary, enabled = reason.isNotBlank() && reason.trim() != ig.reason)
        Row {
            Spacer(Modifier.weight(1f))
            MSButton("무시 풀기", {
                appState.sheet = com.example.pclectmng.occupy.ui.Sheet.Confirm("중복 무시 해제", "이 두 일정의 중복 경고를 다시 표시하시겠습니까?") {
                    appState.write("중복 무시 해제 완료", then = { appState.conflictPair = null }) { unignoreOverlap(ig.occupancyId1, ig.occupancyId2) }
                }
            })
        }
        Txt("무시를 해제하면 아직 겹치는 일정이 ‘처리할 중복’에 나타납니다.", MSType.table, c.textSecondary)
    }
}
