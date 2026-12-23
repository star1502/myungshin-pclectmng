package com.example.pclectmng.occupy.ui.edit

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.unit.dp
import com.example.pclectmng.occupy.DTO.*
import com.example.pclectmng.occupy.api.*
import com.example.pclectmng.occupy.format.*
import com.example.pclectmng.occupy.model.*
import com.example.pclectmng.occupy.ui.*
import com.example.pclectmng.occupy.ui.booking.BookingSheet
import com.example.pclectmng.occupy.ui.common.*

@Composable
fun UsageInfoDialog(appState: AppState, usageId: RoomUsageId, rooms: List<ClassroomDTO>) {
    val editing = appState.dialogData("사용 신청 수정", usageId) { selectedUsages(listOf(usageId)).single() } ?: return
    BookingSheet(appState, rooms, editing)
}

@Composable
fun EditDialog(appState: AppState, t: PeekTarget, rooms: List<ClassroomDTO>) {
    val (usageName, occ, date) = appState.dialogData("일정 수정", t) { scheduleEditTarget(t.usageId, t.occupancyId, t.date) } ?: return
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
    // 연 뒤에 바꾼 값이 있으면 닫을 때 버릴지 묻는다.
    ReportUnsaved(appState, input != initial)
    val startTime = parseTime(start)
    val endTime = parseTime(end)
    val targetDate = parseDate(targetDateText)
    val canMoveDate = form.canMoveDate(scope)
    val movingDate = canMoveDate && targetDate != null && targetDate != date
    // 바꿀 수 있는지, 한 번 더 물어야 하는지, 빈 강의실 상태는 받는 쪽에서 판단한다.
    val request = form.request(input)
    val check = appState.rememberApiRead(request, resetOn = request) { reviewScheduleEdit(request) }
    // 아직 확인을 받지 못했으면 바뀐 것이 없는 것으로 보아 저장 버튼을 꺼 둔다.
    val review = check.result?.getOrElse { ScheduleEditReview(it.message, false, false, null) } ?: ScheduleEditReview(null, false, false, null)
    val issue = review.issue
    var conflicts by remember(input.conflictKey()) { mutableStateOf<List<ConflictDTO>>(emptyList()) }
    val c = LocalPalette.current
    val fitsByRoom = remember(review.roomFits) { review.roomFits.associateBy { it.room.id } }
    val selectedFit = fitsByRoom[roomId]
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

    /** 첫 줄: 날짜(날짜를 옮길 수 있을 때만)·시작·종료·강의실. 강의실 목록에는 강의실마다 이 시간의 빈 상태가 붙는다. */
    @Composable
    fun dateTimeRoomRow() {
        Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.md), verticalAlignment = Alignment.Top) {
            if (canMoveDate) MSField("날짜", Modifier.width(154.dp)) { DateField(targetDateText, { targetDateText = it }, Modifier.fillMaxWidth()) }
            // 읽을 수 없는 시각, 시작보다 이르거나 같은 종료 시각은 칸에 오류로 표시된다.
            MSField("시작") { TimeInput(start, { start = it }, startTime == null) }
            MSField("종료") { TimeInput(end, { end = it }, endTime == null || startTime != null && endTime <= startTime) }
            MSField("강의실", Modifier.weight(1f)) {
                MSSelect(rooms.firstOrNull { it.id == roomId }?.name.orEmpty(), rooms.map { classroomOptionLabel(it, fitsByRoom[it.id]) }, { roomId = rooms[it].id }, Modifier.fillMaxWidth())
            }
        }
    }

    /** 고른 강의실을 이 시간에 쓰기 어려울 때의 안내 한 줄: 사용 중(겹친 일정 두 건까지), 정원 초과, 미설치 프로그램 중 앞선 것 */
    @Composable
    fun roomFitNote() {
        selectedFit?.let { fit ->
            when {
                !fit.isFree -> {
                    val busyNames = fit.busy.map { b -> "${b.date.short()} ${b.usageName} (${timeRange(b.startTime, b.endTime)})" }.distinct().take(2).joinToString(", ")
                    HelpText("이 시간대에 사용 중: $busyNames${if (fit.busy.size > 2) " 외 ${fit.busy.size - 2}건" else ""}", c.danger, Lucide.circleAlert)
                }
                fit.tooSmall -> HelpText("정원 초과 · 쓸 수 있는 자리 ${fit.room.seatsLabel}", c.warningText, Lucide.triangleAlert)
                fit.missingPrograms.isNotEmpty() -> HelpText("필요한 프로그램 중 미설치 항목이 있습니다.", c.warningText, Lucide.triangleAlert)
            }
        }
    }

    /**
     * 반복 일정에서 바꿀 범위. 고른 범위 아래에만 그 범위의 칸이 펼쳐진다. 위에서부터:
     *  1. 하루만: 변경 사유
     *  2. 지정한 날부터: 적용 시작일과 바뀌는 횟수
     *  3. 반복 일정 전체: 일시 변경된 일정이 있으면 그 일정도 통일할지
     *  4. 특정 기간만: 적용 기간, 바뀌는 횟수, 변경 사유. 기간 일시 변경 안의 날짜로 열지 않았으면 접혀 있다가 단추로 펼쳐진다.
     */
    @Composable
    fun scopeOptions() {
        // 고른 범위에서 바뀌는 횟수. 확인을 받은 뒤에 표시된다.
        @Composable
        fun affectedCount() {
            review.affectedCount?.let { Txt("총 ${it}회", MSType.caption.tnum(), c.textSecondary) }
        }

        val periodShown = showPeriodOption || scope == EditRange.PERIOD
        ScopeOptionGroup(
            options = listOfNotNull(EditRange.ONLY, EditRange.FROM, EditRange.ALL, EditRange.PERIOD.takeIf { periodShown }),
            selected = scope, onSelect = { scope = it },
            label = {
                when (it) {
                    EditRange.ONLY -> "${date.label()} 하루만 수정"
                    EditRange.FROM -> "지정한 날부터 수정"
                    EditRange.ALL -> "반복 일정 전체 수정"
                    EditRange.PERIOD -> "특정 기간만 일시 수정"
                }
            },
            description = {
                when (it) {
                    EditRange.ONLY -> "다른 날짜의 일정은 그대로 유지됩니다."
                    EditRange.FROM -> "시작일을 포함해 이 반복 일정의 모든 요일이 바뀝니다."
                    EditRange.ALL -> "${dates.first().short()}부터 ${dates.last().short()}까지 · 지난 일정 포함"
                    EditRange.PERIOD -> "지정한 기간의 일정만 일시 변경하고 나머지는 유지합니다."
                }
            },
            extra = { option ->
                when (option) {
                    // 1. 하루만: 변경 사유
                    EditRange.ONLY -> ({ MSField("변경 사유", Modifier.fillMaxWidth(), optional = true) { MSInput(note, { note = it }, Modifier.fillMaxWidth(), placeholder = "예: PC 점검, 시험 감독") } })
                    // 2. 지정한 날부터: 적용 시작일과 바뀌는 횟수
                    EditRange.FROM -> ({
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
                            Txt("적용 시작일", MSType.tableStrong)
                            DateField(effective, { effective = it })
                            affectedCount()
                        }
                    })
                    // 3. 반복 일정 전체: 일시 변경된 일정이 있을 때만 통일 체크 상자
                    EditRange.ALL -> if (form.alignShown(scope)) ({ MSCheckbox(align, { align = !align }, "일시 변경된 일정도 새 값으로 통일") }) else null
                    // 4. 특정 기간만: 적용 기간과 바뀌는 횟수, 그 아래 변경 사유
                    EditRange.PERIOD -> ({
                        Column(verticalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
                                Txt("적용 기간", MSType.tableStrong)
                                DateRangeInputs(periodFromText, { periodFromText = it }, periodToText, { periodToText = it })
                                affectedCount()
                            }
                            MSField("변경 사유", Modifier.fillMaxWidth(), optional = true) { MSInput(note, { note = it }, Modifier.fillMaxWidth()) }
                        }
                    })
                }
            },
            showToggle = !periodShown,
            toggleLabel = "특정 기간만 일시 수정…",
            onToggle = {
                showPeriodOption = true
                scope = EditRange.PERIOD
            },
        )
    }

    /** 저장하려다 겹친 일정들. 모두 이미 무시한 중복이면 새 사유를 적고 다시 무시한 채 저장할 수 있다. */
    @Composable
    fun conflictList() {
        Txt("겹치는 일정이 있습니다.", MSType.tableStrong, c.danger)
        fun otherId(item: ConflictDTO) = if (item.occupancyId1 == occ.id || item.usageId1 == t.usageId) item.usageId2 else item.usageId1
        val alreadySuppressed = ConflictLines(appState, conflicts, rooms, ::otherId) {
            val suppressed = suppressDuplicateOccupancies().map { it.occupancyId1 to it.occupancyId2 }.toSet()
            conflicts.all { (it.occupancyId1 to it.occupancyId2) in suppressed }
        }
        if (alreadySuppressed == true) {
            var reason by remember(conflicts) { mutableStateOf("") }
            Txt("이미 사유가 있는 중복입니다. 새 사유로 저장하면 기존 사유가 바뀝니다.", MSType.table)
            MSInput(reason, { reason = it }, Modifier.fillMaxWidth(), placeholder = "새 중복 사유")
            MSButton("중복 사유를 입력하고 저장", { saveChanges(ConflictApproval(conflicts, reason)) }, enabled = reason.isNotBlank() && issue == null && review.changed)
        }
    }

    MSDialog("일정 변경", "‘${usageName}’ · ${occ.ruleLabel()}", 620.dp, footer = {
        Spacer(Modifier.weight(1f))
        MSButton("닫기", { appState.closeSheet() })
        if (check.error != null) MSButton("다시 확인", check.retry)
        MSButton(if (movingClass) "정규수업 이동 확인" else "변경 확인", { saveChanges() }, kind = Btn.Primary, enabled = review.canSave(conflicts))
    }) {
        dateTimeRoomRow()
        roomFitNote()
        // 정규수업이 옮겨진다는 경고
        if (movingClass) MSBannerText(Tone.Warning, "정규수업의 배정 강의실 또는 날짜가 변경됩니다.")
        // 한 번뿐인 일정에는 범위 선택지가 없다.
        if (!single) scopeOptions()
        issue?.let { HelpText(it, c.danger, Lucide.circleAlert) }
        if (conflicts.isNotEmpty()) conflictList()
    }
}

@Composable
fun CancelDialog(appState: AppState, t: PeekTarget) {
    var attempt by remember(t) { mutableStateOf(0) }
    // 아직 읽지 못했으면 아무것도 그리지 않는다.
    val result = appState.rememberLoaded(t, attempt) { appState.api.loadCancelTarget(t) } ?: return
    val usage = result.getOrNull() ?: return MSRetryDialog(
        title = if (t.occupancyId != null) "일정 삭제" else "신청 처리",
        error = result.exceptionOrNull()?.message.orEmpty(),
        onClose = { appState.sheet = null }, onRetry = { attempt++ },
    )
    val choices = CancelChoices(usage, t)
    val rule = choices.rule
    val date = choices.date
    // 처음에는 아무 선택지도 골라져 있지 않다. 고르지 않고 확인을 누르면 고르라는 빨간 안내가 나온다.
    var option by remember(t, choices.repeated, choices.permanent) { mutableStateOf<CancelOption?>(null) }
    // 일시 변경된 날짜에서 맨 아래 선택지 ‘원래 일정으로 되돌리기’를 골랐는지
    var restoring by remember(t) { mutableStateOf(false) }
    var attempted by remember(t) { mutableStateOf(false) }
    var showPeriodOption by remember(t) { mutableStateOf(false) }
    var periodFromText by remember(t) { mutableStateOf(date?.input().orEmpty()) }
    var periodToText by remember(t) { mutableStateOf(date?.input().orEmpty()) }
    // 기간을 고쳐 적었으면 닫을 때 버릴지 묻는다.
    ReportUnsaved(appState, periodFromText != date?.input().orEmpty() || periodToText != date?.input().orEmpty())
    val action = option?.let(choices::action)
    // 범위를 바꾼 뒤 확인이 돌아올 때까지는 앞선 범위의 확인이 남아 있다. 지금 고른 범위의 확인일 때만 실행할 수 있게 한다.
    val scopeKey = listOf(option, periodFromText, periodToText, rule)
    val prepared = appState.rememberLoaded(t, option, periodFromText, periodToText, attempt, rule) {
        scopeKey to option?.let { appState.api.prepareCancel(t, it, rule, parseDate(periodFromText), parseDate(periodToText)) }
    }?.takeIf { it.first == scopeKey }?.second
    // 일시 변경된 날짜의 블록에서 열었으면, 지우지 않고 원래 일정으로 되돌리는 선택지를 맨 아래에 둔다.
    val modified = date != null && rule != null && rule.occursOn(date) &&
        rule.deltas.any { it.type == ExceptionType.MODIFY && date in it.startDate..it.endDate }
    // 확인 단추: 지금 고른 범위의 확인이 끝났을 때만 실행한다. 실패하면 확인을 다시 받는다.
    fun runAction() {
        if (prepared !is CancelAction.Ready) return
        appState.write(
            "${usage.usageName} · $action 완료",
            then = {
                appState.sheet = null
                appState.peekWhat = null
            },
            failed = { attempt++ },
            call = prepared.submit,
        )
    }

    /**
     * 처리할 범위. 선택지는 어디서 열었는지와 신청에 따라 정해진다([CancelChoices.options]).
     *  - 반복 일정의 타일: 이 날만, 이 날부터, 이 반복 일정 전체, 기간 지정(접혀 있다가 단추로 펼쳐진다)
     *  - 한 번뿐인 일정의 타일: 기록을 남기는 취소·폐강과 이 일정 삭제
     *  - 신청 전체: 기록을 남기는 취소·폐강과 영구 삭제
     * 대여불가처럼 영구 삭제만 할 수 있는 신청에는 기록을 남기는 선택지가 없다. 기간 지정을 고르면 그 아래에 기간 칸이 펼쳐진다.
     */
    @Composable
    fun scopeOptions() {
        val periodShown = showPeriodOption || option == CancelOption.PERIOD
        ScopeOptionGroup(
            options = choices.options(periodShown), selected = option.takeUnless { restoring },
            onSelect = {
                option = it
                restoring = false
            },
            label = choices::label,
            description = { choice ->
                when (choice) {
                    // 휴강은 ‘휴강 해제’로 되살릴 수 있고, 삭제는 복구할 수 없다.
                    CancelOption.ONLY -> date!!.label() + if (choices.suspendDay) "" else " · 복구할 수 없음"
                    CancelOption.FROM -> "${date!!.short()}부터 같은 반복 일정의 모든 요일 삭제 · 복구할 수 없음"
                    CancelOption.ALL -> "${rule!!.ruleLabel()} · 이 사용의 다른 반복 일정은 유지 · 복구할 수 없음"
                    CancelOption.PERIOD -> "지정한 기간 안의 일정만 제외하고 나머지는 유지합니다." + if (choices.suspendDay) "" else " 복구할 수 없습니다."
                    CancelOption.CANCEL_USAGE -> cancelOptionText(usage.usageType == UsageType.REGULAR_CLASS)
                    CancelOption.DELETE_USAGE -> "이 신청과 관련된 모든 기록이 영구적으로 삭제되며 복구할 수 없습니다."
                }
            },
            extra = { choice ->
                if (choice == CancelOption.PERIOD && option == CancelOption.PERIOD) ({
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
                        Txt("기간", MSType.tableStrong)
                        DateRangeInputs(periodFromText, { periodFromText = it }, periodToText, { periodToText = it })
                    }
                }) else null
            },
            showToggle = choices.hasPeriod && !periodShown,
            toggleLabel = if (choices.suspendDay) "특정 기간만 지정해 휴강…" else "특정 기간만 지정해 삭제…",
            onToggle = {
                showPeriodOption = true
                option = CancelOption.PERIOD
                restoring = false
            },
        )
        // 맨 아래: 일시 변경된 날이면 지우지 않고 원래 강의실·시간으로 되돌리는 선택지
        if (modified) MSOption(restoring, "원래 일정으로 되돌리기", "${date!!.label()}의 일시 변경을 지우고 원래 강의실·시간으로 되돌립니다. 휴강·삭제하지 않습니다.", { restoring = true })
    }

    // 확인 단추 하나가 고른 선택지를 실행한다. 아무것도 고르지 않았으면 고르라는 안내만 띄운다.
    fun confirm() {
        attempted = true
        when {
            // 원래 강의실의 같은 시간에 다른 사용이 있으면 되돌리지 않고 까닭을 알린다(상세의 ‘원래대로’와 같다).
            restoring -> appState.save("${date!!.short()} 원래 일정으로 되돌림", then = { conflicts ->
                if (conflicts.isEmpty()) {
                    appState.sheet = null
                    appState.peekWhat = null
                } else appState.read({
                    "원래 강의실에 같은 시간대의 다른 사용이 있어 되돌릴 수 없습니다. 지금 일정은 그대로입니다.\n" + conflicts.joinToString("\n") { cf ->
                        val other = findUsage(if (cf.occupancyId1 == rule!!.id) cf.usageId2 else cf.usageId1)?.usageName.orEmpty()
                        "${cf.date.label()} · $other"
                    }
                }) { appState.error = it }
            }) { restoreOccurrence(rule!!.id, date, rule) }
            option != null -> runAction()
        }
    }

    MSDialog(choices.title, "‘${usage.usageName}’", width = 560.dp, footer = {
        Spacer(Modifier.weight(1f))
        MSButton("닫기", { appState.closeSheet() })
        if (!restoring && prepared is CancelAction.Blocked) MSButton("다시 확인", { attempt++ })
        MSButton(
            when {
                restoring -> "원래 일정으로 되돌리기"
                else -> action?.let { "$it 확인" } ?: "확인"
            },
            { confirm() },
            kind = if (restoring) Btn.Primary else option?.let(choices::buttonKind) ?: Btn.Primary,
            // 고른 범위의 확인을 기다리는 동안만 꺼진다.
            enabled = restoring || option == null || prepared is CancelAction.Ready,
        )
    }) {
        scopeOptions()
        if (attempted && option == null && !restoring) HelpText("처리 방법을 고르세요.", LocalPalette.current.danger, Lucide.circleAlert)
        // 확인 결과: 실행할 수 없는 까닭, 또는 마지막 일정이라 신청까지 지워진다는 경고
        if (!restoring) when (prepared) {
            is CancelAction.Blocked -> HelpText(prepared.message, LocalPalette.current.danger, Lucide.circleAlert)
            is CancelAction.Ready -> if (prepared.removesUsage) MSBannerText(Tone.Danger, "마지막 일정이므로 신청 정보와 연결된 기록도 영구 삭제됩니다.")
            null -> Unit
        }
    }
}

/** 신청 처리 대화상자에서 사용 취소·폐강 선택지의 설명. 정규수업이면 [classes]. */
private fun cancelOptionText(classes: Boolean) =
    if (classes) "모든 날짜가 시간표에서 빠지고, 데이터베이스에 ‘폐강’ 기록이 남습니다.\n나중에 다시 개설하면 ‘폐강 해제’로 되살릴 수 있습니다. 폐강된 수업은 수업 목록의 ‘폐강된 수업만 보기’에서 찾습니다."
    else "모든 날짜가 시간표에서 빠지고, 데이터베이스에 ‘취소됨’ 기록이 남습니다.\n나중에 다시 사용 요청이 들어오면 ‘사용 취소 해제’로 되살릴 수 있습니다. 취소된 사용은 사용 목록의 ‘취소된 사용만 보기’에서 찾습니다."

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
    MSConfirmDialog(
        title = "선택한 신청 ${usages.size}건 처리",
        confirmLabel = if (delete) "영구 삭제 확인 (${usages.size}건)" else "$status 확인 (${targetCount}건)",
        cancelLabel = "닫기", confirmKind = Btn.Danger, spacerBeforeButtons = true, width = 560.dp,
        onDismiss = { appState.sheet = null },
        onConfirm = {
            appState.write(
                "신청 ${targetCount}건 처리 완료",
                then = {
                    appState.sheet = null
                    appState.peekWhat = null
                },
            ) {
                if (delete) deleteUsages(usageIds) else cancelUsages(cancelable.map { it.id })
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
            if (canSoftCancel) MSOption(
                !delete,
                if (allCancelable) "$status 처리 (${cancelable.size}건)" else "취소 가능한 신청 ${cancelable.size}건만 $status 처리",
                if (allCancelable) cancelOptionText(status == "폐강") else "대여불가 또는 이미 처리된 ${skippedCount}건은 건너뛰고, 활성 신청만 기록을 남기며 처리합니다.",
                { delete = false },
            ) else HelpText("선택한 신청이 모두 대여불가 또는 이미 처리된 건입니다. 영구 삭제만 가능합니다.", LocalPalette.current.danger, Lucide.circleAlert)
            MSOption(delete, if (allCancelable) "데이터베이스에서 영구 삭제" else "선택한 ${usages.size}건 모두 영구 삭제", "선택한 신청과 관련된 모든 기록이 영구적으로 삭제되며 복구할 수 없습니다.", { delete = true })
        }
        ListBox {
            usages.forEach { u ->
                val excluded = !delete && u.onlyDeletable
                Txt("${u.usageName}${if (excluded) " (제외)" else ""}", MSType.table, if (excluded) LocalPalette.current.textSecondary else LocalPalette.current.text)
            }
        }
    }
}

@Composable
fun RestoreUsageDialog(appState: AppState, usageId: RoomUsageId, rooms: List<ClassroomDTO>) {
    val usage = appState.dialogData("신청 복원", usageId) { selectedUsages(listOf(usageId)).single() } ?: return
    val actionLabel = if (usage.usageType == UsageType.REGULAR_CLASS) "폐강 해제" else "사용 취소 해제"
    RestoreDialog(appState, rooms, usage.id, arrayOf(usage), actionLabel, "‘${usage.usageName}’", "이 신청의 모든 일정을 다시 시간표에 표시합니다.", "${usage.usageName} · $actionLabel 완료") {
        restoreUsage(usage.id, it, seen = usage)
    }
}

@Composable
fun RestoreCanceledDialog(appState: AppState, sheet: Sheet.RestoreCanceled, rooms: List<ClassroomDTO>) {
    val usage = appState.dialogData("휴강 해제", sheet) { cancelTarget(sheet.usageId, sheet.occupancyId, sheet.from) } ?: return
    val rule = usage.roomOccupancies.firstOrNull { it.id == sheet.occupancyId } ?: return
    val dateText = if (sheet.from == sheet.to) sheet.from.label() else period(sheet.from, sheet.to)
    val roomName = rooms.firstOrNull { it.id == rule.classroomId }?.name
    RestoreDialog(
        appState, rooms, usage.id, arrayOf(rule, sheet), "휴강 해제", "‘${usage.usageName}’ · $dateText",
        "휴강을 해제하여 원래 일정(${roomName.orEmpty()} · ${timeRange(rule.startTime, rule.endTime)})으로 다시 표시합니다.", "$dateText 휴강 해제 완료",
    ) { restoreCanceledOccurrence(rule.id, sheet.from, sheet.to, seen = rule, approval = it) }
}

/**
 * 취소·폐강한 신청이나 휴강한 날짜를 되살리는 대화상자의 뼈대. 겹치는 일정이 있으면 저장되지 않고 그 일정들이 표시되며,
 * 사유를 적으면 중복을 무시하고 되살릴 수 있다. [resetOn]의 값이 하나라도 바뀌면 표시된 중복이 비워진다.
 * [restore]의 인자는 확인한 중복과 사유([ConflictApproval])다(처음 시도에서는 null).
 */
@Composable
private fun RestoreDialog(
    appState: AppState, rooms: List<ClassroomDTO>, ownUsageId: RoomUsageId, resetOn: Array<out Any?>,
    action: String, subtitle: String, description: String, done: String, restore: OccupyApi.(ConflictApproval?) -> SaveResult<*>,
) {
    var conflicts by remember(*resetOn) { mutableStateOf<List<ConflictDTO>>(emptyList()) }
    var reason by remember(conflicts) { mutableStateOf("") }
    // 중복 사유를 적었으면 닫을 때 버릴지 묻는다.
    ReportUnsaved(appState, reason.isNotBlank())
    fun submit(approval: ConflictApproval? = null) {
        appState.save(done, then = { result ->
            conflicts = result
            if (result.isEmpty()) appState.sheet = null
        }) {
            restore(approval)
        }
    }
    MSConfirmDialog(
        title = action, subtitle = subtitle,
        confirmLabel = if (conflicts.isEmpty()) "$action 확인" else "중복 사유를 입력하고 $action", cancelLabel = "닫기",
        confirmEnabled = conflicts.isEmpty() || reason.isNotBlank(), spacerBeforeButtons = true, width = 540.dp,
        onDismiss = { appState.closeSheet() },
        onConfirm = { submit(if (conflicts.isEmpty()) null else ConflictApproval(conflicts, reason)) },
    ) {
        Txt(description, MSType.table)
        if (conflicts.isNotEmpty()) {
            Txt("취소·휴강 사이에 등록된 일정과 겹칩니다. 중복 사유를 입력하면 사유 있는 중복으로 두고 복원할 수 있습니다.", MSType.tableStrong, LocalPalette.current.danger)
            fun otherId(item: ConflictDTO) = if (item.usageId1 == ownUsageId) item.usageId2 else item.usageId1
            ConflictLines(appState, conflicts, rooms, ::otherId) {}
            MSField("중복 사유") { MSInput(reason, { reason = it }, Modifier.fillMaxWidth(), placeholder = "중복 사유 입력") }
        }
    }
}

@Composable
private fun <T> ScopeOptionGroup(
    options: List<T>, selected: T?, onSelect: (T) -> Unit, label: (T) -> String, description: (T) -> String?,
    extra: (T) -> (@Composable () -> Unit)? = { null }, showToggle: Boolean = false, toggleLabel: String = "", onToggle: () -> Unit = {},
) = Column(verticalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
    // 기간 지정이 펼쳐지거나 접혀도 다른 선택지의 포커스와 상태가 유지되도록 선택지마다 키를 붙인다.
    options.forEach { o ->
        key(o) {
            val active = selected == o
            MSOption(active, label(o), description(o), { onSelect(o) }, extra = if (active) extra(o) else null)
        }
    }
    if (showToggle) MSButton(toggleLabel, onToggle, kind = Btn.Plain, size = BtnSize.Sm)
}
