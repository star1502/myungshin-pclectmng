package com.example.pclectmng.occupy.ui.edit


import com.example.pclectmng.occupy.ui.common.input

import com.example.pclectmng.occupy.format.short

import com.example.pclectmng.occupy.ui.common.ruleLabel

import com.example.pclectmng.occupy.format.label
import com.example.pclectmng.occupy.format.period

import com.example.pclectmng.occupy.format.hm

import com.example.pclectmng.occupy.DTO.cancelLabel

import com.example.pclectmng.occupy.api.ScheduleEditReview

import com.example.pclectmng.occupy.ui.common.dialogData
import com.example.pclectmng.occupy.ui.common.rememberApiRead
import com.example.pclectmng.occupy.ui.common.rememberLoaded

import com.example.pclectmng.occupy.api.ScheduleEditRequest

import com.example.pclectmng.occupy.api.EditRange
import com.example.pclectmng.occupy.api.OverlapApproval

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
import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.ConflictDTO
import com.example.pclectmng.occupy.model.ExceptionType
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
    val current = occ.deltas.firstOrNull { date in it.startDate..it.endDate }
    val dates = remember(occ) { occ.occurrenceDates().toList() }
    val single = dates.size == 1
    val hasPeriodDelta = current != null && current.startDate != current.endDate
    var start by remember { mutableStateOf((current?.newStartTime ?: occ.startTime).hm()) }
    var end by remember { mutableStateOf((current?.newEndTime ?: occ.endTime).hm()) }
    var roomId by remember { mutableStateOf(current?.newClassroomId ?: occ.classroomId) }
    var targetDateText by remember { mutableStateOf(date.input()) }
    var scope by remember { mutableStateOf(if (single) 2 else if (hasPeriodDelta) 3 else 0) }
    var showPeriodOption by remember { mutableStateOf(hasPeriodDelta) }
    var effective by remember { mutableStateOf(date.input()) }
    var periodFromText by remember { mutableStateOf((current?.startDate ?: date).input()) }
    var periodToText by remember { mutableStateOf((current?.endDate ?: date).input()) }
    var align by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf(current?.reason.orEmpty()) }
    val st = parseTime(start)
    val et = parseTime(end)
    val targetDate = parseDate(targetDateText)
    val from = parseDate(if (scope == 3) periodFromText else effective)
    val to = parseDate(periodToText)
    val canMoveDate = single || scope == 0
    val movingDate = canMoveDate && targetDate != null && targetDate != date
    // 바꿀 수 있는지, 한 번 더 물어야 하는지, 빈 강의실 상태는 받는 쪽에서 판단한다.
    val request = ScheduleEditRequest(
        occ.id, date, EditRange.entries[scope], st, et, roomId,
        effectiveFrom = from.takeIf { scope == 1 || scope == 3 },
        effectiveTo = to.takeIf { scope == 3 },
        alignModified = align, reason = note.takeIf { scope == 0 || scope == 3 }, seen = occ,
        targetDate = if (canMoveDate) targetDate else date,
    )
    val check = appState.rememberApiRead(request) { reviewScheduleEdit(request) }
    // 아직 확인을 받지 못했으면 바뀐 것이 없는 것으로 보아 저장 버튼을 꺼 둔다.
    val review = check.result?.getOrElse { ScheduleEditReview(it.message, false, false, null) } ?: ScheduleEditReview(null, false, false, null)
    val issue = review.issue
    var conflicts by remember(scope, st, et, roomId, targetDateText, effective, periodFromText, periodToText, align) { mutableStateOf<List<ConflictDTO>>(emptyList()) }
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
    fun saveChanges(approval: OverlapApproval? = null) {
        if (issue != null || !review.changed || (conflicts.isNotEmpty() && approval == null)) return
        appState.save("일정 변경 완료", then = { result ->
            conflicts = result
            if (result.isEmpty()) {
                appState.sheet = null
                appState.peekWhat = null
                appState.roomId = roomId
                when {
                    canMoveDate && targetDate != null -> appState.day = targetDate
                    scope == 1 || scope == 3 -> dates.firstOrNull { it >= from!! }?.let { appState.day = it }
                }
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
            enabled = issue == null && conflicts.isEmpty() && review.changed,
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
        if (!single && scope == 0 && movingDate) {
            MSBannerText(Tone.Info, "원래 일정(${date.short()})은 휴강 처리되고 ${targetDate.short()}에 보강 일정이 추가됩니다.")
        }
        if (movingClass) {
            MSBannerText(Tone.Warning, "정규수업의 배정 강의실 또는 날짜가 변경됩니다.")
        }
        if (!single) {
            Column(verticalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
                MSOption(
                    scope == 0,
                    "${date.label()} 하루만 수정",
                    "다른 날짜의 일정은 그대로 유지됩니다.",
                    { scope = 0 },
                    extra = if (scope == 0) ({
                        MSField("변경 사유", Modifier.fillMaxWidth(), optional = true) {
                            MSInput(note, { note = it }, Modifier.fillMaxWidth(), placeholder = "예: PC 점검, 보강 이동")
                        }
                    }) else null,
                )
                MSOption(
                    scope == 1,
                    "지정한 날부터 수정",
                    "시작일을 포함해 이 반복 일정의 모든 요일이 바뀝니다.",
                    { scope = 1 },
                    extra = if (scope == 1) ({
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
                            Txt("적용 시작일", MSType.tableStrong)
                            DateField(effective, { effective = it })
                            review.affectedCount?.let { Txt("총 ${it}회", MSType.caption.tnum(), c.textSecondary) }
                        }
                    }) else null,
                )
                MSOption(
                    scope == 2,
                    "반복 일정 전체 수정",
                    "${dates.first().short()}부터 ${dates.last().short()}까지 · 지난 일정 포함",
                    { scope = 2 },
                    extra = if (scope == 2 && occ.deltas.any { it.type == ExceptionType.MODIFY }) ({
                        com.example.pclectmng.occupy.ui.common.MSCheckbox(align, { align = !align }, "일시 변경된 일정도 새 값으로 통일")
                    }) else null,
                )
                if (showPeriodOption || scope == 3) {
                    MSOption(
                        scope == 3,
                        "특정 기간만 일시 수정",
                        "지정한 기간의 일정만 일시 변경하고 나머지는 유지합니다.",
                        { scope = 3 },
                        extra = if (scope == 3) ({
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
                    MSButton("특정 기간만 일시 수정…", { showPeriodOption = true; scope = 3 }, kind = Btn.Plain, size = BtnSize.Sm)
                }
            }
        }
        issue?.let { HelpText(it, c.danger, Lucide.circleAlert) }
        if (conflicts.isNotEmpty()) {
            Txt("겹치는 일정이 있습니다.", MSType.tableStrong, c.danger)
            fun otherId(item: ConflictDTO) =
                if (item.occupancyId1 == occ.id || item.usageId1 == t.usageId) item.usageId2 else item.usageId1
            val names = appState.rememberApiRead(conflicts) {
                val ignored = overlapIgnores().map { it.occupancyId1 to it.occupancyId2 }.toSet()
                val previous = conflicts.all { (it.occupancyId1 to it.occupancyId2) in ignored }
                conflicts.map(::otherId).distinct().associateWith { findUsage(it)?.usageName } to previous
            }
            names.error?.let {
                HelpText(it.message.orEmpty(), c.danger, Lucide.circleAlert)
                MSButton("다시 확인", names.retry)
            }
            conflicts.forEach { item ->
                val other = otherId(item)
                Txt("${item.date.label()} · ${rooms.find { it.id == item.classroomId }?.name} · ${names.value?.first?.get(other).orEmpty()} · " +
                    "${timeRange(item.startTime1, item.endTime1)} / ${timeRange(item.startTime2, item.endTime2)}", MSType.table)
            }
            if (names.value?.second == true) {
                var reason by remember(conflicts) { mutableStateOf("") }
                Txt("이미 무시한 중복입니다. 다시 무시하면 기존 사유가 바뀝니다.", MSType.table)
                MSInput(reason, { reason = it }, Modifier.fillMaxWidth(), placeholder = "새 중복 무시 사유")
                MSButton("다시 무시하고 저장", { saveChanges(OverlapApproval(conflicts, reason)) },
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
    val rule = usage.roomOccupancies.firstOrNull { it.id == t.occupancyId }
    val date = t.date
    val tile = rule != null && date != null
    val repeated = rule != null && rule.occurrenceDates().take(2).count() > 1
    val permanent = usage.onlyDeletable
    val status = usage.cancelLabel
    val singleSoftCancel = tile && !repeated && !permanent
    var option by remember(t, repeated, permanent) {
        mutableStateOf(
            when {
                singleSoftCancel -> 4
                tile && !repeated -> 2
                !tile && permanent -> 1
                else -> 0
            },
        )
    }
    var showPeriodOption by remember(t) { mutableStateOf(false) }
    var periodFromText by remember(t) { mutableStateOf(date?.input().orEmpty()) }
    var periodToText by remember(t) { mutableStateOf(date?.input().orEmpty()) }
    val periodFrom = parseDate(periodFromText)
    val periodTo = parseDate(periodToText)
    val suspendDay = repeated && usage.usageType != com.example.pclectmng.occupy.model.UsageType.BLOCK
    val action = when {
        option == 4 -> status
        tile && (option == 0 || option == 3) && suspendDay -> "휴강"
        tile || option == 1 -> "삭제"
        else -> status
    }
    // 범위를 바꾼 뒤 확인이 돌아올 때까지는 앞선 범위의 확인이 남아 있다. 지금 고른 범위의 확인일 때만 실행할 수 있게 한다.
    val scopeKey = listOf(option, periodFromText, periodToText, rule)
    val prepared = appState.rememberLoaded(t, option, periodFromText, periodToText, attempt, rule) {
        scopeKey to appState.api.prepareCancel(t, option, rule, periodFrom, periodTo)
    }?.takeIf { it.first == scopeKey }?.second
    MSDialog(
        if (tile && suspendDay) "휴강·삭제" else if (singleSoftCancel) "취소·삭제" else if (tile) "일정 삭제" else "신청 처리",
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
                kind = if (option == 4 || (!tile && option == 0)) Btn.Primary else Btn.Danger,
                enabled = prepared is CancelAction.Ready,
            )
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
            if (tile) {
                if (repeated) {
                    MSOption(option == 0, if (suspendDay) "이 날만 휴강" else "이 날만 삭제", date.label(), { option = 0 })
                    MSOption(option == 1, "이 날부터 이후 일정 모두 삭제", "${date.short()}부터 같은 반복 일정의 모든 요일 삭제", { option = 1 })
                    MSOption(option == 2, "이 반복 일정 전체 삭제", "${rule.ruleLabel()} · 이 사용신청의 다른 반복 일정은 유지하기", { option = 2 })
                    if (showPeriodOption || option == 3) {
                        MSOption(
                            option == 3,
                            if (suspendDay) "기간 지정 휴강" else "기간 지정 삭제",
                            "지정한 기간 안의 일정만 제외하고 나머지는 유지합니다.",
                            { option = 3 },
                            extra = if (option == 3) ({
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
                                    Txt("기간", MSType.tableStrong)
                                    DateField(periodFromText, { periodFromText = it })
                                    Txt("–", MSType.table, LocalPalette.current.textSecondary)
                                    DateField(periodToText, { periodToText = it })
                                }
                            }) else null,
                        )
                    } else {
                        MSButton(
                            if (suspendDay) "특정 기간만 지정해 휴강…" else "특정 기간만 지정해 삭제…",
                            { showPeriodOption = true; option = 3 },
                            kind = Btn.Plain,
                            size = BtnSize.Sm,
                        )
                    }
                } else {
                    if (singleSoftCancel) {
                        MSOption(option == 4, "$status 처리 (기록 보존)", cancelOptionText(usage.usageType == UsageType.REGULAR_CLASS), { option = 4 })
                    }
                    MSOption(
                        option == 2,
                        if (singleSoftCancel) "이 일정 영구 삭제" else "이 일정 삭제",
                        "${rule.ruleLabel()} · 이 사용신청의 다른 반복 일정은 유지하기",
                        { option = 2 },
                    )
                }
            } else {
                if (!permanent) {
                    MSOption(option == 0, "$status 처리", cancelOptionText(usage.usageType == UsageType.REGULAR_CLASS), { option = 0 })
                }
                MSOption(option == 1, "데이터베이스에서 영구 삭제", "이 신청과 관련된 모든 기록이 영구적으로 삭제되며 복구할 수 없습니다.", { option = 1 })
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
    var conflicts by remember(usage) { mutableStateOf<List<ConflictDTO>>(emptyList()) }
    var reason by remember(conflicts) { mutableStateOf("") }
    fun submit(approval: OverlapApproval? = null) {
        appState.save("${usage.usageName} · $actionLabel 완료", then = { result ->
            conflicts = result
            if (result.isEmpty()) appState.sheet = null
        }) {
            restoreUsage(usage.id, approval, seen = usage)
        }
    }
    MSDialog(actionLabel, "‘${usage.usageName}’", width = 540.dp, footer = {
        Spacer(Modifier.weight(1f))
        MSButton("닫기", { appState.sheet = null })
        if (conflicts.isEmpty()) {
            MSButton("$actionLabel 확인", { submit() }, kind = Btn.Primary)
        } else {
            MSButton("무시하고 $actionLabel", { submit(OverlapApproval(conflicts, reason)) }, kind = Btn.Primary, enabled = reason.isNotBlank())
        }
    }) {
        Txt("이 신청의 모든 일정을 다시 시간표에 표시합니다.", MSType.table)
        if (conflicts.isNotEmpty()) {
            RestoreConflictSection(appState, conflicts, rooms, reason, { reason = it }, ownUsageId = usage.id)
        }
    }
}

@Composable
fun RestoreCanceledDialog(appState: AppState, sheet: Sheet.RestoreCanceled, rooms: List<ClassroomDTO>) {
    val usage = appState.dialogData("휴강 해제", sheet) { cancelTarget(sheet.usageId, sheet.occupancyId, sheet.from) } ?: return
    val rule = usage.roomOccupancies.firstOrNull { it.id == sheet.occupancyId } ?: return
    val dateText = if (sheet.from == sheet.to) sheet.from.label() else period(sheet.from, sheet.to)
    val roomName = rooms.firstOrNull { it.id == rule.classroomId }?.name
    var conflicts by remember(rule, sheet) { mutableStateOf<List<ConflictDTO>>(emptyList()) }
    var reason by remember(conflicts) { mutableStateOf("") }
    fun submit(approval: OverlapApproval? = null) {
        appState.save("$dateText 휴강 해제 완료", then = { result ->
            conflicts = result
            if (result.isEmpty()) appState.sheet = null
        }) {
            restoreCanceledOccurrence(rule.id, sheet.from, sheet.to, seen = rule, approval = approval)
        }
    }
    MSDialog("휴강 해제", "‘${usage.usageName}’ · $dateText", width = 540.dp, footer = {
        Spacer(Modifier.weight(1f))
        MSButton("닫기", { appState.sheet = null })
        if (conflicts.isEmpty()) {
            MSButton("휴강 해제 확인", { submit() }, kind = Btn.Primary)
        } else {
            MSButton("무시하고 휴강 해제", { submit(OverlapApproval(conflicts, reason)) }, kind = Btn.Primary, enabled = reason.isNotBlank())
        }
    }) {
        Txt("휴강을 해제하여 원래 일정(${roomName.orEmpty()} · ${timeRange(rule.startTime, rule.endTime)})으로 다시 표시합니다.", MSType.table)
        if (conflicts.isNotEmpty()) {
            RestoreConflictSection(appState, conflicts, rooms, reason, { reason = it }, ownUsageId = usage.id)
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
    val names = appState.rememberApiRead(conflicts) {
        conflicts.map(::otherId).distinct().associateWith { findUsage(it)?.usageName }
    }
    names.error?.let {
        HelpText(it.message.orEmpty(), c.danger, Lucide.circleAlert)
        MSButton("다시 확인", names.retry)
    }
    conflicts.forEach { item ->
        val other = otherId(item)
        Txt(
            "${item.date.label()} · ${rooms.find { it.id == item.classroomId }?.name} · ${names.value?.get(other).orEmpty()} · " +
                "${timeRange(item.startTime1, item.endTime1)} / ${timeRange(item.startTime2, item.endTime2)}",
            MSType.table,
        )
    }
    MSField("중복 무시 사유") {
        MSInput(reason, onReasonChange, Modifier.fillMaxWidth(), placeholder = "중복 무시 사유 입력")
    }
}
