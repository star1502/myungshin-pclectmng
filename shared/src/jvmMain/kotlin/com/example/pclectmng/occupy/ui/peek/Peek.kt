package com.example.pclectmng.occupy.ui.peek

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.dp
import com.example.pclectmng.occupy.DTO.*
import com.example.pclectmng.occupy.format.*
import com.example.pclectmng.occupy.model.*
import com.example.pclectmng.occupy.ui.*
import com.example.pclectmng.occupy.ui.common.*
import kotlinx.datetime.LocalDate

/** 블록·행을 고르면 오른쪽에 열리는 상세. Esc로 닫는다. 목록에서 Tab으로 들어와 단추 사이를 Tab으로 옮기고 Enter·Space로 누른다. */
@Composable
fun Peek(appState: AppState, rooms: List<ClassroomDTO>, modifier: Modifier) {
    // Tab으로 들어오거나 안에서 Tab을 누르면 포커스 테두리를 그리고, 마우스를 누르면 지운다.
    var keyboardNav by remember { mutableStateOf(false) }
    CompositionLocalProvider(LocalKeyboardNav provides keyboardNav) {
        PeekContent(appState, rooms, modifier.keyboardNavTracking { keyboardNav = it })
    }
}

@Composable
private fun PeekContent(appState: AppState, rooms: List<ClassroomDTO>, modifier: Modifier) {
    val c = LocalPalette.current
    val t = appState.peekWhat ?: return
    // 다른 일정을 고르더라도 새 상세가 올 때까지 패널 폭과 이전 내용을 유지해 시간표가 깜빡이지 않게 한다.
    val read = appState.rememberApiRead(t, rooms) { loadPeek(appState, t, rooms) }
    if (read.error != null) {
        Column(modifier.background(c.surface).padding(MSSpace.lg)) {
            ReadError(read)
            MSButton("닫기", { appState.peekWhat = null })
        }
        return
    }
    if (read.loading) {
        // 처음 열릴 때도 패널 폭을 바로 잡아 시간표가 두 번 다시 배치되지 않게 한다.
        Box(modifier.shadow(16.dp).background(c.surface).leftLine(c.line)) {}
        return
    }
    val peekTarget = read.value
    if (peekTarget == null) {
        appState.peekWhat = null
        return
    }
    val shown = peekTarget.target
    val stale = shown != t
    val u = peekTarget.usage
    val kind = kindOf(u.usageType, u.isPending)
    val room = rooms.firstOrNull { it.id == peekTarget.roomId }

    @Composable
    fun TypeAndisCanceledAndCloseButtonRow(){
        Row(Modifier.fillMaxWidth().padding(start = MSSpace.xl, end = MSSpace.lg, top = MSSpace.lg, bottom = MSSpace.md), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
            MSTag(kind)
            if (u.isCanceled) MSBadge(if (u.usageType == UsageType.REGULAR_CLASS) "폐강" else "취소됨", Badge.Danger)
            peekTarget.repeatLabel?.let { Txt(it, MSType.caption, c.textSecondary) }
            Spacer(Modifier.weight(1f))
            MSButton(null, { appState.peekWhat = null }, kind = Btn.Quiet, size = BtnSize.Sm, icon = Lucide.x, tooltip = "닫기 (Esc)")
        }
    }

    @Composable
    fun DuplicationWarningCardsColumn(){
        peekTarget.conflicts.forEach { (conflict, other) ->
            val subject = if (kind == Kind.Regular) "이 수업이" else "이 사용이"
            val otherKind = kindOf(other.usageType, other.isPending)
            val mine = conflict.occupancyId1 == shown.occupancyId
            val (os, oe) = if (mine) conflict.startTime2 to conflict.endTime2 else conflict.startTime1 to conflict.endTime1
            ConflictCard("$subject ${quoted(other.usageName, "과", "와")} 겹침") {
                Txt("${otherKind.tag} · ${timeRange(os, oe)}", MSType.table.tnum())
                Txt(listOfNotNull(other.department, other.userName).joinToString(" · "), MSType.table, c.textSecondary)
                // 사유는 팝업 창에서 입력한다(등록은 모두 팝업 창).
                var entering by remember(conflict) { mutableStateOf(false) }
                if (entering) SuppressReasonDialog(appState, "${quoted(u.usageName, "과", "와")} ‘${other.usageName}’", onClose = { entering = false }) { reason ->
                    if (!stale) appState.write("중복 사유 입력 완료", then = { entering = false }) { suppressDuplicate(conflict.occupancyId1, conflict.occupancyId2, reason) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
                    MSButton("사유 입력", { if (!stale) entering = true }, size = BtnSize.Sm)
                    MSButton("중복 상세", {
                        if (!stale) {
                            appState.openConflict(conflict)
                        }
                    }, kind = Btn.Plain, size = BtnSize.Sm)
                }
            }
        }
    }

    Column(modifier.shadow(16.dp).background(c.surface).leftLine(c.line)) {
        TypeAndisCanceledAndCloseButtonRow()
        Column(Modifier.weight(1f).fadingVerticalScroll().padding(start = MSSpace.xl, end = MSSpace.xl, bottom = MSSpace.xl), verticalArrangement = Arrangement.spacedBy(MSSpace.xl)) {
            // 강의실명+점유 시간+프로그램 이름
            Column(verticalArrangement = Arrangement.spacedBy(MSSpace.xxs)) {
                Txt(u.usageName, MSType.title2)
                peekTarget.when_?.let { Txt(it, MSType.bodyStrong.tnum()) }
                room?.let { Txt(it.name, MSType.table, c.textSecondary) }
            }

            // 충돌 건수 카드
            DuplicationWarningCardsColumn()

            val changeCount = u.roomOccupancies.sumOf { r -> r.deltas.count { it.type == ExceptionType.MODIFY } }
            if (changeCount > 0) MSButton("일시 변경 내역 전체 보기 (${changeCount}건)", { if (!stale) appState.sheet = Sheet.Changes(listOf(u.id)) }, Modifier.fillMaxWidth())

            peekTarget.rules.forEach { rule ->
                rule.deltas.filter { it.type == ExceptionType.MODIFY }.forEach { delta ->
                    val updatedRoom = rooms.firstOrNull { it.id == (delta.newClassroomId ?: rule.classroomId) }
                    Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
                        Column(Modifier.weight(1f)) {
                            Txt("${period(delta.startDate, delta.endDate)} (일시적으로 변경됨)", MSType.tableStrong, c.textLink)
                            Txt("${updatedRoom?.name} · ${timeRange(delta.newStartTime ?: rule.startTime, delta.newEndTime ?: rule.endTime)}", MSType.table)
                            delta.reason?.let { Txt(it, MSType.table, c.textSecondary) }
                        }
                        if (!u.isCanceled) {
                            val dateText = if (delta.startDate == delta.endDate) delta.startDate.label() else period(delta.startDate, delta.endDate)
                            val original = "${rooms.firstOrNull { it.id == rule.classroomId }?.name} · ${timeRange(rule.startTime, rule.endTime)}"
                            MSButton("원래대로", {
                                if (stale) return@MSButton
                                appState.sheet = Sheet.Confirm(
                                    "원래대로 되돌리기",
                                    "‘${u.usageName}’ $dateText 일정을 되돌리시겠습니까?\n" +
                                        "현재  ${updatedRoom?.name} · ${timeRange(delta.newStartTime ?: rule.startTime, delta.newEndTime ?: rule.endTime)}\n" +
                                        "복원 후  $original" + if (delta.reason != null) "\n변경 사유도 함께 삭제됩니다." else "",
                                ) {
                                    appState.save("$dateText 일정이 원래대로 복원됨", then = { conflicts ->
                                        // 보고 있던 블록을 되돌렸으면 시간표를 원래 강의실로 바꾼다.
                                        if (conflicts.isEmpty() && shown.occupancyId == rule.id && shown.date != null && shown.date in delta.startDate..delta.endDate) appState.roomId = rule.classroomId
                                        if (conflicts.isNotEmpty()) appState.read({
                                            "원래 강의실에 같은 시간대의 다른 사용이 있어 되돌릴 수 없습니다. 현재 변경 내역은 유지됩니다.\n" + conflicts.joinToString("\n") { cf ->
                                                val mine = cf.occupancyId1 == rule.id
                                                val other = findUsage(if (mine) cf.usageId2 else cf.usageId1)?.usageName.orEmpty()
                                                val (os, oe) = if (mine) cf.startTime2 to cf.endTime2 else cf.startTime1 to cf.endTime1
                                                "${cf.date.label()} · ${rooms.firstOrNull { it.id == cf.classroomId }?.name} · $other · ${timeRange(os, oe)}"
                                            }
                                        }) { appState.error = it }
                                    }) { restoreOccurrence(rule.id, delta.startDate, rule, delta.endDate) }
                                }
                            }, size = BtnSize.Sm)
                        }
                    }
                }
                rule.deltas.filter { it.type == ExceptionType.CANCEL }.forEach { delta ->
                    Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.md), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Txt("${period(delta.startDate, delta.endDate)} (휴강)", MSType.tableStrong, c.danger)
                            Txt("${rooms.firstOrNull { it.id == rule.classroomId }?.name} · ${timeRange(rule.startTime, rule.endTime)}", MSType.table, c.textSecondary)
                        }
                        if (!u.isCanceled) MSButton("휴강 해제", { if (!stale) appState.sheet = Sheet.RestoreCanceled(u.id, rule.id, delta.startDate, delta.endDate) }, size = BtnSize.Sm)
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
                DlRow("반복") {
                    Column {
                        peekTarget.rules.forEach { r ->
                            Txt(r.ruleLabel() + (rooms.firstOrNull { it.id == r.classroomId }?.takeIf { peekTarget.rules.size > 1 }?.let { " · ${it.name}" } ?: "") + (r.headcount?.let { " · ${it}명" } ?: ""), MSType.table.tnum())
                            if (r.startDate != r.endDate) Txt(period(r.startDate, r.endDate), MSType.table.tnum(), c.textSecondary)
                        }
                    }
                }
                DlRow("학기", peekTarget.term)
                UsageMetaRows(u, peekTarget.rules.firstOrNull { it.id == shown.occupancyId }, room, showHeadcountDetail = true, showAppliedAndMemo = true)
            }
            // 강의실 사용에서 필요한 프로그램 있는 경우
            if (peekTarget.required.isNotEmpty()) {
                MSDivider()
                Column(verticalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
                    Txt("필요한 프로그램", MSType.tableStrong, c.textSecondary)
                    peekTarget.required.forEach { (name, installed) ->
                        if (installed) Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.md), verticalAlignment = Alignment.CenterVertically) {
                            Ic(Lucide.check, c.text, size = 14.dp)
                            Txt(name, MSType.table)
                        } else HelpText("이 강의실에 $name 없음", c.warningText, Lucide.triangleAlert)
                    }
                }
            }
        }
        MSDivider()
        // 아래에 고정된 단추들: 예약 확정 → 이 일정만 → 신청 전체
        PeekActions(appState, u, peekTarget.rules, shown, stale)
    }
}

/**
 * 상세 아래에 고정된 단추들. 위에서부터 세 줄이다.
 *  1. 예약 확정: 확정 전 예약일 때만
 *  2. 이 일정만: 시간표 블록을 눌러 열었을 때(일정과 날짜가 있을 때) 그 하루의 일정 변경, 휴강·취소·삭제
 *  3. 신청 전체: 정보·일정 전체 수정(취소된 신청이면 취소 해제)과 전체 취소·삭제
 * 취소된 신청에는 1·2번 줄이 없다. [shown]은 상세에 보이고 있는 대상이고, [rules]는 그 신청의 일정들이다.
 */
@Composable
private fun PeekActions(appState: AppState, u: RoomUsageDTO, rules: List<RoomOccupancyDTO>, shown: PeekTarget, stale: Boolean) {
    // 다른 일정을 골라 새 상세를 읽는 동안([stale])에는 단추를 눌러도 창을 열지 않는다. 이전 일정에 잘못 적용되지 않게 한다.
    fun open(sheet: Sheet) {
        if (!stale) appState.sheet = sheet
    }
    val regular = u.usageType == UsageType.REGULAR_CLASS
    val block = u.usageType == UsageType.BLOCK

    Column(Modifier.fillMaxWidth().padding(MSSpace.xl), verticalArrangement = Arrangement.spacedBy(MSSpace.md)) {
        // 1. 예약 확정: 확정 전 예약이고 취소되지 않았을 때. 한 번 더 물은 뒤 확정한다.
        if (u.isPending && !u.isCanceled) MSButton("예약 확정", {
            open(Sheet.Confirm("예약 확정", "‘${u.usageName}’ 예약을 확정하시겠습니까?") { appState.write("예약 확정 완료") { confirmUsages(listOf(u.id)) } })
        }, Modifier.fillMaxWidth(), kind = Btn.Primary)

        // 2. 이 일정만: 시간표 블록에서 연 상세(일정과 날짜가 정해짐)이고 취소되지 않았을 때
        val oneDay = shown.occupancyId != null && shown.date != null
        if (oneDay && !u.isCanceled) {
            // 지우기 단추 이름: 대여불가는 일정 삭제, 반복 일정의 하루는 휴강, 한 번뿐인 일정은 취소
            val repeated = rules.find { it.id == shown.occupancyId }?.isRepeated == true
            val cancelOne = when {
                block -> "일정 삭제"
                repeated -> "휴강·삭제"
                else -> "취소·삭제"
            }
            Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
                MSButton("일정 변경", { open(Sheet.Edit(shown)) }, Modifier.weight(1f))
                MSButton(cancelOne, { open(Sheet.Cancel(shown)) }, Modifier.weight(1f))
            }
        }

        // 3. 신청 전체: 왼쪽은 전체 수정(취소된 신청이면 취소 해제), 오른쪽은 전체 취소·삭제
        Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
            if (!u.isCanceled) {
                val editAll = when {
                    regular -> "수업 전체 수정"
                    block -> "대여불가 전체 수정"
                    else -> "사용 전체 수정"
                }
                MSButton(
                    editAll,
                    { open(Sheet.EditInfo(u.id)) },
                    Modifier.weight(1f))
            } else if (!block) {
                // 취소된 수업·대여는 되살릴 수 있다. 대여불가에는 이 단추를 두지 않는다.
                MSButton(
                    if (regular) "폐강 해제" else "사용 취소 해제",
                    { open(Sheet.RestoreUsage(u.id)) },
                    Modifier.weight(1f))
            }
            // 대여불가와 취소된 신청은 영구 삭제만 할 수 있다([RoomUsageDTO.onlyDeletable]).
            val cancelAll = when {
                u.onlyDeletable -> "전체 영구 삭제"
                regular -> "전체 폐강·삭제"
                else -> "전체 취소·삭제"
            }
            MSButton(cancelAll, { open(Sheet.Cancel(PeekTarget(u.id))) }, Modifier.weight(1f), kind = Btn.DangerWeak)
        }
    }
}

// 시각표에서, 강의실 타일 하나 눌러서 오른쪽에 나오는 Occupancy Data
private class PeekData(
    val target: PeekTarget, val usage: RoomUsageDTO, val roomId: ClassroomId?, val rules: List<RoomOccupancyDTO>,
    val repeatLabel: String?, val when_: String?, val term: String,
    val conflicts: List<Pair<ConflictDTO, RoomUsageDTO>>, val required: List<Pair<String, Boolean>>,
)

private fun loadPeek(s: AppState, t: PeekTarget, rooms: List<ClassroomDTO>): PeekData? {
    val db = s.api
    val usage = db.findUsage(t.usageId) ?: return null
    val rules = usage.roomOccupancies
    val rule = rules.firstOrNull { it.id == t.occupancyId }
    val occurrence = if (rule != null && t.date != null) db.effectiveOccupancies(rule.classroomId, t.date, t.date).firstOrNull { it.occupancyId == rule.id }
        ?: db.effectiveOccupanciesBetween(t.date, t.date).firstOrNull { it.occupancyId == rule.id } else null
    val roomId = occurrence?.classroomId ?: rule?.classroomId ?: rules.map { it.classroomId }.distinct().singleOrNull()
    val dates = rule?.occurrenceDates()?.toList().orEmpty()
    val repeat = when {
        rule == null || t.date == null -> null
        dates.size <= 1 -> "1회"
        else -> "반복 ${dates.size}회 중 ${dates.indexOf(t.date) + 1}회"
    }
    val conflicts = if (t.date != null && rule != null) {
        db.conflicts(from = t.date, to = t.date).filter { it.occupancyId1 == rule.id || it.occupancyId2 == rule.id }
            .mapNotNull { cf -> db.findUsage(if (cf.occupancyId1 == rule.id) cf.usageId2 else cf.usageId1)?.let { cf to it } }
    } else emptyList()
    val roomPrograms = rooms.associate { r -> r.id to r.programs.map { it.id }.toSet() }
    val usageRooms = rules.map { it.classroomId }.toSet()
    val required = usage.usingPrograms.map { p -> p.name to (if (roomId != null) setOf(roomId) else usageRooms).all { r -> p.id in roomPrograms[r].orEmpty() } }
    val date = t.date ?: usage.startDate
    return PeekData(
        target = t, usage = usage, roomId = roomId, rules = rules, repeatLabel = repeat,
        when_ = occurrence?.let { "${it.date.label()} ${timeRange(it.startTime, it.endTime)}" } ?: if (t.date == null) period(usage.startDate, usage.endDate) else null,
        term = db.semesters().firstOrNull { it.id == usage.semesterId }?.let { "${it.name} · ${termKind(it, date)}" } ?: "—",
        conflicts = conflicts, required = required,
    )
}

internal class TemporaryChange(val name: String, val rule: RoomOccupancyDTO, val change: RoomOccupancyDeltaDTO)

internal fun temporaryChanges(usages: List<RoomUsageDTO>, month: LocalDate?): List<TemporaryChange> =
    usages.flatMap { usage ->
        usage.roomOccupancies.flatMap { rule ->
            rule.deltas.filter { change ->
                change.type == ExceptionType.MODIFY && (month == null || rule.occurrenceDates().any {
                    it.year == month.year && it.month == month.month && it in change.startDate..change.endDate
                })
            }.map { TemporaryChange(usage.usageName, rule, it) }
        }
    }.sortedBy { it.change.startDate }

@Composable
internal fun ChangeHistoryDialog(state: AppState, rooms: List<ClassroomDTO>, sheet: Sheet.Changes) {
    val usages = state.dialogData("일시 변경 내역", sheet.ids) { selectedUsages(sheet.ids) } ?: return
    val changes = remember(usages, sheet.month) { temporaryChanges(usages, sheet.month) }
    val roomNames = remember(rooms) { rooms.associate { it.id to it.name } }
    val c = LocalPalette.current
    // 다른 팝업과 같이 열리면 닫기 단추가 골라져 있어 Enter로 닫힌다.
    val buttons = remember { DialogButtons() }
    MSSheet(
        width = 680.dp, modifier = Modifier.dialogKeys(buttons), headerDividerColor = c.lineSubtle,
        header = {
            Row(Modifier.fillMaxWidth().padding(MSSpace.xl)) {
                Txt("일시 변경 내역 · ${changes.size}건", MSType.title2)
                Spacer(Modifier.weight(1f))
                ProvideDialogButtons(buttons) { MSButton("닫기", { state.sheet = null }) }
            }
        },
    ) {
        if (changes.isEmpty()) Txt("일시 변경 내역이 없습니다.", MSType.body, modifier = Modifier.padding(MSSpace.xl))
        val listState = rememberLazyListState()
        LazyColumn(Modifier.weight(1f, fill = false).fillMaxWidth().scrollFade(listState), listState) {
            items(changes) { item ->
                val rule = item.rule
                val delta = item.change
                Column(Modifier.padding(MSSpace.xl), verticalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
                    Txt("${period(delta.startDate, delta.endDate)} · ${item.name}", MSType.tableStrong)
                    Txt("변경 전  ${roomNames[rule.classroomId]} · ${timeRange(rule.startTime, rule.endTime)}", MSType.table, c.textSecondary)
                    Txt("변경 후  ${roomNames[delta.newClassroomId ?: rule.classroomId]} · ${timeRange(delta.newStartTime ?: rule.startTime, delta.newEndTime ?: rule.endTime)}", MSType.table, c.textLink)
                    delta.reason?.let { Txt("사유  $it", MSType.table) }
                }
                MSDivider()
            }
        }
    }
}