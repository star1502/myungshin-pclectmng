package com.example.pclectmng.occupy.ui.edit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.pclectmng.occupy.db.EditScope
import com.example.pclectmng.occupy.db.ScheduleChange
import com.example.pclectmng.occupy.db.entity.ClassroomEntity
import com.example.pclectmng.occupy.db.entity.ConflictView
import com.example.pclectmng.occupy.db.entity.ExceptionType
import com.example.pclectmng.occupy.db.entity.RoomUsageId
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.PeekTarget
import com.example.pclectmng.occupy.ui.common.Btn
import com.example.pclectmng.occupy.ui.common.CrBanner
import com.example.pclectmng.occupy.ui.common.CrButton
import com.example.pclectmng.occupy.ui.common.CrDialog
import com.example.pclectmng.occupy.ui.common.CrField
import com.example.pclectmng.occupy.ui.common.CrInput
import com.example.pclectmng.occupy.ui.common.CrOption
import com.example.pclectmng.occupy.ui.common.CrPanel
import com.example.pclectmng.occupy.ui.common.CrRadio
import com.example.pclectmng.occupy.ui.common.CrSelect
import com.example.pclectmng.occupy.ui.common.CrType
import com.example.pclectmng.occupy.ui.common.HelpText
import com.example.pclectmng.occupy.ui.common.LocalPalette
import com.example.pclectmng.occupy.ui.common.Lucide
import com.example.pclectmng.occupy.ui.common.TimeInput
import com.example.pclectmng.occupy.ui.common.Tone
import com.example.pclectmng.occupy.ui.common.Txt
import com.example.pclectmng.occupy.ui.common.hm
import com.example.pclectmng.occupy.ui.common.interactive
import com.example.pclectmng.occupy.ui.common.label
import com.example.pclectmng.occupy.ui.common.parseTime
import com.example.pclectmng.occupy.ui.common.ruleLabel
import com.example.pclectmng.occupy.ui.common.short
import com.example.pclectmng.occupy.ui.common.timeRange
import com.example.pclectmng.occupy.ui.common.today
import com.example.pclectmng.occupy.ui.common.withRo

/**
 * 반복 일정 수정 — 새 값(시간·강의실)을 정하고 범위를 고른다.
 * 이 날짜만 / 이 날짜부터 이후 모두 / 모든 날짜. 각 선택지에 바뀌는 횟수를 먼저 보여 준다.
 */
@Composable
fun EditDialog(s: AppState, t: PeekTarget, rooms: List<ClassroomEntity>) {
    val c = LocalPalette.current
    val date = t.date ?: return
    val loaded = remember(t) {
        val occ = t.occupancyId?.let { s.db.findOccupancy(it) }
        val usage = s.db.findUsage(t.usageId)
        if (occ == null || usage == null) null else Triple(occ, usage, s.db.exceptionsOf(occ.id))
    } ?: run { s.sheet = null; return }
    val (occ, usage, exceptions) = loaded
    val current = exceptions.firstOrNull { date >= it.startDate && date <= it.endDate }
    val all = remember(occ) { occ.occurrenceDates().toList() }
    val index = all.indexOf(date)
    val modifiedCount = exceptions.count { it.type == ExceptionType.MODIFY }

    var start by remember { mutableStateOf((current?.newStartTime ?: occ.startTime).hm()) }
    var end by remember { mutableStateOf((current?.newEndTime ?: occ.endTime).hm()) }
    var roomId by remember { mutableStateOf(current?.newClassroomId ?: occ.classroomId) }
    var scope by remember { mutableStateOf(0) } // 0 이 날짜만, 1 이후 모두, 2 모든 날짜
    var alignModified by remember { mutableStateOf(false) }
    var conflicts by remember { mutableStateOf<List<ConflictView>>(emptyList()) }
    var reason by remember { mutableStateOf("") }

    val single = all.size <= 1
    val showFrom = index > 0 && index < all.lastIndex
    if (single) scope = 2
    val st = parseTime(start)
    val et = parseTime(end)
    val timeError = when {
        st == null -> "시작 시간을 10:30 꼴로 써 주세요."
        et == null -> "종료 시간을 10:30 꼴로 써 주세요."
        st >= et -> "종료 시간을 시작 시간(${st.hm()}) 뒤로 정해 주세요."
        else -> null
    }
    val room = rooms.first { it.id == roomId }
    val newLabel = "${if (st != null && et != null) timeRange(st, et) else "—"} · ${room.name}"
    val unchanged = st == occ.startTime && et == occ.endTime && roomId == occ.classroomId && (scope != 0 || current == null)

    CrDialog(
        title = if (single) "일정을 바꿔 주세요" else "변경을 적용할 범위를 골라 주세요",
        subtitle = "‘${usage.usageName}’ · ${occ.ruleLabel()}" + if (single) "" else ". 이 일정은 ${all.size}회 반복돼요.",
        width = 560.dp,
        footer = {
            Spacer(Modifier.weight(1f))
            CrButton("닫기", { s.sheet = null })
            CrButton(
                if (conflicts.isEmpty()) "바꾸기" else "사유를 쓰고 바꾸기",
                onClick = {
                    val change = ScheduleChange(
                        classroomId = roomId.takeIf { it != occ.classroomId },
                        startTime = st.takeIf { it != occ.startTime },
                        endTime = et.takeIf { it != occ.endTime },
                    ).takeIf { it.classroomId != null || it.startTime != null || it.endTime != null }
                    val editScope = when (scope) {
                        0 -> EditScope.Only(date)
                        1 -> EditScope.From(date)
                        else -> EditScope.All
                    }
                    val result = s.save("${if (scope == 0) date.label() + " 사용이" else "일정이"} ${withRo(newLabel)} 바뀌었어요") {
                        if (scope == 0) current?.let { deleteException(it.id) }
                        if (scope == 2 && alignModified) exceptions.filter { it.type == ExceptionType.MODIFY }.forEach { deleteException(it.id) }
                        if (change == null) com.example.pclectmng.occupy.db.SaveResult.Saved(Unit, emptyList())
                        else editOccupancy(occ.id, editScope, change, reason.ifBlank { null })
                    }
                    when {
                        result == null -> Unit
                        result.isEmpty() -> { s.sheet = null }
                        else -> conflicts = result
                    }
                },
                kind = Btn.Primary,
                enabled = timeError == null && !unchanged && (conflicts.isEmpty() || reason.isNotBlank()),
            )
        },
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
            CrField("시작") { TimeInput(start, { start = it; conflicts = emptyList() }, invalid = st == null) }
            CrField("종료") { TimeInput(end, { end = it; conflicts = emptyList() }, invalid = et == null || timeError != null && st != null) }
            CrField("강의실", Modifier.weight(1f)) {
                CrSelect(room.name, rooms.map { "${it.name} · ${it.capacity}석" }, { roomId = rooms[it].id; conflicts = emptyList() })
            }
        }
        timeError?.let { HelpText(it, c.danger, Lucide.circleAlert) }
        if (!single) {
            CrOption(scope == 0, "${date.label()}만", "이 날짜의 사용만 ${withRo(newLabel)} 바뀌어요. 다른 날짜는 그대로예요.", { scope = 0; conflicts = emptyList() })
            if (showFrom) {
                CrOption(
                    scope == 1,
                    "${date.short()}부터 이후 모두",
                    "${date.short()}부터 ${all.size - index}회가 바뀌어요. 지난 ${index}회는 그대로예요.",
                    { scope = 1; conflicts = emptyList() },
                )
            }
            CrOption(scope == 2, "모든 날짜", "${all.first().short()}부터 ${all.size}회가 모두 바뀌어요.", { scope = 2; conflicts = emptyList() }) {
                if (scope == 2 && modifiedCount > 0) {
                    Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        RadioLine(!alignModified, "날짜별로 바꾼 ${modifiedCount}회는 그대로 두기") { alignModified = false }
                        RadioLine(alignModified, "${modifiedCount}회도 새 값으로 맞추기") { alignModified = true }
                    }
                }
            }
        }
        if (unchanged) HelpText("시간이나 강의실을 바꾸면 ‘바꾸기’ 버튼이 켜져요.", c.textSecondary)
        if (conflicts.isNotEmpty()) OverlapReason(conflicts, reason) { reason = it }
    }
}

@Composable
fun RadioLine(selected: Boolean, text: String, onClick: () -> Unit) {
    Row(
        Modifier.interactive(onClick, hover = LocalPalette.current.surfaceWindow).padding(2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        CrRadio(selected)
        Txt(text, CrType.table)
    }
}

/** 저장하려는 변경이 만든 중복 + 사유 입력. 사유를 쓰면 저장할 수 있다. */
@Composable
fun OverlapReason(conflicts: List<ConflictView>, reason: String, onReason: (String) -> Unit) {
    val c = LocalPalette.current
    val pairs = conflicts.map { it.occupancyId1 to it.occupancyId2 }.distinct().size
    val days = conflicts.map { it.date }.distinct().sorted()
    CrBanner(Tone.Warning) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Txt(
                "이 변경으로 일정 ${pairs}쌍이 ${days.size}회 겹쳐요: ${days.take(3).joinToString(", ") { it.short() }}" + (if (days.size > 3) " 외 ${days.size - 3}회" else "") +
                    ". 시간이나 강의실을 바꾸거나 사유를 남겨 주세요.",
                CrType.table,
                c.warningText,
            )
            CrInput(reason, onReason, Modifier.fillMaxWidth(), placeholder = "사유 (예: 기말고사 대체로 수업 없음)")
        }
    }
}

/** 취소 범위 — 이 날짜만 취소 / 사용 전체 취소 */
@Composable
fun CancelDialog(s: AppState, t: PeekTarget) {
    val usage = remember(t) { s.db.findUsage(t.usageId) } ?: run { s.sheet = null; return }
    val canDate = t.occupancyId != null && t.date != null
    var scope by remember { mutableStateOf(if (canDate) 0 else 1) }
    val remaining = remember(t) {
        s.db.occupanciesOf(usage.id).sumOf { o -> o.occurrenceDates().count { it >= today() } }
    }
    CrDialog(
        title = "취소할 범위를 골라 주세요",
        subtitle = "‘${usage.usageName}’" + (t.date?.let { "의 ${it.label()} 사용이에요." } ?: "이에요."),
        width = 520.dp,
        footer = {
            Spacer(Modifier.weight(1f))
            CrButton("닫기", { s.sheet = null })
            if (scope == 0) {
                CrButton("이 날짜 취소", {
                    s.write("${t.date!!.label()} ‘${usage.usageName}’ 사용이 취소됐어요") { cancelOccurrence(t.occupancyId!!, t.date) }
                        ?.let { s.sheet = null }
                }, kind = Btn.DangerWeak)
            } else {
                CrButton("사용 취소", {
                    s.write("‘${usage.usageName}’ 사용 1건이 취소됐어요") { cancelUsage(usage.id) }?.let {
                        s.sheet = null
                        s.peek = null
                    }
                }, kind = Btn.Danger)
            }
        },
    ) {
        if (canDate) {
            CrOption(scope == 0, "${t.date.label()}만 취소", "이 날짜의 사용만 시간표에서 빠지고, 기록에는 ‘이 날짜 취소’로 남아요.", { scope = 0 })
        }
        CrOption(scope == 1, "사용 전체 취소", "앞으로 남은 ${remaining}회가 시간표에서 빠지고, 이 사용은 ‘취소됨’으로 남아요.", { scope = 1 })
    }
}

/** 여러 건을 한 번에 취소 — 되돌릴 수 없는 일괄 작업이라 확인을 받는다. */
@Composable
fun BulkCancelDialog(s: AppState, usageIds: List<RoomUsageId>) {
    val c = LocalPalette.current
    val usages = remember(usageIds) { usageIds.mapNotNull { s.db.findUsage(it) } }
    CrDialog(
        title = "선택한 사용 ${usages.size}건이 취소돼요",
        subtitle = "앞으로 남은 날짜가 시간표에서 빠지고, 지난 날짜의 기록은 그대로 남아요.",
        footer = {
            Spacer(Modifier.weight(1f))
            CrButton("닫기", { s.sheet = null })
            CrButton("${usages.size}건 사용 취소", {
                s.write("사용 ${usages.size}건이 취소됐어요") { usages.forEach { cancelUsage(it.id) } }?.let { s.sheet = null }
            }, kind = Btn.Danger)
        },
    ) {
        CrPanel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                usages.take(4).forEach { Txt(it.usageName, CrType.table, maxLines = 1) }
                if (usages.size > 4) Txt("외 ${usages.size - 4}건", CrType.table, c.textSecondary)
            }
        }
    }
}
