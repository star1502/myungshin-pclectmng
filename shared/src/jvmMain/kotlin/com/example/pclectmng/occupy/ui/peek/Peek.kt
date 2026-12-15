package com.example.pclectmng.occupy.ui.peek

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import com.example.pclectmng.occupy.db.entity.ClassroomEntity
import com.example.pclectmng.occupy.db.entity.ClassroomId
import com.example.pclectmng.occupy.db.entity.ConflictView
import com.example.pclectmng.occupy.db.entity.RoomUsageEntity
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.PeekTarget
import com.example.pclectmng.occupy.ui.Sheet
import com.example.pclectmng.occupy.ui.View
import com.example.pclectmng.occupy.ui.common.Badge
import com.example.pclectmng.occupy.ui.common.Btn
import com.example.pclectmng.occupy.ui.common.BtnSize
import com.example.pclectmng.occupy.ui.common.ConflictCard
import com.example.pclectmng.occupy.ui.common.CrBadge
import com.example.pclectmng.occupy.ui.common.CrButton
import com.example.pclectmng.occupy.ui.common.CrDivider
import com.example.pclectmng.occupy.ui.common.CrMenu
import com.example.pclectmng.occupy.ui.common.CrMenuItem
import com.example.pclectmng.occupy.ui.common.CrTag
import com.example.pclectmng.occupy.ui.common.CrType
import com.example.pclectmng.occupy.ui.common.DlRow
import com.example.pclectmng.occupy.ui.common.HelpText
import com.example.pclectmng.occupy.ui.common.Ic
import com.example.pclectmng.occupy.ui.common.Kind
import com.example.pclectmng.occupy.ui.common.LocalPalette
import com.example.pclectmng.occupy.ui.common.Lucide
import com.example.pclectmng.occupy.ui.common.Txt
import com.example.pclectmng.occupy.ui.common.kindOf
import com.example.pclectmng.occupy.ui.common.label
import com.example.pclectmng.occupy.ui.common.period
import com.example.pclectmng.occupy.ui.common.phone
import com.example.pclectmng.occupy.ui.common.quoted
import com.example.pclectmng.occupy.ui.common.ruleLabel
import com.example.pclectmng.occupy.ui.common.termKind
import com.example.pclectmng.occupy.ui.common.timeRange
import com.example.pclectmng.occupy.ui.common.tnum
import com.example.pclectmng.occupy.ui.common.withJosa

/** 블록·행을 고르면 오른쪽에 열리는 상세. Esc 로 닫는다. */
@Composable
fun Peek(s: AppState, rooms: List<ClassroomEntity>, modifier: Modifier) {
    val c = LocalPalette.current
    val t = s.peek ?: return
    val d = remember(s.revision, t) { loadPeek(s, t) }
    if (d == null) {
        s.peek = null
        return
    }
    val u = d.usage
    val kind = kindOf(u.usageType, u.isPending)
    val room = rooms.firstOrNull { it.id == d.roomId }
    var more by remember { mutableStateOf(false) }

    Column(
        modifier.shadow(16.dp).background(c.surface)
            .drawBehind { drawLine(c.line, Offset(0f, 0f), Offset(0f, size.height), 1f) },
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CrTag(kind)
            if (u.isCanceled) CrBadge("취소됨", Badge.Danger)
            d.repeatLabel?.let { Txt(it, CrType.caption, c.textSecondary) }
            Spacer(Modifier.weight(1f))
            CrButton(null, { s.peek = null }, kind = Btn.Quiet, size = BtnSize.Sm, icon = Lucide.x, tooltip = "닫기 (Esc)")
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Txt(u.usageName, CrType.title2)
                d.when_?.let { Txt(it, CrType.bodyStrong.tnum()) }
                room?.let { Txt(it.name, CrType.table, c.textSecondary) }
            }

            d.conflicts.forEach { (conflict, other) ->
                val subject = if (kind == Kind.Regular) "이 수업이" else "이 사용이"
                val otherKind = kindOf(other.usageType, other.isPending)
                val mine = conflict.occupancyId1 == t.occupancyId
                val (os, oe) = if (mine) conflict.startTime2 to conflict.endTime2 else conflict.startTime1 to conflict.endTime1
                ConflictCard("$subject ${quoted(other.usageName, "과", "와")} 겹쳐요") {
                    Txt("${otherKind.tag} · ${timeRange(os, oe)}", CrType.table.tnum())
                    Txt(listOfNotNull(other.department, other.userName).joinToString(" · "), CrType.table, c.textSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CrButton("이 날짜 취소…", { s.sheet = Sheet.Cancel(t) }, size = BtnSize.Sm)
                        CrButton("사유를 쓰고 그대로 두기", {
                            s.conflictPair = conflict.occupancyId1 to conflict.occupancyId2
                            s.go(View.Conflicts)
                        }, kind = Btn.Plain, size = BtnSize.Sm)
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DlRow("반복") {
                    Column {
                        d.rules.forEach { r ->
                            Txt(r.ruleLabel() + (rooms.firstOrNull { it.id == r.classroomId }?.takeIf { d.rules.size > 1 }?.let { " · ${it.name}" } ?: ""), CrType.table.tnum())
                            if (r.startDate != r.endDate) Txt(period(r.startDate, r.endDate), CrType.table.tnum(), c.textSecondary)
                        }
                    }
                }
                DlRow("학기", d.term)
                DlRow("사용자", listOfNotNull(u.userName, u.department).joinToString(" · "))
                DlRow("연락처", phone(u.userContact))
                DlRow("인원") {
                    val over = room != null && u.headcount > room.capacity
                    Txt("${u.headcount}명" + (room?.let { " / 정원 ${it.capacity}" } ?: ""), CrType.table.tnum(), if (over) c.warningText else c.text)
                }
                DlRow("신청일", u.appliedOn.label())
                u.memo?.let { DlRow("메모", it) }
            }

            if (d.required.isNotEmpty()) {
                CrDivider()
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Txt("필요한 프로그램", CrType.tableStrong, c.textSecondary)
                    d.required.forEach { (name, installed) ->
                        if (installed) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Ic(Lucide.check, c.text, size = 14.dp)
                                Txt(name, CrType.table)
                            }
                        } else {
                            HelpText("이 강의실에는 ${withJosa(name, "이", "가")} 없어요", c.warningText, Lucide.triangleAlert)
                        }
                    }
                }
            }
        }
        CrDivider()
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // 시간표에서 고른 일정이면 ‘일정 수정’이 앞에 오고, 정보 수정은 더 보기 메뉴로 간다.
            val canEditSchedule = t.occupancyId != null && t.date != null && !u.isCanceled
            if (u.isPending && !u.isCanceled) {
                CrButton("확정", { s.write("‘${u.usageName}’ 사용이 확정됐어요") { confirmUsage(u.id) } }, Modifier.weight(1f), kind = Btn.Primary)
            }
            if (canEditSchedule) {
                CrButton("일정 수정", { s.sheet = Sheet.Edit(t) }, Modifier.weight(1f))
            } else {
                CrButton("정보 수정", { s.sheet = Sheet.EditInfo(u.id) }, Modifier.weight(1f))
            }
            if (!u.isCanceled) Box {
                CrButton(null, { more = true }, icon = Lucide.ellipsis, tooltip = "더 보기")
                CrMenu(more, { more = false }, Alignment.BottomEnd, offsetY = (-36).dp) {
                    if (canEditSchedule) CrMenuItem("정보 수정…", { more = false; s.sheet = Sheet.EditInfo(u.id) })
                    if (t.date != null) CrMenuItem("이 날짜 취소…", { more = false; s.sheet = Sheet.Cancel(t) })
                    CrMenuItem("사용 취소…", { more = false; s.sheet = Sheet.Cancel(PeekTarget(u.id)) }, danger = true)
                }
            }
        }
    }
}

private class PeekData(
    val usage: RoomUsageEntity,
    val roomId: ClassroomId?,
    val rules: List<com.example.pclectmng.occupy.db.entity.RoomOccupancyEntity>,
    val repeatLabel: String?,
    val when_: String?,
    val term: String,
    val conflicts: List<Pair<ConflictView, RoomUsageEntity>>,
    val required: List<Pair<String, Boolean>>,
)

private fun loadPeek(s: AppState, t: PeekTarget): PeekData? {
    val db = s.db
    val usage = db.findUsage(t.usageId) ?: return null
    val rules = db.occupanciesOf(usage.id)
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
    val programNames = db.programs().associate { it.id to it.name }
    val installedRooms = db.classroomPrograms()
    val usageRooms = rules.map { it.classroomId }.toSet()
    val required = db.requiredProgramIds(usage.id).map { pid ->
        val inRooms = if (roomId != null) setOf(roomId) else usageRooms
        programNames[pid].orEmpty() to inRooms.all { r -> installedRooms.any { it.classroomId == r && it.programId == pid } }
    }
    val semesters = db.semesters()
    val date = t.date ?: usage.startDate
    return PeekData(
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
