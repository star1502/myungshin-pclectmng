package com.example.pclectmng.occupy.ui.peek

import com.example.pclectmng.occupy.ui.common.fadingVerticalScroll
import com.example.pclectmng.occupy.ui.common.rememberApiRead
import com.example.pclectmng.occupy.ui.common.ReadError
import com.example.pclectmng.occupy.ui.common.tnum

import com.example.pclectmng.occupy.ui.common.ruleLabel

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.model.ExceptionType
import com.example.pclectmng.occupy.DTO.ConflictDTO
import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.ui.common.MSInput
import com.example.pclectmng.occupy.ui.PeekTarget
import com.example.pclectmng.occupy.ui.Sheet
import com.example.pclectmng.occupy.ui.View
import com.example.pclectmng.occupy.ui.common.Badge
import com.example.pclectmng.occupy.ui.common.Btn
import com.example.pclectmng.occupy.ui.common.BtnSize
import com.example.pclectmng.occupy.ui.common.ConflictCard
import com.example.pclectmng.occupy.ui.common.MSBadge
import com.example.pclectmng.occupy.ui.common.MSButton
import com.example.pclectmng.occupy.ui.common.MSDivider
import com.example.pclectmng.occupy.ui.common.MSTag
import com.example.pclectmng.occupy.ui.common.MSType
import com.example.pclectmng.occupy.ui.common.DlRow
import com.example.pclectmng.occupy.ui.common.HelpText
import com.example.pclectmng.occupy.ui.common.Ic
import com.example.pclectmng.occupy.model.Kind
import com.example.pclectmng.occupy.ui.common.LocalKeyboardNav
import com.example.pclectmng.occupy.ui.common.LocalPalette
import com.example.pclectmng.occupy.ui.common.Lucide
import com.example.pclectmng.occupy.ui.common.Txt
import com.example.pclectmng.occupy.ui.common.keyboardNavTracking
import com.example.pclectmng.occupy.model.kindOf
import com.example.pclectmng.occupy.format.label
import com.example.pclectmng.occupy.format.period
import com.example.pclectmng.occupy.ui.common.phone
import com.example.pclectmng.occupy.ui.common.quoted
import com.example.pclectmng.occupy.ui.common.termKind
import com.example.pclectmng.occupy.ui.common.timeRange
import com.example.pclectmng.occupy.ui.common.MSSpace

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
        Box(
            modifier.shadow(16.dp).background(c.surface)
                .drawBehind { drawLine(c.line, Offset(0f, 0f), Offset(0f, size.height), 1f) },
        ) {}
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

    Column(
        modifier.shadow(16.dp).background(c.surface)
            .drawBehind { drawLine(c.line, Offset(0f, 0f), Offset(0f, size.height), 1f) },
    ) {
        // 종류+횟수+닫기 버튼
        Row(Modifier.fillMaxWidth().padding(start = MSSpace.xl, end = MSSpace.lg, top = MSSpace.lg, bottom = MSSpace.md), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
            MSTag(kind)
            if (u.isCanceled) MSBadge(if (u.usageType == UsageType.REGULAR_CLASS) "폐강" else "취소됨", Badge.Danger)
            peekTarget.repeatLabel?.let { Txt(it, MSType.caption, c.textSecondary) }
            Spacer(Modifier.weight(1f))
            MSButton(null, { appState.peekWhat = null }, kind = Btn.Quiet, size = BtnSize.Sm, icon = Lucide.x, tooltip = "닫기 (Esc)")
        }

        //
        Column(
            Modifier.weight(1f).fadingVerticalScroll().padding(start = MSSpace.xl, end = MSSpace.xl, bottom = MSSpace.xl),
            verticalArrangement = Arrangement.spacedBy(MSSpace.xl),
        ) {
            // 강의실명+점유 시간+프로그램 이름
            Column(verticalArrangement = Arrangement.spacedBy(MSSpace.xxs)) {
                Txt(u.usageName, MSType.title2)
                peekTarget.when_?.let { Txt(it, MSType.bodyStrong.tnum()) }
                room?.let { Txt(it.name, MSType.table, c.textSecondary) }
            }

            // 충돌 건수 카드
            peekTarget.conflicts.forEach { (conflict, other) ->
                val subject = if (kind == Kind.Regular) "이 수업이" else "이 사용이"
                val otherKind = kindOf(other.usageType, other.isPending)
                val mine = conflict.occupancyId1 == shown.occupancyId
                val (os, oe) = if (mine) conflict.startTime2 to conflict.endTime2 else conflict.startTime1 to conflict.endTime1
                ConflictCard("$subject ${quoted(other.usageName, "과", "와")} 겹침") {
                    Txt("${otherKind.tag} · ${timeRange(os, oe)}", MSType.table.tnum())
                    Txt(listOfNotNull(other.department, other.userName).joinToString(" · "), MSType.table, c.textSecondary)
                    var reason by remember(conflict) { mutableStateOf("") }
                    MSInput(reason, { reason = it }, Modifier.fillMaxWidth(), placeholder = "중복 무시 사유")
                    Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
                        MSButton("무시 확인", {
                            if (stale) return@MSButton
                            appState.write("중복 무시 사유 저장 완료") {
                                suppressDuplicate(conflict.occupancyId1, conflict.occupancyId2, reason)
                            }
                        }, size = BtnSize.Sm, enabled = reason.isNotBlank())
                        MSButton("중복 상세", {
                            if (stale) return@MSButton
                            appState.conflictPair = conflict.occupancyId1 to conflict.occupancyId2
                            appState.go(View.Conflicts)
                        }, kind = Btn.Plain, size = BtnSize.Sm)
                    }
                }
            }

            val changeCount = u.roomOccupancies.sumOf { r ->
                r.deltas.count { it.type == com.example.pclectmng.occupy.model.ExceptionType.MODIFY }
            }
            if (changeCount > 0) {
                MSButton("일시 변경 내역 전체 보기 (${changeCount}건)", {
                    if (stale) return@MSButton
                    appState.sheet = Sheet.Changes(listOf(u.id))
                }, Modifier.fillMaxWidth())
            }
            peekTarget.rules.forEach { rule ->
                rule.deltas.filter { it.type == com.example.pclectmng.occupy.model.ExceptionType.MODIFY }.forEach { delta ->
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
                                        "복원 후  $original" +
                                        if (delta.reason != null) "\n변경 사유도 함께 삭제됩니다." else "",
                                ) {
                                    appState.save("$dateText 일정이 원래대로 복원됨", then = { conflicts ->
                                        // 보고 있던 블록을 되돌렸으면 시간표를 원래 강의실로 바꾼다.
                                        if (conflicts.isEmpty() && shown.occupancyId == rule.id && shown.date != null && shown.date in delta.startDate..delta.endDate) {
                                            appState.roomId = rule.classroomId
                                        }
                                        if (conflicts.isNotEmpty()) appState.read({
                                            "원래 강의실에 같은 시간대의 다른 대여나 수업이 있어 되돌릴 수 없습니다. 현재 변경 내역은 유지됩니다.\n" + conflicts.joinToString("\n") { cf ->
                                                val mine = cf.occupancyId1 == rule.id
                                                val other = findUsage(if (mine) cf.usageId2 else cf.usageId1)?.usageName.orEmpty()
                                                val (os, oe) = if (mine) cf.startTime2 to cf.endTime2 else cf.startTime1 to cf.endTime1
                                                "${cf.date.label()} · ${rooms.firstOrNull { it.id == cf.classroomId }?.name} · $other · ${timeRange(os, oe)}"
                                            }
                                        }) { appState.error = it }
                                    }) {
                                        restoreOccurrence(rule.id, delta.startDate, rule, delta.endDate)
                                    }
                                }
                            }, size = BtnSize.Sm)
                        }
                    }
                }
                rule.deltas.filter { it.type == ExceptionType.CANCEL }.forEach { delta ->
                    val baseRoom = rooms.firstOrNull { it.id == rule.classroomId }
                    Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.md), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Txt("${period(delta.startDate, delta.endDate)} (휴강)", MSType.tableStrong, c.danger)
                            Txt("${baseRoom?.name} · ${timeRange(rule.startTime, rule.endTime)}", MSType.table, c.textSecondary)
                        }
                        if (!u.isCanceled) {
                            MSButton("휴강 해제", {
                                if (stale) return@MSButton
                                appState.sheet = Sheet.RestoreCanceled(u.id, rule.id, delta.startDate, delta.endDate)
                            }, size = BtnSize.Sm)
                        }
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
                DlRow("사용자", listOfNotNull(u.userName, u.department).joinToString(" · "))
                u.applicantName?.let { DlRow("신청서 작성자", it) }
                DlRow("연락처", phone(u.userContact))
                DlRow("인원") {
                    // 강의실에 배정한 인원이 있으면 그 인원을, 없으면 신청의 사용 인원을 정원과 비교한다.
                    val assigned = peekTarget.rules.firstOrNull { it.id == shown.occupancyId }?.headcount
                    val need = assigned ?: u.headcount
                    val over = room != null && need != null && need > room.usableSeats
                    Txt(
                        (u.headcount?.let { "${it}명" } ?: "미기재") + (assigned?.let { " (이 강의실 ${it}명)" } ?: "") + (room?.let { " / 정원 ${it.seatsLabel}" } ?: ""),
                        MSType.table.tnum(), if (over) c.warningText else c.text,
                    )
                }
                room?.note?.let { DlRow("운영 메모", it) }
                DlRow("신청일", u.appliedOn.label())
                u.memo?.let { DlRow("메모", it) }
            }

            // 강의실 사용에서 필요한 프로그램 있는 경우
            if (peekTarget.required.isNotEmpty()) {
                MSDivider()
                Column(verticalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
                    Txt("필요한 프로그램", MSType.tableStrong, c.textSecondary)
                    peekTarget.required.forEach { (name, installed) ->
                        if (installed) {
                            Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.md), verticalAlignment = Alignment.CenterVertically) {
                                Ic(Lucide.check, c.text, size = 14.dp)
                                Txt(name, MSType.table)
                            }
                        } else {
                            HelpText("이 강의실에 $name 없음", c.warningText, Lucide.triangleAlert)
                        }
                    }
                }
            }
        }
        MSDivider()

        Column(Modifier.fillMaxWidth().padding(MSSpace.xl), verticalArrangement = Arrangement.spacedBy(MSSpace.md)) {
            if (u.isPending && !u.isCanceled) {
                MSButton("예약 확정", {
                    if (stale) return@MSButton
                    appState.sheet = Sheet.Confirm("예약 확정", "‘${u.usageName}’ 예약을 확정하시겠습니까?") {
                        appState.write("예약 확정 완료") { confirmUsages(listOf(u.id)) }
                    }
                }, Modifier.fillMaxWidth(), kind = Btn.Primary)
            }
            val tile = shown.occupancyId != null && shown.date != null
            if (tile && !u.isCanceled) {
                val repeated = peekTarget.rules.find { it.id == shown.occupancyId }?.isRepeated == true
                val remove = when {
                    u.usageType == UsageType.BLOCK -> "일정 삭제"
                    repeated -> "휴강·삭제"
                    else -> "취소·삭제"
                }
                Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
                    MSButton("일정 변경", { if (!stale) appState.sheet = Sheet.Edit(shown) }, Modifier.weight(1f))
                    MSButton(remove, { if (!stale) appState.sheet = Sheet.Cancel(shown) }, Modifier.weight(1f))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
                if (!u.isCanceled) {
                    val edit = when (u.usageType) {
                        UsageType.REGULAR_CLASS -> "수업 전체 수정"
                        UsageType.BLOCK -> "대여불가 전체 수정"
                        else -> "대여 전체 수정"
                    }
                    MSButton(edit, { if (!stale) appState.sheet = Sheet.EditInfo(u.id) }, Modifier.weight(1f))
                } else if (u.usageType != UsageType.BLOCK) {
                    val restore = if (u.usageType == UsageType.REGULAR_CLASS) "폐강 해제" else "사용 취소 해제"
                    MSButton(restore, { if (!stale) appState.sheet = Sheet.RestoreUsage(u.id) }, Modifier.weight(1f))
                }
                val label = when {
                    u.onlyDeletable -> "전체 영구 삭제"
                    u.usageType == UsageType.REGULAR_CLASS -> "전체 폐강·삭제"
                    else -> "전체 취소·삭제"
                }
                MSButton(label, { if (!stale) appState.sheet = Sheet.Cancel(PeekTarget(u.id)) }, Modifier.weight(1f), kind = Btn.DangerWeak)
            }
        }
    }
}

// 시각표에서, 강의실 타일 하나 눌러서 오른쪽에 나오는 Occupancy Data
private class PeekData(
    val target: PeekTarget,
    val usage: RoomUsageDTO,
    val roomId: ClassroomId?,
    val rules: List<com.example.pclectmng.occupy.DTO.RoomOccupancyDTO>,
    val repeatLabel: String?,
    val when_: String?,
    val term: String,
    val conflicts: List<Pair<ConflictDTO, RoomUsageDTO>>,
    val required: List<Pair<String, Boolean>>,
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
        db.conflicts(from = t.date, to = t.date)
            .filter { it.occupancyId1 == rule.id || it.occupancyId2 == rule.id }
            .mapNotNull { cf -> db.findUsage(if (cf.occupancyId1 == rule.id) cf.usageId2 else cf.usageId1)?.let { cf to it } }
    } else emptyList()
    val roomPrograms = rooms.associate { r -> r.id to r.programs.map { it.id }.toSet() }
    val usageRooms = rules.map { it.classroomId }.toSet()
    val required = usage.usingPrograms.map { p ->
        val inRooms = if (roomId != null) setOf(roomId) else usageRooms
        p.name to inRooms.all { r -> p.id in roomPrograms[r].orEmpty() }
    }
    val semesters = db.semesters()
    val date = t.date ?: usage.startDate
    return PeekData(
        target = t,
        usage = usage,
        roomId = roomId,
        rules = rules,
        repeatLabel = repeat,
        when_ = occurrence?.let { "${it.date.label()} ${timeRange(it.startTime, it.endTime)}" } ?: if (t.date == null) period(usage.startDate, usage.endDate) else null,
        term = semesters.firstOrNull { it.id == usage.semesterId }?.let { "${it.name} · ${termKind(it, date)}" } ?: "—",
        conflicts = conflicts,
        required = required,
    )
}
