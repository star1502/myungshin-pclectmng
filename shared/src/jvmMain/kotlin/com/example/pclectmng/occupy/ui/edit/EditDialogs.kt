package com.example.pclectmng.occupy.ui.edit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.ConflictDTO
import com.example.pclectmng.occupy.db.entity.ExceptionType
import com.example.pclectmng.occupy.db.entity.RoomUsageId
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.PeekTarget
import com.example.pclectmng.occupy.ui.common.Btn
import com.example.pclectmng.occupy.ui.common.MSBanner
import com.example.pclectmng.occupy.ui.common.MSButton
import com.example.pclectmng.occupy.ui.common.MSDialog
import com.example.pclectmng.occupy.ui.common.MSField
import com.example.pclectmng.occupy.ui.common.MSInput
import com.example.pclectmng.occupy.ui.common.MSOption
import com.example.pclectmng.occupy.ui.common.MSPanel
import com.example.pclectmng.occupy.ui.common.MSRadio
import com.example.pclectmng.occupy.ui.common.MSSelect
import com.example.pclectmng.occupy.ui.common.MSType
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
import com.example.pclectmng.occupy.ui.common.withRo
import com.example.pclectmng.occupy.DTO.RoomOccupancyDTO
import com.example.pclectmng.occupy.db.entity.ClassroomId
import com.example.pclectmng.occupy.service.OccupyService
import com.example.pclectmng.occupy.service.SaveResult
import com.example.pclectmng.occupy.ui.onForeignKey
import com.example.pclectmng.occupy.db.entity.UsageType
import kotlinx.datetime.LocalTime

/**
 * 반복 일정 수정 — 새 값(시간·강의실)을 정하고 범위를 고른다.
 * 이 날짜만 / 이 날짜부터 이후 모두 / 모든 날짜. 각 선택지에 바뀌는 횟수를 먼저 보여 준다.
 */
@Composable
fun EditDialog(appState: AppState, t: PeekTarget, rooms: List<ClassroomDTO>) {
    val c = LocalPalette.current
    val date = t.date ?: return
    val loaded = remember(t) {
        val usage = appState.db.findUsage(t.usageId)
        val occ = usage?.roomOccupancies?.firstOrNull { it.id == t.occupancyId }
        if (usage == null || occ == null) null else occ to usage
    } ?: run { appState.sheet = null; return }
    val (occ, usage) = loaded
    val exceptions = occ.deltas
    val current = exceptions.firstOrNull { date >= it.startDate && date <= it.endDate }
    val all = remember(occ) { occ.occurrenceDates().toList() }
    val index = all.indexOf(date)
    val modifiedCount = exceptions.count { it.type == ExceptionType.MODIFY }

    var start by remember { mutableStateOf((current?.newStartTime ?: occ.startTime).hm()) }
    var end by remember { mutableStateOf((current?.newEndTime ?: occ.endTime).hm()) }
    var roomId by remember { mutableStateOf(current?.newClassroomId ?: occ.classroomId) }
    var scope by remember { mutableStateOf(0) } // 0 이 날짜만, 1 이후 모두, 2 모든 날짜
    var alignModified by remember { mutableStateOf(false) }
    var conflicts by remember { mutableStateOf<List<ConflictDTO>>(emptyList()) }
    var reason by remember { mutableStateOf("") }

    val single = all.size <= 1
    val showFrom = index > 0 && index < all.lastIndex
    if (single) scope = 2
    val st = parseTime(start)
    val et = parseTime(end)
    val timeError = when {
        st == null -> "시작 시간은 10:30 꼴로 입력 필요."
        et == null -> "종료 시간은 10:30 꼴로 입력 필요."
        st >= et -> "종료 시간은 시작 시간(${st.hm()}) 이후여야 함."
        else -> null
    }
    val room = rooms.first { it.id == roomId }
    val newLabel = "${if (st != null && et != null) timeRange(st, et) else "—"} · ${room.name}"
    // 규칙과 같은 값이라도, 이 날짜에 걸린 변경이 있으면 ‘이 날짜만’·‘이 날짜부터’는 그 변경을 걷어 원래대로 돌리는 저장이다
    val unchanged = st == occ.startTime && et == occ.endTime && roomId == occ.classroomId && (scope == 2 || current == null)

    MSDialog(
        title = if (single) "일정을 바꿔 주세요" else "변경을 적용할 범위를 골라 주세요",
        subtitle = "‘${usage.usageName}’ · ${occ.ruleLabel()}" + if (single) "" else ". 이 일정은 ${all.size}회 반복돼요.",
        width = 560.dp,
        footer = {
            Spacer(Modifier.weight(1f))
            MSButton("닫기", { appState.sheet = null })
            MSButton(
                if (conflicts.isEmpty()) "바꾸기" else "사유 입력 후 바꾸기",
                onClick = {
                    if (st == null || et == null) return@MSButton
                    val editScope = when (scope) {
                        0 -> EditScope.Only(date)
                        1 -> EditScope.From(date)
                        else -> EditScope.All
                    }
                    val result = appState.save("${if (scope == 0) date.label() + " 사용이" else "일정이"} ${withRo(newLabel)} 변경됨", onError = onForeignKey("다른 인스턴스에서 이 강의실을 삭제했으므로 이 강의실로 사용 변경할 수 없습니다.")) {
                        saveScheduleEdit(occ, editScope, st, et, roomId, alignModified, reason.ifBlank { null })
                    }
                    when {
                        result == null -> Unit
                        result.isEmpty() -> { appState.sheet = null }
                        else -> conflicts = result
                    }
                },
                kind = Btn.Primary,
                enabled = timeError == null && !unchanged && (conflicts.isEmpty() || reason.isNotBlank()),
            )
        },
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
            MSField("시작") { TimeInput(start, { start = it; conflicts = emptyList() }, invalid = st == null) }
            MSField("종료") { TimeInput(end, { end = it; conflicts = emptyList() }, invalid = et == null || timeError != null && st != null) }
            MSField("강의실", Modifier.weight(1f)) {
                MSSelect(room.name, rooms.map { "${it.name} · ${it.capacity}석" }, { roomId = rooms[it].id; conflicts = emptyList() })
            }
        }
        timeError?.let { HelpText(it, c.danger, Lucide.circleAlert) }
        if (!single) {
            MSOption(scope == 0, "${date.label()}만", "이 날짜의 사용만 ${withRo(newLabel)} 바뀌어요. 다른 날짜는 그대로예요.", { scope = 0; conflicts = emptyList() })
            if (showFrom) {
                MSOption(
                    scope == 1,
                    "${date.short()}부터 이후 모두",
                    "${date.short()}부터 ${all.size - index}회가 바뀌어요. 지난 ${index}회는 그대로예요.",
                    { scope = 1; conflicts = emptyList() },
                )
            }
            MSOption(scope == 2, "모든 날짜", "${all.first().short()}부터 ${all.size}회가 모두 바뀌어요.", { scope = 2; conflicts = emptyList() }) {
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

/**
 * 일정 수정 대화상자의 저장. [startTime]·[endTime]·[classroomId] 는 대화상자에 적힌 값 — 고른 범위의 날짜들이 갖게 될 값이다.
 * 여러 번 쓰므로 한 트랜잭션 안에서 부른다 ([com.example.pclectmng.occupy.ui.AppState.save]).
 *
 * - 이 날짜만 / 이 날짜부터: 그 날짜에 걸려 있던 변경·취소를 먼저 걷는다. 남겨 두면 그 날짜에서 옛 값이 새 값을 덮는다.
 * - 모든 날짜: [alignModified] 면 날짜별로 바꿔 둔 변경을 모두 걷어 새 값으로 맞춘다.
 *
 * 적힌 값이 규칙과 같으면 규칙은 건드리지 않는다 — 걸려 있던 변경을 걷는 것만으로 원래대로 돌아간다.
 */
internal fun OccupyService.saveScheduleEdit(
    occ: RoomOccupancyDTO,
    scope: EditScope,
    startTime: LocalTime,
    endTime: LocalTime,
    classroomId: ClassroomId,
    alignModified: Boolean = false,
    overlapReason: String? = null,
): SaveResult<Unit> {
    when (scope) {
        is EditScope.Only -> restoreOccurrence(occ.id, scope.date)
        is EditScope.From -> restoreOccurrence(occ.id, scope.from)
        EditScope.All -> if (alignModified) occ.deltas.filter { it.type == ExceptionType.MODIFY }.forEach { deleteException(it.id) }
    }
    if (startTime == occ.startTime && endTime == occ.endTime && classroomId == occ.classroomId) return SaveResult.Saved(Unit, emptyList())
    val change = ScheduleChange(
        classroomId = classroomId.takeIf { it != occ.classroomId },
        startTime = startTime.takeIf { it != occ.startTime },
        endTime = endTime.takeIf { it != occ.endTime },
    )
    return editOccupancy(occ.id, scope, change, overlapReason)
}

@Composable
fun RadioLine(selected: Boolean, text: String, onClick: () -> Unit) {
    Row(
        Modifier.interactive(onClick, hover = LocalPalette.current.surfaceWindow).padding(2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        MSRadio(selected)
        Txt(text, MSType.table)
    }
}

/** 저장하려는 변경이 만든 중복 + 사유 입력. 사유를 쓰면 저장할 수 있다. */
@Composable
fun OverlapReason(conflicts: List<ConflictDTO>, reason: String, onReason: (String) -> Unit) {
    val c = LocalPalette.current
    val pairs = conflicts.map { it.occupancyId1 to it.occupancyId2 }.distinct().size
    val days = conflicts.map { it.date }.distinct().sorted()
    MSBanner(Tone.Warning) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Txt(
                "이렇게 변경하면 일정 ${pairs}쌍이 ${days.size}회 겹치게 됩니다. ${days.take(3).joinToString(", ") { it.short() }}" + (if (days.size > 3) " 외 ${days.size - 3}회" else "") +
                    ". 시간 또는 강의실을 변경하거나, 사유를 입력하여 중복을 무시하도록 처리하세요.",
                MSType.table,
                c.warningText,
            )
            MSInput(reason, onReason, Modifier.fillMaxWidth(), placeholder = "사유 (예: 기말고사 대체로 수업 없음)")
        }
    }
}

/** 취소 범위 — 이 날짜만 취소 / 사용 전체 취소 */
@Composable
fun CancelDialog(appState: AppState, t: PeekTarget) {
    val usage = remember(t) { appState.db.findUsage(t.usageId) } ?: run { appState.sheet = null; return }
    val canDate = t.occupancyId != null && t.date != null
    var scope by remember { mutableStateOf(if (canDate) 0 else 1) }
    MSDialog(
        title = "취소할 범위를 골라 주세요",
        subtitle = "‘${usage.usageName}’" + (t.date?.let { "의 ${it.label()} 사용이에요." } ?: "이에요."),
        width = 520.dp,
        footer = {
            Spacer(Modifier.weight(1f))
            MSButton("닫기", { appState.sheet = null })
            if (scope == 0) {
                MSButton("이 날짜 취소", {
                    appState.write("${t.date!!.label()} ‘${usage.usageName}’ 사용이 취소됨") { cancelOccurrence(t.occupancyId!!, t.date) }
                        ?.let { appState.sheet = null }
                }, kind = Btn.DangerWeak)
            } else {
                MSButton("사용 취소", {
                    appState.write("‘${usage.usageName}’ 사용 1건이 취소됨") { cancelUsage(usage.id) }?.let {
                        appState.sheet = null
                        appState.peekWhat = null
                    }
                }, kind = Btn.Danger)
            }
        },
    ) {
        if (canDate) {
            MSOption(scope == 0, "${t.date.label()}만 취소", "이 날짜의 사용만 취소됩니다.", { scope = 0 })
        }
        MSOption(scope == 1, "사용 전체 취소", "앞으로 남은 모든 사용이 삭제됩니다.", { scope = 1 })
    }
}

@Composable
fun BulkCancelDialog(appState: AppState, usageIds: List<RoomUsageId>) {
    val usages = remember(usageIds) { usageIds.mapNotNull { appState.db.findUsage(it) } }
    val onlyDelete = usages.any { it.usageType == UsageType.BLOCK || it.isCanceled }
    var delete by remember { mutableStateOf(onlyDelete) }
    val status = if (usages.all { it.usageType == UsageType.REGULAR_CLASS }) "폐강" else "사용 취소"
    MSDialog("선택한 신청 ${usages.size}건 처리", footer = {
        Spacer(Modifier.weight(1f))
        MSButton("닫기", { appState.sheet = null })
        MSButton(if (delete) "영구 삭제 확인" else "$status 확인", {
            appState.write("신청 ${usages.size}건 처리 완료") {
                usages.forEach { if (delete) deleteUsage(it.id) else cancelUsage(it.id) }
            }?.let { appState.sheet = null; appState.peekWhat = null }
        }, kind = Btn.Danger)
    }) {
        if (!onlyDelete) MSOption(!delete, status, "신청은 목록에 남고 모든 날짜의 시간표에서 제외됩니다.", { delete = false })
        MSOption(delete, "신청 전체 영구 삭제", "선택한 신청과 모든 일정이 삭제됩니다. 복구할 수 없습니다.", { delete = true })
        usages.forEach { Txt(it.usageName, MSType.table) }
    }
}
