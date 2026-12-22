package com.example.pclectmng.occupy.mcp

import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.ConflictDTO
import com.example.pclectmng.occupy.DTO.McpActivityDTO
import com.example.pclectmng.occupy.DTO.McpOutcome
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.api.BookingByEachDate
import com.example.pclectmng.occupy.api.BookingByWeeklyPeriodicalRule
import com.example.pclectmng.occupy.api.BookingRequest
import com.example.pclectmng.occupy.api.BookingReview
import com.example.pclectmng.occupy.api.OccupyApi
import com.example.pclectmng.occupy.api.RoomSearchQuery
import com.example.pclectmng.occupy.api.SaveResult
import com.example.pclectmng.occupy.format.dayName
import com.example.pclectmng.occupy.format.hm
import com.example.pclectmng.occupy.model.Campus
import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.model.ProgramId
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.model.kindOf
import io.modelcontextprotocol.kotlin.sdk.types.ToolSchema
import java.util.UUID
import kotlin.time.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonArrayBuilder
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/** MCP로 내보내는 도구 하나. [writes]는 데이터베이스를 바꾸는지, [summary]는 앱의 작업 내역에 보일 결과 한 줄이다. */
internal class McpTool(
    val name: String,
    val title: String,
    val description: String,
    val schema: ToolSchema,
    val writes: Boolean = false,
    val summary: (arguments: JsonObject, result: JsonObject) -> String,
    val run: (tools: BookingTools, arguments: JsonObject) -> JsonObject,
) {
    fun activity(arguments: JsonObject, result: Result<JsonObject>): McpActivityDTO {
        val value = result.getOrNull()
        // 이미 등록한 확인 번호로 다시 부른 것은 새 등록이 아니다.
        val registered = writes && value != null && value["already_registered"]?.jsonPrimitive?.booleanOrNull == false
        return McpActivityDTO(
            at = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()),
            tool = title,
            outcome = if (value == null) McpOutcome.REJECTED else if (registered) McpOutcome.REGISTERED else McpOutcome.READ,
            summary = if (value == null) plain(result.exceptionOrNull()) else summary(arguments, value),
            usageId = value?.get("usage_id")?.jsonPrimitive?.longOrNull?.let(::RoomUsageId),
        )
    }
}

/** 실패한 까닭을 앱의 내역에 보일 말로 바꾼다. 도구 이름과 괄호 안의 인자 이름은 AI에만 필요하다. */
private fun plain(failure: Throwable?): String =
    if ((failure as? BadArgument)?.wrongFormat == true) "AI에서 보낸 요청의 형식이 잘못됨"
    else failure?.message.orEmpty().replace(Regex("""\([a-z_]+\)"""), "").replace("review_booking", "‘등록 전 확인’").replace("register_booking", "‘사용 등록’").replace("review_id", "확인 번호")

private fun JsonObject.text(key: String): String = (get(key) as? JsonPrimitive)?.contentOrNull.orEmpty()
private fun JsonObject.count(key: String): Int = (get(key) as? JsonArray)?.size ?: 0

/**
 * AI에 여는 기능. 조회와 새 사용 등록뿐이고, 수정·취소·삭제와 중복 무시는 없다. 없는 기능은 설명서에서 앱 화면의 방법을 찾아 안내한다.
 *
 *  - 등록은 [review]로 확인해 받은 확인 번호로만 한다. 확인한 내용과 다른 내용은 등록되지 않는다.
 *  - 입력 오류나 중복이 있으면 확인 번호를 주지 않는다.
 *  - 같은 확인 번호로 다시 불러도 한 번만 등록된다(응답을 받지 못해 다시 보내는 경우).
 *  - 연락처·메모·신청서 작성자는 조회 결과에 싣지 않는다.
 */
class BookingTools(private val api: OccupyApi) {

    private class Reviewed(val request: BookingRequest, val review: BookingReview, var savedId: Long? = null)

    private val reviewed = mutableMapOf<String, Reviewed>()

    // ---------------------------------------------------------------------
    //  조회
    // ---------------------------------------------------------------------

    private fun referenceData(json: JsonObject): JsonObject {
        Arguments(json, emptySet())
        return buildJsonObject {
            putJsonArray("semesters") {
                api.semesters().forEach { s ->
                    addJsonObject {
                        put("name", s.name)
                        put("regular", "${s.regularStartDate}~${s.regularEndDate}")
                        put("seasonal", "${s.seasonalStartDate}~${s.seasonalEndDate}")
                        put("vacation", "${s.vacationStartDate}~${s.vacationEndDate}")
                    }
                }
            }
            putJsonArray("rooms") { api.classrooms().forEach { room(it) } }
            putJsonArray("programs") { api.programs().forEach { add(it.name) } }
            putJsonArray("holidays") { api.holidays().forEach { add("${it.date} ${it.name}") } }
            putJsonArray("usage_types") { UsageType.entries.forEach { add(it.label) } }
        }
    }

    private fun freeRooms(json: JsonObject): JsonObject {
        val a = Arguments(json, setOf("dates", "from", "to", "days", "start", "end", "headcount", "programs", "campus"))
        val repeated = listOf("from", "to", "days").any { a.has(it) }
        if (a.has("dates") == repeated) badFormat("dates와 from·to·days 중 한 가지로만 날짜를 지정하세요.")
        val dates = if (repeated) {
            val from = a.date("from")
            val to = a.date("to")
            val days = a.days("days")
            if (from > to) bad("시작일(from)은 종료일(to)보다 늦을 수 없습니다.")
            if (from.daysUntil(to) > MAX_SEARCH_DAYS) bad("한 번에 찾을 수 있는 기간은 ${MAX_SEARCH_DAYS}일입니다.")
            generateSequence(from) { it.plus(1, DateTimeUnit.DAY) }.takeWhile { it <= to }.filter { it.dayOfWeek in days }.toList()
        } else a.dates("dates").distinct().sorted()
        if (dates.isEmpty()) bad("찾을 날짜가 없습니다. 기간과 요일을 확인하세요.")
        val start = a.time("start")
        val end = a.time("end")
        if (start >= end) bad("종료 시각은 시작 시각보다 늦어야 합니다.")
        val headcount = a.int("headcount") ?: 0
        if (headcount < 0) bad("인원(headcount)은 0 이상이어야 합니다.")
        val campus = a.textOrNull("campus")?.let { label -> Campus.entries.find { it.label == label } ?: bad("없는 캠퍼스입니다: $label") }
        val fits = api.findRooms(RoomSearchQuery(dates, start, end, headcount, programIds(a.texts("programs")), campus))
        val programs = api.programs().associate { it.id to it.name }
        val holidays = api.holidays().filter { it.date in dates }
        return buildJsonObject {
            put("date_count", dates.size)
            put("first_date", dates.first().toString())
            put("last_date", dates.last().toString())
            putJsonArray("holidays") { holidays.forEach { add("${it.date} ${it.name}") } }
            putJsonArray("available") { fits.filter { it.isFree && it.isSuitable }.forEach { room(it.room) } }
            putJsonArray("unavailable") {
                fits.filterNot { it.isFree && it.isSuitable }.forEach { fit ->
                    addJsonObject {
                        put("room", fit.room.name)
                        put("campus", fit.room.campus.label)
                        if (fit.tooSmall) put("seats", fit.room.usableSeats)
                        if (fit.missingPrograms.isNotEmpty()) putJsonArray("missing_programs") { fit.missingPrograms.forEach { add(programs[it]) } }
                        if (!fit.isFree) {
                            put("busy_date_count", fit.busy.map { it.date }.distinct().size)
                            putJsonArray("busy_examples") { fit.busy.sortedBy { it.date }.take(3).forEach { add("${it.date} ${it.startTime.hm()}~${it.endTime.hm()} ${it.usageName}") } }
                        }
                    }
                }
            }
        }
    }

    private fun schedule(json: JsonObject): JsonObject {
        val a = Arguments(json, setOf("from", "to", "room"))
        val from = a.date("from")
        val to = a.date("to")
        if (from > to) bad("시작일(from)은 종료일(to)보다 늦을 수 없습니다.")
        if (from.daysUntil(to) >= MAX_SCHEDULE_DAYS) bad("한 번에 조회할 수 있는 기간은 ${MAX_SCHEDULE_DAYS}일입니다.")
        val rooms = api.classrooms()
        val names = rooms.associate { it.id to it.name }
        val found = a.textOrNull("room")?.let { api.effectiveOccupancies(roomId(it, rooms), from, to) } ?: api.effectiveOccupanciesBetween(from, to)
        return buildJsonObject {
            put("total", found.size)
            putJsonArray("uses") {
                found.sortedWith(compareBy({ it.date }, { it.classroomId.value }, { it.startTime })).forEach { o ->
                    addJsonObject {
                        put("date", dated(o.date))
                        put("time", "${o.startTime.hm()}~${o.endTime.hm()}")
                        put("room", names[o.classroomId])
                        put("name", o.usageName)
                        put("user", o.userName)
                        put("kind", kindOf(o.usageType, o.isPending).tag)
                    }
                }
            }
        }
    }

    private fun searchUsages(json: JsonObject): JsonObject {
        val a = Arguments(json, setOf("semester", "text"))
        val semester = semester(a.text("semester"))
        val q = a.textOrNull("text")
        val names = api.classrooms().associate { it.id to it.name }
        val found = api.usagesOf(semester.id, includeCanceled = true)
            .filter { u -> q == null || listOfNotNull(u.usageName, u.userName, u.department).any { it.contains(q, ignoreCase = true) } }
        return buildJsonObject {
            put("total", found.size)
            putJsonArray("usages") {
                found.take(MAX_USAGES).forEach { u ->
                    addJsonObject {
                        put("id", u.id.value)
                        put("name", u.usageName)
                        put("user", u.userName)
                        put("department", u.department)
                        put("kind", kindOf(u.usageType, u.isPending).tag)
                        put("canceled", u.isCanceled)
                        put("period", "${u.startDate}~${u.endDate}")
                        putJsonArray("schedules") {
                            u.roomOccupancies.forEach { o ->
                                add("${o.startDate}~${o.endDate} ${o.days.sorted().joinToString("·") { dayName(it) }} ${o.startTime.hm()}~${o.endTime.hm()} ${names[o.classroomId]}")
                            }
                        }
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------------
    //  확인과 등록
    // ---------------------------------------------------------------------

    private fun review(json: JsonObject): JsonObject {
        val request = bookingRequest(json)
        val review = api.reviewBooking(request)
        val dates = review.occupancies.flatMap { it.occurrenceDates() }.toSet()
        val names = api.classrooms().associate { it.id to it.name }
        val ok = review.canRegister
        val id = if (ok) UUID.randomUUID().toString().also { synchronized(reviewed) { reviewed[it] = Reviewed(request, review) } } else null
        return buildJsonObject {
            put("can_register", ok)
            put("review_id", id)
            put("type", request.type.label)
            put("pending", request.pending)
            put("semester", api.semesters().first { it.id == request.semesterId }.name)
            put("name", request.name)
            put("user", request.user)
            put("headcount", request.headcount.toIntOrNull())
            put("total_uses", review.total)
            putJsonArray("schedules") {
                review.occupancies.forEach { o ->
                    addJsonObject {
                        put("room", names[o.classroomId])
                        put("time", "${o.startTime.hm()}~${o.endTime.hm()}")
                        putJsonArray("dates") { o.occurrenceDates().forEach { add(dated(it)) } }
                    }
                }
            }
            putJsonArray("problems") { review.problems.forEach { add(it) } }
            putJsonArray("notes") { review.notes.forEach { add(it) } }
            putJsonArray("holidays") { api.holidays().filter { it.date in dates }.forEach { add("${it.date} ${it.name}") } }
            putJsonArray("conflicts") { conflicts(review.conflicts, names) }
        }
    }

    private fun register(json: JsonObject): JsonObject {
        val id = Arguments(json, setOf("review_id")).text("review_id")
        return synchronized(reviewed) {
            val entry = reviewed[id] ?: bad("확인 번호가 없습니다. review_booking으로 다시 확인하세요.")
            entry.savedId?.let { return@synchronized registered(it, entry, already = true) }
            val now = api.reviewBooking(entry.request)
            // 파일이 잠겨 중복을 확인하지 못한 것은 내용이 바뀐 것이 아니다. 확인 번호를 남겨 다시 시도할 수 있게 한다.
            if (now.conflictCheckFailed) bad("등록하지 않았습니다. 잠시 후 같은 review_id로 다시 시도하세요. ${now.problems.joinToString(" ")}")
            if (!now.sameAs(entry.review)) {
                reviewed.remove(id)
                bad("확인한 뒤 데이터베이스의 내용이 바뀌어 등록하지 않았습니다. review_booking으로 다시 확인하고 사용자에게 보여 주세요.")
            }
            when (val result = api.saveBooking(entry.request)) {
                is SaveResult.Saved -> {
                    entry.savedId = result.value.value
                    registered(result.value.value, entry, already = false)
                }
                is SaveResult.Conflicted -> {
                    reviewed.remove(id)
                    bad("다른 일정과 겹쳐 등록하지 않았습니다. review_booking으로 다시 확인하세요.")
                }
            }
        }
    }

    private fun registered(usageId: Long, entry: Reviewed, already: Boolean) = buildJsonObject {
        put("registered", true)
        put("already_registered", already)
        put("usage_id", usageId)
        put("name", entry.request.name)
        put("total_uses", entry.review.total)
        put("message", "데스크톱 앱이 열려 있으면 곧 화면에 표시됩니다.")
    }

    private val BookingReview.canRegister get() = problems.isEmpty() && conflicts.isEmpty() && !conflictCheckFailed && occupancies.isNotEmpty()

    /** 사용자에게 보여 준 내용이 그대로인지. 새 신청의 번호는 모두 0이라 그대로 견줄 수 있다. */
    private fun BookingReview.sameAs(other: BookingReview) =
        occupancies == other.occupancies && problems == other.problems && notes == other.notes && conflicts == other.conflicts && conflictCheckFailed == other.conflictCheckFailed

    private fun bookingRequest(json: JsonObject): BookingRequest {
        val a = Arguments(
            json,
            setOf("type", "pending", "semester", "name", "user", "headcount", "applicant", "department", "contact", "memo", "applied_on", "programs", "weekly", "dates"),
        )
        val type = a.text("type").let { label -> UsageType.entries.find { it.label == label } ?: bad("없는 유형입니다: $label. 쓸 수 있는 유형: ${UsageType.entries.joinToString { it.label }}") }
        val pending = a.boolean("pending")
        if (pending && type == UsageType.BLOCK) bad("대여불가는 확정 전 예약(pending)으로 등록할 수 없습니다.")
        if (a.has("weekly") == a.has("dates")) badFormat("weekly와 dates 중 하나만 넣으세요.")
        val rooms = api.classrooms()
        val rules = a.objects("weekly", setOf("from", "to", "days", "start", "end", "rooms")).map { r ->
            BookingByWeeklyPeriodicalRule(
                days = r.days("days"), startDate = r.time("start").hm(), endDate = r.time("end").hm(),
                rooms = r.texts("rooms").map { roomId(it, rooms) }.distinct(), sinceDate = r.date("from").toString(), untilDate = r.date("to").toString(),
            )
        }
        val dates = a.objects("dates", setOf("date", "start", "end", "room")).map { d ->
            d.date("date") to BookingByEachDate(d.time("start").hm(), d.time("end").hm(), roomId(d.text("room"), rooms))
        }.groupBy({ it.first }, { it.second })
        if (rules.isEmpty() && dates.isEmpty()) bad("일정을 하나 이상 넣으세요.")
        return BookingRequest(
            type = type, pending = pending, semesterId = semester(a.text("semester")).id,
            name = a.text("name"), headcount = a.int("headcount")?.toString().orEmpty(), user = a.text("user"),
            applicant = a.textOrNull("applicant").orEmpty(), department = a.textOrNull("department").orEmpty(),
            contact = a.textOrNull("contact").orEmpty(), memo = a.textOrNull("memo").orEmpty(),
            appliedOn = a.dateOrNull("applied_on")?.toString().orEmpty(),
            weekly = rules.isNotEmpty(), rules = rules, dates = dates,
            requiredPrograms = programIds(a.texts("programs")).toSet(),
        )
    }

    // ---------------------------------------------------------------------
    //  이름 찾기와 공통 표기
    // ---------------------------------------------------------------------

    private fun semester(name: String): SemesterDTO {
        val semesters = api.semesters()
        return semesters.find { it.name == name } ?: bad("없는 학기입니다: $name. 등록된 학기: ${semesters.joinToString { it.name }}")
    }

    /** 이름이 두 캠퍼스에 다 있으면 고르지 않고 캠퍼스를 붙여 달라고 한다. */
    private fun roomId(name: String, rooms: List<ClassroomDTO>): ClassroomId {
        val found = rooms.filter { it.name == name || "${it.campus.label} ${it.name}" == name }
        return when (found.size) {
            1 -> found.single().id
            0 -> bad("없는 강의실입니다: $name. 등록된 강의실: ${rooms.joinToString { it.name }}")
            else -> bad("이름이 같은 강의실이 여럿입니다. 캠퍼스를 붙여 넣으세요: ${found.joinToString { "${it.campus.label} ${it.name}" }}")
        }
    }

    private fun programIds(names: List<String>): List<ProgramId> {
        if (names.isEmpty()) return emptyList()
        val programs = api.programs()
        return names.map { name -> programs.find { it.name.equals(name, ignoreCase = true) }?.id ?: bad("없는 프로그램입니다: $name. 등록된 프로그램: ${programs.joinToString { it.name }}") }.distinct()
    }

    private fun dated(date: LocalDate) = "$date (${dayName(date.dayOfWeek)})"

    private fun JsonArrayBuilder.room(r: ClassroomDTO) = addJsonObject {
        put("name", r.name)
        put("campus", r.campus.label)
        put("seats", r.usableSeats)
        putJsonArray("programs") { r.programs.forEach { add(it.name) } }
        r.note?.let { put("note", it) }
    }

    /** 새 신청과 겹치는 기존 신청. 아직 저장하지 않은 새 신청의 번호는 저장소에서 찾아지지 않는다. */
    private fun JsonArrayBuilder.conflicts(found: List<ConflictDTO>, rooms: Map<ClassroomId, String>) {
        val usages = found.flatMap { listOf(it.usageId1, it.usageId2) }.distinct().associateWith { api.findUsage(it) }
        found.forEach { c ->
            val first = usages[c.usageId1]
            val second = usages[c.usageId2]
            addJsonObject {
                put("date", dated(c.date))
                put("room", rooms[c.classroomId])
                if (first != null) put("with", "${first.usageName} ${c.startTime1.hm()}~${c.endTime1.hm()}")
                else if (second != null) put("with", "${second.usageName} ${c.startTime2.hm()}~${c.endTime2.hm()}")
                else put("with", "이 신청의 다른 일정")
            }
        }
    }

    internal companion object {
        private fun userGuide(json: JsonObject): JsonObject {
            val a = Arguments(json, setOf("text", "pages"))
            if (a.has("text") && a.has("pages")) badFormat("text와 pages 중 하나만 넣으세요.")
            val numbers = a.ints("pages")
            if (numbers.size > MAX_GUIDE_PAGES) bad("한 번에 읽을 수 있는 쪽은 ${MAX_GUIDE_PAGES}쪽입니다.")
            val found = if (numbers.isEmpty()) a.textOrNull("text")?.let(UserGuide::search).orEmpty()
            else numbers.distinct().map { n -> UserGuide.pages.find { it.number == n } ?: bad("설명서에 없는 쪽이거나 표지·목차입니다: $n") }
            return buildJsonObject {
                put("source", "강의실 사용관리 사용자 설명서")
                putJsonArray("pages") {
                    found.take(MAX_GUIDE_PAGES).forEach { page ->
                        addJsonObject { page.number?.let { put("page", it) }; put("title", page.title); put("text", page.text) }
                    }
                }
                // 찾은 것이 없으면 AI에서 쪽을 고를 수 있게 차례를 준다.
                putJsonArray(if (found.isEmpty()) "contents" else "more") {
                    found.drop(MAX_GUIDE_PAGES).ifEmpty { UserGuide.pages.takeIf { found.isEmpty() }.orEmpty() }.forEach { add("${it.number?.let { n -> "${n}쪽 " }.orEmpty()}${it.title}") }
                }
            }
        }

        private const val MAX_SCHEDULE_DAYS = 31
        private const val MAX_SEARCH_DAYS = 366
        private const val MAX_USAGES = 50

        private const val MAX_GUIDE_PAGES = 5

        internal val all: List<McpTool> = listOf(
            McpTool(
                "get_user_guide", "사용 설명서 찾기",
                "이 프로그램의 화면(GUI)에서 할 수 있는 기능과 하는 방법을 사용자 설명서에서 찾는다. 수정·예약 확정·취소·삭제·휴강·강의실 이동·중복 처리·설정·내보내기·단축키 등 " +
                    "이 도구들로 직접 할 수 없는 일도 나온다. text로 찾거나 pages로 쪽을 읽는다. 둘 다 없으면 차례를 준다.",
                schema("text" to text("찾을 낱말. 화면에 나오는 말로 짧게. 예: 휴강 해제"), "pages" to list(int("쪽 번호"), "읽을 쪽. 최대 ${MAX_GUIDE_PAGES}쪽")),
                summary = { a, r -> "${a.text("text").ifEmpty { if (r.count("pages") == 0) "차례" else "쪽 읽기" }}: ${r.count("pages")}쪽" },
                run = { _, a -> userGuide(a) },
            ),
            McpTool(
                "get_reference_data", "학기·강의실 정보 조회",
                "학기(기간 포함), 강의실(정원·설치 프로그램·운영 메모), 프로그램, 공휴일 목록을 조회한다. 다른 도구에는 여기 나온 이름을 그대로 쓴다.",
                schema(),
                summary = { _, _ -> "학기·강의실·프로그램·공휴일" },
                run = BookingTools::referenceData,
            ),
            McpTool(
                "find_free_rooms", "빈 강의실 찾기",
                "지정한 모든 날짜의 같은 시간에 비어 있는 강의실을 찾는다. 날짜는 dates로 나열하거나, from·to·days로 매주 반복을 지정한다.",
                schema(
                    "dates" to list(text("YYYY-MM-DD")), "from" to text("반복 시작일 YYYY-MM-DD"), "to" to text("반복 종료일 YYYY-MM-DD"), "days" to DAYS,
                    "start" to text("시작 시각 HH:MM"), "end" to text("종료 시각 HH:MM"), "headcount" to int("필요한 자리 수"),
                    "programs" to list(text("필요한 프로그램 이름")), "campus" to choice(Campus.entries.map { it.label }),
                    required = listOf("start", "end"),
                ),
                summary = { a, r -> "${r.text("first_date")}~${r.text("last_date")} 중 ${r.text("date_count")}일, ${a.text("start")}~${a.text("end")}: ${r.count("available")}곳" },
                run = BookingTools::freeRooms,
            ),
            McpTool(
                "list_schedule", "날짜별 사용 조회",
                "기간 안의 실제 사용을 날짜순으로 조회한다(휴강·일시 변경 반영, 취소된 신청 제외). 기간은 최대 ${MAX_SCHEDULE_DAYS}일이다.",
                schema(
                    "from" to text("YYYY-MM-DD"), "to" to text("YYYY-MM-DD"), "room" to text("강의실 이름. 없으면 모든 강의실"),
                    required = listOf("from", "to"),
                ),
                summary = { a, r -> "${a.text("from")}~${a.text("to")} ${a.text("room").ifEmpty { "모든 강의실" }}: ${r.text("total")}건" },
                run = BookingTools::schedule,
            ),
            McpTool(
                "search_usages", "신청 검색",
                "한 학기의 신청을 사용 이름·사용자·부서로 검색한다. 이미 등록된 신청인지 확인할 때 쓴다. 최대 ${MAX_USAGES}건을 돌려주고 전체 건수는 total에 있다.",
                schema(
                    "semester" to text("학기 이름. 예: 2026-2"), "text" to text("검색어. 없으면 전체"),
                    required = listOf("semester"),
                ),
                summary = { a, r -> "${a.text("semester")} ${a.text("text").ifEmpty { "전체" }}: ${r.text("total")}건" },
                run = BookingTools::searchUsages,
            ),
            McpTool(
                "review_booking", "등록 전 확인",
                "새 사용을 등록하기 전에 만들어질 일정, 입력 오류, 확인 사항, 중복을 확인한다. 저장하지 않는다. 등록할 수 있으면 review_id가 나온다. " +
                    "매주 반복이면 weekly, 날짜를 따로 정하면 dates 중 하나만 넣는다.",
                bookingSchema(),
                summary = { _, r -> "‘${r.text("name")}’ ${r.text("total_uses")}회: ${if (r.text("can_register") == "true") "등록 가능" else "등록 불가(중복 ${r.count("conflicts")}건, 입력 오류 ${r.count("problems")}건)"}" },
                run = BookingTools::review,
            ),
            McpTool(
                "register_booking", "사용 등록",
                "review_booking으로 확인한 내용을 그대로 등록한다. 확인 결과를 사용자에게 보여 주고 승인을 받은 뒤에만 부른다.",
                schema("review_id" to text("review_booking에서 받은 번호"), required = listOf("review_id")),
                writes = true,
                summary = { _, r -> if (r.text("already_registered") == "true") "이미 등록된 확인 번호: ‘${r.text("name")}’" else "‘${r.text("name")}’ 사용 ${r.text("total_uses")}회가 등록됨" },
                run = BookingTools::register,
            ),
        )
    }
}
