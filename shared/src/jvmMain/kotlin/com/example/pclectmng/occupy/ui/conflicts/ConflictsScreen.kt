package com.example.pclectmng.occupy.ui.conflicts

import com.example.pclectmng.occupy.ui.tour.tourTarget
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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

/** 화면에 필요한 것: 학기의 사유 있는 중복, 일정, 사용, 사유 있는 중복마다 실제로 겹친 날짜(날짜순) */
private data class SuppressedData(
    val suppressions: List<SuppressDuplicateOccupancyDTO>,
    val rules: Map<RoomOccupancyId, RoomOccupancyDTO>,
    val usages: Map<RoomUsageId, RoomUsageDTO>,
    val overlaps: Map<Pair<RoomOccupancyId, RoomOccupancyId>, List<ConflictDTO>>,
)

/** 겹친 구간(두 시간 중 늦은 시작~이른 끝) */
private fun ConflictDTO.overlapRange(): String = timeRange(maxOf(startTime1, startTime2), minOf(endTime1, endTime2))

/**
 * 겹친 두 일정 중 한쪽. [index]는 쌍 안에서의 순서(0: 첫째, 1: 둘째)로, 겹친 날짜의 시간을 [ConflictDTO]에서 꺼낼 때 쓴다.
 * [days]는 이 일정이 상대 사용([other])의 어느 일정과든 겹친 날짜 모두다. 상대가 요일마다 줄을 나눈 신청이면 쌍 하나의 날짜보다 많다.
 */
private class Side(val index: Int, val rule: RoomOccupancyDTO, val usage: RoomUsageDTO, val other: RoomUsageDTO, val days: List<LocalDate>) {
    /** [cf] 날짜의 이 일정 시간. 그 날짜에 변경이 걸려 있으면 규칙의 시간과 다르다. */
    fun timesOf(cf: ConflictDTO): Pair<LocalTime, LocalTime> = if (index == 0) cf.startTime1 to cf.endTime1 else cf.startTime2 to cf.endTime2
}

/** 중복을 어떻게 처리할지: 첫째·둘째 옮기기, 첫째·둘째 휴강, 사유 입력. [side]는 옮기거나 휴강할 쪽(쌍 안의 순서)이다. */
private enum class Decision(val side: Int?, val move: Boolean) {
    MoveFirst(0, true), MoveSecond(1, true), CancelFirst(0, false), CancelSecond(1, false), Keep(null, false);

    companion object {
        fun move(side: Int) = if (side == 0) MoveFirst else MoveSecond
        fun cancel(side: Int) = if (side == 0) CancelFirst else CancelSecond
    }
}

/** 사유 있는 중복의 사유를 고르는 칸과 사유를 지우는 확인 창에 함께 쓰는 문장 */
private const val BackToOpen = "사유를 삭제하면 아직 겹치는 일정이 ‘사유 없는 중복’으로 돌아갑니다."

/** 처리할 범위 칸에서 날짜 열·상태 열의 너비와 고르기 열의 너비 */
private val ScopeDateColumn = 120.dp
private val ScopeStatusColumn = 136.dp
private val ScopePickColumn = 36.dp

/** 두 사용 비교 표에서 항목 이름 열의 너비 */
private val CompareLabelColumn = 72.dp

/** 선택된 학기의 전체 기간. 학기가 없으면 null */
private fun OccupyApi.periodOf(id: SemesterId?) = semesters().firstOrNull { it.id == id }?.wholePeriod

/** 두 시간 구간이 겹친 분 */
private fun overlapMinutes(cf: ConflictDTO): Int =
    (minOf(cf.endTime1, cf.endTime2).toSecondOfDay() - maxOf(cf.startTime1, cf.startTime2).toSecondOfDay()) / 60

/** 겹친 길이: 한 시간이 안 되면 `50분`, 넘으면 `9시간`, `1시간 15분` */
private fun overlapLabel(minutes: Int): String = when {
    minutes < 60 -> "${minutes}분"
    minutes % 60 == 0 -> "${minutes / 60}시간"
    else -> "${minutes / 60}시간 ${minutes % 60}분"
}

/**
 * 중복(디자인 ‘중복 — 결정 하나만 묻기’): 사유 없는 중복·사유 있는 중복. [conflicts]는 선택된 학기의 사유 없는 중복이다.
 * 사유 있는 중복도 그 학기에 겹친 날짜가 있는 쌍만 나온다. 더는 겹치지 않는 쌍은 어느 한쪽 신청의 학기로 정한다.
 * 이 화면의 머리 줄에는 내보내기·사용 등록 버튼을 두지 않는다.
 */
@Composable
fun ConflictsScreen(appState: AppState, rooms: List<ClassroomDTO>, conflicts: List<ConflictDTO>) {
    val c = LocalPalette.current
    val semesterId = appState.semesterId
    val (suppressions, rules, usages, overlaps) = appState.screenData(conflicts, semesterId) {
        val suppressions = suppressDuplicateOccupancies()
        val rules = allOccupancies().associateBy { it.id }
        val ids = (conflicts.flatMap { listOf(it.usageId1, it.usageId2) } + suppressions.flatMap { listOf(it.occupancyId1, it.occupancyId2) }.mapNotNull { rules[it]?.usageId }).distinct()
        val usages = if (ids.isEmpty()) emptyMap() else selectedUsages(ids).associateBy { it.id }
        val period = periodOf(semesterId)
        // 사유 있는 중복이 실제로 겹친 날짜·강의실·시간. 카드에는 일정의 기본 강의실이 아니라 겹친 곳을 적는다.
        val overlaps = if (suppressions.isEmpty()) emptyMap() else allDuplicates().groupBy { it.occupancyId1 to it.occupancyId2 }.mapValues { (_, v) -> v.sortedBy { it.date } }
        val inSemester = suppressions.filter { s ->
            val dates = overlaps[s.occupancyId1 to s.occupancyId2]?.map { it.date }
            if (dates != null) period != null && dates.any { it in period }
            else listOf(s.occupancyId1, s.occupancyId2).any { id -> usages[rules[id]?.usageId]?.semesterId == semesterId }
        }
        SuppressedData(inSemester, rules, usages, overlaps)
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

    /** 머리: 제목과 사유 없는 중복|사유 있는 중복 탭(건수 포함). 탭을 바꾸면 고른 쌍과 체크가 풀린다. 내보내기·사용 등록 버튼은 없다. */
    @Composable
    fun firstRow() {
        ScreenHeader("중복", horizontalSpacing = MSSpace.xl, controls = {
            Box(Modifier.tourTarget(appState, "conflicts-tabs")) { MSSegmented(
                listOf("사유 없는 중복 ${allOpen.size}", "사유 있는 중복 ${suppressions.size}"),
                tab,
                {
                    tab = it
                    appState.conflictPair = null
                    checked = emptySet()
                },
                large = true,
            ) }
        })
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
     * 쌍 카드 목록(가까운 날짜순). 고른 쌍(고르지 않았으면 맨 위 쌍)의 카드가 강조된다.
     *  - 사유 없는 중복: 비었을 때의 안내, 카드(겹친 강의실, 겹친 횟수, 두 사용, 날짜 세 개까지와 겹친 시간)
     *  - 사유 있는 중복: 비었을 때의 안내, 카드(겹친 강의실, 두 사용, 사유)
     */
    @Composable
    fun pairCards(modifier: Modifier) {
        Column(modifier.fillMaxWidth().fadingVerticalScroll().padding(MSSpace.lg), verticalArrangement = Arrangement.spacedBy(MSSpace.md)) {
            if (tab == 0) {
                if (allOpen.isEmpty()) MSEmpty("사유 없는 중복이 없음", "겹치는 일정이 생기면 여기에 표시됩니다.", icon = Lucide.circleCheck)
                else if (open.isEmpty()) MSEmpty("찾는 중복이 없음", "다른 이름으로 찾아보세요.", icon = Lucide.search)
                open.forEach { pair ->
                    val first = pair.dates.first()
                    PairCard(
                        on = selected == pair.ids || (selected == null && pair == open.first()), checked = pair.ids in checked, onCheck = { toggle(pair.ids) },
                        room = roomName[first.classroomId].orEmpty(), count = "${pair.dates.size}회",
                        a = usageOf(pair.ids.first)?.usageName.orEmpty(), b = usageOf(pair.ids.second)?.usageName.orEmpty(),
                        sub = "${pair.dates.take(3).joinToString(", ") { it.date.short() }}${if (pair.dates.size > 3) " 외" else ""} · ${first.overlapRange()} 겹침",
                    ) { appState.conflictPair = pair.ids }
                }
            } else {
                if (suppressions.isEmpty()) MSEmpty("사유 있는 중복이 없음", "사유를 입력한 중복이 표시됩니다.", icon = Lucide.eyeOff)
                else if (shownSuppressions.isEmpty()) MSEmpty("찾는 중복이 없음", "다른 이름으로 찾아보세요.", icon = Lucide.search)
                shownSuppressions.forEach { suppression ->
                    val ids = suppression.occupancyId1 to suppression.occupancyId2
                    // 겹친 곳: 일시 변경으로 다른 강의실에서 겹쳤으면 그 강의실이다. 더는 겹치지 않으면 일정의 강의실을 적는다.
                    val where = overlaps[ids]?.firstOrNull()?.classroomId ?: rules[suppression.occupancyId1]?.classroomId
                    PairCard(
                        on = selected == ids || (selected == null && suppression == shownSuppressions.first()), checked = ids in checked, onCheck = { toggle(ids) },
                        room = where?.let { roomName[it] }.orEmpty(), count = null,
                        a = usageOf(suppression.occupancyId1)?.usageName.orEmpty(), b = usageOf(suppression.occupancyId2)?.usageName.orEmpty(), sub = "사유: ${suppression.reason}",
                    ) { appState.conflictPair = ids }
                }
            }
        }
    }

    /**
     * 오른쪽 상세: 목록에서 고른 쌍, 고르지 않았으면 맨 위 쌍.
     *  - 사유 없는 중복: 겹친 날짜와 처리할 범위, 두 사용 비교, 처리 방법([OpenDetail])
     *  - 사유 있는 중복: 겹친 날짜와 두 일정이 남아 있으면 처리 방법에 사유가 붙은 [OpenDetail], 아니면 사유만([SuppressedDetail])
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
                else Column(Modifier.fillMaxSize().padding(horizontal = MSSpace.xxxl, vertical = MSSpace.xl)) { SuppressedDetail(appState, suppression, ua, ub, title = true) }
            }
        }
    }

    Column(Modifier.fillMaxSize().background(c.surface)) {
        firstRow()
        MasterDetailSplit(
            modifier = Modifier.weight(1f), listWidth = 340.dp, listBackground = c.surfaceWindow,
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

/** 사유 있는 중복의 사유를 삭제한다. 확인 창을 거친다. */
private fun confirmUnsuppress(appState: AppState, message: String, toast: String, pairs: List<Pair<RoomOccupancyId, RoomOccupancyId>>, onDone: () -> Unit = {}) {
    appState.sheet = Sheet.Confirm("중복 사유 삭제", message) {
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
 * 목록에서 고른 쌍을 한꺼번에 처리하는 칸. [open]이면 사유 없는 중복(일괄 사유 입력), 아니면 사유 있는 중복(모두 사유 삭제)이다.
 * [times]는 고른 사유 없는 중복의 겹친 횟수 합이다. 일괄 사유 입력은 확인 창을 거친다.
 */
@Composable
private fun BulkBar(appState: AppState, open: Boolean, chosen: List<Pair<RoomOccupancyId, RoomOccupancyId>>, times: Int?, clear: () -> Unit) {
    val c = LocalPalette.current
    // 일괄 사유 입력 창. 창의 확인 버튼이 곧 확인 단계다(고른 쌍 수가 버튼에 적힌다).
    var entering by remember { mutableStateOf(false) }
    if (entering) SuppressReasonDialog(appState, "${times?.let { "겹친 ${it}회 · " } ?: ""}같은 사유가 고른 쌍 모두에 들어갑니다.", count = chosen.size, onClose = { entering = false }) { text ->
        appState.write(
            "중복 ${chosen.size}쌍에 사유 입력 완료",
            then = {
                entering = false
                clear()
                appState.conflictPair = null
            },
        ) { suppressDuplicates(chosen, text) }
    }
    Column(
        Modifier.fillMaxWidth().background(c.surface).drawBehind { drawLine(c.line, Offset(0f, 0f), Offset(size.width, 0f), 1f) }.padding(MSSpace.lg),
        verticalArrangement = Arrangement.spacedBy(MSSpace.sm),
    ) {
        Txt(if (times != null) "고른 중복 ${chosen.size}쌍 · ${times}회" else "고른 사유 있는 중복 ${chosen.size}쌍", MSType.tableStrong)
        if (!open) Txt(BackToOpen, MSType.caption, c.textSecondary)
        Row(verticalAlignment = Alignment.CenterVertically) {
            MSButton("고르기 해제", clear, kind = Btn.Plain, size = BtnSize.Sm)
            Spacer(Modifier.weight(1f))
            if (open) MSButton("일괄 사유 입력", { entering = true }, kind = Btn.Primary, size = BtnSize.Sm)
            else MSButton("${chosen.size}쌍 사유 삭제", {
                confirmUnsuppress(appState, "고른 ${chosen.size}쌍의 사유를 삭제하시겠습니까?\n$BackToOpen", "중복 ${chosen.size}쌍의 사유 삭제 완료", chosen, clear)
            }, kind = Btn.Primary, size = BtnSize.Sm)
        }
    }
}

/** 목록의 쌍 카드: 위에서부터 체크 상자·강의실·겹친 횟수, 첫째 사용, ↔ 둘째 사용, 날짜와 시간(또는 무시 사유) */
@Composable
private fun PairCard(on: Boolean, checked: Boolean, onCheck: () -> Unit, room: String, count: String?, a: String, b: String, sub: String, onClick: () -> Unit) {
    val c = LocalPalette.current
    val shape = MSShape.lg
    Column(
        Modifier.fillMaxWidth().interactive(onClick, shape, if (on) c.surfaceSelectedMuted else c.surface)
            .border(if (on) 2.dp else 1.dp, if (on) c.accent else c.line, shape).padding(MSSpace.lg),
        verticalArrangement = Arrangement.spacedBy(MSSpace.xs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
            MSCheckbox(checked, onCheck)
            Txt(room, MSType.caption, c.textSecondary, Modifier.weight(1f), 1)
            if (count != null) MSBadge(count, Badge.Warning)
        }
        Txt(a, MSType.bodyStrong, maxLines = 1)
        Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.sm), verticalAlignment = Alignment.CenterVertically) {
            Txt("↔", MSType.body, c.textSecondary)
            Txt(b, MSType.bodyStrong, maxLines = 1)
        }
        Txt(sub, MSType.caption.tnum(), c.textSecondary, maxLines = 2)
    }
}

/**
 * 고른 쌍의 상세. 위에서부터:
 *  1. 머리: 강의실과 날짜, ‘두 사용이 겹침’, 겹친 시간(경고 색)
 *  2. 겹친 날짜: 하루뿐이면 시간 막대([Timeline]), 여럿이면 처리할 범위(모든 날짜 | 특정 날짜만)와 날짜마다의 막대([DateScope])
 *  3. 두 사용 비교([CompareTable])
 *  4. 처리 방법: 셋 중 하나만 고른다. 한쪽을 다른 강의실로 옮기기, 한쪽을 취소·휴강하기, 사유를 남기고 둘 다 두기.
 *     무시한 중복([suppressed])이면 셋째가 무시 사유 바꾸기·무시 풀기다.
 * 옮기기·취소는 처리할 범위의 날짜에 적용된다. ‘모든 날짜’는 고른 쪽이 상대 사용과 겹친 날짜 모두다([Side.days]).
 */
@Composable
private fun OpenDetail(
    appState: AppState, rooms: List<ClassroomDTO>, p: ConflictPair, a: RoomOccupancyDTO, b: RoomOccupancyDTO, ua: RoomUsageDTO, ub: RoomUsageDTO,
    suppressed: SuppressDuplicateOccupancyDTO? = null,
    /** ‘모든 날짜’를 셀 때 보는 중복. 처리할 중복이면 그 전부, 무시한 중복이면 이 쌍의 겹침이다. */
    related: List<ConflictDTO> = p.dates,
) {
    val c = LocalPalette.current
    val first = p.dates.first()
    val room = rooms.firstOrNull { it.id == first.classroomId }
    // 상대 사용과 여러 날 겹친 일정은 그 날짜 모두를 한꺼번에 옮기거나 휴강할 수 있다.
    fun daysOf(rule: RoomOccupancyDTO, other: RoomUsageDTO) = related.filter {
        it.occupancyId1 == rule.id && it.usageId2 == other.id || it.occupancyId2 == rule.id && it.usageId1 == other.id
    }.map { it.date }.plus(p.dates.map { it.date }).distinct().sorted()
    val sides = listOf(Side(0, a, ua, ub, daysOf(a, ub)), Side(1, b, ub, ua, daysOf(b, ua)))
    // 날짜가 하나뿐이고 어느 쪽도 상대와 더 겹치지 않으면 범위를 고를 것이 없다.
    val scoped = p.dates.size > 1 || sides.any { it.days.size > 1 }
    var all by remember(p.ids) { mutableStateOf(p.dates.size > 1) }
    var picked by remember(p.ids, p.dates) { mutableStateOf(setOf(first.date)) }
    // 처음에는 아무것도 고르지 않는다. 사유 있는 중복이면 사유 칸이 펼쳐져 있다.
    var decision by remember(p.ids, suppressed) { mutableStateOf(if (suppressed != null) Decision.Keep else null) }
    /** [side]에 적용될 날짜: 하루뿐인 쌍은 그 날, ‘겹친 날짜 모두’는 그쪽이 상대와 겹친 날짜 모두, ‘특정 날짜만’은 고른 날짜 */
    fun targetsOf(side: Side) = when {
        !scoped -> listOf(first.date)
        all -> side.days
        else -> p.dates.map { it.date }.filter { it in picked }
    }

    Column(Modifier.fillMaxSize().fadingVerticalScroll().padding(horizontal = MSSpace.xxxl, vertical = MSSpace.xl), verticalArrangement = Arrangement.spacedBy(MSSpace.xl)) {
        // 1. 머리
        Column(verticalArrangement = Arrangement.spacedBy(MSSpace.xxs)) {
            Txt(
                "${room?.name.orEmpty()} · " + if (p.dates.size == 1) first.date.label() else "${period(first.date, p.dates.last().date)} · ${p.dates.size}회",
                MSType.table, c.textSecondary,
            )
            Txt("${quoted(ua.usageName, "과", "와")} ${quoted(ub.usageName, "이", "가")} 겹침", MSType.title2)
            val spans = p.dates.map { timeRange(maxOf(it.startTime1, it.startTime2), minOf(it.endTime1, it.endTime2)) to overlapLabel(overlapMinutes(it)) }.distinct()
            Txt(
                when {
                    p.dates.size == 1 -> "${spans.single().first} · ${spans.single().second} 겹침"
                    spans.size == 1 -> "매번 ${spans.single().first} · ${spans.single().second} 겹침 · ${p.dates.size}회"
                    else -> "겹친 시간이 날짜마다 다름 · ${p.dates.size}회"
                },
                MSType.tableStrong.tnum(), c.warningText,
            )
        }
        // 2. 겹친 날짜
        if (!scoped) Timeline(first, ua, ub, overlapMinutes(first))
        else DateScope(
            p, ua, ub, all, { all = it }, picked,
            onPick = { d -> picked = if (d in picked) picked - d else picked + d },
            onPickAll = { picked = if (picked.size == p.dates.size) emptySet() else p.dates.map { it.date }.toSet() },
            summary = when {
                !all -> if (picked.isEmpty()) "고른 날짜 없음" else "${picked.size}회 고름 · ${picked.sorted().take(3).joinToString(", ") { it.short() }}${if (picked.size > 3) " 외" else ""}"
                sides[0].days.size == sides[1].days.size -> "${sides[0].days.size}회에 적용"
                else -> "‘${ua.usageName.shorten()}’ ${sides[0].days.size}회 · ‘${ub.usageName.shorten()}’ ${sides[1].days.size}회에 적용"
            },
        )
        // 3. 두 사용 비교
        CompareTable(sides)
        // 4. 처리 방법: 첫째 옮기기, 둘째 옮기기, [첫째 휴강 | 둘째 휴강], 사유 입력 중 하나만 고른다.
        Column(verticalArrangement = Arrangement.spacedBy(MSSpace.md)) {
            Txt("처리 방법", MSType.title3)
            /** 처리 방법 하나. 고른 것만 그 아래에 [body]가 펼쳐진다. */
            @Composable
            fun option(d: Decision, title: String, description: String?, enabled: Boolean = true, body: @Composable () -> Unit) =
                MSOption(decision == d, title, description, { decision = d }, enabled, extra = body.takeIf { decision == d && enabled })

            /** [side]를 옮기는 선택지. 고르면 그쪽을 옮길 수 있는 곳을 읽는다. 대여불가는 옮길 수 없다. */
            @Composable
            fun moveOption(side: Side) {
                val d = Decision.move(side.index)
                val targets = targetsOf(side)
                val block = side.usage.usageType == UsageType.BLOCK
                val options = if (decision != d || targets.isEmpty() || block) null
                else appState.screenData(side.rule.id, targets) { if (targets.size > 1) moveOptions(side.rule.id, targets) else moveOptions(side.rule.id, targets.single()) }
                option(
                    d, "${quoted(side.usage.usageName.shorten(), "을", "를")} 다른 강의실로 옮기기",
                    when {
                        block -> "대여불가는 옮길 수 없음"
                        targets.isEmpty() -> "날짜를 고르세요"
                        options == null -> scopeText(targets)
                        options.free.isEmpty() -> "${scopeText(targets)} · 빈 곳 없음"
                        else -> "${scopeText(targets)} · 빈 곳: ${options.free.first().name}" + (if (options.free.size > 1) " 외 ${options.free.size - 1}곳" else "") + " · 정원과 프로그램 충족 ${options.suitable.size}곳"
                    },
                    enabled = !block,
                ) { MoveBody(appState, p, side, targets, options, "${scopeText(targets)} 옮기기") }
            }

            /** [side]를 휴강하는 선택지. 반복 일정은 고른 날짜를 휴강하고, 한 번뿐인 일정은 취소 창을 연다. 대여불가는 이 화면에서 처리하지 않는다. */
            @Composable
            fun cancelOption(side: Side, modifier: Modifier) = Box(modifier) {
                val d = Decision.cancel(side.index)
                val targets = targetsOf(side)
                val block = side.usage.usageType == UsageType.BLOCK
                val verb = if (side.rule.isRepeated) "휴강" else "취소"
                option(
                    d, "${quoted(side.usage.usageName.shorten(), "을", "를")} ${if (all && targets.size > 1) "모두 " else ""}$verb",
                    when {
                        block -> "대여불가는 이 화면에서 휴강할 수 없음"
                        targets.isEmpty() -> "날짜를 고르세요"
                        else -> "${scopeText(targets)} · 다른 날짜는 그대로"
                    },
                    enabled = !block,
                ) { CancelBody(appState, side, targets, verb) }
            }

            moveOption(sides[0])
            moveOption(sides[1])
            Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
                cancelOption(sides[0], Modifier.weight(1f))
                cancelOption(sides[1], Modifier.weight(1f))
            }
            if (suppressed == null) option(Decision.Keep, "사유 입력", "‘사유 있는 중복’으로 옮겨지고, 같은 두 일정이 다시 겹쳐도 경고하지 않음") { SuppressBody(appState, p.ids, "${quoted(ua.usageName, "과", "와")} ‘${ub.usageName}’ · ${rooms.firstOrNull { it.id == a.classroomId }?.name.orEmpty()}") }
            else option(Decision.Keep, "사유 있는 중복으로 두기", "사유: ${suppressed.reason}") { SuppressedDetail(appState, suppressed, ua, ub, title = false) }
        }
    }
}

/** 적용될 날짜를 적는 말: 하루면 그 날짜, 여럿이면 ‘n회’ */
private fun scopeText(targets: List<LocalDate>): String = targets.singleOrNull()?.short() ?: "${targets.size}회"

/** 버튼에 넣을 만큼 사용 이름을 줄인다. */
private fun String.shorten(max: Int = 14): String = if (length <= max) this else take(max - 1) + "…"

/** [cf] 날짜의 겹친 구간을 대각선 줄무늬 바탕에 양옆만 굵은 선으로 칠한다(디자인 ‘Conflicts’의 겹침 띠). */
private fun DrawScope.overlapStripes(palette: MSPalette) {
    val stripe = 4.dp.toPx()
    // 줄무늬 한 벌(색 4 + 바탕 4)의 가로 간격. 45도로 기울어 있어 √2배가 된다.
    val step = stripe * 2 * 1.4142135f
    clipRect {
        var from = -size.height
        while (from < size.width) {
            drawLine(palette.warningTint, Offset(from, size.height), Offset(from + size.height, 0f), stripe)
            from += step
        }
    }
    val edge = 2.dp.toPx()
    drawRect(palette.warningStrong, Offset.Zero, Size(edge, size.height))
    drawRect(palette.warningStrong, Offset(size.width - edge, 0f), Size(edge, size.height))
}

/**
 * 처리할 범위와 겹친 날짜들(cr-cdates). 위에서부터:
 *  1. 머리: ‘처리할 범위’, 모든 날짜 | 특정 날짜만, 적용될 횟수([summary]), 특정 날짜만이면 모두 고르기
 *  2. 시간 눈금
 *  3. 날짜마다 한 줄: 고르기(특정 날짜만), 날짜와 요일, 두 일정의 막대와 겹친 띠, 겹친 분
 */
@Composable
private fun DateScope(
    p: ConflictPair, ua: RoomUsageDTO, ub: RoomUsageDTO, all: Boolean, onAll: (Boolean) -> Unit,
    picked: Set<LocalDate>, onPick: (LocalDate) -> Unit, onPickAll: () -> Unit, summary: String,
) {
    val c = LocalPalette.current
    val starts = p.dates.flatMap { listOf(it.startTime1, it.startTime2) }
    val ends = p.dates.flatMap { listOf(it.endTime1, it.endTime2) }
    val hours = maxOf(0, starts.min().hour - 1)..minOf(24, ends.max().let { it.hour + if (it.minute > 0) 2 else 1 })
    val pickWidth = if (all) MSSpace.lg else ScopePickColumn
    MSPanel(Modifier.fillMaxWidth()) {
        // 1. 머리
        Row(
            Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = MSSpace.lg, vertical = MSSpace.md),
            horizontalArrangement = Arrangement.spacedBy(MSSpace.lg), verticalAlignment = Alignment.CenterVertically,
        ) {
            Txt("처리할 범위", MSType.tableStrong)
            MSSegmented(listOf("겹친 날짜 모두", "특정 날짜만"), if (all) 0 else 1, { onAll(it == 0) })
            Txt(summary, MSType.caption.tnum(), c.textSecondary, Modifier.weight(1f), 1)
            if (!all) MSButton(if (picked.size == p.dates.size) "고르기 해제" else "모두 고르기", onPickAll, kind = Btn.Plain, size = BtnSize.Sm)
        }
        MSDivider()
        // 2. 시간 눈금
        Row(Modifier.fillMaxWidth().height(24.dp), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.width(pickWidth))
            Txt("날짜", MSType.caption, c.textSecondary, Modifier.width(ScopeDateColumn))
            BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
                val axis = HorizontalAxis(hours.first.toFloat(), hours.last.toFloat(), maxWidth)
                for (h in hours.first + 1 until hours.last) Txt("%02d:00".format(h), MSType.caption.tnum(), c.textSecondary, Modifier.offset(x = axis.x(h.toFloat()) - 16.dp, y = 4.dp))
            }
            Txt("상태", MSType.caption, c.textSecondary, Modifier.width(ScopeStatusColumn).padding(end = MSSpace.lg), align = TextAlign.End)
        }
        // 3. 날짜마다 한 줄
        p.dates.forEach { cf ->
            val on = all || cf.date in picked
            Row(
                Modifier.fillMaxWidth().height(48.dp)
                    .then(if (all) Modifier.background(c.surfaceSelectedMuted) else Modifier.interactive({ onPick(cf.date) }, androidx.compose.ui.graphics.RectangleShape, if (on) c.surfaceSelectedMuted else c.surface, focusable = false))
                    .drawBehind { drawLine(c.lineSubtle, Offset(0f, 0f), Offset(size.width, 0f), 1f) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(pickWidth), contentAlignment = Alignment.Center) {
                    if (!all) MSCheckbox(cf.date in picked, { onPick(cf.date) }, focusable = false)
                }
                Column(Modifier.width(ScopeDateColumn)) {
                    Txt(cf.date.short(), MSType.tableStrong.tnum(), maxLines = 1)
                    Txt("${dayName(cf.date.dayOfWeek)}요일", MSType.caption, c.textSecondary, maxLines = 1)
                }
                HorizontalTimeAxis(hours, Modifier.weight(1f).fillMaxHeight(), showLabels = false, includeEndLine = true) { axis ->
                    val os = maxOf(cf.startTime1, cf.startTime2)
                    val oe = minOf(cf.endTime1, cf.endTime2)
                    Box(Modifier.offset(x = axis.x(os), y = 2.dp).width(axis.widthOf(os, oe)).height(44.dp).drawBehind { overlapStripes(c) })
                    listOf(Triple(cf.startTime1, cf.endTime1, ua), Triple(cf.startTime2, cf.endTime2, ub)).forEachIndexed { i, (st, et, u) ->
                        val k = c.of(kindOf(u.usageType, u.isPending))
                        Box(
                            Modifier.offset(x = axis.x(st) + 1.dp, y = 5.dp + 20.dp * i).size(maxOf(axis.widthOf(st, et) - 2.dp, 6.dp), 18.dp)
                                .kindTile(k).padding(start = tilePaddingStart(), end = MSSpace.sm),
                            contentAlignment = Alignment.CenterStart,
                        ) { Txt("${kindOf(u.usageType, u.isPending).prefix}${u.usageName}  ${timeRange(st, et)}", MSType.blockTitle.tnum(), k.fg, maxLines = 1) }
                    }
                }
                Txt("${overlapLabel(overlapMinutes(cf))} 겹침", MSType.caption.copy(fontWeight = FontWeight.SemiBold), c.warningText, Modifier.width(ScopeStatusColumn).padding(end = MSSpace.lg), 1, align = TextAlign.End)
            }
        }
    }
}

/** 두 사용 나란히 비교(cr-vs): 머리(유형·이름), 일정(규칙, 기간·횟수), 사용자, 연락처, 인원 */
@Composable
private fun CompareTable(sides: List<Side>) {
    val c = LocalPalette.current
    val shape = MSShape.lg

    /** 표의 한 줄. [head]면 옅은 바탕의 머리 줄이다. */
    @Composable
    fun line(label: String, head: Boolean = false, cell: @Composable (Side) -> Unit) {
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min)
                .then(if (head) Modifier.background(c.surfaceWindow) else Modifier.drawBehind { drawLine(c.lineSubtle, Offset(0f, 0f), Offset(size.width, 0f), 1f) }),
        ) {
            Box(Modifier.width(CompareLabelColumn).fillMaxHeight().padding(horizontal = MSSpace.lg, vertical = MSSpace.sm)) { Txt(label, MSType.table, c.textSecondary) }
            sides.forEach { s -> Box(Modifier.weight(1f).padding(horizontal = MSSpace.lg, vertical = MSSpace.sm)) { cell(s) } }
        }
    }

    Column(Modifier.fillMaxWidth().clip(shape).background(c.surface).border(MSStroke.thin, c.line, shape)) {
        line("", head = true) { s ->
            Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.md), verticalAlignment = Alignment.CenterVertically) {
                MSTag(kindOf(s.usage.usageType, s.usage.isPending))
                Txt(s.usage.usageName, MSType.bodyStrong, maxLines = 1)
            }
        }
        line("일정") { s ->
            Column {
                Txt(s.rule.ruleLabel(), MSType.table.tnum())
                Txt("${period(s.rule.startDate, s.rule.endDate)} · ${s.rule.occurrenceDates().count()}회", MSType.caption.tnum(), c.textSecondary)
            }
        }
        line("사용자") { s -> Txt(listOfNotNull(s.usage.userName, s.usage.department).joinToString(" · "), MSType.table) }
        line("연락처") { s -> Txt(phone(s.usage.userContact), MSType.table.tnum()) }
        line("인원") { s -> Txt((s.rule.headcount ?: s.usage.headcount)?.let { "${it}명" } ?: "미기재", MSType.table.tnum()) }
    }
}

private fun formatConflicts(errors: List<ConflictDTO>) = errors.joinToString("\n") { "${it.date.label()} · ${timeRange(it.startTime1, it.endTime1)} / ${timeRange(it.startTime2, it.endTime2)} 중복" }

/** 한 회를 옮긴 뒤 저장에 성공한 경우에만 이동한 강의실의 주간 시간표를 연다. */
internal fun AppState.moveConflictOccurrence(
    usage: RoomUsageDTO, rule: RoomOccupancyDTO, date: LocalDate, room: ClassroomDTO, note: String,
    then: (List<ConflictDTO>) -> Unit = {},
) {
    save("${date.label()} · ${usage.usageName} → ${room.name}", then = { errors ->
        if (errors.isEmpty()) showOccurrence(room.id, date, usage.id, rule.id)
        else error = formatConflicts(errors)
        then(errors)
    }) { moveOccurrence(rule.id, date, room.id, note) }
}

/**
 * 처리 방법 ‘…을 다른 강의실로 옮기기’의 칸: 옮길 곳, 사유, 옮기기 버튼. 사유를 적어야 옮길 수 있다.
 * [targets]가 하나면 그 날짜만 옮기고 그 강의실의 시간표로 간다. 여럿이면 모두 한꺼번에 옮긴다.
 * [options]는 [side]를 [targets]에 옮길 수 있는 곳이다. 없으면(날짜를 고르지 않았으면) 옮길 곳을 고를 수 없다.
 * 정규수업([MoveOptionsDTO.needsConfirm])이면 옮기기 전에 확인 창이 뜬다.
 */
@Composable
private fun MoveBody(appState: AppState, p: ConflictPair, side: Side, targets: List<LocalDate>, options: MoveOptionsDTO?, buttonLabel: String) {
    val c = LocalPalette.current
    val rule = side.rule
    val u = side.usage
    // 신청 인원: 일정에 적힌 인원, 없으면 신청의 인원
    val need = rule.headcount ?: u.headcount ?: 0
    val free = options?.free.orEmpty()
    val suitable = free.filter { options != null && it.id in options.suitable }
    var destination by remember(rule.id, targets) { mutableStateOf<ClassroomId?>(null) }
    var note by remember(rule.id) { mutableStateOf("") }
    val target = free.find { it.id == destination }
    val one = targets.singleOrNull()
    val daysText = targets.take(3).joinToString(", ") { it.short() } + if (targets.size > 3) " 외 ${targets.size - 3}일" else ""
    fun applyMove() {
        val r = target ?: return
        if (one == null) {
            appState.save("${u.usageName} ${targets.size}회 → ${r.name}", then = { errors ->
                if (errors.isEmpty()) appState.conflictPair = null
                else appState.error = "겹치는 날짜가 있어 아무 날짜도 옮기지 않았습니다.\n" + formatConflicts(errors)
            }) { moveOccurrences(rule.id, targets, r.id, note) }
        } else appState.moveConflictOccurrence(u, rule, one, r, note)
    }
    // 옮기기 버튼: 정규수업이면 확인 창을 거쳐 옮긴다.
    fun confirmAndMove() {
        if (options?.needsConfirm == true && target != null) appState.sheet = Sheet.Confirm(
            "정규수업을 이동하시겠습니까?",
            if (one == null) "${u.usageName} · ${targets.size}회($daysText) → ${target.name}"
            else "${u.usageName} · ${one.label()} · ${p.dates.firstOrNull { it.date == one }?.let { side.timesOf(it) }?.let { (s, e) -> timeRange(s, e) } ?: timeRange(rule.startTime, rule.endTime)} → ${target.name}",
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
    Column(verticalArrangement = Arrangement.spacedBy(MSSpace.md)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(MSSpace.md), verticalArrangement = Arrangement.spacedBy(MSSpace.sm), itemVerticalAlignment = Alignment.CenterVertically) {
            Txt("어디로", MSType.table, c.textSecondary)
            MSSelect(target?.name ?: "강의실 고르기", roomOptions, { destination = free[it].id }, Modifier.width(240.dp), enabled = free.isNotEmpty())
        }
        if (one == null && targets.isNotEmpty()) Txt("‘${u.usageName}’ ${targets.size}회 · $daysText", MSType.caption.tnum(), c.textSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.md), verticalAlignment = Alignment.CenterVertically) {
            MSInput(note, { note = it }, Modifier.weight(1f), placeholder = if (one == null) "날짜를 모두 옮기는 사유" else "이 날짜만 옮기는 사유")
            MSButton(buttonLabel, ::confirmAndMove, enabled = target != null && note.isNotBlank(), kind = Btn.Primary, size = BtnSize.Sm)
        }
        if (target != null && target !in suitable) UnsuitableRoomNotes(target, need, u.usingPrograms)
    }
}

/**
 * 처리 방법 ‘…을 휴강’의 칸: 휴강할 날짜와 버튼.
 * 반복 일정은 확인한 뒤 [targets]만 휴강한다(다른 날짜는 그대로). 한 번뿐인 일정은 그 날짜의 취소 창을 연다([verb]가 ‘취소’).
 */
@Composable
private fun CancelBody(appState: AppState, side: Side, targets: List<LocalDate>, verb: String) {
    val c = LocalPalette.current
    val rule = side.rule
    val u = side.usage
    val daysText = targets.take(3).joinToString(", ") { it.short() } + if (targets.size > 3) " 외 ${targets.size - 3}일" else ""
    Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.md), verticalAlignment = Alignment.CenterVertically) {
        Txt(daysText, MSType.table.tnum(), c.textSecondary, Modifier.weight(1f), 2)
        when {
            targets.isEmpty() -> Unit
            !rule.isRepeated -> MSButton("$verb…", { appState.sheet = Sheet.Cancel(PeekTarget(u.id, rule.id, targets.first())) }, size = BtnSize.Sm)
            else -> MSButton("${scopeText(targets)} $verb…", {
                appState.sheet = Sheet.Confirm("${quoted(u.usageName, "을", "를")} ${targets.size}회 휴강하시겠습니까?", "$daysText\n다른 날짜의 일정은 그대로 유지됩니다. 나중에 상세의 ‘휴강 해제’로 되살릴 수 있습니다.") {
                    appState.write("${u.usageName} · ${targets.size}회 휴강 완료", then = { appState.conflictPair = null }) { cancelOccurrences(rule.id, targets) }
                }
            }, size = BtnSize.Sm)
        }
    }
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

/** 처리 방법 ‘사유 입력’의 칸: 사유 입력 창([SuppressReasonDialog])을 여는 버튼. 등록은 모두 팝업 창에서 한다. [what]은 창에 적을 두 사용과 강의실이다. */
@Composable
private fun SuppressBody(appState: AppState, ids: Pair<RoomOccupancyId, RoomOccupancyId>, what: String) {
    var open by remember(ids) { mutableStateOf(false) }
    MSButton("사유 입력", { open = true }, kind = Btn.Primary, size = BtnSize.Sm)
    if (open) SuppressReasonDialog(appState, what, onClose = { open = false }) { reason ->
        appState.write("중복 사유 입력 완료", then = {
            open = false
            appState.conflictPair = null
        }) { suppressDuplicate(ids.first, ids.second, reason) }
    }
}

/** 두 일정의 시간 막대와 겹친 구간(겹친 날짜가 하루뿐인 쌍) */
@Composable
private fun Timeline(cf: ConflictDTO, ua: RoomUsageDTO, ub: RoomUsageDTO, overlapMinutes: Int) {
    val c = LocalPalette.current
    val startH = maxOf(0, minOf(cf.startTime1.hour, cf.startTime2.hour) - 1)
    val endH = minOf(24, maxOf(cf.endTime1.hour, cf.endTime2.hour) + 2)
    MSPanel(Modifier.fillMaxWidth()) {
        HorizontalTimeAxis(startH..endH, Modifier.fillMaxWidth().height(120.dp).padding(horizontal = MSSpace.xl, vertical = MSSpace.lg)) { axis ->
            val os = maxOf(cf.startTime1, cf.startTime2)
            val oe = minOf(cf.endTime1, cf.endTime2)
            Box(Modifier.offset(x = axis.x(os), y = 20.dp).width(axis.widthOf(os, oe)).height(60.dp).drawBehind {
                drawRect(c.surface)
                overlapStripes(c)
            })
            listOf(Triple(cf.startTime1, cf.endTime1, ua), Triple(cf.startTime2, cf.endTime2, ub)).forEachIndexed { i, (st, et, u) ->
                val k = c.of(kindOf(u.usageType, u.isPending))
                Box(Modifier.offset(x = axis.x(st), y = 26.dp + 26.dp * i).size(axis.widthOf(st, et), 22.dp).kindTile(k).padding(start = tilePaddingStart(), end = MSSpace.sm), contentAlignment = Alignment.CenterStart) {
                    Txt("${u.usageName}  ${timeRange(st, et)}", MSType.blockTitle.tnum(), k.fg, maxLines = 1)
                }
            }
            Txt("${overlapLabel(overlapMinutes)} 겹침", MSType.caption.copy(fontWeight = FontWeight.Bold), c.warningText, Modifier.offset(x = axis.x(os), y = 84.dp))
        }
    }
}

/**
 * 사유 있는 중복의 사유 바꾸기와 사유 삭제. [title]이면 맨 위에 ‘두 사용의 중복 사유’ 제목을 둔다
 * (겹친 날짜가 더는 없어 상세에 이것만 보일 때).
 */
@Composable
private fun SuppressedDetail(appState: AppState, suppression: SuppressDuplicateOccupancyDTO, ua: RoomUsageDTO?, ub: RoomUsageDTO?, title: Boolean) {
    val c = LocalPalette.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MSSpace.ml)) {
        if (title) Txt("${quoted(ua?.usageName.orEmpty(), "과", "와")} ‘${ub?.usageName.orEmpty()}’의 중복 사유", MSType.title2)
        var reason by remember(suppression) { mutableStateOf(suppression.reason) }
        Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.md), verticalAlignment = Alignment.CenterVertically) {
            MSInput(reason, { reason = it }, Modifier.weight(1f), placeholder = "중복 사유")
            MSButton("사유 변경 확인", {
                appState.write("중복 사유 변경 완료") { suppressDuplicate(suppression.occupancyId1, suppression.occupancyId2, reason) }
            }, kind = Btn.Primary, size = BtnSize.Sm, enabled = reason.isNotBlank() && reason.trim() != suppression.reason)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.md), verticalAlignment = Alignment.CenterVertically) {
            Txt(BackToOpen, MSType.table, c.textSecondary, Modifier.weight(1f))
            MSButton("사유 삭제", {
                confirmUnsuppress(appState, "이 두 일정의 중복 사유를 삭제하시겠습니까?\n$BackToOpen", "중복 사유 삭제 완료", listOf(suppression.occupancyId1 to suppression.occupancyId2))
            }, size = BtnSize.Sm)
        }
    }
}
