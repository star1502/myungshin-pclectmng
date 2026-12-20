package com.example.pclectmng.occupy.ui.edit


import com.example.pclectmng.occupy.ui.common.input

import com.example.pclectmng.occupy.format.short

import com.example.pclectmng.occupy.ui.common.ruleLabel

import com.example.pclectmng.occupy.format.label
import com.example.pclectmng.occupy.format.period

import com.example.pclectmng.occupy.DTO.cancelLabel

import com.example.pclectmng.occupy.api.ScheduleEditReview

import com.example.pclectmng.occupy.ui.common.dialogData
import com.example.pclectmng.occupy.ui.common.rememberApiRead
import com.example.pclectmng.occupy.ui.common.rememberLoaded

import com.example.pclectmng.occupy.api.EditRange
import com.example.pclectmng.occupy.api.ConflictApproval
import com.example.pclectmng.occupy.api.OccupyApi
import com.example.pclectmng.occupy.api.SaveResult

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.ConflictDTO
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.PeekTarget
import com.example.pclectmng.occupy.ui.Sheet
import com.example.pclectmng.occupy.ui.common.Btn
import com.example.pclectmng.occupy.ui.common.MSBannerText
import com.example.pclectmng.occupy.ui.common.MSButton
import com.example.pclectmng.occupy.ui.common.MSDialog
import com.example.pclectmng.occupy.ui.common.MSField
import com.example.pclectmng.occupy.ui.common.MSInput
import com.example.pclectmng.occupy.ui.common.MSOption
import com.example.pclectmng.occupy.ui.common.MSSelect
import com.example.pclectmng.occupy.ui.common.MSType
import com.example.pclectmng.occupy.ui.common.HelpText
import com.example.pclectmng.occupy.ui.common.LocalPalette
import com.example.pclectmng.occupy.ui.common.Lucide
import com.example.pclectmng.occupy.ui.common.TimeInput
import com.example.pclectmng.occupy.ui.common.Tone
import com.example.pclectmng.occupy.ui.common.Txt
import com.example.pclectmng.occupy.ui.common.tnum
import com.example.pclectmng.occupy.format.parseTime
import com.example.pclectmng.occupy.ui.common.timeRange
import com.example.pclectmng.occupy.ui.common.BtnSize

import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.ui.common.DateField
import com.example.pclectmng.occupy.format.parseDate
import com.example.pclectmng.occupy.ui.common.MSSpace

@Composable
fun EditDialog(appState: AppState, t: PeekTarget, rooms: List<ClassroomDTO>) {
    val (usageName, occ, date) = appState.dialogData("일정 수정", t) {
        scheduleEditTarget(t.usageId, t.occupancyId, t.date)
    } ?: return
    val form = remember(occ, date) { ScheduleEditForm(occ, date) }
    val dates = form.dates
    val single = form.single
    val initial = form.initial
    var start by remember { mutableStateOf(initial.start) }
    var end by remember { mutableStateOf(initial.end) }
    var roomId by remember { mutableStateOf(initial.roomId) }
    var targetDateText by remember { mutableStateOf(initial.targetDate) }
    var scope by remember { mutableStateOf(initial.scope) }
    var showPeriodOption by remember { mutableStateOf(form.hasPeriodDelta) }
    var effective by remember { mutableStateOf(initial.effective) }
    var periodFromText by remember { mutableStateOf(initial.periodFrom) }
    var periodToText by remember { mutableStateOf(initial.periodTo) }
    var align by remember { mutableStateOf(initial.align) }
    var note by remember { mutableStateOf(initial.note) }
    val input = ScheduleEditInput(start, end, roomId, targetDateText, scope, effective, periodFromText, periodToText, align, note)
    val st = parseTime(start)
    val et = parseTime(end)
    val targetDate = parseDate(targetDateText)
    val canMoveDate = form.canMoveDate(scope)
    val movingDate = canMoveDate && targetDate != null && targetDate != date
    // 바꿀 수 있는지, 한 번 더 물어야 하는지, 빈 강의실 상태는 받는 쪽에서 판단한다.
    val request = form.request(input)
    val check = appState.rememberApiRead(request) { reviewScheduleEdit(request) }
    // 아직 확인을 받지 못했으면 바뀐 것이 없는 것으로 보아 저장 버튼을 꺼 둔다.
    val review = check.result?.getOrElse { ScheduleEditReview(it.message, false, false, null) } ?: ScheduleEditReview(null, false, false, null)
    val issue = review.issue
    var conflicts by remember(input.conflictKey()) { mutableStateOf<List<ConflictDTO>>(emptyList()) }
    val c = LocalPalette.current
    val fitsByRoom = remember(review.roomFits) { review.roomFits.associateBy { it.room.id } }
    val selectedFit = fitsByRoom[roomId]
    fun roomOptionLabel(r: ClassroomDTO): String {
        val fit = fitsByRoom[r.id]
        val status = when {
            fit == null -> r.seatsLabel
            !fit.isFree -> {
                val first = fit.busy.first()
                "사용 중 (${first.usageName})"
            }
            fit.tooSmall -> "정원 초과 · ${r.seatsLabel}"
            fit.missingPrograms.isNotEmpty() -> "프로그램 부족 · ${r.seatsLabel}"
            else -> "추천 · ${r.seatsLabel}"
        }
        return "${r.name} · ${r.campus.label} · $status"
    }
    fun saveChanges(approval: ConflictApproval? = null) {
        if (issue != null || !review.changed || (conflicts.isNotEmpty() && approval == null)) return
        appState.save("일정 변경 완료", then = { result ->
            conflicts = result
            if (result.isEmpty()) {
                appState.sheet = null
                appState.peekWhat = null
                appState.roomId = roomId
                form.dayAfterSave(input)?.let { appState.day = it }
            }
        }) { saveScheduleEdit(request, approval) }
    }
    val movingClass = review.needsMoveConfirm
    MSDialog("일정 변경", "‘${usageName}’ · ${occ.ruleLabel()}", 620.dp, footer = {
        Spacer(Modifier.weight(1f))
        MSButton("닫기", { appState.sheet = null })
        if (check.error != null) MSButton("다시 확인", check.retry)
        MSButton(
            if (movingClass) "정규수업 이동 확인" else "변경 확인",
            { saveChanges() },
            kind = Btn.Primary,
            enabled = review.canSave(conflicts),
        )
    }) {
        Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.md), verticalAlignment = Alignment.Top) {
            if (canMoveDate) MSField("날짜", Modifier.width(154.dp)) {
                DateField(targetDateText, { targetDateText = it }, Modifier.fillMaxWidth())
            }
            MSField("시작") { TimeInput(start, { start = it }, st == null) }
            MSField("종료") { TimeInput(end, { end = it }, et == null || st != null && et <= st) }
            MSField("강의실", Modifier.weight(1f)) {
                val labels = rooms.map(::roomOptionLabel)
                val currentLabel = rooms.firstOrNull { it.id == roomId }?.name.orEmpty()
                MSSelect(currentLabel, labels, { roomId = rooms[it].id }, Modifier.fillMaxWidth())
            }
        }
        if (selectedFit != null) {
            when {
                !selectedFit.isFree -> {
                    val busyNames = selectedFit.busy.map { "${it.date.short()} ${it.usageName} (${timeRange(it.startTime, it.endTime)})" }.distinct().take(2).joinToString(", ")
                    val more = if (selectedFit.busy.size > 2) " 외 ${selectedFit.busy.size - 2}건" else ""
                    HelpText("이 시간대에 사용 중: $busyNames$more", c.danger, Lucide.circleAlert)
                }
                selectedFit.tooSmall -> HelpText("정원 초과 · 쓸 수 있는 자리 ${selectedFit.room.seatsLabel}", c.warningText, Lucide.triangleAlert)
                selectedFit.missingPrograms.isNotEmpty() -> HelpText("필요한 프로그램 중 미설치 항목이 있습니다.", c.warningText, Lucide.triangleAlert)
            }
        }
        if (!single && scope == EditRange.ONLY && movingDate) {
            MSBannerText(Tone.Info, "원래 일정(${date.short()})은 휴강 처리되고 ${targetDate.short()}에 보강 일정이 추가됩니다.")
        }
        if (movingClass) {
            MSBannerText(Tone.Warning, "정규수업의 배정 강의실 또는 날짜가 변경됩니다.")
        }
        if (!single) {
            Column(verticalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
                MSOption(
                    scope == EditRange.ONLY,
                    "${date.label()} 하루만 수정",
                    "다른 날짜의 일정은 그대로 유지됩니다.",
                    { scope = EditRange.ONLY },
                    extra = if (scope == EditRange.ONLY) ({
                        MSField("변경 사유", Modifier.fillMaxWidth(), optional = true) {
                            MSInput(note, { note = it }, Modifier.fillMaxWidth(), placeholder = "예: PC 점검, 보강 이동")
                        }
                    }) else null,
                )
                MSOption(
                    scope == EditRange.FROM,
                    "지정한 날부터 수정",
                    "시작일을 포함해 이 반복 일정의 모든 요일이 바뀝니다.",
                    { scope = EditRange.FROM },
                    extra = if (scope == EditRange.FROM) ({
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
                            Txt("적용 시작일", MSType.tableStrong)
                            DateField(effective, { effective = it })
                            review.affectedCount?.let { Txt("총 ${it}회", MSType.caption.tnum(), c.textSecondary) }
                        }
                    }) else null,
                )
                MSOption(
                    scope == EditRange.ALL,
                    "반복 일정 전체 수정",
                    "${dates.first().short()}부터 ${dates.last().short()}까지 · 지난 일정 포함",
                    { scope = EditRange.ALL },
                    extra = if (form.alignShown(scope)) ({
                        com.example.pclectmng.occupy.ui.common.MSCheckbox(align, { align = !align }, "일시 변경된 일정도 새 값으로 통일")
                    }) else null,
                )
                if (showPeriodOption || scope == EditRange.PERIOD) {
                    MSOption(
                        scope == EditRange.PERIOD,
                        "특정 기간만 일시 수정",
                        "지정한 기간의 일정만 일시 변경하고 나머지는 유지합니다.",
                        { scope = EditRange.PERIOD },
                        extra = if (scope == EditRange.PERIOD) ({
                            Column(verticalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
                                    Txt("적용 기간", MSType.tableStrong)
                                    DateField(periodFromText, { periodFromText = it })
                                    Txt("–", MSType.table, c.textSecondary)
                                    DateField(periodToText, { periodToText = it })
                                    review.affectedCount?.let { Txt("총 ${it}회", MSType.caption.tnum(), c.textSecondary) }
                                }
                                MSField("변경 사유", Modifier.fillMaxWidth(), optional = true) {
                                    MSInput(note, { note = it }, Modifier.fillMaxWidth())
                                }
                            }
                        }) else null,
                    )
                } else {
                    MSButton("특정 기간만 일시 수정…", { showPeriodOption = true; scope = EditRange.PERIOD }, kind = Btn.Plain, size = BtnSize.Sm)
                }
            }
        }
        issue?.let { HelpText(it, c.danger, Lucide.circleAlert) }
        if (conflicts.isNotEmpty()) {
            Txt("겹치는 일정이 있습니다.", MSType.tableStrong, c.danger)
            fun otherId(item: ConflictDTO) =
                if (item.occupancyId1 == occ.id || item.usageId1 == t.usageId) item.usageId2 else item.usageId1
            val previous = ConflictLines(appState, conflicts, rooms, ::otherId) {
                val suppressed = suppressDuplicateOccupancies().map { it.occupancyId1 to it.occupancyId2 }.toSet()
                conflicts.all { (it.occupancyId1 to it.occupancyId2) in suppressed }
            }
            if (previous == true) {
                var reason by remember(conflicts) { mutableStateOf("") }
                Txt("이미 무시한 중복입니다. 다시 무시하면 기존 사유가 바뀝니다.", MSType.table)
                MSInput(reason, { reason = it }, Modifier.fillMaxWidth(), placeholder = "새 중복 무시 사유")
                MSButton("다시 무시하고 저장", { saveChanges(ConflictApproval(conflicts, reason)) },
                    enabled = reason.isNotBlank() && issue == null && review.changed)
            }
        }
    }
}

@Composable
fun CancelDialog(appState: AppState, t: PeekTarget) {
    var attempt by remember(t) { mutableStateOf(0) }
    // 아직 읽지 못했으면 아무것도 그리지 않는다.
    val result = appState.rememberLoaded(t, attempt) { appState.api.loadCancelTarget(t) } ?: return
    val usage = result.getOrNull()
    if (usage == null) {
        MSDialog(if (t.occupancyId != null) "일정 삭제" else "신청 처리", footer = {
            MSButton("닫기", { appState.sheet = null })
            MSButton("다시 확인", { attempt++ })
        }) {
            HelpText(result.exceptionOrNull()?.message.orEmpty(), LocalPalette.current.danger, Lucide.circleAlert)
        }
        return
    }
    val choices = CancelChoices(usage, t)
    val rule = choices.rule
    val date = choices.date
    var option by remember(t, choices.repeated, choices.permanent) { mutableStateOf(choices.initial) }
    var showPeriodOption by remember(t) { mutableStateOf(false) }
    var periodFromText by remember(t) { mutableStateOf(date?.input().orEmpty()) }
    var periodToText by remember(t) { mutableStateOf(date?.input().orEmpty()) }
    val periodFrom = parseDate(periodFromText)
    val periodTo = parseDate(periodToText)
    val action = choices.action(option)
    // 범위를 바꾼 뒤 확인이 돌아올 때까지는 앞선 범위의 확인이 남아 있다. 지금 고른 범위의 확인일 때만 실행할 수 있게 한다.
    val scopeKey = listOf(option, periodFromText, periodToText, rule)
    val prepared = appState.rememberLoaded(t, option, periodFromText, periodToText, attempt, rule) {
        scopeKey to appState.api.prepareCancel(t, option, rule, periodFrom, periodTo)
    }?.takeIf { it.first == scopeKey }?.second
    MSDialog(
        choices.title,
        "‘${usage.usageName}’",
        width = 560.dp,
        footer = {
            Spacer(Modifier.weight(1f))
            MSButton("닫기", { appState.sheet = null })
            if (prepared is CancelAction.Blocked) MSButton("다시 확인", { attempt++ })
            MSButton(
                "$action 확인",
                {
                    if (prepared !is CancelAction.Ready) return@MSButton
                    appState.write("${usage.usageName} · $action 완료", then = {
                        appState.sheet = null
                        appState.peekWhat = null
                    }, failed = { attempt++ }, call = prepared.submit)
                },
                kind = choices.buttonKind(option),
                enabled = prepared is CancelAction.Ready,
            )
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
            val periodShown = showPeriodOption || option == CancelOption.PERIOD
            // 기간 지정이 펼쳐지거나 접혀도 다른 선택지의 포커스와 상태가 유지되도록 선택지마다 키를 붙인다.
            choices.options(periodShown).forEach { o -> key(o) {
                MSOption(
                    option == o,
                    choices.label(o),
                    when (o) {
                        CancelOption.ONLY -> date!!.label()
                        CancelOption.FROM -> "${date!!.short()}부터 같은 반복 일정의 모든 요일 삭제"
                        CancelOption.ALL -> "${rule!!.ruleLabel()} · 이 사용신청의 다른 반복 일정은 유지하기"
                        CancelOption.PERIOD -> "지정한 기간 안의 일정만 제외하고 나머지는 유지합니다."
                        CancelOption.CANCEL_USAGE -> cancelOptionText(usage.usageType == UsageType.REGULAR_CLASS)
                        CancelOption.DELETE_USAGE -> "이 신청과 관련된 모든 기록이 영구적으로 삭제되며 복구할 수 없습니다."
                    },
                    { option = o },
                    extra = if (o == CancelOption.PERIOD && option == CancelOption.PERIOD) ({
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
                            Txt("기간", MSType.tableStrong)
                            DateField(periodFromText, { periodFromText = it })
                            Txt("–", MSType.table, LocalPalette.current.textSecondary)
                            DateField(periodToText, { periodToText = it })
                        }
                    }) else null,
                )
            } }
            if (choices.hasPeriod && !periodShown) {
                MSButton(
                    if (choices.suspendDay) "특정 기간만 지정해 휴강…" else "특정 기간만 지정해 삭제…",
                    { showPeriodOption = true; option = CancelOption.PERIOD },
                    kind = Btn.Plain,
                    size = BtnSize.Sm,
                )
            }
        }
        when (prepared) {
            is CancelAction.Blocked -> HelpText(prepared.message, LocalPalette.current.danger, Lucide.circleAlert)
            is CancelAction.Ready -> if (prepared.removesUsage) {
                MSBannerText(Tone.Danger, "마지막 일정이므로 신청 정보와 연결된 기록도 영구 삭제됩니다.")
            }
            null -> Unit
        }
    }
}

/** 신청 처리 대화상자에서 사용 취소·폐강 선택지의 설명. 정규수업이면 [classes]. */
private fun cancelOptionText(classes: Boolean) =
    if (classes) "모든 날짜가 시간표에서 빠지고, 데이터베이스에 ‘폐강’ 기록이 남습니다.\n나중에 다시 개설하면 ‘폐강 해제’로 되살릴 수 있습니다."
    else "모든 날짜가 시간표에서 빠지고, 데이터베이스에 ‘취소됨’ 기록이 남습니다.\n나중에 다시 대여 요청이 들어오면 ‘사용 취소 해제’로 되살릴 수 있습니다."

@Composable
fun BulkCancelDialog(appState: AppState, usageIds: List<RoomUsageId>) {
    val usages = appState.dialogData("선택한 신청 처리", usageIds) { selectedUsages(usageIds) } ?: return
    val cancelable = usages.filterNot { it.onlyDeletable }
    val skippedCount = usages.size - cancelable.size
    val canSoftCancel = cancelable.isNotEmpty()
    val allCancelable = skippedCount == 0
    var delete by remember(usages) { mutableStateOf(!canSoftCancel) }
    val status = if (canSoftCancel) cancelable.cancelLabel else usages.cancelLabel
    val targetCount = if (delete) usages.size else cancelable.size
    MSDialog("선택한 신청 ${usages.size}건 처리", width = 560.dp, footer = {
        Spacer(Modifier.weight(1f))
        MSButton("닫기", { appState.sheet = null })
        MSButton(
            if (delete) "영구 삭제 확인 (${usages.size}건)" else "$status 확인 (${targetCount}건)",
            {
                appState.write("신청 ${targetCount}건 처리 완료", then = { appState.sheet = null; appState.peekWhat = null }) {
                    if (delete) deleteUsages(usageIds) else cancelUsages(cancelable.map { it.id })
                }
            },
            kind = Btn.Danger,
        )
    }) {
        Column(verticalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
            if (canSoftCancel) {
                MSOption(
                    !delete,
                    if (allCancelable) "$status 처리 (${cancelable.size}건)" else "취소 가능한 신청 ${cancelable.size}건만 $status 처리",
                    if (allCancelable) cancelOptionText(status == "폐강")
                    else "대여불가 또는 이미 처리된 ${skippedCount}건은 건너뛰고, 활성 신청만 기록을 남기며 처리합니다.",
                    { delete = false },
                )
            } else {
                HelpText("선택한 신청이 모두 대여불가 또는 이미 처리된 건입니다. 영구 삭제만 가능합니다.", LocalPalette.current.danger, Lucide.circleAlert)
            }
            MSOption(
                delete,
                if (allCancelable) "데이터베이스에서 영구 삭제" else "선택한 ${usages.size}건 모두 영구 삭제",
                "선택한 신청과 관련된 모든 기록이 영구적으로 삭제되며 복구할 수 없습니다.",
                { delete = true },
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(MSSpace.xxs)) {
            usages.forEach { u ->
                val note = if (!delete && u.onlyDeletable) " (제외)" else ""
                Txt("${u.usageName}$note", MSType.table, if (!delete && u.onlyDeletable) LocalPalette.current.textSecondary else LocalPalette.current.text)
            }
        }
    }
}

@Composable
fun RestoreUsageDialog(appState: AppState, usageId: RoomUsageId, rooms: List<ClassroomDTO>) {
    val usage = appState.dialogData("신청 복원", usageId) { selectedUsages(listOf(usageId)).single() } ?: return
    val actionLabel = if (usage.usageType == UsageType.REGULAR_CLASS) "폐강 해제" else "사용 취소 해제"
    RestoreDialog(
        appState, rooms, usage.id,
        resetOn = arrayOf(usage),
        action = actionLabel,
        subtitle = "‘${usage.usageName}’",
        description = "이 신청의 모든 일정을 다시 시간표에 표시합니다.",
        done = "${usage.usageName} · $actionLabel 완료",
    ) { approval ->
        restoreUsage(usage.id, approval, seen = usage)
    }
}

@Composable
fun RestoreCanceledDialog(appState: AppState, sheet: Sheet.RestoreCanceled, rooms: List<ClassroomDTO>) {
    val usage = appState.dialogData("휴강 해제", sheet) { cancelTarget(sheet.usageId, sheet.occupancyId, sheet.from) } ?: return
    val rule = usage.roomOccupancies.firstOrNull { it.id == sheet.occupancyId } ?: return
    val dateText = if (sheet.from == sheet.to) sheet.from.label() else period(sheet.from, sheet.to)
    val roomName = rooms.firstOrNull { it.id == rule.classroomId }?.name
    RestoreDialog(
        appState, rooms, usage.id,
        resetOn = arrayOf(rule, sheet),
        action = "휴강 해제",
        subtitle = "‘${usage.usageName}’ · $dateText",
        description = "휴강을 해제하여 원래 일정(${roomName.orEmpty()} · ${timeRange(rule.startTime, rule.endTime)})으로 다시 표시합니다.",
        done = "$dateText 휴강 해제 완료",
    ) { approval ->
        restoreCanceledOccurrence(rule.id, sheet.from, sheet.to, seen = rule, approval = approval)
    }
}

/**
 * 취소·폐강한 신청이나 휴강한 날짜를 되살리는 대화상자의 뼈대. 겹치는 일정이 있으면 저장되지 않고 그 일정들이 표시되며,
 * 사유를 적으면 중복을 무시하고 되살릴 수 있다. [resetOn]의 값이 하나라도 바뀌면 표시된 중복이 비워진다.
 * [restore]의 인자는 확인한 중복과 사유([ConflictApproval])다(처음 시도에서는 null).
 */
@Composable
private fun RestoreDialog(
    appState: AppState,
    rooms: List<ClassroomDTO>,
    ownUsageId: RoomUsageId,
    resetOn: Array<out Any?>,
    action: String,
    subtitle: String,
    description: String,
    done: String,
    restore: OccupyApi.(ConflictApproval?) -> SaveResult<*>,
) {
    var conflicts by remember(*resetOn) { mutableStateOf<List<ConflictDTO>>(emptyList()) }
    var reason by remember(conflicts) { mutableStateOf("") }
    fun submit(approval: ConflictApproval? = null) {
        appState.save(done, then = { result ->
            conflicts = result
            if (result.isEmpty()) appState.sheet = null
        }) {
            restore(approval)
        }
    }
    MSDialog(action, subtitle, width = 540.dp, footer = {
        Spacer(Modifier.weight(1f))
        MSButton("닫기", { appState.sheet = null })
        if (conflicts.isEmpty()) {
            MSButton("$action 확인", { submit() }, kind = Btn.Primary)
        } else {
            MSButton("무시하고 $action", { submit(ConflictApproval(conflicts, reason)) }, kind = Btn.Primary, enabled = reason.isNotBlank())
        }
    }) {
        Txt(description, MSType.table)
        if (conflicts.isNotEmpty()) {
            RestoreConflictSection(appState, conflicts, rooms, reason, { reason = it }, ownUsageId = ownUsageId)
        }
    }
}

@Composable
private fun RestoreConflictSection(
    appState: AppState,
    conflicts: List<ConflictDTO>,
    rooms: List<ClassroomDTO>,
    reason: String,
    onReasonChange: (String) -> Unit,
    ownUsageId: RoomUsageId,
) {
    val c = LocalPalette.current
    Txt("취소·휴강 사이에 등록된 일정과 겹칩니다. 사유를 입력하면 중복을 무시하고 복원할 수 있습니다.", MSType.tableStrong, c.danger)
    fun otherId(item: ConflictDTO) = if (item.usageId1 == ownUsageId) item.usageId2 else item.usageId1
    ConflictLines(appState, conflicts, rooms, ::otherId) {}
    MSField("중복 무시 사유") {
        MSInput(reason, onReasonChange, Modifier.fillMaxWidth(), placeholder = "중복 무시 사유 입력")
    }
}

/**
 * 겹치는 일정을 한 줄씩 적는다: 날짜 · 강의실 · 상대 신청 이름 · 두 일정의 시간. 상대 신청의 번호는 [otherId]에서 정해진다.
 * 상대 신청 이름은 [extra]와 같은 조회에서 함께 읽힌다. 반환값은 [extra]의 값이다(아직 읽지 못했거나 읽기에 실패했으면 null).
 */
@Composable
private fun <T> ConflictLines(
    appState: AppState,
    conflicts: List<ConflictDTO>,
    rooms: List<ClassroomDTO>,
    otherId: (ConflictDTO) -> RoomUsageId,
    extra: OccupyApi.() -> T,
): T? {
    val c = LocalPalette.current
    val names = appState.rememberApiRead(conflicts) {
        val more = extra()
        conflicts.map(otherId).distinct().associateWith { findUsage(it)?.usageName } to more
    }
    names.error?.let {
        HelpText(it.message.orEmpty(), c.danger, Lucide.circleAlert)
        MSButton("다시 확인", names.retry)
    }
    conflicts.forEach { item ->
        val other = otherId(item)
        Txt(
            "${item.date.label()} · ${rooms.find { it.id == item.classroomId }?.name} · ${names.value?.first?.get(other).orEmpty()} · " +
                "${timeRange(item.startTime1, item.endTime1)} / ${timeRange(item.startTime2, item.endTime2)}",
            MSType.table,
        )
    }
    return names.value?.second
}
