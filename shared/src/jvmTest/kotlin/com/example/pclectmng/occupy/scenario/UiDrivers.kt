package com.example.pclectmng.occupy.scenario

import com.example.pclectmng.occupy.ui.common.input

import com.example.pclectmng.occupy.DTO.cancelLabel

import com.example.pclectmng.occupy.api.ApiException

import com.example.pclectmng.occupy.api.EditRange

import com.example.pclectmng.occupy.api.ScheduleEditRequest

import com.example.pclectmng.occupy.api.BookingReview

import com.example.pclectmng.occupy.api.BookingDate

import com.example.pclectmng.occupy.api.BookingRule

import com.example.pclectmng.occupy.api.BookingRequest

import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.ConflictDTO
import com.example.pclectmng.occupy.DTO.RoomOccupancyDTO
import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.model.EditScope
import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.model.ExceptionType
import com.example.pclectmng.occupy.model.ProgramId
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.model.SemesterId
import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.domain.DateDraft
import com.example.pclectmng.occupy.domain.RuleDraft
import com.example.pclectmng.occupy.domain.check
import com.example.pclectmng.occupy.format.hm
import com.example.pclectmng.occupy.format.parseDate
import com.example.pclectmng.occupy.format.parseTime
import com.example.pclectmng.occupy.format.today
import com.example.pclectmng.occupy.api.SaveResult
import com.example.pclectmng.occupy.ui.PeekTarget
import com.example.pclectmng.occupy.DTO.semesterOf
import com.example.pclectmng.occupy.ui.onForeignKey
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate

/*
 * 화면 조작을 화면과 같은 코드 경로로 옮긴 운전자들.
 * 컴포저블 안의 상태·조건식은 아래에 그대로 옮겨 적었고, 파일:줄 을 함께 적는다.
 * 저장은 화면과 같이 AppState.save / AppState.write 를 거쳐 OccupyService 를 부른다.
 */

// =====================================================================
//  사용 등록·신청 수정 (ui/booking/BookingSheet.kt)
// =====================================================================

sealed interface FormOutcome {
    /** 입력 오류로 등록 버튼이 꺼져 있다 (BookingSheet.kt:182, 394) */
    data class Blocked(val problems: List<String>) : FormOutcome
    /** 정규수업 강의실 변경 확인 창에서 ‘돌아가기’ (BookingSheet.kt:398-405) */
    data object MoveDeclined : FormOutcome
    /** 처리하지 않은 중복 경고 창이 떴고 사유가 비어 저장하지 않았다 (BookingSheet.kt:418-428, 461) */
    data class WarnShown(val conflicts: List<ConflictDTO>) : FormOutcome
    /** 저장됨. AppState.save 가 빈 목록을 돌려줌 */
    data class Saved(val usageId: RoomUsageId, val reasonUsed: String?) : FormOutcome
    /** 저장 시 새 중복이 생겨 되돌려짐 (AppState.save 가 중복 목록을 돌려줌) */
    data class SaveConflicted(val conflicts: List<ConflictDTO>) : FormOutcome
    /** 저장 중 오류 (AppState.save 가 null, 오류 창 문구) */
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
    // BookingSheet.kt:110-145
    val semesters = env.db.semesters()
    val programs = env.db.programs()
    private val current = semesters.find { it.id == editing?.semesterId } ?: semesterOf(semesters, state.day) ?: semesters.firstOrNull()
    var termId: SemesterId? = current?.id
    var type: UsageType = editing?.usageType ?: UsageType.REGULAR_CLASS
    var pending: Boolean = editing?.isPending ?: false
    var name: String = editing?.usageName.orEmpty()
    var headcount: String = editing?.headcount?.toString().orEmpty()
    var user: String = editing?.userName.orEmpty()
    var applicant: String = editing?.applicantName.orEmpty()
    var dept: String = editing?.department.orEmpty()
    var contact: String = editing?.userContact.orEmpty()
    var memo: String = editing?.memo.orEmpty()
    val originals = editing?.roomOccupancies.orEmpty()
    val byDate = originals.isNotEmpty() && originals.all { it.startDate == it.endDate }
    var mode: Int = if (byDate) 1 else 0
    var from: String = (editing?.startDate ?: current?.regularStartDate ?: today()).input()
    var to: String = (editing?.endDate ?: current?.regularEndDate ?: today()).input()
    var rules: List<RuleDraft> = originals.map {
        RuleDraft(it.days, it.startTime.hm(), it.endTime.hm(), listOf(it.classroomId), it, it.startDate.input(), it.endDate.input())
    }.ifEmpty { listOf(RuleDraft(rooms = listOfNotNull(state.roomId))) }
    var defaults: DateDraft = DateDraft("10:00", "12:00", state.roomId)
    var perDate: Map<LocalDate, List<DateDraft>> =
        if (!byDate) emptyMap() else originals.groupBy({ it.startDate }, { DateDraft(it.startTime.hm(), it.endTime.hm(), it.classroomId, it.id) })
    var required: Set<ProgramId> = editing?.usingPrograms.orEmpty().map { it.id }.toSet()
    var reason: String = ""

    /** MainWindow 의 rooms = db.classrooms() (App.kt:126) */
    val rooms: List<ClassroomDTO> get() = env.db.classrooms()
    val semester get() = semesters.find { it.id == termId }

    // ---- 입력 조작 ----
    /** 사용 인원 입력란은 숫자만 남긴다 (BookingSheet.kt:255) */
    fun typeHeadcount(raw: String) { headcount = raw.filter(Char::isDigit) }

    /** 정규학기·계절학기 적용 버튼은 정규수업·매주 반복일 때만 보인다 (BookingSheet.kt:273-283) */
    val periodButtonsShown get() = mode == 0 && type == UsageType.REGULAR_CLASS && semester != null

    fun applyPeriod(a: LocalDate, b: LocalDate) {
        check(periodButtonsShown) { "기간 적용 버튼이 보이지 않는 상태" }
        from = a.input(); to = b.input()
        if (editing != null) rules = rules.map { it.copy(from = from, to = to) }
    }

    fun applyRegular() = semester!!.let { applyPeriod(it.regularStartDate, it.regularEndDate) }
    fun applySeasonal() = semester!!.let { applyPeriod(it.seasonalStartDate, it.seasonalEndDate) }

    /** 일정 추가 (BookingSheet.kt:297) */
    fun addRule(): Int { rules = rules + RuleDraft(rooms = rules.last().rooms); return rules.lastIndex }

    /** 이 일정 빼기 — 두 줄 이상일 때만 (BookingSheet.kt:295) */
    fun removeRule(i: Int) { check(rules.size > 1) { "한 줄뿐이면 빼기 버튼이 없음" }; rules = rules.filterIndexed { j, _ -> j != i } }

    fun setRule(i: Int, f: (RuleDraft) -> RuleDraft) { rules = rules.toMutableList().also { it[i] = f(it[i]) } }

    /** 강의실 칩 빼기·더하기 (BookingSheet.kt:509, 514) */
    fun removeRoom(i: Int, room: ClassroomId) = setRule(i) { it.copy(rooms = it.rooms - room) }
    fun addRoom(i: Int, room: ClassroomId) = setRule(i) { check(room !in it.rooms); it.copy(rooms = it.rooms + room) }

    /** 달력에서 날짜 누르기 (BookingSheet.kt:299-301) */
    fun pick(d: LocalDate) { perDate = if (d in perDate.keys) perDate - d else perDate + (d to listOf(defaults)) }

    /** ‘날짜 일정 추가’ (BookingSheet.kt:318) */
    fun addLine(d: LocalDate) { perDate = perDate + (d to (perDate.getValue(d) + defaults)) }

    /** 줄 ‘빼기’ (BookingSheet.kt:325) */
    fun removeLine(d: LocalDate, i: Int) {
        val items = perDate.getValue(d)
        perDate = if (items.size == 1) perDate - d else perDate + (d to items.filterIndexed { n, _ -> n != i })
    }

    fun setLine(d: LocalDate, i: Int, f: (DateDraft) -> DateDraft) {
        val items = perDate.getValue(d)
        perDate = perDate + (d to items.toMutableList().also { it[i] = f(it[i]) })
    }

    /** 날짜를 고르고 그 줄의 값을 바로 적는다 */
    fun dated(d: LocalDate, start: String, end: String, room: ClassroomId?) {
        if (d !in perDate.keys) { pick(d); setLine(d, 0) { DateDraft(start, end, room) } }
        else { addLine(d); setLine(d, perDate.getValue(d).lastIndex) { DateDraft(start, end, room) } }
    }

    // ---- 계산: 화면과 같이 적힌 글자를 그대로 보내고, 확인과 저장은 OccupyApi 가 한다 (BookingSheet.kt) ----
    fun request() = BookingRequest(
        editingId = editing?.id, type = type, pending = pending, semesterId = termId, name = name, headcount = headcount, user = user,
        applicant = applicant, department = dept, contact = contact, memo = memo,
        weekly = mode == 0, from = from, to = to,
        rules = rules.map { BookingRule(it.days, it.start, it.end, it.rooms, it.original?.id, it.from, it.to) },
        dates = perDate.mapValues { (_, lines) -> lines.map { BookingDate(it.start, it.end, it.room, it.id.takeIf { id -> id.value != 0L }) } },
        requiredPrograms = required,
    )

    private var reviewKey: Any? = null
    private var reviewValue: BookingReview? = null
    private var detected: List<ConflictDTO>? = null
    private var detectedKey: Any? = null

    /** remember(확인에 쓰이는 값, appState.revision) 과 같이 열쇠가 바뀔 때만 다시 묻는다 */
    fun review(): BookingReview {
        val r = request()
        val key = listOf(r.copy(applicant = "", department = "", contact = "", memo = ""), state.revision)
        if (key != reviewKey) { reviewKey = key; reviewValue = env.api.reviewBooking(r) }
        return reviewValue!!
    }

    fun preview(): Result<List<ConflictDTO>> = review().let { if (it.conflictCheckFailed) Result.failure(IllegalStateException(it.problems.lastOrNull())) else Result.success(it.conflicts) }

    fun problems(): List<String> = review().problems
    val canSave get() = problems().isEmpty()

    /** detected ?: review.conflicts. detected 는 확인 결과의 중복·일정이 바뀌면 사라진다. */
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
     * [confirmMove] 는 정규수업 강의실 변경 확인 창에서 ‘변경 확인’을 누르는지, [warnReason] 은 중복 경고 창에 적는 사유.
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
        val result = state.save("‘${name.trim()}’ ${r.total}회 저장 완료", onError = onForeignKey("다른 인스턴스에서 이 학기/강의실/프로그램을 삭제하여 사용 등록할 수 없습니다.")) {
            saveBooking(request(), approval).also { created = (it as? SaveResult.Saved<RoomUsageId>)?.value }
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
            rules = listOf(RuleDraft(days, start, end, rooms))
        }

        /** 새 사용 등록: 날짜 지정 (날짜마다 한 줄씩) */
        fun dated(env: Env, type: UsageType, name: String, people: Int, user: String, lines: List<Triple<LocalDate, Pair<String, String>, ClassroomId>>) =
            FormDriver(env).apply {
                this.type = type; this.name = name; headcount = "$people"; this.user = user
                mode = 1
                lines.forEach { (d, t, room) -> dated(d, t.first, t.second, room) }
            }
    }
}

/** 신청 수정 양식 열기 (목록 → 신청 수정 / 블록 ⋯ → 신청 전체 수정: UsageInfoDialog.kt → BookingSheet(editing)) */
fun Env.editForm(id: RoomUsageId) = FormDriver(this, usage(id))

/** 저장 결과에서 신청 id. 저장되지 않았으면 예외 */
fun FormOutcome.id(): RoomUsageId = (this as? FormOutcome.Saved)?.usageId ?: error("저장되지 않음: ${kind()}")

// =====================================================================
//  일정 수정 대화상자 (ui/edit/EditDialogs.kt:57-156)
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

class EditDriver(val env: Env, val t: PeekTarget) {
    val date: LocalDate = t.date!!
    val usage = env.db.findUsage(t.usageId)!!
    val occ: RoomOccupancyDTO = usage.roomOccupancies.first { it.id == t.occupancyId }
    val current = occ.deltas.firstOrNull { date in it.startDate..it.endDate }
    val dates = occ.occurrenceDates().toList()
    val single = dates.size == 1
    var start = (current?.newStartTime ?: occ.startTime).hm()
    var end = (current?.newEndTime ?: occ.endTime).hm()
    var roomId: ClassroomId = current?.newClassroomId ?: occ.classroomId
    /** 0 하루만 · 1 지정한 날부터 · 2 반복 일정 전체 */
    var scope = if (single) 2 else 0
    var effective = date.input()
    var align = false
    var note = current?.reason.orEmpty()

    init {
        // 시간표에 블록이 있는 날짜여야 연다 (Peek.kt:185 canEditSchedule, 취소된 날은 블록이 없다)
        check(!usage.isCanceled) { "취소된 신청은 수정 버튼이 없음" }
        check(env.eff(usage.id, date, date).any { it.occupancyId == occ.id }) { "${date} 에 ${occ.id} 블록이 없음" }
    }

    val st get() = parseTime(start)
    val et get() = parseTime(end)
    val from get() = parseDate(effective)
    val newRoom get() = roomId != occ.classroomId
    val newTime get() = st != occ.startTime || et != occ.endTime

    /** 대화상자가 보내는 요청 (EditDialogs.kt) */
    fun request() = ScheduleEditRequest(
        occ.id, date, EditRange.entries[scope], st, et, roomId, effectiveFrom = from.takeIf { scope == 1 },
        alignModified = align, reason = note.takeIf { scope == 0 },
    )

    /** 바꿀 수 있는지, 한 번 더 물어야 하는지는 OccupyApi 가 판단한다 */
    private fun review() = env.api.reviewScheduleEdit(request())

    val issue: String? get() = review().issue

    private var conflicts: List<ConflictDTO> = emptyList()
    private var conflictsKey: Any? = null
    private fun key() = listOf(scope, st, et, roomId, effective, align)

    /** remember(scope, st, et, roomId, effective, align) — 값이 바뀌면 지난 중복 표시가 사라진다 (EditDialogs.kt:84) */
    fun shownConflicts(): List<ConflictDTO> = if (conflictsKey == key()) conflicts else emptyList()

    /** EditDialogs.kt:116-117 */
    val enabled get() = issue == null && shownConflicts().isEmpty() && review().changed

    /** EditDialogs.kt:87 */
    val movingClass get() = review().needsMoveConfirm

    /** ‘일시 변경된 일정도 새 값으로 통일’ 체크 상자가 보이는지 (EditDialogs.kt:137) */
    val alignShown get() = !single && scope == 2 && occ.deltas.any { it.type == ExceptionType.MODIFY }

    fun set(start: String? = null, end: String? = null, room: ClassroomId? = null, scope: Int? = null, effective: LocalDate? = null, align: Boolean? = null, note: String? = null): EditDriver {
        start?.let { this.start = it }; end?.let { this.end = it }; room?.let { roomId = it }
        scope?.let { check(!single || it == 2) { "단발 일정은 범위 선택이 없음" }; this.scope = it }
        effective?.let { this.effective = it.input() }
        align?.let { check(!it || alignShown) { "통일 체크 상자가 보이지 않음" }; this.align = it }
        note?.let { this.note = it }
        return this
    }

    /** 변경 확인 (EditDialogs.kt:110-118) → 정규수업이면 이동 확인 창 (151-155) → saveChanges (88-106) */
    fun save(confirmMove: Boolean = true): EditOutcome {
        if (!enabled) return EditOutcome.Disabled(issue, "issue=$issue, 지난 중복 ${shownConflicts().size}, 바뀐 값 없음=${!review().changed}")
        if (movingClass && !confirmMove) return EditOutcome.MoveDeclined
        env.state.error = null
        val result = env.state.save("일정 변경 완료") { saveScheduleEdit(request()) }
        return when {
            result == null -> EditOutcome.Error(env.state.error)
            result.isEmpty() -> EditOutcome.Saved
            else -> { conflicts = result; conflictsKey = key(); EditOutcome.Conflicted(result) }
        }
    }

    /** 호출을 사람이 읽게: saveScheduleEdit(Only 9/8, room=B, …) */
    fun callText(): String {
        val range = when (scope) { 0 -> "Only ${date.s()}"; 1 -> "From ${from?.s()}"; else -> "All" }
        return "saveScheduleEdit($range, ${start}–${end}, room=${env.roomName(roomId)}, align=${align || single}, moveReason=${note.takeIf { scope == 0 }?.let { "‘$it’" }})"
    }
}

/** 블록(시간표) 하나를 연다: 그 날짜에 [usage] 의 [roomName] 에 있는 블록 */
fun Env.block(usage: RoomUsageId, date: LocalDate, roomName: String? = null, start: String? = null): PeekTarget {
    val o = eff(usage, date, date).filter { (roomName == null || it.classroomId == room(roomName).id) && (start == null || it.startTime == hm(start)) }
    val one = o.singleOrNull() ?: error("${date} 에 ${roomName ?: ""} 블록이 ${o.size}개")
    return PeekTarget(usage, one.occupancyId, date)
}

fun Env.edit(usage: RoomUsageId, date: LocalDate, roomName: String? = null, start: String? = null) = EditDriver(this, block(usage, date, roomName, start))

// =====================================================================
//  삭제·신청 처리 대화상자 (ui/edit/EditDialogs.kt:158-227)
// =====================================================================

class CancelDriver(val env: Env, val t: PeekTarget) {
    val usage = env.db.findUsage(t.usageId)!!
    val rule = usage.roomOccupancies.firstOrNull { it.id == t.occupancyId }
    val date = t.date
    val tile = rule != null && date != null
    val repeated = rule != null && rule.occurrenceDates().take(2).count() > 1
    val permanent = usage.onlyDeletable
    val status = usage.cancelLabel
    var option = if (tile && !repeated) 2 else if (!tile && permanent) 1 else 0

    /** 보이는 선택지 (EditDialogs.kt:184-199) */
    val options: List<String>
        get() = if (tile) listOfNotNull(
            "이 날만 삭제".takeIf { repeated }, "이 날부터 이후 일정 모두 삭제".takeIf { repeated },
            if (repeated) "이 반복 일정 전체 삭제" else "이 일정 삭제",
        ) else listOfNotNull(status.takeIf { !permanent }, "신청 전체 영구 삭제")

    /** ‘마지막 일정이므로 … 영구 삭제됩니다.’ 경고 (EditDialogs.kt:191-192) */
    private val warnings = mutableMapOf<Int, Boolean>()

    /** 고른 선택지에서 대화상자가 보여 준 경고. 삭제한 뒤에도 그때 보였던 값을 답한다. */
    val lastWarning: Boolean get() = warnings.getOrPut(option) {
        tile && try {
            env.api.reviewDeleteOccupancy(rule!!.id, when (option) {
                0 -> EditScope.Only(date!!)
                1 -> EditScope.From(date!!)
                else -> EditScope.All
            }).removesUsage
        } catch (e: ApiException) { false }
    }

    val action get() = if (tile || option == 1) "삭제" else status

    /** ‘… 확인’ (EditDialogs.kt:172-182). 성공하면 true */
    fun confirm(): Boolean {
        if (tile) check(option in (if (repeated) 0..2 else 2..2)) { "보이지 않는 선택지 $option" }
        else check(option == 1 || !permanent) { "영구 삭제만 가능" }
        lastWarning // 확인을 누르기 전에 보인 경고를 남겨 둔다
        env.state.error = null
        return env.state.write("${usage.usageName} · $action 완료") {
            if (tile) {
                deleteOccupancy(rule!!.id, when (option) {
                    0 -> EditScope.Only(date!!)
                    1 -> EditScope.From(date!!)
                    else -> EditScope.All
                })
            } else if (option == 1) deleteUsages(listOf(usage.id)) else cancelUsages(listOf(usage.id))
        } != null
    }

    fun callText(): String = if (tile) "deleteOccupancy(#${rule!!.id.value}, ${when (option) { 0 -> "Only ${date!!.s()}"; 1 -> "From ${date!!.s()}"; else -> "All" }})"
    else if (option == 1) "deleteUsage(${usage.id.value})" else "cancelUsage(${usage.id.value})"
}

fun Env.deleteBlock(usage: RoomUsageId, date: LocalDate, option: Int, roomName: String? = null): Pair<CancelDriver, Boolean> {
    val d = CancelDriver(this, block(usage, date, roomName))
    d.option = option
    return d to d.confirm()
}

/** 목록 상세(블록이 아닌 신청 단위)의 취소·삭제 */
fun Env.usageAction(usage: RoomUsageId, option: Int? = null): Pair<CancelDriver, Boolean> {
    val d = CancelDriver(this, PeekTarget(usage))
    option?.let { d.option = it }
    return d to d.confirm()
}

/** 선택한 신청 처리 (EditDialogs.kt:203-227) */
class BulkCancelDriver(val env: Env, ids: List<RoomUsageId>) {
    val usages = ids.mapNotNull { env.db.findUsage(it) }
    val onlyDelete = usages.any { it.onlyDeletable }
    var delete = onlyDelete
    val status = usages.cancelLabel
    val cancelOptionShown get() = !onlyDelete

    fun confirm(): Boolean {
        check(delete || !onlyDelete)
        env.state.error = null
        return env.state.write("신청 ${usages.size}건 처리 완료") {
            if (delete) deleteUsages(usages.map { it.id }) else cancelUsages(usages.map { it.id })
        } != null
    }
}
