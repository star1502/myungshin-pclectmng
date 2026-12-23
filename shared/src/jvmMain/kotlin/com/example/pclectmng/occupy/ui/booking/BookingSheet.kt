package com.example.pclectmng.occupy.ui.booking

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.unit.dp
import com.example.pclectmng.occupy.DTO.*
import com.example.pclectmng.occupy.api.*
import com.example.pclectmng.occupy.format.*
import com.example.pclectmng.occupy.model.*
import com.example.pclectmng.occupy.ui.*
import com.example.pclectmng.occupy.ui.common.*

/** 사용 등록: 매주 반복(강의실 여러 곳) 또는 날짜 지정(부정기). 오른쪽에 등록 결과와 중복을 미리 보여 준다. */
@Composable
fun BookingSheet(appState: AppState, rooms: List<ClassroomDTO>, editing: RoomUsageDTO? = null, slot: Sheet.NewBookingAt? = null, defaultType: UsageType? = null) {
    val (semesters, programs) = appState.dialogData(if (editing == null) "사용 등록" else "사용 신청 수정", editing?.id) { semesters() to programs() } ?: return
    val form = remember(editing, semesters, slot, defaultType) { BookingFormState(semesters, appState.day, appState.roomId, editing, slot, defaultType) }
    // Tab을 누르면 포커스 테두리를 그리고, 마우스를 누르면 지운다.
    var keyboardNav by remember { mutableStateOf(false) }
    CompositionLocalProvider(LocalKeyboardNav provides keyboardNav) {
        BookingContent(appState, rooms, programs, form) { keyboardNav = it }
    }
}

@Composable
private fun BookingContent(appState: AppState, rooms: List<ClassroomDTO>, programs: List<ProgramDTO>, form: BookingFormState, onKeyboard: (Boolean) -> Unit) = with(form) {
    val c = LocalPalette.current
    val semester = form.semester
    val request = form.request()
    // 연 뒤에 입력한 내용이 있으면 닫을 때 버릴지 묻는다.
    val opened = remember(form) { request }
    ReportUnsaved(appState, request != opened)
    // 기본 정보의 글자만 바뀐 때에는 일정과 중복을 다시 묻지 않도록, 확인에 쓰이는 값만 열쇠로 삼는다.
    val key = request.reviewKey()
    val check = appState.rememberApiRead(key) { key to reviewBooking(request) }
    val (reviewed, review) = appState.dialogValue("저장 전 확인", check) ?: return@with
    val occupancies = review.occupancies
    val start = review.start
    val end = review.end
    val total = review.total
    var reason by remember(occupancies, termId, type) { mutableStateOf("") }
    val problems = listOfNotNull("유형을 고르세요.".takeUnless { typeChosen }) + review.problems +
        listOfNotNull("날짜를 읽지 못했습니다. 9/3, 2026-09-03처럼 적으세요.".takeIf { pendingDateInvalid })
    var detected by remember(review.conflicts, occupancies) { mutableStateOf<List<ConflictDTO>?>(null) }
    val conflicts = detected ?: review.conflicts
    val (grouped, conflictOthers) = appState.dialogData("중복 확인", conflicts, editing?.id) {
        val names = conflicts.flatMap { listOf(it.usageId1, it.usageId2) }.distinct().filter { it != editing?.id }.associateWith { findUsage(it) }
        conflicts to conflicts.groupBy { cf -> names[cf.usageId1] ?: names[cf.usageId2] }
    } ?: return@with
    val usedRooms = review.usedRooms
    // 입력 오류가 있으면 등록을 눌러도 저장되지 않고 비어 있는 입력란이 빨갛게 표시된다. 중복이 있으면 등록을 누를 때 '처리하지 않은 중복' 경고 창으로 사유를 받는다.
    val ready = reviewed == key && grouped == conflicts
    val canSave = ready && problems.isEmpty() && !review.conflictCheckFailed
    val movingClass = review.movingClass
    // 경고 창에서 사유를 남기지 않을 중복 묶음(상대 사용별, [conflictOthers]의 순서). 체크를 끈 묶음은 ‘처리할 중복’에 남는다.
    var unchecked by remember(conflictOthers) { mutableStateOf(emptySet<Int>()) }
    val groups = conflictOthers.values.toList()

    /** [leave]면 중복을 처리하지 않고 그대로 저장한다. 그 중복은 ‘처리할 중복’에 남는다. */
    fun register(leave: Boolean = false) {
        if (!canSave || semester == null || start == null || end == null) return
        if (conflicts.isNotEmpty() && reason.isBlank() && !leave) return
        if (conflicts.isNotEmpty() && !leave && unchecked.size >= groups.size) return
        // 화면에 보인 중복만 이 사유로 무시되거나 그대로 남는다. 그 사이 다른 중복이 생겼으면 저장되지 않고 새 목록이 다시 뜬다.
        val approval = when {
            conflicts.isEmpty() -> null
            leave -> ConflictApproval(conflicts, "", leaveUnresolved = true)
            else -> ConflictApproval(conflicts, reason.trim(), leave = groups.filterIndexed { i, _ -> i in unchecked }.flatten())
        }
        appState.save("‘${name.trim()}’ ${total}회 저장 완료", then = { result ->
            if (result.isNotEmpty()) {
                detected = result
                showConflicts()
            } else {
                appState.peekWhat = null
                appState.sheet = null
                appState.day = start
                appState.semesterId = semester.id
                appState.roomId = occupancies.first().classroomId
                // 월 보기에는 정규수업이 나오지 않으므로, 등록한 수업이 보이는 주 보기로 바꾼다.
                if (type == UsageType.REGULAR_CLASS && appState.timetableMode == TimetableMode.MONTH) {
                    appState.timetableMode = TimetableMode.WEEK
                }
            }
        }) { saveBooking(request, approval) }
    }

    // 입력 직후 저장한 경우 작업 스레드에서 그 입력의 검사가 끝나기를 기다린다.
    // 기다리는 중 양식이 다시 바뀌면 다른 내용으로 저장하지 않는다.
    var pendingSubmit by remember { mutableStateOf<BookingRequest?>(null) }
    fun submit() {
        if (dialog != null || appState.saving) return
        if (mode == 1 && dateText.isNotBlank() && !addTypedDates()) return
        pendingSubmit = form.request()
    }
    LaunchedEffect(pendingSubmit, request, ready, dateText) {
        val submitted = pendingSubmit ?: return@LaunchedEffect
        if (submitted != request || (mode == 1 && dateText.isNotBlank())) pendingSubmit = null
        else if (ready) {
            pendingSubmit = null
            if (canSave && review.droppedChanges.isNotEmpty()) showDroppedChanges()
            else form.submit(canSave, movingClass, conflicts.isNotEmpty()) { register() }
        }
    }

    // 대여불가는 새로 등록할 때와 대여불가를 수정할 때에만 고를 수 있다.
    val types = UsageType.entries.filter { it != UsageType.BLOCK || editing == null || editing.usageType == UsageType.BLOCK }

    /** 머리: 제목(사용 등록·사용 신청 수정), 사용 유형, 확정 전 예약 체크(대여불가에는 없음), 오른쪽 끝에 단축키 안내 */
    @Composable
    fun headerRow() {
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = MSSpace.xxxl, vertical = MSSpace.lg), horizontalArrangement = Arrangement.spacedBy(MSSpace.xl), verticalArrangement = Arrangement.spacedBy(MSSpace.sm), itemVerticalAlignment = Alignment.CenterVertically) {
            Txt(if (editing == null) "사용 등록" else "사용 신청 수정", MSType.title2)
            // 새 등록은 아무 유형도 고르지 않은 채 열린다. 고르지 않고 등록을 누르면 빨간 테두리가 둘린다.
            Box(Modifier.thenIf(attempted && !typeChosen) { border(MSStroke.thin, c.danger, MSShape.md) }) {
                MSSegmented(types.map { it.label }, if (typeChosen) types.indexOf(type) else -1, { form.selectType(types[it]) }, large = true)
            }
            if (type != UsageType.BLOCK) MSCheckbox(pending, { pending = !pending }, "확정 전 예약으로 두기")
            Spacer(Modifier.weight(1f))
            Txt("Tab 다음 칸 · Esc 닫기 · Ctrl+Enter 저장", MSType.caption, c.textSecondary)
        }
    }

    /**
     * 바닥: 둘 중 하나가 놓인다.
     *  1. 정규수업 변경 확인 띠: 정규수업의 강의실·일정을 바꾸고 저장을 누른 뒤. 쓰이는 강의실을 보이고 한 번 더 묻는다.
     *  2. 단추 줄: 그 밖의 때. 중복 확인에 실패했으면 실패 문구와 다시 확인, 오른쪽 끝에 닫기와 등록(수정) 확인
     */
    @Composable
    fun footerRow() {
        if (dialog == BookingDialog.Move) {
            // 1. 정규수업 변경 확인 띠
            Row(Modifier.fillMaxWidth().background(c.warningTint).padding(horizontal = MSSpace.xxxl, vertical = MSSpace.lg), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
                Ic(Lucide.triangleAlert, c.warningStrong)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MSSpace.xxs)) {
                    Txt("정규수업 강의실·일정을 변경하시겠습니까?", MSType.bodyStrong)
                    if (usedRooms.isNotEmpty()) Txt(usedRooms.joinToString { it.name }, MSType.caption, c.textSecondary)
                }
                MSButton("돌아가기", { dismiss() }, size = BtnSize.Lg)
                MSButton("변경 확인", { confirmMove(canSave, conflicts.isNotEmpty()) { register() } }, kind = Btn.Primary, size = BtnSize.Lg)
            }
        } else MSSheetFooter {
            // 2. 단추 줄. 입력 오류와 중복은 오른쪽 칸에만 나온다.
            if (review.conflictCheckFailed) {
                HelpText("중복 확인 실패", c.danger, Lucide.circleAlert)
                MSButton("다시 확인", check.retry)
            }
            Spacer(Modifier.weight(1f))
            MSButton("닫기", { appState.closeSheet() }, size = BtnSize.Lg)
            MSButton(if (editing == null) "${total}회 등록 확인" else "수정 확인", { submit() }, kind = Btn.Primary, size = BtnSize.Lg, enabled = !review.conflictCheckFailed)
        }
    }

    MSSheet(
        width = 1120.dp,
        // Ctrl+Enter(맥에서는 ⌘+Enter): 어느 입력란에 있든 저장한다.
        modifier = Modifier.keyboardNavTracking(onInitialFocus = false, onChange = onKeyboard).onPreviewKeyEvent { e ->
            if (e.type == KeyEventType.KeyDown && (e.key == Key.Enter || e.key == Key.NumPadEnter) && (e.isCtrlPressed || e.isMetaPressed)) {
                submit()
                true
            } else false
        },
        header = { headerRow() },
        footer = { footerRow() },
    ) {
        BoxWithConstraints(Modifier.weight(1f)) {
            // 창이 좁으면 입력란이 잘리지 않도록 확인 칸을 입력란 아래에 둔다.
            if (maxWidth < 860.dp) Column(Modifier.fillMaxWidth().fadingVerticalScroll()) {
                Column(Modifier.fillMaxWidth().padding(MSSpace.xxl), verticalArrangement = Arrangement.spacedBy(MSSpace.xxl)) { BookingFields(form, rooms, programs, review) }
                MSDivider(color = c.line)
                BookingPreview(review, problems, conflictOthers, attempted, Modifier.fillMaxWidth())
            } else Row {
                Column(Modifier.weight(1f).fadingVerticalScroll().padding(MSSpace.xxxl), verticalArrangement = Arrangement.spacedBy(MSSpace.xxl)) { BookingFields(form, rooms, programs, review) }
                BookingPreview(review, problems, conflictOthers, attempted, Modifier.width(380.dp).fillMaxHeight().leftLine(c.line).fadingVerticalScroll())
            }
        }
    }

    // 저장 전에 한 번 더 묻는 창. 둘 중 하나만 뜬다.
    if (dialog == BookingDialog.DropChanges) {
        DropChangesDialog(
            review.droppedChanges, canSave,
            onBack = { dismiss() },
            onContinue = {
                dismiss()
                form.submit(canSave, movingClass, conflicts.isNotEmpty()) { register() }
            },
        )
    } else if (dialog == BookingDialog.Conflicts && ready && conflicts.isNotEmpty()) {
        UnresolvedConflictsDialog(
            conflictDescriptions(review, rooms, conflictOthers), editing != null, reason, { reason = it },
            onBack = { dismiss() }, onLeave = { register(leave = true) }, onRegister = { register() },
            unchecked = unchecked, onToggle = { i -> unchecked = if (i in unchecked) unchecked - i else unchecked + i },
        )
    }
}

/**
 * 날짜별 변경·휴강 기록 삭제 확인. 새 일정에 들지 않는 날짜의 기록([changes])이 있으면 저장 전에 뜬다.
 * 돌아가기 단추와 Esc는 [onBack]으로, 동의 단추는 [onContinue]로 이어진다. [canSave]가 아니면 동의 단추가 꺼진다.
 */
@Composable
private fun DropChangesDialog(changes: List<String>, canSave: Boolean, onBack: () -> Unit, onContinue: () -> Unit) {
    MSDialog(
        title = "날짜별 변경·휴강 기록을 지우시겠습니까?",
        subtitle = "새 일정에 포함되지 않는 날짜입니다. 저장하면 아래 기록을 복구할 수 없습니다.",
        warning = true,
        modifier = Modifier.onPreviewKeyEvent { e ->
            if (e.type == KeyEventType.KeyDown && e.key == Key.Escape) {
                onBack()
                true
            } else false
        },
        footer = {
            MSButton("돌아가기", onBack)
            MSButton("기록 삭제에 동의하고 계속", onContinue, kind = Btn.Danger, enabled = canSave)
        },
    ) { ListBox { changes.forEach { Txt(it, MSType.table) } } }
}

/**
 * 오른쪽(창이 좁으면 아래) 저장 전 확인 칸. 위에서부터 다섯 부분이다.
 *  1. 요약: 횟수·일정 수, 기간·강의실 수
 *  2. 입력할 칸: 있을 때만. 등록을 누르기 전에는 회색 목록, 누른 뒤에는 빨간 입력 오류
 *  3. 중복: 상대 사용마다 펼칠 수 있는 칸. 없으면 ‘중복 없음’, 일정이 없거나 확인에 실패했으면 안내 문구
 *  4. 정규수업 변경 경고: 정규수업의 강의실·일정이 바뀔 때만
 *  5. 확인 사항: 있을 때만
 */
@Composable
private fun BookingPreview(review: BookingReview, shownProblems: List<String>, conflictOthers: Map<RoomUsageDTO?, List<ConflictDTO>>, showErrors: Boolean, modifier: Modifier) = with(review) {
    val c = LocalPalette.current
    Column(Modifier.background(c.surfaceWindow).then(modifier).padding(MSSpace.xxl), verticalArrangement = Arrangement.spacedBy(MSSpace.xl)) {
        // 1. 요약
        Column(verticalArrangement = Arrangement.spacedBy(MSSpace.xxs)) {
            Txt("저장 전 확인", MSType.caption, c.textSecondary)
            Txt("${total}회 · 일정 ${occupancies.size}개", MSType.title2.tnum())
            if (start != null && end != null) Txt("${period(start, end)} · 강의실 ${usedRooms.size}곳", MSType.table.tnum(), c.textSecondary)
        }
        // 2. 입력할 칸: 등록을 누르기 전에는 회색 할 일 목록, 누른 뒤에는 빨간 입력 오류
        if (shownProblems.isNotEmpty()) {
            if (showErrors) {
                Txt("입력 오류 · ${shownProblems.distinct().size}", MSType.caption, c.textSecondary)
                shownProblems.distinct().forEach { MSBannerText(Tone.Danger, it) }
            } else {
                Txt("입력할 칸 · ${shownProblems.distinct().size}", MSType.caption, c.textSecondary)
                shownProblems.distinct().forEach { HelpText(it, c.textSecondary, Lucide.circle) }
            }
        }
        // 3. 중복
        if (conflictOthers.isNotEmpty()) {
            // 사용마다 겹치는 횟수. 새 일정끼리는 줄 수, 다른 사용과는 겹치는 날짜 수로 센다.
            val counts = conflictOthers.mapValues { (other, list) -> if (other == null) list.size else list.map { it.date }.distinct().size }
            val times = counts.values.sum()
            Txt("중복 · ${conflictOthers.size}건" + if (times > conflictOthers.size) " · 총 ${times}회" else "", MSType.caption, c.textSecondary)
            conflictOthers.forEach { (other, list) ->
                val title = if (other == null) "새 일정끼리 ${counts[other]}회 겹침" else "이 사용이 ${quoted(other.usageName, "과", "와")} ${counts[other]}회 겹침"
                // 매주 겹치는 중복은 날짜가 길게 이어지므로 처음 세 줄만 보이고 나머지는 눌러서 편다.
                ExpandableConflictCard(title, list, other?.id) {
                    other?.let { Txt("${kindOf(it.usageType, it.isPending).tag} · ${listOfNotNull(it.userName, it.department).joinToString(" · ")}", MSType.table, c.textSecondary) }
                }
            }
            Txt("중복은 사유 없이 저장하면 ‘사유 없는 중복’에 남습니다.", MSType.caption, c.textSecondary)
        } else if (occupancies.isEmpty() || review.conflictCheckFailed) {
            Txt("일정 입력 후 중복 확인", MSType.table, c.textSecondary)
        } else Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.sm), verticalAlignment = Alignment.CenterVertically) {
            Ic(Lucide.check, c.textLink)
            Txt("중복 없음", MSType.tableStrong)
        }
        // 4. 정규수업 변경 경고
        if (movingClass) MSBannerText(Tone.Warning, "정규수업의 강의실 또는 일정이 변경됩니다.")
        // 5. 확인 사항
        if (notes.isNotEmpty()) {
            Txt("확인 사항 · ${notes.size}", MSType.caption, c.textSecondary)
            notes.forEach { MSBannerText(Tone.Warning, it) }
        }
    }
}

private fun conflictDescriptions(review: BookingReview, rooms: List<ClassroomDTO>, conflictOthers: Map<RoomUsageDTO?, List<ConflictDTO>>): List<Pair<String, String>> {
    /** 미리 본 중복에서 새 일정 쪽의 이름표('일정 2', '12월 28일 (월)') */
    fun newSide(cf: ConflictDTO, other: RoomUsageDTO?): List<String> = listOfNotNull(
        (cf.startTime1 to cf.endTime1).takeIf { other == null || cf.usageId1 != other.id },
        (cf.startTime2 to cf.endTime2).takeIf { other == null || cf.usageId2 != other.id },
    ).mapNotNull { (st, et) ->
        review.occupancies.indexOfFirst { it.classroomId == cf.classroomId && it.occursOn(cf.date) && it.startTime == st && it.endTime == et }
            .takeIf { it >= 0 }?.let { review.labels[it] }
    }.distinct()

    return conflictOthers.entries.map { (other, list) ->
        val labels = list.flatMap { newSide(it, other) }.distinct().joinToString(", ").ifEmpty { "새 일정" }
        val title = if (other == null) "$labels · 새 일정끼리" else "$labels  ↔  ‘${other.usageName}’ ${kindOf(other.usageType, other.isPending).tag}"
        title to list.sortedBy { it.date }.joinToString("\n") { cf ->
            "${rooms.find { it.id == cf.classroomId }?.name.orEmpty()} · ${cf.date.label()} · ${timeRange(cf.startTime1, cf.endTime1)} / ${timeRange(cf.startTime2, cf.endTime2)}"
        }
    }
}

/**
 * 처리하지 않은 중복 경고(디자인 ‘NewBookingWarn’). 중복이 남은 채 등록을 누르면 시트 위에 뜬다.
 * [pairs]는 중복 쌍마다 (제목 줄, 강의실·날짜·시간 줄). 선택지는 셋이다: 취소([onBack]),
 * 중복을 처리하지 않고 그대로 등록([onLeave], 중복은 ‘처리할 중복’에 남는다), 사유를 입력하고 저장([onRegister], 사유는 체크한 중복에 기록된다).
 * 묶음이 둘 이상이면 묶음마다 체크 상자가 붙는다. [unchecked]는 체크를 끈 묶음의 순번으로, 그 중복은 사유 없이 ‘처리할 중복’에 남는다.
 * 본문은 위에서부터 세 부분이다.
 *  1. 안내: 묶음이 둘 이상일 때만
 *  2. 묶음마다 한 칸([ConflictPairCard])
 *  3. 무시 사유 입력
 */
@Composable
internal fun UnresolvedConflictsDialog(
    pairs: List<Pair<String, String>>, editing: Boolean, reason: String, onReason: (String) -> Unit,
    onBack: () -> Unit, onLeave: () -> Unit, onRegister: () -> Unit,
    unchecked: Set<Int> = emptySet(), onToggle: (Int) -> Unit = {},
) {
    val c = LocalPalette.current
    val focus = remember { FocusRequester() }
    val checkedCount = pairs.size - unchecked.count { it in pairs.indices }
    MSDialog(
        title = "중복 ${pairs.size}건",
        subtitle = "이대로 저장하면 아래 ${if (pairs.size == 1) "두 사용이" else "사용들이"} 같은 강의실·같은 시간대에 중복됩니다.",
        width = 620.dp, warning = true,
        modifier = Modifier.onPreviewKeyEvent { e ->
            when {
                e.type != KeyEventType.KeyDown -> false
                e.key == Key.Escape -> {
                    onBack()
                    true
                }
                // Enter는 다른 팝업과 같이 처리된다: 고른 단추, 없으면 확인 단추(사유를 적어야 켜지는 저장)를 누른다.
                else -> false
            }
        },
        // 단추는 둘: 그만두기와 등록. 등록 단추는 사유 칸이 비었는지에 따라 이름과 하는 일이 바뀐다.
        // 사유 없이 등록하는 단추는 위험한 동작이라 Enter로 눌리지 않는다.
        footer = {
            val verb = if (editing) "저장" else "등록"
            MSButton(if (editing) "저장하지 않기" else "등록하지 않기", onBack)
            if (reason.isBlank()) MSButton("중복 사유를 입력하지 않고 $verb", onLeave, kind = Btn.Danger)
            else MSButton(if (checkedCount == pairs.size) "중복 사유를 입력하고 $verb" else "체크한 ${checkedCount}건에 중복 사유를 입력하고 $verb", onRegister, kind = Btn.Primary, enabled = checkedCount > 0)
        },
    ) {
        val many = pairs.size > 1
        // 1. 안내
        if (many) Txt("사유를 입력할 중복을 체크하세요. 체크를 끈 중복은 ‘사유 없는 중복’으로 남습니다.", MSType.table, c.textSecondary)
        // 2. 묶음마다 한 칸
        pairs.forEachIndexed { i, (title, detail) ->
            ConflictPairCard(title, detail, checked = i !in unchecked, checkable = many, onToggle = { onToggle(i) })
        }
        // 3. 무시 사유: 창이 열리면 바로 적을 수 있게 입력란에 포커스를 둔다.
        Column(verticalArrangement = Arrangement.spacedBy(MSSpace.md)) {
            Txt("중복 사유", MSType.tableStrong)
            SuppressReasonInput(reason, onReason, placeholder = "예: 담당 교수 협의 완료, 합반 수업", inputModifier = Modifier.focusRequester(focus), spacing = MSSpace.md)
            LaunchedEffect(Unit) { focus.requestFocus() }
            HelpText("사유를 입력하면 등록 버튼이 ‘중복 사유를 입력하고 ${if (editing) "저장" else "등록"}’으로 바뀝니다. 사유 없이 ${if (editing) "저장" else "등록"}하면 ‘사유 없는 중복’에 남습니다.", c.textSecondary)
        }
    }
}

/**
 * 처리하지 않은 중복 경고의 묶음 한 칸: [title](제목 줄)과 [detail](강의실·날짜·시간 줄).
 * [checked]면 경고 색으로 칠한다. [checkable]이면(묶음이 둘 이상) 왼쪽에 체크 상자가 붙고, 누르면 [onToggle]로 이어진다.
 */
@Composable
private fun ConflictPairCard(title: String, detail: String, checked: Boolean, checkable: Boolean, onToggle: () -> Unit) {
    val c = LocalPalette.current
    Row(Modifier.fillMaxWidth().background(if (checked) c.warningTint else c.surface, MSShape.lg).border(MSStroke.thin, if (checked) c.warningStrong else c.line, MSShape.lg).padding(horizontal = MSSpace.lg, vertical = MSSpace.ml), horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
        if (checkable) MSCheckbox(checked, onToggle)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MSSpace.xxs)) {
            Txt(title, MSType.tableStrong)
            Txt(detail, MSType.table.tnum(), c.textSecondary)
        }
    }
}