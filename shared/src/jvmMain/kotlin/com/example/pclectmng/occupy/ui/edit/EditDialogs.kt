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
import kotlinx.datetime.LocalTime

import com.example.pclectmng.occupy.db.entity.UsageType
import com.example.pclectmng.occupy.ui.common.DateField
import com.example.pclectmng.occupy.ui.common.input
import com.example.pclectmng.occupy.ui.common.parseDate
import com.example.pclectmng.occupy.ui.common.MSSpace

@Composable
fun EditDialog(appState: AppState, t: PeekTarget, rooms: List<ClassroomDTO>) {
    val date = t.date ?: return
    val usage = remember(t) { appState.db.findUsage(t.usageId) } ?: return
    val occ = usage.roomOccupancies.firstOrNull { it.id == t.occupancyId } ?: return
    val current = occ.deltas.firstOrNull { date in it.startDate..it.endDate }
    val dates = remember(occ) { occ.occurrenceDates().toList() }
    val single = dates.size == 1
    var start by remember { mutableStateOf((current?.newStartTime ?: occ.startTime).hm()) }
    var end by remember { mutableStateOf((current?.newEndTime ?: occ.endTime).hm()) }
    var roomId by remember { mutableStateOf(current?.newClassroomId ?: occ.classroomId) }
    var scope by remember { mutableStateOf(if (single) 2 else 0) }
    var effective by remember { mutableStateOf(date.input()) }
    var align by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf(current?.reason.orEmpty()) }
    val st = parseTime(start)
    val et = parseTime(end)
    val from = parseDate(effective)
    val newRoom = roomId != occ.classroomId
    val newTime = st != occ.startTime || et != occ.endTime
    val issue = when {
        st == null || et == null -> "시작과 종료 시간을 입력하세요. 예시 09, 0930, 09:30"
        st >= et -> "종료 시간은 시작 시간보다 늦어야 합니다."
        scope == 0 && newRoom && newTime -> "하루만 변경할 때는 강의실과 시간 중 하나만 변경할 수 있습니다."
        scope == 1 && (from == null || from !in occ.startDate..dates.last()) -> "적용 시작일이 일정 기간을 벗어났습니다."
        else -> null
    }
    var conflicts by remember(scope, st, et, roomId, effective, align) { mutableStateOf<List<ConflictDTO>>(emptyList()) }
    val c = LocalPalette.current
    var confirmMove by remember { mutableStateOf(false) }
    val movingClass = usage.usageType == UsageType.REGULAR_CLASS && roomId != (current?.newClassroomId ?: occ.classroomId)
    fun saveChanges() {
        val range = when (scope) {
            0 -> EditScope.Only(date)
            1 -> EditScope.From(from!!)
            else -> EditScope.All
        }
        val result = appState.save("일정 변경 완료") {
            saveScheduleEdit(occ, range, st!!, et!!, roomId, align || single, moveReason = note.takeIf { scope == 0 })
        }
        if (result != null) {
            conflicts = result
            if (result.isEmpty()) {
                appState.sheet = null
                appState.peekWhat = null
                appState.roomId = roomId
                if (scope == 1) appState.day = dates.first { it >= from!! }
            }
        }
    }
    MSDialog("일정 수정", "‘${usage.usageName}’ · ${occ.ruleLabel()}", 560.dp, footer = {
        Spacer(Modifier.weight(1f))
        MSButton("닫기", { appState.sheet = null })
        MSButton("변경 확인", {
            if (movingClass) {
                confirmMove = true
                return@MSButton
            }
            saveChanges()
        }, kind = Btn.Primary, enabled = issue == null && conflicts.isEmpty() &&
            (newTime || newRoom || current != null || scope == 2 && align))
    }) {
        Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.lg)) {
            MSField("시작") { TimeInput(start, { start = it }, st == null) }
            MSField("종료") { TimeInput(end, { end = it }, et == null || st != null && et <= st) }
            MSField("강의실", Modifier.weight(1f)) {
                val labels = rooms.map { "${it.name} · ${it.campus.label} · ${it.capacity}석" }
                MSSelect(labels.getOrNull(rooms.indexOfFirst { it.id == roomId }).orEmpty(), labels, { roomId = rooms[it].id })
            }
        }
        if (!single) {
            MSOption(scope == 0, "${date.label()} 하루만 수정", "다른 날짜의 일정은 유지됩니다.", { scope = 0 })
            if (scope == 0) MSField("변경 사유", optional = true) { MSInput(note, { note = it }, Modifier.fillMaxWidth()) }
            MSOption(scope == 1, "지정한 날부터 수정", "시작일을 포함해 이 반복 일정의 모든 요일이 바뀝니다.", { scope = 1 })
            if (scope == 1) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.ml)) {
                Txt("적용 시작일", MSType.tableStrong)
                DateField(effective, { effective = it })
                if (from != null) Txt("총 ${dates.count { day -> day >= from && occ.deltas.none { it.type == ExceptionType.CANCEL && day in it.startDate..it.endDate } }}회", MSType.table, c.textSecondary)
            }
            MSOption(scope == 2, "반복 일정 전체 수정", "${dates.first().short()}부터 ${dates.last().short()}까지 · 지난 일정 포함", { scope = 2 })
            if (scope == 2 && occ.deltas.any { it.type == ExceptionType.MODIFY }) {
                com.example.pclectmng.occupy.ui.common.MSCheckbox(align, { align = !align }, "일시 변경된 일정도 새 값으로 통일")
            }
        }
        issue?.let { HelpText(it, c.danger, Lucide.circleAlert) }
        if (conflicts.isNotEmpty()) {
            Txt("겹치는 일정이 있습니다. 시간 또는 강의실을 변경하세요.", MSType.tableStrong, c.danger)
            conflicts.forEach { item ->
                val other = if (item.occupancyId1 == occ.id || item.usageId1 == t.usageId) item.usageId2 else item.usageId1
                Txt("${item.date.label()} · ${rooms.find { it.id == item.classroomId }?.name} · ${appState.db.findUsage(other)?.usageName.orEmpty()} · " +
                    "${timeRange(item.startTime1, item.endTime1)} / ${timeRange(item.startTime2, item.endTime2)}", MSType.table)
            }
        }
    }
    if (confirmMove) MSDialog("정규수업을 이동하시겠습니까?",
        "${usage.usageName} · ${rooms.find { it.id == roomId }?.name} · ${timeRange(st!!, et!!)}", footer = {
            MSButton("돌아가기", { confirmMove = false })
            MSButton("이동 확인", { confirmMove = false; saveChanges() }, kind = Btn.Primary)
        })
}

/** 기존 예외의 해제까지 포함해 변경 전후를 한 번만 비교한다. */
internal fun OccupyService.saveScheduleEdit(
    occ: RoomOccupancyDTO, scope: EditScope, startTime: LocalTime, endTime: LocalTime, classroomId: ClassroomId,
    alignModified: Boolean = false, overlapReason: String? = null, moveReason: String? = null,
): SaveResult<Unit> {
    if (startTime == occ.startTime && endTime == occ.endTime && classroomId == occ.classroomId && scope is EditScope.Only) {
        return restoreOccurrence(occ.id, scope.date, overlapReason)
    }
    val change = ScheduleChange(
        classroomId = classroomId.takeIf { it != occ.classroomId },
        startTime = startTime.takeIf { it != occ.startTime || scope !is EditScope.Only },
        endTime = endTime.takeIf { it != occ.endTime },
        reason = moveReason?.trim()?.ifEmpty { null },
    )
    return editOccupancy(occ.id, scope, change, overlapReason, alignModified, resetFirst = true)
}

@Composable
fun CancelDialog(appState: AppState, t: PeekTarget) {
    val usage = remember(t) { appState.db.findUsage(t.usageId) } ?: return
    val rule = usage.roomOccupancies.firstOrNull { it.id == t.occupancyId }
    val date = t.date
    val tile = rule != null && date != null
    val repeated = rule != null && rule.occurrenceDates().take(2).count() > 1
    val permanent = usage.usageType == UsageType.BLOCK || usage.isCanceled
    val status = if (usage.usageType == UsageType.REGULAR_CLASS) "폐강" else "사용 취소"
    var option by remember { mutableStateOf(if (tile && !repeated) 2 else if (!tile && permanent) 1 else 0) }
    val action = if (tile || option == 1) "삭제" else status
    MSDialog(if (tile) "일정 삭제" else "신청 처리", "‘${usage.usageName}’", width = 540.dp, footer = {
        Spacer(Modifier.weight(1f))
        MSButton("닫기", { appState.sheet = null })
        MSButton("$action 확인", {
            appState.write("${usage.usageName} · $action 완료") {
                if (tile) {
                    deleteOccupancy(rule.id, when (option) {
                        0 -> EditScope.Only(date)
                        1 -> EditScope.From(date)
                        else -> EditScope.All
                    })
                } else if (option == 1) deleteUsage(usage.id) else cancelUsage(usage.id)
            }?.let { appState.sheet = null; appState.peekWhat = null }
        }, kind = Btn.Danger)
    }) {
        if (tile) {
            if (repeated) {
                MSOption(option == 0, "이 날만 삭제", date.label(), { option = 0 })
                MSOption(option == 1, "이 날부터 이후 일정 모두 삭제", "${date.short()}부터 같은 반복 일정의 모든 요일 삭제", { option = 1 })
            }
            MSOption(option == 2, if (repeated) "이 반복 일정 전체 삭제" else "이 일정 삭제",
                "${rule.ruleLabel()} · 다른 강의실과 별도 일정은 유지", { option = 2 })
            if (usage.roomOccupancies.size == 1 && (option == 2 || option == 1 && date == rule.firstOccurrence))
                Txt("마지막 일정이므로 신청 정보와 연결된 기록도 영구 삭제됩니다.", MSType.table, LocalPalette.current.danger)
        } else {
            if (!permanent) {
                val filter = if (usage.usageType == UsageType.REGULAR_CLASS) "수업 목록의 ‘폐강 포함’" else "사용 목록의 ‘취소된 사용 포함’"
                MSOption(option == 0, status, "모든 날짜의 시간표에서 빠집니다. ${filter}을 선택하면 기록을 볼 수 있습니다.", { option = 0 })
            }
            MSOption(option == 1, "신청 전체 영구 삭제", "신청과 모든 일정, 날짜별 변경 및 중복 무시 기록을 삭제합니다. 복구할 수 없습니다.", { option = 1 })
        }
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
        if (!onlyDelete) {
            val filter = if (status == "폐강") "폐강 포함" else "취소된 사용 포함"
            MSOption(!delete, status, "모든 날짜의 시간표에서 빠집니다. 목록에서 ‘$filter’을 선택하면 기록을 볼 수 있습니다.", { delete = false })
        } else {
            Txt("대여불가 또는 이미 처리한 신청을 선택했습니다. 영구 삭제만 가능합니다.", MSType.table, LocalPalette.current.danger)
        }
        MSOption(delete, "신청 전체 영구 삭제", "선택한 신청과 모든 일정이 삭제됩니다. 복구할 수 없습니다.", { delete = true })
        usages.forEach { Txt(it.usageName, MSType.table) }
    }
}
