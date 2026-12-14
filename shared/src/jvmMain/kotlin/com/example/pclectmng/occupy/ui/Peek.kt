package com.example.pclectmng.occupy.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.example.pclectmng.occupy.db.entity.Classroom
import com.example.pclectmng.occupy.db.entity.ClassroomId
import com.example.pclectmng.occupy.db.entity.Conflict
import com.example.pclectmng.occupy.db.entity.RoomUsage

/** 블록·행을 고르면 오른쪽에 열리는 상세. Esc 로 닫는다. */
@Composable
fun Peek(s: AppState, rooms: List<Classroom>, modifier: Modifier) {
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
            if (t.occupancyId != null && t.date != null && !u.isCanceled) {
                CrButton("수정", { s.sheet = Sheet.Edit(t) }, Modifier.weight(1f))
            } else {
                Spacer(Modifier.weight(1f))
            }
            if (!u.isCanceled) Box {
                CrButton(null, { more = true }, icon = Lucide.ellipsis, tooltip = "더 보기")
                CrMenu(more, { more = false }, Alignment.BottomEnd, offsetY = (-36).dp) {
                    if (t.date != null) CrMenuItem("이 날짜 취소…", { more = false; s.sheet = Sheet.Cancel(t) })
                    CrMenuItem("사용 취소…", { more = false; s.sheet = Sheet.Cancel(PeekTarget(u.id)) }, danger = true)
                }
            }
        }
    }
}

private class PeekData(
    val usage: RoomUsage,
    val roomId: ClassroomId?,
    val rules: List<com.example.pclectmng.occupy.db.entity.RoomOccupancy>,
    val repeatLabel: String?,
    val when_: String?,
    val term: String,
    val conflicts: List<Pair<Conflict, RoomUsage>>,
    val required: List<Pair<String, Boolean>>,
)

private fun loadPeek(s: AppState, t: PeekTarget): PeekData? {
    val db = s.db
    val usage = db.findUsage(t.usageId) ?: return null
    val rules = db.occupanciesOf(usage.id)
    val rule = rules.firstOrNull { it.id == t.occupancyId }
    val occurrence = if (rule != null && t.date != null) db.occurrences(rule.classroomId, t.date, t.date).firstOrNull { it.occupancyId == rule.id }
        ?: db.occurrencesBetween(t.date, t.date).firstOrNull { it.occupancyId == rule.id } else null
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

@Composable
fun ConflictCard(title: String, ignored: Boolean = false, content: @Composable () -> Unit) {
    val c = LocalPalette.current
    val shape = RoundedCornerShape(8.dp)
    Column(Modifier.fillMaxWidth().background(c.surface, shape).border(1.dp, if (ignored) c.line else c.warningStrong, shape)) {
        Row(
            Modifier.fillMaxWidth().background(if (ignored) c.surfaceWindow else c.warningTint, RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Ic(Lucide.triangleAlert, if (ignored) c.textSecondary else c.warningStrong)
            Txt(title, CrType.bodyStrong, modifier = Modifier.weight(1f))
        }
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

/** 받침에 따라 조사를 붙인다: withJosa("SPSS 29", "이", "가") */
fun withJosa(word: String, withBatchim: String, without: String): String {
    val last = word.lastOrNull { it.isLetterOrDigit() } ?: return word + without
    val batchim = when (last) {
        in '가'..'힣' -> (last - '가') % 28 != 0
        in '0'..'9' -> last in "0136789"
        else -> last.lowercaseChar() in "lmnr"
    }
    return word + if (batchim) withBatchim else without
}

/** ‘이름’과 — 따옴표로 묶고 조사를 붙인다. */
fun quoted(word: String, withBatchim: String, without: String): String =
    "‘$word’" + withJosa(word, withBatchim, without).removePrefix(word)

/** 로/으로: 받침이 없거나 ㄹ 받침이면 ‘로’ */
fun withRo(word: String): String {
    val last = word.lastOrNull { it.isLetterOrDigit() } ?: return word + "로"
    val ro = when (last) {
        in '가'..'힣' -> (last - '가') % 28 == 0 || (last - '가') % 28 == 8
        in '0'..'9' -> last in "1789"
        else -> true
    }
    return word + if (ro) "로" else "으로"
}
