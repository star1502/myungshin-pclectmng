package com.example.pclectmng.occupy.scenario

import com.example.pclectmng.occupy.ui.saveNow
import com.example.pclectmng.occupy.ui.writeNow
import com.example.pclectmng.occupy.ui.common.input

import com.example.pclectmng.occupy.DTO.cancelLabel

import com.example.pclectmng.occupy.ui.edit.CancelAction
import com.example.pclectmng.occupy.ui.edit.CancelChoices
import com.example.pclectmng.occupy.ui.edit.CancelOption
import com.example.pclectmng.occupy.ui.edit.ScheduleEditForm
import com.example.pclectmng.occupy.ui.edit.ScheduleEditInput
import com.example.pclectmng.occupy.ui.edit.canSave
import com.example.pclectmng.occupy.ui.edit.loadCancelTarget
import com.example.pclectmng.occupy.ui.edit.prepareCancel

import com.example.pclectmng.occupy.api.EditRange
import com.example.pclectmng.occupy.api.ConflictApproval

import com.example.pclectmng.occupy.api.BookingReview

import com.example.pclectmng.occupy.api.BookingByEachDate

import com.example.pclectmng.occupy.api.BookingByWeeklyPeriodicalRule

import com.example.pclectmng.occupy.ui.booking.BookingFormState
import com.example.pclectmng.occupy.ui.booking.reviewKey

import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.ConflictDTO
import com.example.pclectmng.occupy.DTO.RoomOccupancyDTO
import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.format.parseDate
import com.example.pclectmng.occupy.format.parseTime
import com.example.pclectmng.occupy.api.SaveResult
import com.example.pclectmng.occupy.ui.PeekTarget
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate

/*
 * 화면 조작을 화면과 같은 코드 경로로 옮긴 드라이버.
 * 사용 등록과 신청 수정의 양식 입력과 요청 생성에는 화면의 BookingFormState를 쓴다.
 * 저장은 화면과 같이 AppState.save/AppState.write를 거쳐 OccupyService에서 처리된다.
 */

// =====================================================================
//  사용 등록·신청 수정(ui/booking/BookingSheet.kt)
// =====================================================================

sealed interface FormOutcome {
    /** 입력 오류로 등록 버튼이 꺼져 있다. */
    data class Blocked(val problems: List<String>) : FormOutcome
    /** 정규수업 강의실 변경 확인 창에서 ‘돌아가기’ */
    data object MoveDeclined : FormOutcome
    /** 처리하지 않은 중복 경고 창이 떴고 사유가 비어 저장하지 않았다. */
    data class WarnShown(val conflicts: List<ConflictDTO>) : FormOutcome
    /** 저장됨. AppState.save의 결과가 빈 목록 */
    data class Saved(val usageId: RoomUsageId, val reasonUsed: String?) : FormOutcome
    /** 저장 시 새 중복이 생겨 되돌려짐(AppState.save의 결과가 중복 목록) */
    data class SaveConflicted(val conflicts: List<ConflictDTO>) : FormOutcome
    /** 저장 중 오류(AppState.save가 null, 오류 창 문구) */
    data class Error(val message: String?) : FormOutcome
}

fun FormOutcome.kind(): String = when (this) {
    is FormOutcome.Blocked -> "Blocked(입력 오류: ${problems.joinToString(" / ")})"
    FormOutcome.MoveDeclined -> "MoveDeclined(돌아가기)"
    is FormOutcome.WarnShown -> "WarnShown(중복 ${conflicts.size}행, 사유 없음)"
    is FormOutcome.Saved -> "Saved(usage=${usageId.value}${reasonUsed?.let { ", 무시 사유 ‘$it’" } ?: ""})"
    is FormOutcome.SaveConflicted -> "SaveConflicted(${conflicts.size}행)"
    is FormOutcome.Error -> "Error(‘$message’)"
}

class FormDriver(val env: Env, val editing: RoomUsageDTO? = null) {
    private val state = env.state
    val semesters = env.db.semesters()
    val programs = env.db.programs()
    private val form = BookingFormState(semesters, state.day, state.roomId, editing).also { f ->
        // 새 등록은 유형을 고르지 않은 채, 시간을 비운 채 열린다. 시나리오는 사람이 정규수업을 고르고 09:00–10:15를 적은 상태에서 시작한다.
        if (editing == null) {
            f.type = UsageType.REGULAR_CLASS
            f.updateRule(0, f.rules.single().copy(startDate = "09:00", endDate = "10:15"))
        }
    }
    var termId by form::termId
    var type by form::type
    var pending by form::pending
    var name by form::name
    var headcount by form::headcount
    var user by form::user
    var applicant by form::applicant
    var dept by form::dept
    var contact by form::contact
    var memo by form::memo
    var mode by form::mode
    var from by form::from
    var to by form::to
    var rules by form::rules
    var defaults by form::defaults
    var perDate by form::perDate
    var required by form::required
    var reason: String = ""

    /** MainWindow의 rooms. App.kt의 MainWindow에서 screenData로 classrooms()를 읽는다. */
    val rooms: List<ClassroomDTO> get() = env.db.classrooms()
    val semester get() = form.semester

    fun typeHeadcount(raw: String) = form.typeHeadcount(raw)
    val periodButtonsShown get() = form.periodButtonsShown

    fun applyPeriod(a: LocalDate, b: LocalDate) {
        check(periodButtonsShown) { "기간 적용 버튼이 보이지 않는 상태" }
        form.applyPeriod(a, b)
    }

    fun applyRegular() = semester!!.let { applyPeriod(it.regularStartDate, it.regularEndDate) }
    fun applySeasonal() = semester!!.let { applyPeriod(it.seasonalStartDate, it.seasonalEndDate) }

    /** 일정 추가 */
    /** 일정 추가. 새 줄의 시간은 비어 있으므로, 예전 기본값(09:00–10:15)을 사람이 적은 상태로 둔다. */
    fun addRule(): Int = form.addRule().also { i -> form.updateRule(i, rules[i].copy(startDate = "09:00", endDate = "10:15")) }
    fun removeRule(i: Int) = form.removeRule(i)
    fun setRule(i: Int, f: (BookingByWeeklyPeriodicalRule) -> BookingByWeeklyPeriodicalRule) = form.updateRule(i, f(rules[i]))

    fun removeRoom(i: Int, room: ClassroomId) = setRule(i) { it.copy(rooms = it.rooms - room) }
    fun addRoom(i: Int, room: ClassroomId) = setRule(i) { check(room !in it.rooms); it.copy(rooms = it.rooms + room) }

    fun pick(d: LocalDate) = form.pick(d)
    fun addLine(d: LocalDate) = form.addLine(d)
    fun removeLine(d: LocalDate, i: Int) = form.removeLine(d, i)
    fun setLine(d: LocalDate, i: Int, f: (BookingByEachDate) -> BookingByEachDate) = form.updateLine(d, i, f(perDate.getValue(d)[i]))

    /** 날짜를 고르고 그 줄의 값을 바로 적는다. */
    fun dated(d: LocalDate, start: String, end: String, room: ClassroomId?) {
        if (d !in perDate.keys) { pick(d); setLine(d, 0) { BookingByEachDate(start, end, room) } }
        else { addLine(d); setLine(d, perDate.getValue(d).lastIndex) { BookingByEachDate(start, end, room) } }
    }

    // ---- 계산: 화면과 같이 적힌 글자를 그대로 보내고, 확인과 저장은 OccupyApi에서 한다(BookingSheet.kt) ----
    fun request() = form.request()

    private var reviewKey: Any? = null
    private var reviewValue: BookingReview? = null
    private var detected: List<ConflictDTO>? = null
    private var detectedKey: Any? = null

    /** remember(확인에 쓰이는 값, appState.revision)과 같이 열쇠가 바뀔 때만 다시 묻는다. */
    fun review(): BookingReview {
        val r = request()
        val key = listOf(r.reviewKey(), state.revision)
        if (key != reviewKey) { reviewKey = key; reviewValue = env.api.reviewBooking(r) }
        return reviewValue!!
    }

    fun preview(): Result<List<ConflictDTO>> = review().let { if (it.conflictCheckFailed) Result.failure(IllegalStateException(it.problems.lastOrNull())) else Result.success(it.conflicts) }

    fun problems(): List<String> = review().problems
    val canSave get() = problems().isEmpty()

    /** detected ?: review.conflicts. detected는 확인 결과의 중복·일정이 바뀌면 사라진다. */
    fun conflicts(): List<ConflictDTO> {
        val r = review()
        val key = listOf(r.conflicts, r.occupancies)
        if (key != detectedKey) { detected = null }
        return detected ?: r.conflicts
    }

    /** 오른쪽 ‘확인할 중복’ 묶음: 상대 신청 이름(새 일정끼리면 null) → 중복 행 */
    fun conflictGroups(): Map<String?, List<ConflictDTO>> {
        val cs = conflicts()
        val names = cs.flatMap { listOf(it.usageId1, it.usageId2) }.distinct().filter { it != editing?.id }.associateWith { env.api.findUsage(it) }
        return cs.groupBy { cf -> (names[cf.usageId1] ?: names[cf.usageId2])?.usageName }
    }

    val movingClass get() = review().movingClass
    val total get() = review().total

    /**
     * 등록 확인 / 수정 확인 → 필요하면 변경 확인 창 → 중복 경고 창 → register().
     * [confirmMove]는 정규수업 강의실 변경 확인 창에서 ‘변경 확인’을 누르는지, [warnReason]은 중복 경고 창에 적는 사유.
     */
    fun submit(confirmMove: Boolean = true, warnReason: String? = null): FormOutcome {
        if (!canSave) return FormOutcome.Blocked(problems().distinct())
        if (movingClass && !confirmMove) return FormOutcome.MoveDeclined
        val cs = conflicts()
        if (cs.isNotEmpty()) {
            if (warnReason == null || warnReason.isBlank()) { reason = warnReason ?: reason; return FormOutcome.WarnShown(cs) }
            reason = warnReason
        }
        return register()
    }

    fun register(): FormOutcome {
        val r = review()
        if (!canSave || semester == null || r.start == null || r.end == null) return FormOutcome.Blocked(problems().distinct())
        val cs = conflicts()
        if (cs.isNotEmpty() && reason.isBlank()) return FormOutcome.WarnShown(cs)
        var created: RoomUsageId? = null
        val approval = reason.trim().takeIf { cs.isNotEmpty() && it.isNotEmpty() }
        state.error = null
        val result = state.saveNow("‘${name.trim()}’ ${r.total}회 저장 완료") {
            saveBooking(request(), approval?.let { ConflictApproval(cs, it) }).also { created = (it as? SaveResult.Saved<RoomUsageId>)?.value }
        }
        return when {
            result == null -> FormOutcome.Error(state.error)
            result.isNotEmpty() -> { detected = result; detectedKey = review().let { listOf(it.conflicts, it.occupancies) }; FormOutcome.SaveConflicted(result) }
            else -> FormOutcome.Saved(created ?: editing!!.id, approval)
        }
    }

    fun summary(): String {
        val r = review()
        return "저장 전 확인 ${r.total}회 · 일정 ${r.occupancies.size}개 · 강의실 ${r.usedRooms.size}곳 · 입력 오류 ${problems().distinct()} · 확인 사항 ${r.notes} · 중복 ${conflicts().size}행 · 정규수업 이동 확인 ${r.movingClass}"
    }

    companion object {
        /** 새 사용 등록: 매주 반복 한 줄 */
        fun weekly(
            env: Env, type: UsageType, name: String, people: Int, user: String, from: LocalDate, to: LocalDate,
            days: Set<DayOfWeek>, start: String, end: String, rooms: List<ClassroomId>,
        ) = FormDriver(env).apply {
            this.type = type; this.name = name; headcount = "$people"; this.user = user
            mode = 0; this.from = from.input(); this.to = to.input()
            rules = listOf(BookingByWeeklyPeriodicalRule(days, start, end, rooms))
        }

        /** 새 사용 등록: 날짜 지정(날짜마다 한 줄씩) */
        fun dated(env: Env, type: UsageType, name: String, people: Int, user: String, lines: List<Triple<LocalDate, Pair<String, String>, ClassroomId>>) =
            FormDriver(env).apply {
                this.type = type; this.name = name; headcount = "$people"; this.user = user
                mode = 1
                lines.forEach { (d, t, room) -> dated(d, t.first, t.second, room) }
            }
    }
}

/** 신청 수정 양식 열기(목록 → 신청 수정 / 블록 ⋯ → 신청 전체 수정: UsageInfoDialog.kt → BookingSheet(editing)) */
fun Env.editForm(id: RoomUsageId) = FormDriver(this, usage(id))

/** 저장 결과에서 신청 id. 저장되지 않았으면 예외 */
fun FormOutcome.id(): RoomUsageId = (this as? FormOutcome.Saved)?.usageId ?: error("저장되지 않음: ${kind()}")

// =====================================================================
//  일정 수정 대화상자(ui/edit/EditDialogs.kt의 EditDialog)
// =====================================================================

sealed interface EditOutcome {
    data class Disabled(val issue: String?, val reason: String) : EditOutcome
    data object MoveDeclined : EditOutcome
    data object Saved : EditOutcome
    data class Conflicted(val conflicts: List<ConflictDTO>) : EditOutcome
    data class Error(val message: String?) : EditOutcome
}

fun EditOutcome.kind(): String = when (this) {
    is EditOutcome.Disabled -> "Disabled(변경 확인 꺼짐: ${issue ?: reason})"
    EditOutcome.MoveDeclined -> "MoveDeclined(정규수업 이동 확인 창에서 돌아가기)"
    EditOutcome.Saved -> "Saved"
    is EditOutcome.Conflicted -> "Conflicted(${conflicts.size}행)"
    is EditOutcome.Error -> "Error(‘$message’)"
}

/** 처음 값, 날짜 칸, 요청 생성, 중복 표시가 사라지는 기준에는 화면의 ScheduleEditForm을 쓴다. */
class EditDriver(val env: Env, val t: PeekTarget) {
    val date: LocalDate = t.date!!
    val usage = env.db.findUsage(t.usageId)!!
    val occ: RoomOccupancyDTO = usage.roomOccupancies.first { it.id == t.occupancyId }
    private val form = ScheduleEditForm(occ, date)
    val current = form.current
    val dates = form.dates
    val single = form.single
    var start = form.initial.start
    var end = form.initial.end
    var roomId: ClassroomId = form.initial.roomId
    /** 날짜 칸에 적힌 옮길 날짜 */
    var targetDate = form.initial.targetDate
    var scope: EditRange = form.initial.scope
    var effective = form.initial.effective
    var periodFrom = form.initial.periodFrom
    var periodTo = form.initial.periodTo
    var align = form.initial.align
    var note = form.initial.note

    init {
        // 시간표에 블록이 있는 날짜여야 연다(Peek.kt의 ‘일정 변경’ 버튼, 취소된 날은 블록이 없다).
        check(!usage.isCanceled) { "취소된 신청은 수정 버튼이 없음" }
        check(env.eff(usage.id, date, date).any { it.occupancyId == occ.id }) { "${date} 에 ${occ.id} 블록이 없음" }
    }

    private val input get() = ScheduleEditInput(start, end, roomId, targetDate, scope, effective, periodFrom, periodTo, align, note)

    val st get() = parseTime(start)
    val et get() = parseTime(end)
    val from get() = form.from(input)
    val newRoom get() = roomId != occ.classroomId
    val newTime get() = st != occ.startTime || et != occ.endTime

    /** 대화상자에서 보내는 요청(ScheduleEditForm.request) */
    fun request() = form.request(input)

    /** 바꿀 수 있는지, 한 번 더 물어야 하는지는 OccupyApi에서 판단한다. */
    private fun review() = env.api.reviewScheduleEdit(request())

    val issue: String? get() = review().issue

    private var conflicts: List<ConflictDTO> = emptyList()
    private var conflictsKey: Any? = null

    /** 저장할 때 받은 중복. 화면과 같이 ScheduleEditInput.conflictKey()의 값이 바뀌면 사라진다. */
    fun shownConflicts(): List<ConflictDTO> = if (conflictsKey == input.conflictKey()) conflicts else emptyList()

    /** 변경 확인 버튼이 켜지는지(ScheduleEditReview.canSave) */
    val enabled get() = review().canSave(shownConflicts())

    /** 정규수업의 강의실이나 날짜가 바뀌는지(확인 결과의 needsMoveConfirm). 화면에서는 확인 버튼 이름이 ‘정규수업 이동 확인’이 된다. */
    val movingClass get() = review().needsMoveConfirm

    /** ‘일시 변경된 일정도 새 값으로 통일’ 체크 상자가 보이는지(ScheduleEditForm.alignShown) */
    val alignShown get() = form.alignShown(scope)

    /**
     * 대화상자의 칸을 고친다. [moveTo]는 날짜 칸, [period]는 ‘특정 기간만 일시 수정’의 적용 기간이다.
     * 보이지 않는 칸을 고치려고 하면 예외가 난다.
     */
    fun set(
        start: String? = null, end: String? = null, room: ClassroomId? = null, scope: EditRange? = null, effective: LocalDate? = null,
        align: Boolean? = null, note: String? = null, moveTo: LocalDate? = null, period: Pair<LocalDate, LocalDate>? = null,
    ): EditDriver {
        start?.let { this.start = it }; end?.let { this.end = it }; room?.let { roomId = it }
        scope?.let { check(!single || it == EditRange.ALL) { "단발 일정은 범위 선택이 없음" }; this.scope = it }
        effective?.let { this.effective = it.input() }
        period?.let { check(this.scope == EditRange.PERIOD) { "기간 칸이 보이지 않음" }; periodFrom = it.first.input(); periodTo = it.second.input() }
        moveTo?.let { check(form.canMoveDate(this.scope)) { "날짜 칸이 보이지 않음" }; targetDate = it.input() }
        align?.let { check(!it || alignShown) { "통일 체크 상자가 보이지 않음" }; this.align = it }
        note?.let { this.note = it }
        return this
    }

    /**
     * 변경 확인 버튼 → EditDialog의 saveChanges.
     * 정규수업을 옮길 때 [confirmMove]가 false면 저장하지 않는다. 화면에는 따로 묻는 창이 없고 버튼 이름만 ‘정규수업 이동 확인’으로 바뀐다.
     */
    fun save(confirmMove: Boolean = true): EditOutcome {
        if (!enabled) return EditOutcome.Disabled(issue, "issue=$issue, 지난 중복 ${shownConflicts().size}, 바뀐 값 없음=${!review().changed}")
        if (movingClass && !confirmMove) return EditOutcome.MoveDeclined
        env.state.error = null
        val result = env.state.saveNow("일정 변경 완료") { saveScheduleEdit(request()) }
        return when {
            result == null -> EditOutcome.Error(env.state.error)
            result.isEmpty() -> EditOutcome.Saved
            else -> { conflicts = result; conflictsKey = input.conflictKey(); EditOutcome.Conflicted(result) }
        }
    }

    /** 호출을 사람이 읽게: saveScheduleEdit(OnlyDate 9/8, room=B, …) */
    fun callText(): String {
        val request = request()
        val range = when (scope) {
            EditRange.ONLY -> "OnlyDate ${date.s()}"
            EditRange.FROM -> "From ${from?.s()}"
            EditRange.ALL -> "All"
            EditRange.PERIOD -> "Period ${from?.s()}~${request.effectiveTo?.s()}"
        }
        val moved = request.targetDate?.takeIf { it != date }?.let { " → ${it.s()}" }.orEmpty()
        return "saveScheduleEdit($range$moved, ${start}–${end}, room=${env.roomName(roomId)}, align=${align || single}, moveReason=${request.reason?.let { "‘$it’" }})"
    }
}

/** 블록(시간표) 하나를 연다: 그 날짜에 [usage]의 [roomName]에 있는 블록 */
fun Env.block(usage: RoomUsageId, date: LocalDate, roomName: String? = null, start: String? = null): PeekTarget {
    val o = eff(usage, date, date).filter { (roomName == null || it.classroomId == room(roomName).id) && (start == null || it.startTime == hm(start)) }
    val one = o.singleOrNull() ?: error("${date} 에 ${roomName ?: ""} 블록이 ${o.size}개")
    return PeekTarget(usage, one.occupancyId, date)
}

fun Env.edit(usage: RoomUsageId, date: LocalDate, roomName: String? = null, start: String? = null) = EditDriver(this, block(usage, date, roomName, start))

// =====================================================================
//  삭제·신청 처리 대화상자(ui/edit/EditDialogs.kt의 CancelDialog)
// =====================================================================

/** 기본 선택, 보이는 선택지, 제목, 동작 이름에는 화면의 CancelChoices를, 실행할 동작에는 prepareCancel을 쓴다. */
class CancelDriver(val env: Env, val t: PeekTarget) {
    val usage = env.api.loadCancelTarget(t).getOrThrow()
    private val choices = CancelChoices(usage, t)
    val rule = choices.rule
    val date = choices.date
    val tile = choices.tile
    val repeated = choices.repeated
    val permanent = choices.permanent
    val status = choices.status
    /** 고른 선택지. 처음에는 대화상자의 기본 선택이다. 기간 지정을 고르면 ‘특정 기간만 지정해 …’ 버튼을 누른 것과 같다. */
    internal var option = choices.initial
    var periodFrom = date?.input().orEmpty()
    var periodTo = date?.input().orEmpty()

    val title get() = choices.title

    /** 보이는 선택지의 제목. 기간 지정은 고른 뒤에만 들어 있다. */
    val options: List<String>
        get() = choices.options(periodShown = option == CancelOption.PERIOD).map(choices::label)

    private val prepared = mutableMapOf<List<Any?>, CancelAction>()
    private val selected
        get() = prepared.getOrPut(listOf(option, periodFrom, periodTo)) {
            env.api.prepareCancel(t, option, rule, parseDate(periodFrom), parseDate(periodTo))
        }

    /** 고른 선택지에서 대화상자에 표시된 경고. 삭제한 뒤에도 그때 보였던 값이 반환된다. */
    val lastWarning: Boolean get() = (selected as? CancelAction.Ready)?.removesUsage == true

    val action get() = choices.action(option)

    /** ‘… 확인’ 버튼. 성공하면 true */
    fun confirm(): Boolean {
        check(option in choices.options(periodShown = true)) { "보이지 않는 선택지 $option" }
        env.state.error = null
        val ready = selected as? CancelAction.Ready ?: return false
        return env.state.writeNow("${usage.usageName} · $action 완료", ready.submit) != null
    }

    fun callText(): String = when (option) {
        CancelOption.CANCEL_USAGE -> "cancelUsage(${usage.id.value})"
        CancelOption.DELETE_USAGE -> "deleteUsage(${usage.id.value})"
        else -> {
            val scope = when (option) {
                CancelOption.ONLY -> "OnlyDate ${date!!.s()}"
                CancelOption.FROM -> "From ${date!!.s()}"
                CancelOption.PERIOD -> "Period ${parseDate(periodFrom)?.s()}~${parseDate(periodTo)?.s()}"
                else -> "All"
            }
            "deleteOccupancy(#${rule!!.id.value}, $scope)"
        }
    }
}

internal fun Env.deleteBlock(usage: RoomUsageId, date: LocalDate, option: CancelOption, roomName: String? = null): Pair<CancelDriver, Boolean> {
    val d = CancelDriver(this, block(usage, date, roomName))
    d.option = option
    return d to d.confirm()
}

/** 목록 상세(블록이 아닌 신청 단위)의 취소·삭제 */
internal fun Env.usageAction(usage: RoomUsageId, option: CancelOption? = null): Pair<CancelDriver, Boolean> {
    val d = CancelDriver(this, PeekTarget(usage))
    option?.let { d.option = it }
    return d to d.confirm()
}

/** 선택한 신청 처리 */
class BulkCancelDriver(val env: Env, ids: List<RoomUsageId>) {
    val usages = env.api.selectedUsages(ids)
    val onlyDelete = usages.any { it.onlyDeletable }
    var delete = onlyDelete
    val status = usages.cancelLabel
    val cancelOptionShown get() = !onlyDelete

    fun confirm(): Boolean {
        check(delete || !onlyDelete)
        env.state.error = null
        return env.state.writeNow("신청 ${usages.size}건 처리 완료") {
            if (delete) deleteUsages(usages.map { it.id }) else cancelUsages(usages.map { it.id })
        } != null
    }
}
