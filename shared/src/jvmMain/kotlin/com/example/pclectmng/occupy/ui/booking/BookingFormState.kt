package com.example.pclectmng.occupy.ui.booking

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.DTO.semesterOf
import com.example.pclectmng.occupy.api.BookingDate
import com.example.pclectmng.occupy.api.BookingRequest
import com.example.pclectmng.occupy.api.BookingRule
import com.example.pclectmng.occupy.format.hm
import com.example.pclectmng.occupy.format.today
import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.ui.common.input
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

/** 이름과 사용자는 비어 있는지만 검사한다. 실제 저장에는 입력한 원문을 그대로 보낸다. */
internal data class BookingReviewKey(
    val schedule: BookingRequest,
    val missingName: Boolean,
    val missingUser: Boolean,
)

internal fun BookingRequest.reviewKey() = BookingReviewKey(
    schedule = copy(name = "", user = "", applicant = "", department = "", contact = "", memo = ""),
    missingName = name.isBlank(),
    missingUser = user.isBlank(),
)

internal enum class BookingDialog { Programs, Move, Conflicts }

/** 등록과 신청 수정에 쓰는 입력값. 저장 전 검사와 저장에 동일한 요청을 보낸다. */
internal class BookingFormState(
    val semesters: List<SemesterDTO>,
    day: LocalDate,
    roomId: ClassroomId?,
    val editing: RoomUsageDTO?,
) {
    private val current = semesters.find { it.id == editing?.semesterId } ?: semesterOf(semesters, day) ?: semesters.firstOrNull()
    var termId by mutableStateOf(current?.id)
    var type by mutableStateOf(editing?.usageType ?: UsageType.REGULAR_CLASS)
    var pending by mutableStateOf(editing?.isPending ?: false)
    var name by mutableStateOf(editing?.usageName.orEmpty())
    var headcount by mutableStateOf(editing?.headcount?.toString().orEmpty())
    var user by mutableStateOf(editing?.userName.orEmpty())
    var applicant by mutableStateOf(editing?.applicantName.orEmpty())
    var dept by mutableStateOf(editing?.department.orEmpty())
    var contact by mutableStateOf(editing?.userContact.orEmpty())
    var memo by mutableStateOf(editing?.memo.orEmpty())
    private val originals = editing?.roomOccupancies.orEmpty()
    private val byDate = originals.isNotEmpty() && originals.all { it.startDate == it.endDate }
    var mode by mutableStateOf(if (byDate) 1 else 0)
    var from by mutableStateOf((editing?.startDate ?: current?.regularStartDate ?: today()).input())
    var to by mutableStateOf((editing?.endDate ?: current?.regularEndDate ?: today()).input())
    var rules by mutableStateOf(originals.map {
        BookingRule(
            it.days, it.startTime.hm(), it.endTime.hm(), listOf(it.classroomId), it.id, it.startDate.input(), it.endDate.input(),
            people = it.headcount?.let { n -> mapOf(it.classroomId to n.toString()) }.orEmpty(),
        )
    }.ifEmpty { listOf(BookingRule(rooms = listOfNotNull(roomId))) })
    var defaults by mutableStateOf(BookingDate("10:00", "12:00", roomId))
    var perDate by mutableStateOf(if (!byDate) emptyMap() else originals.groupBy({ it.startDate }, {
        BookingDate(it.startTime.hm(), it.endTime.hm(), it.classroomId, it.id, it.headcount?.toString().orEmpty())
    }))
    val picked get() = perDate.keys
    private val anchor = editing?.startDate ?: day
    var month by mutableStateOf(anchor.minus(anchor.day - 1, DateTimeUnit.DAY))
    var required by mutableStateOf(editing?.usingPrograms.orEmpty().map { it.id }.toSet())
    val semester get() = semesters.find { it.id == termId }
    val periodButtonsShown get() = mode == 0 && type == UsageType.REGULAR_CLASS && semester != null

    var dialog by mutableStateOf<BookingDialog?>(null)
        private set

    fun dismiss() { dialog = null }
    fun choosePrograms() { dialog = BookingDialog.Programs }
    fun showConflicts() { dialog = BookingDialog.Conflicts }

    /** 단축키와 두 확인 버튼에서 같은 순서로 확인한다. 대화상자가 열려 있으면 중복 제출하지 않는다. */
    fun submit(canSave: Boolean, movingClass: Boolean, hasConflicts: Boolean, register: () -> Unit) {
        if (!canSave || dialog != null) return
        when {
            movingClass -> dialog = BookingDialog.Move
            hasConflicts -> showConflicts()
            else -> register()
        }
    }

    fun confirmMove(canSave: Boolean, hasConflicts: Boolean, register: () -> Unit) {
        if (dialog != BookingDialog.Move) return
        dismiss()
        submit(canSave, movingClass = false, hasConflicts, register)
    }

    fun typeHeadcount(raw: String) {
        headcount = raw.filter(Char::isDigit)
    }

    fun applyPeriod(start: LocalDate, end: LocalDate) {
        from = start.input()
        to = end.input()
        if (editing != null) rules = rules.map { it.copy(from = from, to = to) }
    }

    fun addPeriod() {
        rules = rules + rules.last().copy(originalId = null, from = "", to = "")
    }

    fun addRule(): Int {
        rules = rules + BookingRule(rooms = rules.last().rooms, people = rules.last().people)
        return rules.lastIndex
    }

    fun removeRule(index: Int) {
        check(rules.size > 1)
        rules = rules.filterIndexed { i, _ -> i != index }
    }

    fun updateRule(index: Int, value: BookingRule) {
        rules = rules.toMutableList().also { it[index] = value }
    }

    fun pick(day: LocalDate) {
        perDate = if (day in picked) perDate - day else perDate + (day to listOf(defaults))
    }

    fun addLine(day: LocalDate) {
        perDate = perDate + (day to (perDate.getValue(day) + defaults))
    }

    fun removeLine(day: LocalDate, index: Int) {
        val items = perDate.getValue(day)
        perDate = if (items.size == 1) perDate - day else perDate + (day to items.filterIndexed { i, _ -> i != index })
    }

    fun updateLine(day: LocalDate, index: Int, value: BookingDate) {
        val items = perDate.getValue(day)
        perDate = perDate + (day to items.toMutableList().also { it[index] = value })
    }

    fun request() = BookingRequest(
        editingId = editing?.id, editingSeen = editing, type = type, pending = pending, semesterId = termId, name = name, headcount = headcount, user = user,
        applicant = applicant, department = dept, contact = contact, memo = memo,
        weekly = mode == 0, from = from, to = to, rules = rules, dates = perDate, requiredPrograms = required,
    )
}
