package com.example.pclectmng.occupy.ui.booking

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.ConflictDTO
import com.example.pclectmng.occupy.DTO.ProgramDTO
import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.api.BookingReview
import com.example.pclectmng.occupy.api.OverlapApproval
import com.example.pclectmng.occupy.format.label
import com.example.pclectmng.occupy.format.period
import com.example.pclectmng.occupy.model.kindOf
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.common.Btn
import com.example.pclectmng.occupy.ui.common.BtnSize
import com.example.pclectmng.occupy.ui.common.ConflictCard
import com.example.pclectmng.occupy.ui.common.HelpText
import com.example.pclectmng.occupy.ui.common.Ic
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
fun BookingSheet(appState: AppState, rooms: List<ClassroomDTO>, editing: RoomUsageDTO? = null) {
    val (semesters, programs) = appState.dialogData(if (editing == null) "사용 등록" else "사용 신청 수정", editing?.id) {
        semesters() to programs()
    } ?: return
    val form = remember(editing, semesters) { BookingFormState(semesters, appState.day, appState.roomId, editing) }
    BookingContent(appState, rooms, programs, form)
}

@Composable
private fun BookingContent(appState: AppState, rooms: List<ClassroomDTO>, programs: List<ProgramDTO>, form: BookingFormState) = with(form) {
    val c = LocalPalette.current
    val semester = form.semester
    val request = form.request()
    // 기본 정보의 글자만 바뀐 때에는 일정과 중복을 다시 묻지 않도록, 확인에 쓰이는 값만 열쇠로 삼는다.
    val check = appState.rememberApiRead(request.reviewKey()) { reviewBooking(request) }
    val review = appState.dialogValue("저장 전 확인", check) ?: return@with
    val occupancies = review.occupancies
    val start = review.start
    val end = review.end
    var reason by remember(occupancies, termId, type) { mutableStateOf("") }

    val total = review.total
    val problems = review.problems
    var detected by remember(review.conflicts, occupancies) { mutableStateOf<List<ConflictDTO>?>(null) }
    val conflicts = detected ?: review.conflicts
    val conflictOthers = appState.dialogData("중복 확인", conflicts, editing?.id) {
        val names = conflicts.flatMap { listOf(it.usageId1, it.usageId2) }.distinct().filter { it != editing?.id }
            .associateWith { findUsage(it) }
        conflicts.groupBy { cf -> names[cf.usageId1] ?: names[cf.usageId2] }
    } ?: return@with
    val usedRooms = review.usedRooms
    // 입력 오류가 있으면 등록 버튼이 꺼지고, 중복이 있으면 등록을 누를 때 '처리하지 않은 중복' 경고 창으로 사유를 받는다.
    val canSave = problems.isEmpty() && !review.conflictCheckFailed
    val movingClass = review.movingClass

    fun register() {
        if (!canSave || semester == null || start == null || end == null) return
        if (conflicts.isNotEmpty() && reason.isBlank()) return
        // 화면에 보인 중복만 이 사유로 무시된다. 그 사이 다른 중복이 생겼으면 저장되지 않고 새 목록이 다시 뜬다.
        val approval = reason.trim().takeIf { conflicts.isNotEmpty() && it.isNotEmpty() }?.let { OverlapApproval(conflicts, it) }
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
            }
        }) {
            saveBooking(request, approval)
        }
    }

    fun submit() = form.submit(canSave, movingClass, conflicts.isNotEmpty(), ::register)

    MSModal(
        1120.dp,
        Modifier.onPreviewKeyEvent { e ->
            if (e.type == KeyEventType.KeyDown && e.key == Key.Enter && (e.isCtrlPressed || e.isMetaPressed)) {
                submit()
                true
            } else false
        },
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = MSSpace.xxxl, vertical = MSSpace.xl), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.xl)) {
            Txt(if (editing == null) "사용 등록" else "사용 신청 수정", MSType.title2)
            Spacer(Modifier.weight(1f))
            Txt("Esc 닫기 · Ctrl+Enter 저장", MSType.caption, c.textSecondary)
        }
        MSDivider(color = c.line)
        Row(Modifier.weight(1f)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(MSSpace.xxxl), verticalArrangement = Arrangement.spacedBy(MSSpace.xxl)) {
                BookingFields(form, rooms, programs, review) { choosePrograms() }
            }
            BookingPreview(review, conflictOthers, ::submit)
        }
        MSDivider()
        Row(Modifier.fillMaxWidth().padding(horizontal = MSSpace.xxxl, vertical = MSSpace.xl), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
            when {
                review.conflictCheckFailed -> {
                    HelpText("중복 확인 실패", c.danger, Lucide.circleAlert)
                    MSButton("다시 확인", check.retry)
                }
                problems.isNotEmpty() -> HelpText("입력 오류 ${problems.distinct().size}건", c.danger, Lucide.circleAlert)
                conflicts.isNotEmpty() -> HelpText("처리하지 않은 중복 ${conflictOthers.size}건", c.warningText, Lucide.triangleAlert)
            }
            Spacer(Modifier.weight(1f))
            MSButton("닫기", { appState.sheet = null }, size = BtnSize.Lg)
            MSButton(if (editing == null) "${total}회 등록 확인" else "수정 확인", { submit() }, kind = Btn.Primary, size = BtnSize.Lg, enabled = canSave)
        }
    }

    if (dialog == BookingDialog.Move) MSDialog("정규수업 강의실을 변경하시겠습니까?",
        usedRooms.joinToString { it.name }, footer = {
            MSButton("돌아가기", { dismiss() })
            MSButton("변경 확인", {
                confirmMove(canSave, conflicts.isNotEmpty(), ::register)
            }, kind = Btn.Primary)
        })
    if (dialog == BookingDialog.Programs) {
        var batch by remember { mutableStateOf(required) }
        MSDialog("프로그램 선택", footer = {
            MSButton("닫기", { dismiss() })
            MSButton("선택 확인", { required = batch; dismiss() }, kind = Btn.Primary)
        }) {
            programs.forEach { p ->
                MSCheckbox(p.id in batch, { batch = if (p.id in batch) batch - p.id else batch + p.id }, p.name)
            }
        }
    }
    if (dialog == BookingDialog.Conflicts && conflicts.isNotEmpty()) {
        val pairs = conflictDescriptions(review, rooms, conflictOthers)
        UnresolvedConflictsDialog(pairs, total, reason, { reason = it }, onBack = { dismiss() }, onRegister = { register() })
    }
}

@Composable
private fun BookingPreview(
    review: BookingReview,
    conflictOthers: Map<RoomUsageDTO?, List<ConflictDTO>>,
    onResolve: () -> Unit,
) = with(review) {
    val c = LocalPalette.current
    val canSave = problems.isEmpty() && !review.conflictCheckFailed
    Column(
        Modifier.width(380.dp).fillMaxHeight().background(c.surfaceWindow)
            .drawBehind { drawLine(c.line, Offset(0f, 0f), Offset(0f, size.height), 1f) }
            .verticalScroll(rememberScrollState()).padding(MSSpace.xxl),
        verticalArrangement = Arrangement.spacedBy(MSSpace.xl),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(MSSpace.xxs)) {
            Txt("저장 전 확인", MSType.caption, c.textSecondary)
            Txt("${total}회 · 일정 ${occupancies.size}개", MSType.title2.tnum())
            if (start != null && end != null) Txt("${period(start, end)} · 강의실 ${usedRooms.size}곳", MSType.table.tnum(), c.textSecondary)
        }
        if (problems.isNotEmpty()) {
            Txt("입력 오류 · ${problems.size}", MSType.caption, c.textSecondary)
            problems.distinct().forEach { MSBannerText(Tone.Danger, it) }
        }
        if (conflictOthers.isNotEmpty()) {
            Txt("확인할 중복 · ${conflictOthers.size}", MSType.caption, c.textSecondary)
            conflictOthers.forEach { (other, list) ->
                val title = if (other == null) "새 일정끼리 ${list.size}회 겹침"
                else "이 사용이 ${quoted(other.usageName, "과", "와")} ${list.map { it.date }.distinct().size}회 겹침"
                ConflictCard(title) {
                    list.sortedBy { it.date }.forEach { cf -> Txt("${cf.date.label()} · ${timeRange(cf.startTime1, cf.endTime1)} / ${timeRange(cf.startTime2, cf.endTime2)}", MSType.table.tnum()) }
                    other?.let { Txt("${kindOf(it.usageType, it.isPending).tag} · ${listOfNotNull(it.userName, it.department).joinToString(" · ")}", MSType.table, c.textSecondary) }
                    MSButton("사유 입력 후 무시", onResolve, kind = Btn.Plain, size = BtnSize.Sm, enabled = canSave)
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
        if (notes.isNotEmpty()) {
            Txt("확인 사항 · ${notes.size}", MSType.caption, c.textSecondary)
            notes.forEach { MSBannerText(Tone.Warning, it) }
            Txt("확인 사항이 있어도 저장할 수 있습니다. 중복 일정은 사유 입력이 필요합니다.", MSType.caption, c.textSecondary)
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
 * [pairs]는 중복 쌍마다 (제목 줄, 강의실·날짜·시간 줄). 사유를 입력해야 등록할 수 있고, 그 사유는 남은 중복 모두에 기록된다.
 */
@Composable
internal fun UnresolvedConflictsDialog(
    pairs: List<Pair<String, String>>,
    total: Int,
    reason: String,
    onReason: (String) -> Unit,
    onBack: () -> Unit,
    onRegister: () -> Unit,
) {
    val c = LocalPalette.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    MSDialog(
        title = "처리되지 않은 중복 ${pairs.size}건",
        subtitle = "이대로 저장하면 아래 ${if (pairs.size == 1) "두 사용이" else "사용들이"} 같은 강의실·같은 시간대에 중복됩니다.",
        warning = true,
        modifier = Modifier.onPreviewKeyEvent { e ->
            when {
                e.type != KeyEventType.KeyDown -> false
                e.key == Key.Escape -> { onBack(); true }
                e.key == Key.Enter -> { if (reason.isNotBlank()) onRegister(); true }
                else -> false
            }
        },
        footer = {
            MSButton("돌아가기", onBack)
            MSButton("무시하고 ${total}회 저장", onRegister, kind = Btn.Primary, enabled = reason.isNotBlank())
        },
    ) {
        pairs.forEach { (title, sub) ->
            Column(
                Modifier.fillMaxWidth().background(c.warningTint, MSShape.lg)
                    .border(MSStroke.thin, c.warningStrong, MSShape.lg).padding(horizontal = MSSpace.lg, vertical = MSSpace.ml),
                verticalArrangement = Arrangement.spacedBy(MSSpace.xxs),
            ) {
                Txt(title, MSType.tableStrong)
                Txt(sub, MSType.table.tnum(), c.textSecondary)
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
            HelpText("중복 처리 시 사유를 반드시 입력해야 합니다.", c.textSecondary)
        }
    }
}
