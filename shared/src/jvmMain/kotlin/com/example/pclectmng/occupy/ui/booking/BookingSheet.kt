package com.example.pclectmng.occupy.ui.booking

import com.example.pclectmng.occupy.ui.common.fadingVerticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.ConflictDTO
import com.example.pclectmng.occupy.DTO.ProgramDTO
import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.api.BookingReview
import com.example.pclectmng.occupy.api.BookingRequest
import com.example.pclectmng.occupy.api.ConflictApproval
import com.example.pclectmng.occupy.format.label
import com.example.pclectmng.occupy.format.period
import com.example.pclectmng.occupy.model.kindOf
import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.Sheet
import androidx.compose.foundation.layout.BoxWithConstraints
import com.example.pclectmng.occupy.ui.common.Btn
import com.example.pclectmng.occupy.ui.common.BtnSize
import com.example.pclectmng.occupy.ui.common.ConflictCard
import com.example.pclectmng.occupy.ui.common.HelpText
import com.example.pclectmng.occupy.ui.common.Ic
import com.example.pclectmng.occupy.ui.common.LocalKeyboardNav
import com.example.pclectmng.occupy.ui.common.LocalPalette
import com.example.pclectmng.occupy.ui.common.Lucide
import com.example.pclectmng.occupy.ui.common.MSBannerText
import com.example.pclectmng.occupy.ui.common.MSButton
import com.example.pclectmng.occupy.ui.common.MSCheckbox
import com.example.pclectmng.occupy.ui.common.MSChip
import com.example.pclectmng.occupy.ui.common.MSDialog
import com.example.pclectmng.occupy.ui.common.MSDivider
import com.example.pclectmng.occupy.ui.common.MSInput
import com.example.pclectmng.occupy.ui.common.MSModal
import com.example.pclectmng.occupy.ui.common.MSSegmented
import com.example.pclectmng.occupy.ui.common.MSShape
import com.example.pclectmng.occupy.ui.common.MSSpace
import com.example.pclectmng.occupy.ui.common.MSStroke
import com.example.pclectmng.occupy.ui.common.MSType
import com.example.pclectmng.occupy.ui.common.Tone
import com.example.pclectmng.occupy.ui.common.Txt
import com.example.pclectmng.occupy.ui.common.dialogData
import com.example.pclectmng.occupy.ui.common.dialogValue
import com.example.pclectmng.occupy.ui.common.rememberApiRead
import com.example.pclectmng.occupy.ui.common.quoted
import com.example.pclectmng.occupy.ui.common.timeRange
import com.example.pclectmng.occupy.ui.common.tnum

/** 사용 등록: 매주 반복(강의실 여러 곳) 또는 날짜 지정(부정기). 오른쪽에 등록 결과와 중복을 미리 보여 준다. */
@Composable
fun BookingSheet(
    appState: AppState,
    rooms: List<ClassroomDTO>,
    editing: RoomUsageDTO? = null,
    slot: Sheet.NewBookingAt? = null,
    defaultType: UsageType? = null,
) {
    val (semesters, programs) = appState.dialogData(if (editing == null) "사용 등록" else "사용 신청 수정", editing?.id) {
        semesters() to programs()
    } ?: return
    val form = remember(editing, semesters, slot, defaultType) { BookingFormState(semesters, appState.day, appState.roomId, editing, slot, defaultType) }
    // Tab을 누르면 포커스 테두리를 그리고, 마우스를 누르면 지운다.
    var keyboardNav by remember { mutableStateOf(false) }
    CompositionLocalProvider(LocalKeyboardNav provides keyboardNav) {
        BookingContent(appState, rooms, programs, form) { keyboardNav = it }
    }
}

@Composable
private fun BookingContent(
    appState: AppState,
    rooms: List<ClassroomDTO>,
    programs: List<ProgramDTO>,
    form: BookingFormState,
    onKeyboard: (Boolean) -> Unit,
) = with(form) {
    val c = LocalPalette.current
    val semester = form.semester
    val request = form.request()
    // 기본 정보의 글자만 바뀐 때에는 일정과 중복을 다시 묻지 않도록, 확인에 쓰이는 값만 열쇠로 삼는다.
    val key = request.reviewKey()
    val check = appState.rememberApiRead(key) { key to reviewBooking(request) }
    val (reviewed, review) = appState.dialogValue("저장 전 확인", check) ?: return@with
    val occupancies = review.occupancies
    val start = review.start
    val end = review.end
    var reason by remember(occupancies, termId, type) { mutableStateOf("") }

    val total = review.total
    val problems = if (pendingDateInvalid) review.problems + "날짜를 읽지 못했어요. 9/3, 2026-09-03처럼 적어 주세요." else review.problems
    var detected by remember(review.conflicts, occupancies) { mutableStateOf<List<ConflictDTO>?>(null) }
    val conflicts = detected ?: review.conflicts
    val (grouped, conflictOthers) = appState.dialogData("중복 확인", conflicts, editing?.id) {
        val names = conflicts.flatMap { listOf(it.usageId1, it.usageId2) }.distinct().filter { it != editing?.id }
            .associateWith { findUsage(it) }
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
                if (type == UsageType.REGULAR_CLASS) appState.monthView = false
            }
        }) {
            saveBooking(request, approval)
        }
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
        if (submitted != request || (mode == 1 && dateText.isNotBlank())) {
            pendingSubmit = null
        } else if (ready) {
            pendingSubmit = null
            if (canSave && review.droppedChanges.isNotEmpty()) showDroppedChanges()
            else form.submit(canSave, movingClass, conflicts.isNotEmpty()) { register() }
        }
    }

    MSModal(
        1120.dp,
        Modifier.onPreviewKeyEvent { e ->
            if (e.type == KeyEventType.KeyDown && e.key == Key.Tab) onKeyboard(true)
            if (e.type == KeyEventType.KeyDown && (e.key == Key.Enter || e.key == Key.NumPadEnter) && (e.isCtrlPressed || e.isMetaPressed)) {
                submit()
                true
            } else false
        }.pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    if (awaitPointerEvent(PointerEventPass.Initial).type == PointerEventType.Press) onKeyboard(false)
                }
            }
        },
    ) {
        val types = UsageType.entries.filter { it != UsageType.BLOCK || editing == null || editing.usageType == UsageType.BLOCK }
        FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = MSSpace.xxxl, vertical = MSSpace.lg),
            horizontalArrangement = Arrangement.spacedBy(MSSpace.xl),
            verticalArrangement = Arrangement.spacedBy(MSSpace.sm),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Txt(if (editing == null) "사용 등록" else "사용 신청 수정", MSType.title2)
            MSSegmented(types.map { it.label }, types.indexOf(type).coerceAtLeast(0), { form.selectType(types[it]) }, large = true)
            if (type != UsageType.BLOCK) MSCheckbox(pending, { pending = !pending }, "확정 전 예약으로 두기")
            Spacer(Modifier.weight(1f))
            Txt("Tab 다음 칸 · Esc 닫기 · Ctrl+Enter 저장", MSType.caption, c.textSecondary)
        }
        MSDivider(color = c.line)
        BoxWithConstraints(Modifier.weight(1f)) {
            // 창이 좁으면 입력란이 잘리지 않도록 확인 칸을 입력란 아래에 둔다.
            if (maxWidth < 860.dp) Column(Modifier.fillMaxWidth().fadingVerticalScroll()) {
                Column(Modifier.fillMaxWidth().padding(MSSpace.xxl), verticalArrangement = Arrangement.spacedBy(MSSpace.xxl)) {
                    BookingFields(form, rooms, programs, review)
                }
                MSDivider(color = c.line)
                BookingPreview(review, problems, conflictOthers, Modifier.fillMaxWidth())
            } else Row {
                Column(Modifier.weight(1f).fadingVerticalScroll().padding(MSSpace.xxxl), verticalArrangement = Arrangement.spacedBy(MSSpace.xxl)) {
                    BookingFields(form, rooms, programs, review)
                }
                BookingPreview(
                    review, problems, conflictOthers,
                    Modifier.width(380.dp).fillMaxHeight().drawBehind { drawLine(c.line, Offset(0f, 0f), Offset(0f, size.height), 1f) }.fadingVerticalScroll(),
                )
            }
        }
        MSDivider()
        if (dialog == BookingDialog.Move) {
            Row(
                Modifier.fillMaxWidth().background(c.warningTint).padding(horizontal = MSSpace.xxxl, vertical = MSSpace.lg),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MSSpace.md),
            ) {
                Ic(Lucide.triangleAlert, c.warningStrong)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MSSpace.xxs)) {
                    Txt("정규수업 강의실·일정을 변경하시겠습니까?", MSType.bodyStrong)
                    if (usedRooms.isNotEmpty()) Txt(usedRooms.joinToString { it.name }, MSType.caption, c.textSecondary)
                }
                MSButton("돌아가기", { dismiss() }, size = BtnSize.Lg)
                MSButton("변경 확인", { confirmMove(canSave, conflicts.isNotEmpty()) { register() } }, kind = Btn.Primary, size = BtnSize.Lg)
            }
        } else {
            Row(Modifier.fillMaxWidth().padding(horizontal = MSSpace.xxxl, vertical = MSSpace.xl), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
                // 입력 오류와 중복은 오른쪽 칸에만 나온다.
                if (review.conflictCheckFailed) {
                    HelpText("중복 확인 실패", c.danger, Lucide.circleAlert)
                    MSButton("다시 확인", check.retry)
                }
                Spacer(Modifier.weight(1f))
                MSButton("닫기", { appState.sheet = null }, size = BtnSize.Lg)
                MSButton(if (editing == null) "${total}회 등록 확인" else "수정 확인", { submit() }, kind = Btn.Primary, size = BtnSize.Lg, enabled = !review.conflictCheckFailed)
            }
        }
    }

    if (dialog == BookingDialog.DropChanges) {
        MSDialog(
            title = "날짜별 변경·휴강 기록을 지우시겠습니까?",
            subtitle = "새 일정에 포함되지 않는 날짜입니다. 저장하면 아래 기록을 복구할 수 없습니다.",
            warning = true,
            modifier = Modifier.onPreviewKeyEvent { e ->
                if (e.type == KeyEventType.KeyDown && e.key == Key.Escape) { dismiss(); true } else false
            },
            footer = {
                MSButton("돌아가기", { dismiss() })
                MSButton("기록 삭제에 동의하고 계속", {
                    dismiss()
                    form.submit(canSave, movingClass, conflicts.isNotEmpty()) { register() }
                }, kind = Btn.Danger, enabled = canSave)
            },
        ) {
            review.droppedChanges.forEach { Txt(it, MSType.body) }
        }
    } else if (dialog == BookingDialog.Conflicts && ready && conflicts.isNotEmpty()) {
        val pairs = conflictDescriptions(review, rooms, conflictOthers)
        UnresolvedConflictsDialog(
            pairs, editing != null, reason, { reason = it }, onBack = { dismiss() }, onLeave = { register(leave = true) }, onRegister = { register() },
            unchecked = unchecked, onToggle = { i -> unchecked = if (i in unchecked) unchecked - i else unchecked + i },
        )
    }
}

@Composable
private fun BookingPreview(
    review: BookingReview,
    shownProblems: List<String>,
    conflictOthers: Map<RoomUsageDTO?, List<ConflictDTO>>,
    modifier: Modifier,
) = with(review) {
    val c = LocalPalette.current
    Column(
        Modifier.background(c.surfaceWindow).then(modifier).padding(MSSpace.xxl),
        verticalArrangement = Arrangement.spacedBy(MSSpace.xl),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(MSSpace.xxs)) {
            Txt("저장 전 확인", MSType.caption, c.textSecondary)
            Txt("${total}회 · 일정 ${occupancies.size}개", MSType.title2.tnum())
            if (start != null && end != null) Txt("${period(start, end)} · 강의실 ${usedRooms.size}곳", MSType.table.tnum(), c.textSecondary)
        }
        if (shownProblems.isNotEmpty()) {
            Txt("입력 오류 · ${shownProblems.distinct().size}", MSType.caption, c.textSecondary)
            shownProblems.distinct().forEach { MSBannerText(Tone.Danger, it) }
        }
        if (conflictOthers.isNotEmpty()) {
            // 사용마다 겹치는 횟수. 새 일정끼리는 줄 수, 다른 사용과는 겹치는 날짜 수로 센다.
            val counts = conflictOthers.mapValues { (other, list) -> if (other == null) list.size else list.map { it.date }.distinct().size }
            val times = counts.values.sum()
            Txt("확인할 중복 · ${conflictOthers.size}건" + if (times > conflictOthers.size) " · 총 ${times}회" else "", MSType.caption, c.textSecondary)
            conflictOthers.forEach { (other, list) ->
                val title = if (other == null) "새 일정끼리 ${counts[other]}회 겹침"
                else "이 사용이 ${quoted(other.usageName, "과", "와")} ${counts[other]}회 겹침"
                ConflictCard(title) {
                    // 매주 겹치는 중복은 날짜가 길게 이어지므로 처음 세 줄만 보이고 나머지는 눌러서 편다.
                    var all by remember(other?.id) { mutableStateOf(false) }
                    val lines = list.sortedBy { it.date }
                    val more = lines.size - 3
                    (if (all || more < 2) lines else lines.take(3)).forEach { cf -> Txt("${cf.date.label()} · ${timeRange(cf.startTime1, cf.endTime1)} / ${timeRange(cf.startTime2, cf.endTime2)}", MSType.table.tnum()) }
                    if (!all && more >= 2) MSButton("나머지 ${more}회 보기", { all = true }, kind = Btn.Plain, size = BtnSize.Sm)
                    other?.let { Txt("${kindOf(it.usageType, it.isPending).tag} · ${listOfNotNull(it.userName, it.department).joinToString(" · ")}", MSType.table, c.textSecondary) }
                }
            }
        } else if (occupancies.isEmpty() || review.conflictCheckFailed) {
            Txt("일정 입력 후 중복 확인", MSType.table, c.textSecondary)
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.sm), verticalAlignment = Alignment.CenterVertically) {
                Ic(Lucide.check, c.textLink)
                Txt("중복 없음", MSType.tableStrong)
            }
        }
        if (movingClass) {
            MSBannerText(Tone.Warning, "정규수업의 강의실 또는 일정이 변경됩니다.")
        }
        if (notes.isNotEmpty()) {
            Txt("확인 사항 · ${notes.size}", MSType.caption, c.textSecondary)
            notes.forEach { MSBannerText(Tone.Warning, it) }
            Txt("중복은 사유 없이 저장하면 ‘처리할 중복’에 남습니다.", MSType.caption, c.textSecondary)
        }
    }
}

private fun conflictDescriptions(
    review: BookingReview,
    rooms: List<ClassroomDTO>,
    conflictOthers: Map<RoomUsageDTO?, List<ConflictDTO>>,
): List<Pair<String, String>> {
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
            val roomName = rooms.find { it.id == cf.classroomId }?.name.orEmpty()
            "$roomName · ${cf.date.label()} · ${timeRange(cf.startTime1, cf.endTime1)} / ${timeRange(cf.startTime2, cf.endTime2)}"
        }
    }
}

/**
 * 처리하지 않은 중복 경고(디자인 ‘NewBookingWarn’). 중복이 남은 채 등록을 누르면 시트 위에 뜬다.
 * [pairs]는 중복 쌍마다 (제목 줄, 강의실·날짜·시간 줄). 선택지는 셋이다: 취소([onBack]),
 * 중복을 처리하지 않고 그대로 등록([onLeave], 중복은 ‘처리할 중복’에 남는다), 사유를 입력하고 저장([onRegister], 사유는 체크한 중복에 기록된다).
 * 묶음이 둘 이상이면 묶음마다 체크 상자가 붙는다. [unchecked]는 체크를 끈 묶음의 순번으로, 그 중복은 사유 없이 ‘처리할 중복’에 남는다.
 */
@Composable
internal fun UnresolvedConflictsDialog(
    pairs: List<Pair<String, String>>,
    editing: Boolean,
    reason: String,
    onReason: (String) -> Unit,
    onBack: () -> Unit,
    onLeave: () -> Unit,
    onRegister: () -> Unit,
    unchecked: Set<Int> = emptySet(),
    onToggle: (Int) -> Unit = {},
) {
    val c = LocalPalette.current
    val focus = remember { FocusRequester() }
    val chosen = pairs.size - unchecked.count { it in pairs.indices }
    val canRegister = reason.isNotBlank() && chosen > 0
    MSDialog(
        title = "처리되지 않은 중복 ${pairs.size}건",
        subtitle = "이대로 저장하면 아래 ${if (pairs.size == 1) "두 사용이" else "사용들이"} 같은 강의실·같은 시간대에 중복됩니다.",
        width = 620.dp,
        warning = true,
        modifier = Modifier.onPreviewKeyEvent { e ->
            when {
                e.type != KeyEventType.KeyDown -> false
                e.key == Key.Escape -> { onBack(); true }
                // Enter는 다른 팝업과 같이 처리된다: 고른 단추, 없으면 확인 단추(사유를 적어야 켜지는 저장)를 누른다.
                else -> false
            }
        },
        footer = {
            MSButton("취소", onBack)
            MSButton(if (editing) "처리할 중복으로 남기고 저장" else "처리할 중복으로 남기고 등록", onLeave, kind = Btn.Danger)
            MSButton(
                if (chosen == pairs.size) "중복 사유를 입력하고 저장" else "체크한 ${chosen}건에 사유를 입력하고 저장",
                onRegister, kind = Btn.Primary, enabled = canRegister,
            )
        },
    ) {
        val many = pairs.size > 1
        if (many) Txt("사유를 남길 중복을 체크하세요. 체크를 끈 중복은 처리할 중복에 남습니다.", MSType.table, c.textSecondary)
        pairs.forEachIndexed { i, (title, sub) ->
            val on = i !in unchecked
            Row(
                Modifier.fillMaxWidth().background(if (on) c.warningTint else c.surface, MSShape.lg)
                    .border(MSStroke.thin, if (on) c.warningStrong else c.line, MSShape.lg).padding(horizontal = MSSpace.lg, vertical = MSSpace.ml),
                horizontalArrangement = Arrangement.spacedBy(MSSpace.md),
            ) {
                if (many) MSCheckbox(on, { onToggle(i) })
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MSSpace.xxs)) {
                    Txt(title, MSType.tableStrong)
                    Txt(sub, MSType.table.tnum(), c.textSecondary)
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(MSSpace.md)) {
            Txt("무시 사유", MSType.tableStrong)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(MSSpace.sm), verticalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
                listOf("해당일 휴강", "조기 종강", "합반 수업", "공동 시험").forEach { preset ->
                    MSChip(preset, reason == preset, { onReason(if (reason == preset) "" else preset) })
                }
            }
            MSInput(reason, onReason, Modifier.fillMaxWidth().focusRequester(focus), placeholder = "예: 담당 교수 협의 완료 — 1월 8일 수업 휴강")
            LaunchedEffect(Unit) { focus.requestFocus() }
            HelpText("사유 없이 등록하면 이 중복은 ‘중복’ 화면의 처리할 중복에 남습니다.", c.textSecondary)
        }
    }
}
