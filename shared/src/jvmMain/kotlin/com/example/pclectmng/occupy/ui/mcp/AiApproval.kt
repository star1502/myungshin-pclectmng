package com.example.pclectmng.occupy.ui.mcp

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.pclectmng.occupy.DTO.ConflictDTO
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.api.AiAnswer
import com.example.pclectmng.occupy.api.AiRequest
import com.example.pclectmng.occupy.api.BookingRequest
import com.example.pclectmng.occupy.api.BookingReview
import com.example.pclectmng.occupy.api.ConflictApproval
import com.example.pclectmng.occupy.api.OccupyApi
import com.example.pclectmng.occupy.api.SaveResult
import com.example.pclectmng.occupy.api.reviewAiRequest
import com.example.pclectmng.occupy.format.label
import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.model.RoomOccupancyId
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.common.quoted
import com.example.pclectmng.occupy.ui.sentenceOf
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/** 여러 건을 저장하는 진행 상황. [queue]는 이번에 저장하는 요청, [saved]는 저장이 끝난 것, [current]는 저장 중인 것이다. */
internal data class AiProgress(val queue: List<AiRequest>, val saved: Set<String>, val current: String)

/** 등록하는 사람이 창에서 입력하는 값. AI에서는 받지 않는다. */
internal data class AiPerson(val user: String = "", val contact: String = "", val applicant: String = "")

/**
 * AI의 등록 요청을 확인하는 창의 상태. 창이 열려 있는 동안의 [requests]만 다룬다.
 *
 *  - 고른 요청을 하나씩 차례로 저장한다. 한 건이 실패해도 앞에서 저장한 것은 남는다.
 *  - 창을 보는 사이에 들어온 요청은 [more]에만 둔다. 보지 못한 요청이 저장되지 않게, 사용자가 불러와야 목록에 더해진다.
 */
class AiApproval internal constructor(private val app: AppState, first: List<AiRequest>) {
    internal var requests by mutableStateOf(first)
        private set

    /** 표로 보여 주는지. 처음부터 한 건이면 그 내용을 바로 보여 준다. */
    internal var several by mutableStateOf(first.size > 1)
        private set
    internal var more by mutableStateOf(emptyList<AiRequest>())
        private set

    /** 사용자가 고른 요청. 아직 고르지 않았으면 null이고, 확인할 사항이 없는 요청이 모두 골라져 있다. */
    private var picked by mutableStateOf<Set<String>?>(null)
    private val people = mutableStateMapOf<String, AiPerson>()

    /** 사용자를 입력하지 않고 ‘등록’을 누른 횟수. 0보다 크면 비어 있는 입력란을 표시한다. */
    internal var attempts by mutableStateOf(0)
        private set
    internal var progress by mutableStateOf<AiProgress?>(null)
        private set
    internal var failure by mutableStateOf<String?>(null)
        private set

    /** 이 창에서 저장한 건수 */
    internal var savedCount by mutableStateOf(0)
        private set

    /** ‘중지’를 눌러 저장 중인 한 건이 끝나기를 기다리는지 */
    internal var stopping by mutableStateOf(false)
        private set

    val running: Boolean get() = progress != null

    internal fun offer(waiting: List<AiRequest>) {
        val known = requests.map { it.id }.toSet()
        more = waiting.filter { it.id !in known }
    }

    internal fun showMore() {
        if (running) return
        requests = requests + more
        more = emptyList()
        several = true
    }

    internal fun chosen(rows: List<AiRow>): List<AiRow> =
        rows.filter { row -> row.state != AiRowState.Blocked && (picked?.contains(row.request.id) ?: (row.state == AiRowState.Ready)) }

    internal fun choose(rows: List<AiRow>, targets: List<AiRow>, on: Boolean) {
        val now = chosen(rows).map { it.request.id }.toSet()
        val ids = targets.filter { it.state != AiRowState.Blocked }.map { it.request.id }.toSet()
        picked = if (on) now + ids else now - ids
    }

    internal fun person(row: AiRow): AiPerson = people[row.request.id] ?: AiPerson()

    /** 사용자·연락처·신청서 작성자 중 하나라도 입력했는지. 창을 닫을 때 버릴지 묻는 데 쓴다. */
    internal val typed: Boolean get() = people.values.any { it != AiPerson() }

    internal fun enter(row: AiRow, person: AiPerson) {
        people[row.request.id] = person
    }

    internal fun lacksUser(row: AiRow): Boolean = person(row).user.isBlank()

    /** [rows]를 차례로 저장한다. 사용자를 입력하지 않은 것이 하나라도 있으면 아무것도 저장하지 않는다. */
    internal fun register(rows: List<AiRow>) {
        if (running || app.saving || rows.isEmpty()) return
        if (rows.any(::lacksUser)) {
            attempts++
            return
        }
        attempts = 0
        failure = null
        stopping = false
        progress = AiProgress(rows.map { it.request }, emptySet(), rows.first().request.id)
        saveNext(rows, emptyList())
    }

    /** 저장 중인 한 건까지만 저장하고 멈춘다. */
    internal fun stop() {
        stopping = true
    }

    private fun saveNext(rest: List<AiRow>, saved: List<RoomUsageId>) {
        val row = rest.firstOrNull()
        if (row == null || stopping) return finish(saved)
        progress = progress?.copy(current = row.request.id)
        val booking = person(row).let { row.request.booking.copy(user = it.user, contact = it.contact, applicant = it.applicant) }
        app.saveAiRequest(row.request, { saveSeen(row, booking, saved.toSet()) }) { result ->
            val id = result.getOrElse {
                // 파일을 쓸 수 없으면 다음 건도 실패하므로 멈추고 까닭을 보여 준다.
                failure = sentenceOf(it)
                return@saveAiRequest finish(saved)
            }
            // 보여 주지 않은 중복이 그사이 생긴 건은 저장되지 않고 목록에 남는다.
            if (id != null) {
                progress = progress?.let { it.copy(saved = it.saved + row.request.id) }
                saveNext(rest.drop(1), saved + id)
            } else saveNext(rest.drop(1), saved)
        }
    }

    private fun finish(saved: List<RoomUsageId>) {
        val done = progress?.saved.orEmpty()
        requests = requests.filter { it.id !in done }
        savedCount += saved.size
        // 남은 요청은 확인할 사항이 있는 것이므로, 직접 고르기 전에는 고르지 않은 것으로 둔다.
        picked = picked?.minus(done)
        progress = null
        app.aiRequestsSaved(saved, close = requests.isEmpty())
    }

    /** 남은 요청을 등록하지 않고 창을 닫는다. 저장할 수 없는 요청([rows]에서 막힌 것)에는 그 까닭을 알린다. */
    internal fun decline(rows: List<AiRow> = emptyList()) {
        if (running) return
        val blocked = rows.filter { it.state == AiRowState.Blocked && !it.unchecked }.associateBy { it.request.id }
        requests.forEach { r -> app.inbox.answerAiRequest(r, blocked[r.id]?.let { AiAnswer.Blocked(it.blockers.joinToString(" ")) } ?: AiAnswer.Declined) }
        app.closeAiRequests(declined = requests.count { it.id !in blocked }, blocked = blocked.size)
    }
}

/**
 * 화면에 보인 중복은 ‘처리할 중복’에 남기고 저장한다. [together]는 함께 골라 먼저 저장한 신청이며, 이들과 겹치는 것도 화면에서 알린 중복이다.
 * 그 밖의 중복이 새로 생겼으면 저장하지 않고 null을 돌려준다.
 */
private fun OccupyApi.saveSeen(row: AiRow, booking: BookingRequest, together: Set<RoomUsageId>): AiAnswer.Registered? {
    val total = row.review.total
    return when (val first = saveBooking(booking)) {
        is SaveResult.Saved -> AiAnswer.Registered(first.value, total)
        is SaveResult.Conflicted -> {
            // 미리보기에서 새 신청에 붙은 번호는 앞의 건을 저장하면 다시 쓰이므로, 번호가 아니라 상대 일정과 시간으로 견준다.
            val others = othersOf(first.conflicts)
            if (others.any { (it, other) -> other !in row.shown && it.usageId1 !in together && it.usageId2 !in together }) return null
            val saved = saveBooking(booking, ConflictApproval(first.conflicts, "", leaveUnresolved = true))
            (saved as? SaveResult.Saved)?.let { AiAnswer.Registered(it.value, total, first.conflicts.distinctBy { c -> c.occupancyId1 to c.occupancyId2 }.size) }
        }
    }
}

/** 새 신청과 겹치는 상대 일정. 이 신청의 일정끼리 겹치면 [occupancy]가 null이다. */
internal data class AiOther(val room: ClassroomId, val date: LocalDate, val occupancy: RoomOccupancyId?, val times: Set<Pair<LocalTime, LocalTime>>)

/** 아직 저장하지 않은 새 신청의 번호는 저장소에서 찾아지지 않는다. */
private fun OccupyApi.othersOf(conflicts: List<ConflictDTO>): List<Pair<ConflictDTO, AiOther>> {
    val stored = conflicts.flatMap { listOf(it.usageId1, it.usageId2) }.distinct().filter { findUsage(it) != null }.toSet()
    return conflicts.map { c ->
        val occupancy = if (c.usageId1 in stored) c.occupancyId1 else if (c.usageId2 in stored) c.occupancyId2 else null
        c to AiOther(c.classroomId, c.date, occupancy, setOf(c.startTime1 to c.endTime1, c.startTime2 to c.endTime2))
    }
}

/** 바로 등록할 수 있음 / 확인할 사항이 있음 / 중복이 있음(처리할 중복으로 남기고 등록할 수 있음) / 등록할 수 없음 */
internal enum class AiRowState { Ready, Check, Conflict, Blocked }

/** 실제로 쓰는 하루치 */
internal data class AiUse(val date: LocalDate, val start: LocalTime, val end: LocalTime, val room: ClassroomId)

/**
 * 등록 요청 하나와 그것을 확인한 결과.
 * [blockers]는 저장을 막는 까닭, [warnings]는 저장은 되지만 사용자가 볼 사항(중복 포함), [infos]는 참고할 내용(강의실 운영 메모)이다.
 * [shown]은 [warnings]에서 알린 중복의 상대이다.
 */
internal class AiRow(
    val request: AiRequest, val review: BookingReview, val semester: SemesterDTO?, val programs: List<String>,
    val blockers: List<String>, val warnings: List<String>, val infos: List<String>, val shown: Set<AiOther>,
) {
    val uses: List<AiUse> = usesOf(review)

    /** 파일이 잠기는 등으로 중복을 확인하지 못했는지. 다시 확인하면 등록할 수 있다. */
    val unchecked: Boolean get() = review.conflictCheckFailed
    val state: AiRowState = when {
        blockers.isNotEmpty() -> AiRowState.Blocked
        review.conflicts.isNotEmpty() -> AiRowState.Conflict
        warnings.isNotEmpty() -> AiRowState.Check
        else -> AiRowState.Ready
    }
}

private fun usesOf(review: BookingReview) =
    review.occupancies.flatMap { o -> o.occurrenceDates().map { AiUse(it, o.startTime, o.endTime, o.classroomId) } }.sortedWith(compareBy({ it.date }, { it.start }, { it.room.value }))

/** 요청마다 저장할 수 있는지 확인한다. 아직 저장하지 않은 요청끼리 겹치는 것도 찾는다. */
internal fun OccupyApi.readAiRows(requests: List<AiRequest>): List<AiRow> {
    val semesters = semesters()
    val programs = programs().associate { it.id to it.name }
    val holidays = holidays().associate { it.date to it.name }
    val reviews = requests.map { it to reviewAiRequest(it.booking) }
    val byDay = reviews.flatMap { (r, review) -> usesOf(review).map { r to it } }.groupBy { (_, use) -> use.date to use.room }
    val names = reviews.flatMap { (_, v) -> v.conflicts.flatMap { listOf(it.usageId1, it.usageId2) } }.distinct().associateWith { findUsage(it)?.usageName }
    return reviews.map { (request, review) ->
        val uses = usesOf(review)
        val conflicts = review.conflicts.groupBy({ names[it.usageId1] ?: names[it.usageId2] ?: "" }, { it.date })
        val overlapping = uses.flatMap { use ->
            byDay.getValue(use.date to use.room).filter { (other, o) -> other.id != request.id && o.start < use.end && use.start < o.end }.map { (other, _) -> other }
        }.distinct()
        val roomNotes = review.usedRooms.mapNotNull { r -> r.note?.let { "${r.name} 운영 메모: $it" } }
        val onHolidays = uses.map { it.date }.distinct().filter { it in holidays }
        AiRow(
            request, review, semesters.find { it.id == request.booking.semesterId }, request.booking.requiredPrograms.mapNotNull { programs[it] },
            blockers = buildList {
                addAll(review.problems)
                if (isEmpty() && uses.isEmpty()) add("등록할 날짜가 없습니다.")
            },
            warnings = buildList {
                conflicts.forEach { (name, all) ->
                    val days = all.distinct().sorted()
                    val on = days.first().label() + if (days.size > 1) " 외 ${days.size - 1}일" else ""
                    add(if (name.isEmpty()) "이 신청의 일정끼리 겹칩니다. $on" else "${quoted(name, "과", "와")} 겹칩니다. $on")
                }
                if (onHolidays.isNotEmpty()) add("공휴일 ${onHolidays.size}일이 포함되어 있습니다.")
                overlapping.forEach { add("함께 요청한 ${quoted(it.booking.name, "과", "와")} 겹칩니다.") }
                addAll(review.notes - roomNotes.toSet())
            },
            infos = roomNotes, shown = othersOf(review.conflicts).map { it.second }.toSet(),
        )
    }
}
