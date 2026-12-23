package com.example.pclectmng.occupy.domain

import com.example.pclectmng.occupy.api.BookingByEachDate

import com.example.pclectmng.occupy.api.BookingByWeeklyPeriodicalRule

import com.example.pclectmng.occupy.api.BookingRequest



import com.example.pclectmng.occupy.api.BookingInput

import com.example.pclectmng.occupy.format.short

import com.example.pclectmng.occupy.format.hm

import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.ProgramDTO
import com.example.pclectmng.occupy.DTO.RoomOccupancyDTO
import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.model.ExceptionType
import com.example.pclectmng.occupy.model.RoomOccupancyId
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.model.firstOnOrAfter
import com.example.pclectmng.occupy.model.keptDeltaPeriods
import com.example.pclectmng.occupy.model.ruleDates
import com.example.pclectmng.occupy.format.dayName
import com.example.pclectmng.occupy.format.label
import com.example.pclectmng.occupy.format.parseDate
import com.example.pclectmng.occupy.format.parseTime
import com.example.pclectmng.occupy.format.period
import com.example.pclectmng.occupy.format.withJosa
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/**
 * 화면에서 보낸 양식([request])에 저장소에서 읽은 자료를 덧붙인 것. 양식의 값은 [request]의 것을 그대로 쓴다.
 * [semester]는 요청이 번호로 가리킨 학기, [editing]은 수정하는 원래 신청(새로 등록하면 null)이다.
 * [today]는 받는 쪽의 오늘로, 신청일이 오늘 뒤인지 볼 때 쓴다(null이면 보지 않는다).
 * 일정 구성과 검사([check])는 여기서 한다.
 */
data class BookingForm(
    val request: BookingRequest,
    val semester: SemesterDTO?,
    val editing: RoomUsageDTO? = null,
    val today: LocalDate? = null,
    /** 이 학기로 저장할 수 있는 사용 기간([SemesterDTO.allowedPeriod]). null이면 학기 전체(개강일~방학 종료일)다. */
    val allowed: ClosedRange<LocalDate>? = null,
) : BookingInput by request {
    /** 적은 신청일. 비웠으면 새 신청은 [today], 수정하는 신청은 원래 날짜다. 읽지 못하면 null */
    val appliedOn: LocalDate?
        get() = if (request.appliedOn.isBlank()) editing?.appliedOn ?: today else parseDate(request.appliedOn)
}

/**
 * [BookingForm]을 확인한 결과.
 *
 * [labels]는 [occupancies]와 같은 순서의 이름표('일정 2', '12월 28일 (월)'),
 * [problems]는 저장을 막는 입력 오류(일정 → 기본 정보순), [notes]는 저장은 되는 확인 사항이다.
 */
data class BookingCheck(
    val occupancies: List<RoomOccupancyDTO>,
    val labels: List<String>,
    val problems: List<String>,
    val notes: List<String>,
    /** 기본 강의실과 수정 후에도 남는 일시 이동 강의실 */
    val usedRooms: List<ClassroomDTO>,
    /** 정규수업을 수정하면서 원래 일정의 강의실을 바꾸거나 일정을 빼는지. 저장 전에 한 번 더 묻는다. */
    val movingClass: Boolean,
    /** 새 세부내역의 순번 → 분리한 원본. 미리보기와 저장이 같은 날짜별 변경을 이어받는다. */
    val splitSources: Map<Int, RoomOccupancyId>,
    val droppedChanges: List<String>,
) {
    val start: LocalDate? = occupancies.minOfOrNull { it.startDate }
    val end: LocalDate? = occupancies.maxOfOrNull { it.endDate }

    /** 모든 일정의 사용 횟수 합 */
    val total: Int = occupancies.sumOf { it.occurrenceDates().count() }
}

/** 양식을 확인한다. [rooms]는 모든 강의실, [programs]는 모든 프로그램이다. 중복 확인은 하지 않는다(DB에서 한다). */
fun BookingForm.check(rooms: List<ClassroomDTO>, programs: List<ProgramDTO>): BookingCheck {
    val schedule = Schedule()
    val originals = editing?.roomOccupancies?.associateBy { it.id }
    if (weekly) schedule.addWeekly(from, to, rules, originals) else schedule.addDated(dates)
    val occupancies = schedule.occupancies.toList()
    val sources = occupancies.mapIndexed { i, o -> schedule.splitSources[i] ?: o.id }
    // 저장 요청에는 기본 일정만 넣고, 확인할 때는 저장 후에도 남는 휴강·일시 변경을 함께 본다.
    val reviewed = occupancies.mapIndexed { i, o ->
        val old = originals?.get(sources[i]) ?: return@mapIndexed o
        o.copy(deltas = old.deltas.flatMap { x ->
            o.keptDeltaPeriods(x.startDate..x.endDate, old.days).map { x.copy(startDate = it.start, endDate = it.endInclusive) }
        })
    }
    val byRoom = reviewed.groupByTo(linkedMapOf()) { it.classroomId }
    for (o in reviewed) {
        for (room in o.deltas.mapNotNull { it.newClassroomId }.distinct()) {
            if (room != o.classroomId) byRoom.getOrPut(room) { mutableListOf() }.add(o)
        }
    }
    val usedRooms = byRoom.keys.mapNotNull { id -> rooms.firstOrNull { it.id == id } }
    val dropped = droppedChanges(occupancies, sources)
    return BookingCheck(
        occupancies = occupancies,
        labels = schedule.labels.toList(),
        problems = schedule.problems + changedDayProblems(reviewed) + infoProblems() +
            outsideSemester(occupancies.minOfOrNull { it.startDate }, occupancies.maxOfOrNull { it.endDate }),
        notes = notes(usedRooms, byRoom, programs, occupancies.minOfOrNull { it.startDate }, occupancies.maxOfOrNull { it.endDate }) + dropped,
        splitSources = schedule.splitSources,
        droppedChanges = dropped,
        usedRooms = usedRooms,
        movingClass = editing?.usageType == UsageType.REGULAR_CLASS &&
            changesClassroom(originals.orEmpty(), reviewed, schedule.splitSources),
    )
}

/** 기존 줄 삭제·방 교체뿐 아니라, 앞 구간은 그대로 두고 나눈 뒤쪽만 옮기는 경우도 확인한다. */
private fun changesClassroom(
    originals: Map<RoomOccupancyId, RoomOccupancyDTO>,
    reviewed: List<RoomOccupancyDTO>,
    splitSources: Map<Int, RoomOccupancyId>,
): Boolean {
    if (originals.values.any { old -> reviewed.none { it.id == old.id && it.classroomId == old.classroomId } }) return true
    return splitSources.any { (index, source) ->
        val part = reviewed[index]
        val old = originals[source] ?: return@any false
        // 휴강하거나 기존 일시 이동을 유지한 날에는 기본 강의실 변경이 적용되지 않는다.
        part.classroomId != old.classroomId && part.occurrenceDates().any { date ->
            part.deltas.none { date in it.startDate..it.endDate && (it.type == ExceptionType.CANCEL || it.newClassroomId != null) }
        }
    }
}

/**
 * 신청을 수정하면서 일정의 시간을 바꿨을 때, 하루만 시작이나 종료 한쪽을 바꿔 둔 날이 새 시간과 어긋나는지 본다.
 * 나눈 일정도 저장할 때와 같은 [keptDeltaPeriods]로 검사한다.
 */
private fun changedDayProblems(occupancies: List<RoomOccupancyDTO>): List<String> {
    val inverted = occupancies.flatMap { o -> o.deltas.invertedBy(o.startTime, o.endTime) }
    return if (inverted.isEmpty()) emptyList() else listOf(invertedDaysSentence(inverted))
}

/** 원래 변경이 적용되던 사용일 중 분리된 어느 줄에도 남지 않는 날을 찾는다. 기간 일부만 잘린 경우도 포함한다. */
private fun BookingForm.droppedChanges(occupancies: List<RoomOccupancyDTO>, sources: List<RoomOccupancyId>): List<String> {
    val originals = editing?.roomOccupancies ?: return emptyList()
    val bySource = occupancies.indices.groupBy({ sources[it] }, { occupancies[it] })
    return originals.flatMapIndexed { i, old ->
        val parts = bySource[old.id].orEmpty()
        old.deltas.mapNotNull { change ->
            val lost = ruleDates(old.days, change.startDate, change.endDate)
                .filter { date -> parts.none { it.occursOn(date) } }.toList()
            if (lost.isEmpty()) return@mapNotNull null
            val dates = lost.take(3).joinToString { it.short() } + if (lost.size > 3) " 외 ${lost.size - 3}일" else ""
            val kind = if (change.type == ExceptionType.CANCEL) "휴강" else "일시 변경"
            "기존 일정 ${i + 1}의 $kind 기록이 사라집니다 ($dates)."
        }
    }
}

/** 기본 정보의 입력 오류 */
private fun BookingForm.infoProblems(): List<String> = buildList {
    if (semester == null) add("설정에서 학기를 먼저 추가하세요.")
    if (name.isBlank()) add("사용 이름을 입력하세요.")
    if (!peopleBlank && people <= 0) add("사용 인원은 1명 이상이어야 합니다.")
    if (user.isBlank()) add("사용자를 입력하세요.")
    val applied = appliedOn
    when {
        request.appliedOn.isNotBlank() && applied == null -> add("신청일을 확인하세요. 예: 2026. 3. 18.")
        // 원래 날짜를 그대로 두었으면 다시 막지 않는다.
        applied != null && today != null && applied > today && applied != editing?.appliedOn -> add("신청일은 오늘(${today.short()}) 뒤일 수 없습니다.")
    }
}

/**
 * 저장은 되는 확인 사항: 정원 초과, 강의실의 운영 메모, 강의실에 없는 필요한 프로그램, 정규학기·계절학기를 벗어난 정규수업.
 * 정원은 강의실마다 그 강의실에 배정한 인원(없으면 사용 인원)을 쓸 수 있는 자리(정원에서 고장 PC 수를 뺀 값)와 비교한다. 인원을 적지 않았으면 비교하지 않는다.
 * 학기 전체(개강일~방학 종료일)를 벗어난 사용은 확인 사항이 아니라 입력 오류다([outsideSemester]).
 */
private fun BookingForm.notes(
    usedRooms: List<ClassroomDTO>, byRoom: Map<ClassroomId, List<RoomOccupancyDTO>>, programs: List<ProgramDTO>, start: LocalDate?, end: LocalDate?,
): List<String> = buildList {
    usedRooms.forEach { r ->
        val mine = byRoom.getValue(r.id)
        val assigned = mine.mapNotNull { it.headcount }.maxOrNull()
        // 배정한 인원이 없는 일정이 하나라도 있으면 그 일정에는 사용 인원 전체가 들어온다.
        val whole = if (mine.any { it.headcount == null }) people else 0
        val most = maxOf(assigned ?: 0, whole)
        if (most > r.usableSeats) {
            val who = if (most == whole) "사용 인원이" else "${r.name}에 배정한 인원이"
            val where = if (most == whole) "${r.name} " else ""
            add(
                if (r.brokenSeats > 0) "$who ${r.name}에서 쓸 수 있는 ${r.usableSeats}석(정원 ${r.capacity}석, 고장 PC ${r.brokenSeats}대)을 초과합니다."
                else "$who ${where}정원 (${r.capacity})명을 초과합니다.",
            )
        }
    }
    usedRooms.forEach { r -> r.note?.let { add("${r.name} 운영 메모: $it") } }
    usedRooms.forEach { r ->
        requiredPrograms.filter { pid -> r.programs.none { it.id == pid } }.forEach { pid ->
            // 다른 곳에서 먼저 지운 프로그램은 이름이 없어 안내하지 않는다. 그런 양식은 저장할 때 거절된다.
            programs.firstOrNull { it.id == pid }?.let { add("${r.name}에는 ${withJosa(it.name, "이", "가")} 설치되지 않았습니다.") }
        }
    }
    if (type == UsageType.REGULAR_CLASS && semester != null && start != null && end != null &&
        (start < semester.regularStartDate || end > semester.regularEndDate) && (start < semester.seasonalStartDate || end > semester.seasonalEndDate)
    ) add("정규수업이 정규학기·계절학기 기간을 벗어납니다.")
}

/**
 * 이 학기로 저장할 수 있는 기간([allowed]: 직전 방학 시작일~이 학기 방학 종료일)을 벗어난 사용은 저장하지 않는다.
 * 여러 학기에 걸친 사용은 학기마다 나누어 등록한다. 학기를 바꾸면 기간이 새 학기로 따라가지 않을 수 있어(종료일의 연도 오타도) 여기서 막는다.
 */
private fun BookingForm.outsideSemester(start: LocalDate?, end: LocalDate?): List<String> {
    val s = semester ?: return emptyList()
    val range = allowed ?: (s.regularStartDate..s.vacationEndDate)
    if (start == null || end == null || (start >= range.start && end <= range.endInclusive)) return emptyList()
    return listOf("사용 기간이 ${s.name} 학기의 범위(${period(range.start, range.endInclusive)})를 벗어납니다. 학기를 바꾸거나 기간을 고치세요.")
}

/** 입력값으로 만드는 세부내역과 그 이름표, 일정의 입력 오류 */
private class Schedule {
    val splitSources = mutableMapOf<Int, RoomOccupancyId>()
    val occupancies = mutableListOf<RoomOccupancyDTO>()
    val labels = mutableListOf<String>()
    val problems = mutableListOf<String>()

    /** 강의실별 인원 입력란의 값. 비웠으면 null(신청의 사용 인원을 쓴다), 숫자가 아니면 0 */
    private fun assigned(text: String?): Int? = text?.trim()?.ifEmpty { null }?.let { it.toIntOrNull() ?: 0 }

    /** 세부내역 하나를 더한다. 세부내역 규칙에 어긋나면 그 사유를 입력 오류로 남긴다. */
    fun add(
        days: Set<DayOfWeek>, a: LocalDate, b: LocalDate, room: ClassroomId, st: LocalTime, et: LocalTime, label: String,
        id: RoomOccupancyId = RoomOccupancyId(0), people: Int? = null,
        splitFromId: RoomOccupancyId? = null,
    ) {
        runCatching { RoomOccupancyDTO(id = id, usageId = RoomUsageId(0), days = days, startDate = a, endDate = b, classroomId = room, startTime = st, endTime = et, deltas = emptyList(), headcount = people) }
            .onSuccess {
                if (splitFromId != null) splitSources[occupancies.size] = splitFromId
                occupancies += it
                labels += label
            }.onFailure { problems += it.message.orEmpty() }
    }

    /** 매주 반복. 일정별로 지정한 기간이 없으면 양식의 기본 기간([from]·[to])을 따른다. */
    /** [originals]는 수정하는 신청의 원래 세부내역(id → 세부내역). 새로 등록하면 null */
    fun addWeekly(from: String, to: String, rules: List<BookingByWeeklyPeriodicalRule>, originals: Map<RoomOccupancyId, RoomOccupancyDTO>?) {
        val editing = originals != null
        val first = parseDate(from)
        val last = parseDate(to)
        if (!editing && rules.any { it.sinceDate == null || it.untilDate == null }) when {
            first == null || last == null -> problems += "시작일과 종료일을 입력하세요."
            first > last -> problems += "기간의 끝은 시작(${first.short()}) 이후여야 합니다."
        }
        rules.forEachIndexed { i, r ->
            val f = parseDate(r.sinceDate ?: from)
            val t = parseDate(r.untilDate ?: to)
            val st = parseTime(r.startDate)
            val et = parseTime(r.endDate)
            when {
                f == null || t == null || f > t -> problems += "일정 ${i + 1}의 시작일과 종료일을 확인하세요."
                r.days.isEmpty() -> problems += "일정 ${i + 1}의 요일을 선택하세요."
                st == null || et == null -> problems += "일정 ${i + 1}의 시작·종료 시간을 입력하세요. 예시 09, 0930"
                st >= et -> problems += "일정 ${i + 1}의 종료 시간은 시작 시간(${st.hm()}) 이후여야 합니다."
                r.rooms.isEmpty() -> problems += "일정 ${i + 1}의 강의실을 선택하세요."
                r.rooms.any { assigned(r.people[it]) == 0 } -> problems += "일정 ${i + 1}의 강의실별 인원은 1명 이상이어야 합니다."
                else -> {
                    // 고른 요일은 강의실마다 한 세부내역(매주 화·목)으로 넣는다.
                    // 기간에 없는 요일은 새로 등록할 때는 오류, 수정할 때는 모든 요일이 없을 때만 오류다.
                    val missing = r.days.sorted().filter { firstOnOrAfter(f, it) > t }
                    if (missing.size == r.days.size || !editing && missing.isNotEmpty()) problems += "${period(f, t)}에 ${missing.joinToString("·") { dayName(it) }}요일이 없습니다. 기간을 늘리거나 요일을 변경하세요."
                    else r.rooms.forEachIndexed { n, room ->
                        // 원래 세부내역 id는 원래 강의실에 이어 준다. 원래 강의실을 뺐으면 첫 강의실에 이어진다.
                        val original = (r.originalId ?: r.splitFromId)?.let { originals?.get(it) }
                        val keep = original != null && (room == original.classroomId || (original.classroomId !in r.rooms && n == 0))
                        add(r.days, f, t, room, st, et, "일정 ${i + 1}",
                            r.originalId?.takeIf { keep } ?: RoomOccupancyId(0), assigned(r.people[room]), r.splitFromId?.takeIf { keep })
                    }
                }
            }
        }
    }

    /** 날짜 지정. 날짜순, 같은 날은 적은 순서대로 넣는다. */
    fun addDated(perDate: Map<LocalDate, List<BookingByEachDate>>) {
        if (perDate.isEmpty()) problems += "사용 날짜를 선택하세요."
        perDate.keys.sorted().forEach { d ->
            perDate.getValue(d).forEach { dd ->
                val st = parseTime(dd.startDate)
                val et = parseTime(dd.endDate)
                when {
                    st == null || et == null -> problems += "${d.label()}의 시작·종료 시간을 입력하세요. 예시 09, 0930"
                    st >= et -> problems += "${d.label()}의 종료 시간은 시작 시간(${st.hm()}) 이후여야 합니다."
                    dd.room == null -> problems += "${d.label()}의 강의실을 선택하세요."
                    assigned(dd.people) == 0 -> problems += "${d.label()}의 강의실별 인원은 1명 이상이어야 합니다."
                    else -> add(setOf(d.dayOfWeek), d, d, dd.room, st, et, d.label(), dd.originalId ?: RoomOccupancyId(0), assigned(dd.people))
                }
            }
        }
    }
}
