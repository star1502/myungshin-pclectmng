package com.example.pclectmng.occupy.ui.booking

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.DTO.semesterOf
import com.example.pclectmng.occupy.api.BookingByEachDate
import com.example.pclectmng.occupy.api.BookingRequest
import com.example.pclectmng.occupy.api.BookingByWeeklyPeriodicalRule
import com.example.pclectmng.occupy.format.hm
import com.example.pclectmng.occupy.format.parseDate
import com.example.pclectmng.occupy.format.parseDates
import com.example.pclectmng.occupy.format.today
import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.model.SemesterId
import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.ui.Sheet
import com.example.pclectmng.occupy.ui.common.input
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus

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

internal enum class BookingDialog { DropChanges, Move, Conflicts }

/** 등록과 신청 수정에 쓰는 입력값. 저장 전 검사와 저장에 동일한 요청을 보낸다. */
internal class BookingFormState(
    val semesters: List<SemesterDTO>,
    day: LocalDate,
    roomId: ClassroomId?,
    val editing: RoomUsageDTO?,
    /**
     * 시간표의 빈 칸이나 빈 강의실 검색에서 열었을 때 그 날짜·시간·조건. 정규 외 사용의 날짜 지정으로 시작한다.
     * 요일이 있으면(요일로 찾기) 그 요일·기간의 매주 반복으로 시작한다.
     */
    slot: Sheet.NewBookingAt? = null,
    /** 미리 고른 유형. 화면에서 여는 새 등록은 유형을 고르지 않은 채 열리고(null), 시험에서만 넘긴다. */
    defaultType: UsageType? = null,
) {
    // 생성자의 day와 이름이 같으면 초기화 식에서 가려지므로 다른 이름을 쓴다.
    private val shown = slot?.date ?: day
    private val initialRoom = slot?.roomId ?: roomId
    private val current = semesters.find { it.id == editing?.semesterId } ?: semesterOf(semesters, shown) ?: semesters.firstOrNull()
    var termId by mutableStateOf(current?.id)
    /** 유형을 골랐는지. 새 등록은 유형을 고르지 않은 채 열리고, 고르기 전에는 등록할 수 없다. */
    var typeChosen by mutableStateOf(editing != null || defaultType != null)
        private set
    // 고르기 전에도 저장 전 확인에 쓸 요청을 만들어야 하므로 안쪽 값은 늘 있다. 화면에는 고르기 전까지 아무 유형도 선택되어 보이지 않는다.
    private var chosenType by mutableStateOf(editing?.usageType ?: defaultType ?: UsageType.NON_REGULAR_CLASS)
    var type: UsageType
        get() = chosenType
        set(value) {
            chosenType = value
            typeChosen = true
        }
    var pending by mutableStateOf(editing?.isPending ?: false)
    var name by mutableStateOf(editing?.usageName.orEmpty())
    var headcount by mutableStateOf(editing?.headcount?.toString() ?: slot?.headcount?.takeIf { it > 0 }?.toString().orEmpty())
    var user by mutableStateOf(editing?.userName.orEmpty())
    var applicant by mutableStateOf(editing?.applicantName.orEmpty())
    var dept by mutableStateOf(editing?.department.orEmpty())
    var contact by mutableStateOf(editing?.userContact.orEmpty())
    var memo by mutableStateOf(editing?.memo.orEmpty())
    /** 신청서를 받은 날짜. 새 신청은 비워 두면 오늘로 저장된다. 지난 신청서를 옮겨 적을 때 그 날짜를 적는다. */
    var applied by mutableStateOf(editing?.appliedOn?.input().orEmpty())
    /** 사용 부서·신청서 작성자·연락처·메모 입력란이 펼쳐져 있는지. 적힌 값이 있으면 펼쳐서 연다. */
    var moreInfo by mutableStateOf(listOf(dept, applicant, contact, memo).any { it.isNotBlank() })
    /**
     * 고급 입력(일정 줄마다 따로 정하는 기간, 강의실별·날짜별 배정 인원, 신청 수정의 이날부터 바꾸기)이 보이는지. 처음에는 접혀 있다.
     * 접혀 있어도 값이 이미 적힌 칸은 보인다.
     */
    var advanced by mutableStateOf(false)
    /** 등록을 한 번 눌렀는지. 누르기 전에는 비어 있는 필수 입력란을 빨갛게 표시하지 않는다. */
    var attempted by mutableStateOf(false)
        private set
    private val originals = editing?.roomOccupancies.orEmpty()
    private val byDate = originals.isNotEmpty() && originals.all { it.startDate == it.endDate }
    private val weeklySlot = slot?.takeIf { it.weekdays.isNotEmpty() }
    private var scheduleTouched = editing != null || slot != null
    var mode by mutableStateOf(
        when {
            weeklySlot != null -> 0
            byDate || slot != null -> 1
            editing == null && defaultType != null && defaultType != UsageType.REGULAR_CLASS && defaultType != UsageType.BLOCK -> 1
            else -> 0
        },
    )
    var from by mutableStateOf((editing?.startDate ?: weeklySlot?.date ?: current?.regularStartDate ?: today()).input())
    var to by mutableStateOf((editing?.endDate ?: weeklySlot?.let { it.until ?: it.date } ?: current?.regularEndDate ?: today()).input())
    var rules by mutableStateOf(originals.map {
        BookingByWeeklyPeriodicalRule(
            it.days, it.startTime.hm(), it.endTime.hm(), listOf(it.classroomId), it.id, it.startDate.input(), it.endDate.input(),
            people = it.headcount?.let { n -> mapOf(it.classroomId to n.toString()) }.orEmpty(),
        )
    }.ifEmpty {
        listOf(
            weeklySlot?.let { BookingByWeeklyPeriodicalRule(it.weekdays, it.start.hm(), it.end.hm(), listOfNotNull(initialRoom)) }
                // 새 일정 줄의 시간은 비워 둔다. 입력란에는 자리 표시 ‘00:00’만 보인다.
                ?: BookingByWeeklyPeriodicalRule(startDate = "", endDate = "", rooms = listOfNotNull(initialRoom)),
        )
    })
    private var common by mutableStateOf(
        originals.firstOrNull()?.takeIf { byDate }?.let { BookingByEachDate(it.startTime.hm(), it.endTime.hm(), it.classroomId) }
            ?: BookingByEachDate(slot?.start?.hm() ?: "10:00", slot?.end?.hm() ?: "12:00", initialRoom),
    )
    var perDate by mutableStateOf(when {
        byDate -> originals.groupBy({ it.startDate }, {
            BookingByEachDate(it.startTime.hm(), it.endTime.hm(), it.classroomId, it.id, it.headcount?.toString().orEmpty())
        })
        // 빈 시간이나 검색 결과에서 명시적으로 고른 날짜만 미리 넣는다.
        slot != null && weeklySlot == null -> (setOf(shown) + slot.extraDates).sorted().associateWith { listOf(common) }
        else -> emptyMap()
    })
    /** 날짜별로 시간·강의실을 다르게 적는지. 꺼져 있으면 고른 날짜 모두에 공통 값([defaults])이 들어간다. */
    var separateDates by mutableStateOf(byDate)
        private set
    /** 날짜 지정의 공통 시간·강의실. 날짜별로 다르게 적지 않는 동안에는 바꾸면 고른 날짜 모두에 적용된다. */
    var defaults: BookingByEachDate
        get() = common
        set(value) {
            common = value
            if (!separateDates) spreadCommon()
        }
    val picked get() = perDate.keys
    private val anchor = editing?.startDate ?: shown
    var month by mutableStateOf(anchor.minus(anchor.day - 1, DateTimeUnit.DAY))
    var required by mutableStateOf(editing?.usingPrograms.orEmpty().map { it.id }.toSet().ifEmpty { slot?.programs.orEmpty() })
    val semester get() = semesters.find { it.id == termId }
    val periodButtonsShown get() = mode == 0 && type == UsageType.REGULAR_CLASS && semester != null

    /** 헤더에서 유형을 바꾼다. 일정을 아직 손대지 않았다면 유형에 맞는 입력 방식(반복/날짜 지정)으로 함께 맞춘다. */
    fun selectType(newType: UsageType) {
        type = newType
        if (!scheduleTouched) {
            mode = if (newType == UsageType.REGULAR_CLASS || newType == UsageType.BLOCK) 0 else 1
        }
    }

    fun selectMode(newMode: Int) {
        scheduleTouched = true
        mode = newMode
    }

    private var customPeriod by mutableStateOf(false)
    /** 기간 선택: 0 정규학기, 1 계절학기, 2 직접 입력. 적힌 기간이 학기 기간과 같으면 그 학기가 선택된 것으로 표시된다. */
    val periodChoice: Int
        get() {
            val s = semester
            if (customPeriod || s == null) return 2
            val periods = if (editing == null) listOf(from to to) else rules.map { (it.sinceDate ?: from) to (it.untilDate ?: to) }
            val presets = listOf(s.regularStartDate to s.regularEndDate, s.seasonalStartDate to s.seasonalEndDate)
            return presets.indexOfFirst { (a, b) -> periods.all { (f, t) -> parseDate(f) == a && parseDate(t) == b } }.takeIf { it >= 0 } ?: 2
        }

    fun choosePeriod(choice: Int) {
        val s = semester ?: return
        customPeriod = choice == 2
        when (choice) {
            0 -> applyPeriod(s.regularStartDate, s.regularEndDate)
            1 -> applyPeriod(s.seasonalStartDate, s.seasonalEndDate)
        }
    }

    var dialog by mutableStateOf<BookingDialog?>(null)
        private set

    fun dismiss() { dialog = null }
    fun showConflicts() { dialog = BookingDialog.Conflicts }
    fun showDroppedChanges() { dialog = BookingDialog.DropChanges }

    /** 단축키와 두 확인 버튼에서 같은 순서로 확인한다. 대화상자가 열려 있으면 중복 제출하지 않는다. */
    fun submit(canSave: Boolean, movingClass: Boolean, hasConflicts: Boolean, register: () -> Unit) {
        if (dialog != null) return
        if (!canSave) {
            attempted = true
            return
        }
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

    /**
     * 학기를 고른다. 새 등록의 기간이 이전 학기의 정규학기·계절학기 그대로였으면 새 학기의 같은 기간으로 바꾼다.
     * 직접 적은 기간과 신청 수정의 기간은 그대로 둔다(학기 밖으로 넘어가면 저장 전 확인에서 막힌다).
     */
    fun selectSemester(id: SemesterId) {
        val old = semester
        val choice = periodChoice
        termId = id
        val new = semester ?: return
        if (editing != null || old == null || old.id == new.id) return
        when (choice) {
            0 -> applyPeriod(new.regularStartDate, new.regularEndDate)
            1 -> applyPeriod(new.seasonalStartDate, new.seasonalEndDate)
        }
    }

    fun applyPeriod(start: LocalDate, end: LocalDate) {
        from = start.input()
        to = end.input()
        if (editing != null) rules = rules.map { it.copy(sinceDate = from, untilDate = to) }
    }

    /** [index]번째 일정과 요일·시간·강의실이 같은 일정을 기간만 비워서 더한다. */
    fun addPeriod(index: Int = rules.lastIndex) {
        scheduleTouched = true
        rules = rules + rules[index].copy(originalId = null, splitFromId = null, sinceDate = "", untilDate = "")
    }

    /** 포커스를 옮길 일정 줄. 줄을 더하면 그 줄의 요일 칸으로 포커스가 옮겨져 키보드로 바로 이어 적을 수 있다. 옮긴 뒤에는 null */
    var focusRule by mutableStateOf<Int?>(null)

    /** [index]번째 일정(기간 포함)을 그대로 복제해 추가한다. 빈 기간 오류가 나지 않고 기간·요일·방만 바로 고칠 수 있다. */
    fun duplicateRule(index: Int) {
        scheduleTouched = true
        val r = rules[index]
        rules = rules + r.copy(originalId = null, splitFromId = null, sinceDate = r.sinceDate ?: from, untilDate = r.untilDate ?: to)
        focusRule = rules.lastIndex
    }

    fun addRule(): Int {
        scheduleTouched = true
        rules = rules + BookingByWeeklyPeriodicalRule(startDate = "", endDate = "", rooms = rules.last().rooms, people = rules.last().people)
        focusRule = rules.lastIndex
        return rules.lastIndex
    }

    /** 신청 수정의 ‘이날부터 바꾸기’에 적은 날짜 */
    var splitDay by mutableStateOf("")

    /** 일정 줄의 기간(줄의 기간이 없으면 양식의 기간). 날짜를 읽지 못하면 null */
    private fun periodOf(r: BookingByWeeklyPeriodicalRule): Pair<LocalDate, LocalDate>? {
        val f = parseDate(r.sinceDate ?: from) ?: return null
        val t = parseDate(r.untilDate ?: to) ?: return null
        return (f to t).takeIf { f <= t }
    }

    /** [day]를 사이에 둔 일정 줄(전날까지도 쓰고 그날부터도 쓰는 줄)의 수. 0이면 나눌 줄이 없다. */
    fun splittable(day: LocalDate): Int = rules.count { r -> periodOf(r)?.let { (f, t) -> f < day && day <= t } == true }

    /**
     * 일정을 [day]부터 바꾸려고 줄을 나눈다. [day]를 사이에 둔 줄은 전날까지로 줄이고(원래 일정을 그대로 잇는다),
     * 요일·시간·강의실·배정 인원이 같은 새 줄을 [day]부터 원래 종료일까지로 맨 뒤에 더한다. 더한 줄의 순번을 돌려준다.
     * 새 줄의 요일·강의실만 고치면 요일·강의실·기간이 함께 바뀌는 변경을 한 번에 저장할 수 있다.
     */
    fun splitFrom(day: LocalDate): List<Int> {
        val before = mutableListOf<BookingByWeeklyPeriodicalRule>()
        val after = mutableListOf<BookingByWeeklyPeriodicalRule>()
        rules.forEach { r ->
            val p = periodOf(r)
            if (p != null && p.first < day && day <= p.second) {
                before += r.copy(sinceDate = p.first.input(), untilDate = day.minus(1, DateTimeUnit.DAY).input())
                after += r.copy(originalId = null, splitFromId = r.originalId ?: r.splitFromId, sinceDate = day.input(), untilDate = p.second.input())
            } else before += r
        }
        if (after.isEmpty()) return emptyList()
        scheduleTouched = true
        rules = before + after
        focusRule = before.size
        return (before.size until rules.size).toList()
    }

    fun removeRule(index: Int) {
        check(rules.size > 1)
        scheduleTouched = true
        rules = rules.filterIndexed { i, _ -> i != index }
    }

    fun updateRule(index: Int, value: BookingByWeeklyPeriodicalRule) {
        scheduleTouched = true
        rules = rules.toMutableList().also { it[index] = value }
    }

    /** 끄면 날짜마다 적은 값은 버려지고 모든 날짜가 공통 값을 따른다. */
    fun splitByDate(on: Boolean) {
        separateDates = on
        if (!on) spreadCommon()
    }

    /** 고른 날짜마다 공통 값 한 줄만 남긴다. 수정하는 신청이면 날짜의 첫 줄이 잇던 원래 일정을 이어 준다. */
    private fun spreadCommon() {
        perDate = perDate.mapValues { (_, lines) -> listOf(common.copy(originalId = lines.firstOrNull()?.originalId)) }
    }

    fun pick(day: LocalDate) {
        scheduleTouched = true
        perDate = if (day in picked) perDate - day else perDate + (day to listOf(defaults))
    }

    /** 이미 고른 날짜를 달력에서 다시 눌렀을 때 그 날짜. 날짜를 빼는 방법을 안내하고, 다른 날짜를 누르거나 날짜를 빼면 사라진다. */
    var dateHint by mutableStateOf<LocalDate?>(null)
        private set

    /** 달력에서 날짜를 누른다. 처음 누르면 그 날짜를 추가하고, 이미 고른 날짜를 다시 누르면 빼는 방법을 안내한다(같은 날에 시간을 더하려면 ‘교시 추가’). */
    fun selectDate(day: LocalDate) {
        if (day in picked) dateHint = day
        else {
            dateHint = null
            pick(day)
        }
    }

    /** 날짜 지정의 날짜 입력란에 적은 글자 */
    private var typed by mutableStateOf("")
    var dateText: String
        get() = typed
        set(value) {
            typed = value
            unreadable = false
        }
    var unreadable by mutableStateOf(false)
        private set

    private fun typedDates(): List<LocalDate>? {
        val near = semester?.let {
            val days = it.vacationEndDate.toEpochDays() - it.regularStartDate.toEpochDays()
            it.regularStartDate.plus(days / 2, DateTimeUnit.DAY)
        } ?: month.plus(1, DateTimeUnit.MONTH)
        return parseDates(dateText, near)
    }

    /**
     * 날짜 입력란의 글자를 읽어 날짜를 더한다. 이미 고른 날짜는 그대로 둔다(달력과 달리 일정 줄을 더하지 않는다).
     * 연도를 적지 않은 날짜는 학기 기준으로 읽는다. 더한 날짜가 보이지 않으면 달력을 그 달로 옮긴다.
     * 읽지 못하면 아무것도 더하지 않고 false
     */
    fun addTypedDates(): Boolean {
        val days = typedDates() ?: run { unreadable = true; return false }
        days.filter { it !in picked }.forEach(::pick)
        val shown = month..month.plus(2, DateTimeUnit.MONTH).minus(1, DateTimeUnit.DAY)
        if (days.any { it !in shown }) month = days.first().let { it.minus(it.day - 1, DateTimeUnit.DAY) }
        dateText = ""
        return true
    }

    fun addLine(day: LocalDate) {
        scheduleTouched = true
        separateDates = true
        val current = perDate.getValue(day)
        val seed = if (defaults.room != null) defaults else defaults.copy(room = current.lastOrNull()?.room)
        perDate = perDate + (day to (current + seed))
    }

    fun removeLine(day: LocalDate, index: Int) {
        scheduleTouched = true
        dateHint = null
        val items = perDate.getValue(day)
        perDate = if (items.size == 1) perDate - day else perDate + (day to items.filterIndexed { i, _ -> i != index })
    }

    fun updateLine(day: LocalDate, index: Int, value: BookingByEachDate) {
        scheduleTouched = true
        separateDates = true
        val items = perDate.getValue(day)
        perDate = perDate + (day to items.toMutableList().also { it[index] = value })
    }

    /** 날짜 칸에 적은 글자를 읽을 수 없는지. 입력 중에도 오른쪽 미리보기에서 바로 알린다. */
    val pendingDateInvalid: Boolean
        get() = mode == 1 && dateText.isNotBlank() && typedDates() == null

    /** 날짜 칸에 적은 값은 Enter를 누르기 전에도 저장 전 확인에 포함한다. 기존 날짜의 개별 설정은 보존한다. */
    private fun datesForReview(): Map<LocalDate, List<BookingByEachDate>> {
        if (mode != 1 || dateText.isBlank()) return perDate
        val extra = typedDates()?.filterNot { it in picked } ?: return perDate
        return perDate + extra.associateWith { listOf(defaults) }
    }

    fun request() = BookingRequest(
        editingId = editing?.id, editingSeen = editing, type = type, pending = pending, semesterId = termId, name = name, headcount = headcount, user = user,
        applicant = applicant, department = dept, contact = contact, memo = memo, appliedOn = applied,
        weekly = mode == 0, from = from, to = to, rules = rules, dates = datesForReview(), requiredPrograms = required,
    )
}
