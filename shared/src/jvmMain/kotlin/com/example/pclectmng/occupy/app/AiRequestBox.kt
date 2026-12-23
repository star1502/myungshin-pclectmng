package com.example.pclectmng.occupy.app

import com.example.pclectmng.occupy.DTO.McpActivityDTO
import com.example.pclectmng.occupy.DTO.McpOutcome
import com.example.pclectmng.occupy.api.AiAnswer
import com.example.pclectmng.occupy.api.AiLimits
import com.example.pclectmng.occupy.api.AiRequest
import com.example.pclectmng.occupy.api.AiRequests
import com.example.pclectmng.occupy.api.BookingByEachDate
import com.example.pclectmng.occupy.api.BookingByWeeklyPeriodicalRule
import com.example.pclectmng.occupy.api.BookingRequest
import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.model.ProgramId
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.model.SemesterId
import com.example.pclectmng.occupy.model.UsageType
import java.io.StringReader
import java.io.StringWriter
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.util.Properties
import kotlin.io.path.extension
import kotlin.io.path.nameWithoutExtension
import kotlin.time.Clock
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/**
 * AI의 등록 요청을 MCP 서버에서 데스크톱 앱으로 건네는 폴더. MCP 서버에서는 저장하지 않고 요청만 넣는다.
 *
 *  - 요청은 `<번호>.request`, 처리 결과는 `<번호>.answer`에 적는다. 결과를 먼저 적고 요청을 지운다.
 *  - 데이터베이스 파일은 여러 PC에서 함께 쓸 수 있으므로, 요청은 데이터베이스 옆이 아니라 이 PC의 사용자 폴더에 둔다.
 *  - 앱에서 파일을 열 때 폴더를 비운다. 앱이 꺼지기 전에 들어온 요청이 나중에 갑자기 뜨지 않게 한다.
 */
class AiRequestBox(private val folder: Path = Path.of(System.getProperty("user.home"), ".pclectmng", "ai-requests")) {

    // ---- MCP 서버 ----

    fun submit(database: Path, request: AiRequest) {
        val text = request.booking.encode().apply {
            setProperty("database", database.key())
            setProperty("at", System.nanoTime().toString())
        }
        // 전하지 못하는 값이 있으면 빠진 채로 등록되지 않게 여기서 멈춘다.
        check(text.decodeBooking() == request.booking) { "전할 수 없는 값이 들어 있는 요청" }
        write(file(request.id, REQUEST), text)
    }

    /** 요청이 앱에서 처리되기를 기다리는 중인지 */
    fun isWaiting(id: String): Boolean = Files.exists(file(id, REQUEST))

    /** 처리 결과. 아직 없으면 null. [isWaiting]을 먼저 본 뒤에 불러야 그 사이에 적힌 결과를 놓치지 않는다. */
    fun answerOf(id: String): AiAnswer? = read(file(id, ANSWER))?.let { p ->
        when (p.getProperty("result")) {
            "registered" -> AiAnswer.Registered(RoomUsageId(p.getProperty("usageId").toLong()), p.getProperty("total").toInt(), p.getProperty("conflicts").toInt())
            "blocked" -> AiAnswer.Blocked(p.getProperty("reason"))
            else -> AiAnswer.Declined
        }
    }

    /** 다 읽은 결과를 지운다. */
    fun forget(id: String) {
        Files.deleteIfExists(file(id, ANSWER))
    }

    // ---- 데스크톱 앱 ----

    /** 앱에서 [database]를 열었을 때 쓴다. 그 전에 들어온 요청은 버린다. */
    fun openFor(database: Path, log: McpActivityLog): AiRequests {
        files().forEach(Files::deleteIfExists)
        return object : AiRequests {
            override fun waiting() = files().filter { it.extension == REQUEST }
                .mapNotNull { f -> runCatching { read(f)?.takeIf { it.getProperty("database") == database.key() }?.let { f to it } }.getOrNull() }
                .sortedBy { (_, p) -> p.getProperty("at").toLong() }
                .mapNotNull { (f, p) -> runCatching { AiRequest(f.nameWithoutExtension, p.decodeBooking()) }.getOrNull() }

            /**
             * MCP 서버에서 넣은 요청은 늘 읽히고 정해진 값만 들어 있다. 그렇지 않은 파일은 다른 프로그램에서 넣은 것이다.
             * 다른 파일에 보낸 요청은 이 파일의 것이 아니므로 세지 않는다.
             */
            override fun abnormal(): String? {
                val mine = files().filter { it.extension == REQUEST }.mapNotNull { f ->
                    if (runCatching { Files.size(f) }.getOrDefault(0L) > AiLimits.MAX_REQUEST_BYTES) return AiLimits.FILE
                    val p = runCatching { read(f) }.getOrElse { return AiLimits.FILE } ?: return@mapNotNull null
                    p.takeIf { it.getProperty("database") == database.key() }
                }
                if (mine.size > AiLimits.MAX_REQUESTS) return AiLimits.REQUESTS
                val broken = mine.any { p ->
                    p.stringPropertyNames().any { !KNOWN_KEY.matches(it) } || p.getProperty("at")?.toLongOrNull() == null || runCatching { p.decodeBooking() }.isFailure
                }
                return AiLimits.FILE.takeIf { broken }
            }

            override fun discardAll() {
                files().filter { it.extension == REQUEST }.forEach(Files::deleteIfExists)
            }

            override fun answer(request: AiRequest, answer: AiAnswer) {
                // 내역을 남기지 못해도 AI에는 결과를 알린다.
                val logged = runCatching { log.append(activity(request, answer)) }
                write(file(request.id, ANSWER), encode(answer))
                Files.deleteIfExists(file(request.id, REQUEST))
                logged.getOrThrow()
            }
        }
    }

    private fun activity(request: AiRequest, answer: AiAnswer): McpActivityDTO {
        val name = request.booking.name
        val (outcome, summary) = when (answer) {
            is AiAnswer.Registered -> McpOutcome.REGISTERED to "‘$name’ 사용 ${answer.total}회가 등록됨" + if (answer.conflicts > 0) " (사유 없는 중복 ${answer.conflicts}건)" else ""
            is AiAnswer.Blocked -> McpOutcome.REJECTED to "‘$name’: ${answer.reason}"
            AiAnswer.Declined -> McpOutcome.DECLINED to "‘$name’"
        }
        return McpActivityDTO(Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()), "사용 등록 요청", outcome, summary, (answer as? AiAnswer.Registered)?.usageId)
    }

    // ---- 파일 ----

    private fun file(id: String, extension: String): Path {
        require(id.matches(Regex("[A-Za-z0-9-]+"))) { "잘못된 요청 번호: $id" }
        return folder.resolve("$id.$extension")
    }

    private fun files(): List<Path> =
        if (!Files.isDirectory(folder)) emptyList()
        else Files.list(folder).use { all -> all.filter { it.extension in setOf(REQUEST, ANSWER, DRAFT) }.toList() }

    /** 읽는 쪽에서 쓰다 만 내용을 보지 않도록 다 적은 파일로 바꿔 놓는다. */
    private fun write(target: Path, content: Properties) {
        Files.createDirectories(folder)
        val draft = target.resolveSibling("${target.fileName}.$DRAFT")
        Files.writeString(draft, StringWriter().also { content.store(it, null) }.toString())
        Files.move(draft, target, REPLACE_EXISTING, ATOMIC_MOVE)
    }

    private fun read(file: Path): Properties? =
        if (!Files.exists(file)) null else Properties().apply { load(StringReader(Files.readString(file))) }

    private fun encode(answer: AiAnswer) = Properties().apply {
        when (answer) {
            is AiAnswer.Registered -> {
                setProperty("result", "registered")
                setProperty("usageId", answer.usageId.value.toString())
                setProperty("total", answer.total.toString())
                setProperty("conflicts", answer.conflicts.toString())
            }
            is AiAnswer.Blocked -> {
                setProperty("result", "blocked")
                setProperty("reason", answer.reason)
            }
            AiAnswer.Declined -> setProperty("result", "declined")
        }
    }

    private companion object {
        const val REQUEST = "request"
        const val ANSWER = "answer"
        const val DRAFT = "tmp"

        /** 요청 파일에 적는 이름([encode]). 이 밖의 이름이 있으면 MCP 서버에서 만든 파일이 아니다. */
        val KNOWN_KEY = Regex("""database|at|type|pending|semester|name|headcount|department|memo|appliedOn|weekly|from|to|programs|rule\.\d+\.(days|start|end|rooms|since|until)|date\.\d+\.(date|start|end|room)""")

        fun Path.key() = toAbsolutePath().normalize().toString()
    }
}

/** 새 신청에 쓰는 값만 옮긴다. 수정에 쓰는 값, 강의실별 배정 인원, 사용자·연락처·신청서 작성자는 AI에서 받지 않는다. */
private fun BookingRequest.encode() = Properties().also { p ->
    fun put(key: String, value: Any) = p.setProperty(key, value.toString())
    put("type", type.name)
    put("pending", pending)
    semesterId?.let { put("semester", it.value) }
    put("name", name)
    put("headcount", headcount)
    put("department", department)
    put("memo", memo)
    put("appliedOn", appliedOn)
    put("weekly", weekly)
    put("from", from)
    put("to", to)
    put("programs", requiredPrograms.joinToString(",") { it.value.toString() })
    rules.forEachIndexed { i, r ->
        put("rule.$i.days", r.days.joinToString(",") { it.name })
        put("rule.$i.start", r.startDate)
        put("rule.$i.end", r.endDate)
        put("rule.$i.rooms", r.rooms.joinToString(",") { it.value.toString() })
        r.sinceDate?.let { put("rule.$i.since", it) }
        r.untilDate?.let { put("rule.$i.until", it) }
    }
    dates.entries.flatMap { (date, uses) -> uses.map { date to it } }.forEachIndexed { i, (date, use) ->
        put("date.$i.date", date)
        put("date.$i.start", use.startDate)
        put("date.$i.end", use.endDate)
        use.room?.let { put("date.$i.room", it.value) }
    }
}

private fun Properties.decodeBooking(): BookingRequest {
    fun text(key: String) = getProperty(key) ?: error("요청에 $key 값이 없음")
    fun list(key: String) = text(key).split(',').filter { it.isNotEmpty() }
    fun count(group: String, field: String) = generateSequence(0) { it + 1 }.takeWhile { containsKey("$group.$it.$field") }
    return BookingRequest(
        type = UsageType.valueOf(text("type")), pending = text("pending").toBooleanStrict(), semesterId = getProperty("semester")?.toLong()?.let(::SemesterId),
        name = text("name"), headcount = text("headcount"), user = "", department = text("department"),
        memo = text("memo"), appliedOn = text("appliedOn"),
        weekly = text("weekly").toBooleanStrict(), from = text("from"), to = text("to"),
        rules = count("rule", "days").map { i ->
            BookingByWeeklyPeriodicalRule(
                days = list("rule.$i.days").map(DayOfWeek::valueOf).toSet(), startDate = text("rule.$i.start"), endDate = text("rule.$i.end"),
                rooms = list("rule.$i.rooms").map { ClassroomId(it.toLong()) }, sinceDate = getProperty("rule.$i.since"), untilDate = getProperty("rule.$i.until"),
            )
        }.toList(),
        dates = count("date", "date").map { i ->
            LocalDate.parse(text("date.$i.date")) to BookingByEachDate(text("date.$i.start"), text("date.$i.end"), getProperty("date.$i.room")?.toLong()?.let(::ClassroomId))
        }.toList().groupBy({ it.first }, { it.second }),
        requiredPrograms = list("programs").map { ProgramId(it.toLong()) }.toSet(),
    )
}
