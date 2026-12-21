package com.example.pclectmng.occupy.ui.find

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.EffectiveOccupancyDTO
import com.example.pclectmng.occupy.DTO.RoomFitDTO
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.api.OccupyApi
import com.example.pclectmng.occupy.format.parseDate
import com.example.pclectmng.occupy.model.ProgramId
import com.example.pclectmng.occupy.ui.View
import com.example.pclectmng.occupy.ui.common.input
import com.example.pclectmng.occupy.ui.common.semesterParts
import com.example.pclectmng.occupy.ui.week.TermPart
import com.example.pclectmng.occupy.ui.week.termDates
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number
import kotlinx.datetime.plus

// ---------------------------------------------------------------------------
//  빈 강의실 찾기: 날짜로 찾기·요일로 찾기에서 함께 쓰는 조건과 판정
// ---------------------------------------------------------------------------

/** 날짜로 찾기에서 고를 수 있는 날짜 수. 날짜마다 한 줄씩 그려서 이보다 많으면 강의실 한 곳이 너무 길어진다. */
const val MaxFindDates = 7

/**
 * 빈 강의실 찾기의 조건. 한 화면([View.FindVacant]) 안에서 날짜로 찾을지 요일로 찾을지([byWeekday])만 바꾼다.
 * 시간·인원·프로그램·캠퍼스 조건은 두 방식에서 함께 쓰고, 고른 날짜([dates])와 요일·기간([weekdays], [part])은 따로 둔다.
 * 다른 화면에 다녀와도 그대로 남는다.
 */
class FindState {
    /** 요일로 찾는지. false면 날짜로 찾는다. */
    var byWeekday by mutableStateOf(false)

    /** 처음 열 때 보고 있던 날로 날짜·요일·기간을 채웠는지 */
    var started = false
        private set

    /** 날짜로 찾기에서 고른 날짜(날짜순) */
    var dates by mutableStateOf(listOf<LocalDate>())
        private set

    var weekdays by mutableStateOf(setOf<DayOfWeek>())
        private set

    /** 요일로 찾기의 기간: 학기의 한 부분. null이면 직접 적은 기간([customFrom]~[customTo])이다. */
    var part by mutableStateOf<TermPart?>(TermPart.Regular)
    var customFrom by mutableStateOf("")
    var customTo by mutableStateOf("")

    var from by mutableStateOf("")
    var to by mutableStateOf("")
    var people by mutableStateOf("")
    var programId by mutableStateOf<ProgramId?>(null)

    /** 0: 전체, 1: 1캠퍼스, 2: 2캠퍼스 */
    var campus by mutableStateOf(0)

    /** 조건에 맞는 강의실만 보는지 */
    var onlyFree by mutableStateOf(false)

    /** 처음 열 때 [day] 하루와 그 요일, [day]가 들어 있는 학기 부분으로 시작한다. 두 번째부터는 그대로 둔다. */
    fun start(day: LocalDate, semester: SemesterDTO?) {
        if (started) return
        started = true
        dates = listOf(day)
        weekdays = setOf(day.dayOfWeek)
        part = semester?.let { partOf(it, day) }
        customFrom = day.input()
        customTo = day.plus(27, DateTimeUnit.DAY).input()
    }

    fun canAdd(date: LocalDate) = date !in dates && dates.size < MaxFindDates

    fun addDate(date: LocalDate) {
        if (canAdd(date)) dates = (dates + date).sorted()
    }

    fun removeDate(date: LocalDate) {
        dates = dates - date
    }

    fun toggleWeekday(day: DayOfWeek) {
        weekdays = if (day in weekdays) weekdays - day else weekdays + day
    }

    /** 기간 선택. [choice]가 null이면 직접 입력으로 바꾸고, 그때 보던 기간을 입력란에 옮겨 적는다. */
    fun choosePart(choice: TermPart?, semester: SemesterDTO?) {
        if (choice == null && part != null && semester != null) {
            val shown = part!!.of(semester)
            customFrom = shown.start.input()
            customTo = shown.endInclusive.input()
        }
        part = choice
    }

    /** 요일로 찾기의 기간. 학기가 없는데 학기 부분을 골랐거나, 직접 적은 글자가 날짜가 아니면 null */
    fun periodOf(semester: SemesterDTO?): ClosedRange<LocalDate>? {
        val p = part
        if (p != null) return semester?.let { p.of(it) }
        val a = parseDate(customFrom) ?: return null
        val b = parseDate(customTo) ?: return null
        return (a..b).takeIf { a <= b }
    }

    /** 시간·인원·프로그램을 지운다. 고른 날짜·요일·기간과 캠퍼스는 그대로 둔다. */
    fun clearConditions() {
        from = ""
        to = ""
        people = ""
        programId = null
        onlyFree = false
    }
}

/** [day]가 들어 있는 학기 부분. 정규학기·계절학기·방학 순으로 보고, 어디에도 없으면 정규학기 */
fun partOf(s: SemesterDTO, day: LocalDate): TermPart =
    listOf(TermPart.Regular, TermPart.Seasonal, TermPart.Vacation).firstOrNull { day in it.of(s) } ?: TermPart.Regular

/** 기간 선택에 적는 이름. 1학기 뒤는 여름, 2학기 뒤는 겨울: `겨울 계절학기`, `겨울방학` */
fun partLabel(s: SemesterDTO, part: TermPart): String {
    val season = when (semesterParts(s.name)?.second) {
        "1학기" -> "여름"
        "2학기" -> "겨울"
        else -> ""
    }
    return when (part) {
        TermPart.Regular -> "정규학기"
        TermPart.Seasonal -> if (season.isEmpty()) "계절학기" else "$season 계절학기"
        TermPart.Vacation -> season + "방학"
        TermPart.Break -> season + "방학+계절학기"
    }
}

/**
 * [range] 안에서 요일이 [weekdays]인 날짜(날짜순). 공휴일도 빼지 않는다.
 * 저장된 매주 반복 일정이 공휴일에도 그대로 있으므로 찾을 때도 공휴일을 건너뛰지 않는다.
 */
fun weekdayDates(range: ClosedRange<LocalDate>, weekdays: Set<DayOfWeek>): List<LocalDate> {
    if (weekdays.isEmpty()) return emptyList()
    return generateSequence(range.start) { it.plus(1, DateTimeUnit.DAY) }
        .takeWhile { it <= range.endInclusive }
        .filter { it.dayOfWeek in weekdays }
        .toList()
}

/**
 * [dates] 날짜들의 모든 실제 사용. 멀리 떨어진 날짜 사이를 모두 읽지 않도록 같은 달끼리 묶어 달마다 한 번씩 읽는다.
 * 고른 날짜가 아닌 날의 사용은 뺀다.
 */
fun OccupyApi.occurrencesOn(dates: List<LocalDate>): List<EffectiveOccupancyDTO> {
    val wanted = dates.toSet()
    return dates.groupBy { it.year to it.month }.values.flatMap { month ->
        effectiveOccupanciesBetween(month.min(), month.max()).filter { it.date in wanted }
    }
}

// ---------------------------------------------------------------------------
//  강의실마다의 판정
// ---------------------------------------------------------------------------

/** 찾는 조건에 맞는지. 맞지 않는 까닭이 여럿이면 쓰이고 있는 것, 정원, 프로그램 순으로 앞의 것 하나만 본다. */
enum class FitState { Fits, Busy, TooSmall, MissingProgram }

/** 강의실 하나의 판정. [busyDates]는 찾는 시간에 사용이 겹치는 날짜(날짜순)다. */
data class RoomFinding(val room: ClassroomDTO, val busyDates: List<LocalDate>, val state: FitState, val suitable: Boolean)

fun judge(fit: RoomFitDTO): RoomFinding {
    val busy = fit.busy.map { it.date }.distinct().sorted()
    val state = when {
        busy.isNotEmpty() -> FitState.Busy
        fit.tooSmall -> FitState.TooSmall
        fit.missingPrograms.isNotEmpty() -> FitState.MissingProgram
        else -> FitState.Fits
    }
    return RoomFinding(fit.room, busy, state, fit.isSuitable)
}

/** 요약에 ‘며칠만 겹치는 곳’으로 따로 적을 겹친 날 수의 상한. 고른 날의 3분의 1(적어도 하루)까지 */
fun nearLimit(days: Int): Int = maxOf(1, days / 3)

/**
 * 정원과 프로그램은 맞지만 고른 날 가운데 며칠만 겹치는 곳. 날짜를 조금 바꾸면 쓸 수 있는 후보다.
 * 겹친 날이 [nearLimit] 이하이고 모든 날이 겹치지는 않은 곳만 든다.
 */
fun nearMisses(findings: List<RoomFinding>, days: Int): List<RoomFinding> =
    findings.filter { it.state == FitState.Busy && it.suitable && it.busyDates.size in 1..nearLimit(days) && it.busyDates.size < days }

/** 날짜로 찾기에서 날짜를 짧게 적는다. 고른 날짜가 모두 한 달 안이면 `17일`, 아니면 `12/17` */
fun dayWord(date: LocalDate, sameMonth: Boolean): String = if (sameMonth) "${date.day}일" else "${date.month.number}/${date.day}"

/** 날짜로 찾기 머리에 적는 고른 날짜: `12월 14일·16일`, 달이 다르면 `12월 30일·31일, 1월 4일` */
fun datesTitle(dates: List<LocalDate>): String =
    dates.sorted().groupBy { it.year to it.month }.values.joinToString(", ") { m -> "${m.first().month.number}월 " + m.joinToString("·") { "${it.day}일" } }

/** 고른 날짜가 모두 같은 해 같은 달인지 */
fun inOneMonth(dates: List<LocalDate>): Boolean = dates.map { it.year to it.month }.distinct().size <= 1

/**
 * 강의실 이름 밑에 적는 판정. 맞는 곳은 null(배지로 보인다).
 * 쓰이고 있는 곳은 겹친 날만 적는다: 날짜로 찾기는 `16일·17일 사용 중`, 요일로 찾기는 `12/23·28·30 사용 중`([termDates] 형식).
 */
fun statusText(finding: RoomFinding, dates: List<LocalDate>, byWeekday: Boolean, programName: String?): String? = when (finding.state) {
    FitState.Fits -> null
    FitState.TooSmall -> "정원 ${finding.room.seatsLabel}"
    FitState.MissingProgram -> "${programName ?: "필요한 프로그램"} 없음"
    FitState.Busy -> {
        val busy = finding.busyDates
        val same = inOneMonth(dates)
        (if (byWeekday) termDates(busy) else busy.joinToString("·") { dayWord(it, same) }) + " 사용 중"
    }
}

/** 겹친 날이 고른 날 전부인지 */
fun RoomFinding.busyEveryDay(days: Int): Boolean = state == FitState.Busy && busyDates.size >= days
