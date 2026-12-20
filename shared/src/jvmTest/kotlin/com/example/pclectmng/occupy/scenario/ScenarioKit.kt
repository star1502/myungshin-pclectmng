package com.example.pclectmng.occupy.scenario

import com.example.pclectmng.occupy.service.LocalOccupyApi

import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.ClassroomProgramDTO
import com.example.pclectmng.occupy.DTO.ConflictDTO
import com.example.pclectmng.occupy.DTO.EffectiveOccupancyDTO
import com.example.pclectmng.occupy.DTO.ProgramDTO
import com.example.pclectmng.occupy.DTO.RoomOccupancyDTO
import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.model.Campus
import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.model.ExceptionType
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.format.dayName
import com.example.pclectmng.occupy.format.hm
import com.example.pclectmng.occupy.service.OccupyService
import com.example.pclectmng.occupy.seed.Semester2026_2
import com.example.pclectmng.occupy.ui.AppState
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.number
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/*
 * 시나리오 실행 도구.
 *  - 결과 기록(Sc·Check)과 results.json 쓰기
 *  - 시나리오마다 새 DB(임시 파일)를 여는 Env
 *  - 초기 데이터로 만든 DB 또는 별도로 지정한 예시 DB를 임시 폴더에 복사한 뒤 복사본만 연다.
 */

// =====================================================================
//  결과 기록
// =====================================================================

const val RUN = "실행"
const val RENDER = "화면 렌더"
const val CODE = "코드 확인"
const val NOT_RUN = "미수행"

/** 예상 결과를 쪼갠 단언 하나. [pass]가 null이면 판정할 수 없었다. */
data class Check(val claim: String, val pass: Boolean?, val actual: String, val level: String)

class Sc(val id: String, val title: String, val expected: String) {
    val steps = mutableListOf<String>()
    val observed = mutableListOf<String>()
    val checks = mutableListOf<Check>()
    val notes = mutableListOf<String>()
    var error: String? = null
    /** 단언이 하나도 없을 때(미수행·확인 불가)의 판정과 수준 */
    var fallbackVerdict: String? = null
    var fallbackLevel: String? = null

    fun step(s: String) { steps += s }
    fun obs(s: String) { observed += s }
    fun note(s: String) { notes += s }

    fun check(claim: String, pass: Boolean?, actual: Any?, level: String = RUN): Boolean? {
        checks += Check(claim, pass, actual.toString(), level)
        return pass
    }

    /** 기대값과 실제값이 같은지 */
    fun eq(claim: String, expected: Any?, actual: Any?, level: String = RUN) =
        check(claim, expected == actual, if (expected == actual) "$actual" else "$actual (기대: $expected)", level)

    fun notRun(reason: String) {
        fallbackVerdict = "미수행"; fallbackLevel = NOT_RUN; note(reason)
    }

    fun unknown(reason: String) {
        fallbackVerdict = "확인 불가"; note(reason)
    }

    val verdict: String
        get() {
            if (error != null) return "확인 불가"
            if (checks.isEmpty()) return fallbackVerdict ?: "확인 불가"
            val t = checks.count { it.pass == true }
            val f = checks.count { it.pass == false }
            val n = checks.count { it.pass == null }
            return when {
                f > 0 && t > 0 -> "부분 일치"
                f > 0 -> "불일치"
                n > 0 && t > 0 -> "부분 일치"
                n > 0 -> "확인 불가"
                else -> "일치"
            }
        }

    val level: String
        get() {
            if (checks.isEmpty()) return fallbackLevel ?: NOT_RUN
            val levels = checks.map { it.level }.toSet()
            return listOf(RUN, RENDER, CODE, NOT_RUN).first { it in levels }
        }
}

/** 지금 실행 중인 시나리오(Env를 닫을 때 최종 상태를 남기려고) */
object Current { var sc: Sc? = null }

/** 시나리오 하나를 실행한다. 예외가 나도 기록하고 다음으로 넘어간다. */
fun MutableList<Sc>.scenario(id: String, title: String, expected: String, body: Sc.() -> Unit) {
    val sc = Sc(id, title, expected)
    Current.sc = sc
    try {
        sc.body()
    } catch (e: Throwable) {
        sc.error = "${e::class.simpleName}: ${e.message}\n" + e.stackTrace.take(6).joinToString("\n") { "  at $it" }
        sc.obs("시험 실행 중 예외: ${e::class.simpleName}: ${e.message}")
    } finally {
        Current.sc = null
    }
    add(sc)
}

// =====================================================================
//  JSON(의존성 없이 직접 쓴다)
// =====================================================================

object Json {
    fun str(s: String?): String = if (s == null) "null" else buildString {
        append('"')
        for (ch in s) when (ch) {
            '"' -> append("\\\"")
            '\\' -> append("\\\\")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> if (ch < ' ') append("\\u%04x".format(ch.code)) else append(ch)
        }
        append('"')
    }

    fun arr(items: List<String>, indent: String): String =
        if (items.isEmpty()) "[]" else items.joinToString(",\n", "[\n", "\n$indent]") { "$indent  $it" }

    fun scenario(sc: Sc, indent: String = "    "): String {
        val i2 = "$indent  "
        val checks = sc.checks.map { c ->
            "{\"claim\": ${str(c.claim)}, \"pass\": ${c.pass}, \"actual\": ${str(c.actual)}, \"level\": ${str(c.level)}}"
        }
        val note = (sc.notes + listOfNotNull(sc.error?.let { "시험 실행 오류: $it" })).joinToString("\n")
        return buildString {
            append("{\n")
            append("$i2\"id\": ${str(sc.id)},\n")
            append("$i2\"title\": ${str(sc.title)},\n")
            append("$i2\"steps\": ${arr(sc.steps.map(::str), i2)},\n")
            append("$i2\"expected\": ${str(sc.expected)},\n")
            append("$i2\"observed\": ${arr(sc.observed.map(::str), i2)},\n")
            append("$i2\"checks\": ${arr(checks, i2)},\n")
            append("$i2\"verdict\": ${str(sc.verdict)},\n")
            append("$i2\"level\": ${str(sc.level)},\n")
            append("$i2\"note\": ${str(note)}\n")
            append("$indent}")
        }
    }
}

// =====================================================================
//  날짜·시간 도우미: 'M/D'는 8~12월이면 2026년, 1~2월이면 2027년(문서 규칙)
// =====================================================================

fun md(text: String): LocalDate {
    val (m, d) = text.split("/").map { it.trim().toInt() }
    return LocalDate(if (m >= 8) 2026 else 2027, m, d)
}

fun mds(vararg texts: String): List<LocalDate> = texts.map(::md)

fun hm(text: String): LocalTime = LocalTime.parse(text.padStart(5, '0'))

/** 9/1(화) */
fun LocalDate.s(): String = "${month.number}/$day(${dayName(dayOfWeek)})"

fun LocalDate.y(): String = if (year == 2026) s() else "$year/${s()}"

fun List<LocalDate>.s(): String = joinToString(", ") { it.y() }

val TUE_THU = setOf(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY)

val FAR_FROM: LocalDate = LocalDate(2026, 1, 1)
val FAR_TO: LocalDate = LocalDate(2027, 12, 31)

// =====================================================================
//  예시 DB와 학기
// =====================================================================

object Example {
    /** 문서 작성 당시의 로컬 DB는 명시적으로 대조할 때만 쓴다. */
    val external = System.getenv("SCENARIO_DB")?.takeIf { it.isNotBlank() }?.let { Path.of(it).toAbsolutePath() }
    val path: Path by lazy {
        external ?: tempDir.resolve("2026-2.db").also { file ->
            OccupyService.open(file).use { Semester2026_2.load(it) }
        }
    }

    lateinit var tempDir: Path

    /** 예시 DB를 임시 폴더로 복사한다. 원본은 열지 않는다. */
    fun copy(tag: String): Path {
        val target = Files.createTempFile(tempDir, "example-$tag-", ".db")
        Files.copy(path, target, StandardCopyOption.REPLACE_EXISTING)
        return target
    }

    /** 예시 DB 복사본에서 읽은 기준 정보(학기·강의실·프로그램·설치) */
    class Base(
        val semester: SemesterDTO,
        val rooms: List<ClassroomDTO>,
        val programs: List<ProgramDTO>,
        val installs: List<ClassroomProgramDTO>,
        val schemaNote: String,
    )

    val base: Base by lazy {
        val file = copy("base")
        OccupyService.open(file).use { db ->
            val sems = db.semesters()
            val sem = sems.single { it.name == "2026-2" }
            Base(sem, db.classrooms(), db.programs(), db.classroomPrograms(), "학기 ${sems.map { it.name }}")
        }
    }
}

// =====================================================================
//  시나리오 하나의 DB
// =====================================================================

class Env(val file: Path, val db: OccupyService, val tag: String = "", private val autoDump: Boolean = false) : AutoCloseable {
    /** 지난 예약의 상태와 신청일은 시나리오 작성일 기준으로 검사한다. */
    val today = LocalDate(2026, 12, 18)
    /** 화면에서 쓰는 창구. 화면 동작을 옮긴 드라이버에서는 저장소([db])가 아니라 이것만 호출한다. */
    val api = LocalOccupyApi(db, today = { today })
    val state = AppState(api, file) // 최근 파일 목록(사용자 설정)을 바꾸지 않도록 openLocalApp은 쓰지 않는다.

    /** 닫기 전에 이 DB의 최종 상태(모든 신청의 일정·예외·실제 배치, 중복·무시)를 지금 시나리오의 observed에 남긴다. */
    override fun close() {
        val sc = Current.sc
        db.use {
            if (autoDump && sc != null) {
                db.allUsages().forEach { u -> sc.obs("[최종 상태 $tag] ${describe(u.id)} · 실제 ${count(u.id)}회 · 배치 ${placement(u.id)}") }
                sc.obs("[최종 상태 $tag] 처리할 중복 ${db.conflicts().size}행, 무시 ${db.suppressDuplicateOccupancies().map { "${it.occupancyId1.value}-${it.occupancyId2.value} ‘${it.reason}’" }}")
            }
        }
    }

    fun rooms() = db.classrooms()

    /** 등록된 공휴일 날짜(사용 목록 Excel의 ‘주말·공휴일 사용 포함’ 칸) */
    fun holidays() = db.holidays().map { it.date }.toSet()
    fun room(name: String): ClassroomDTO = rooms().firstOrNull { it.name == name } ?: error("강의실 없음: $name")
    fun roomName(id: ClassroomId?): String = rooms().firstOrNull { it.id == id }?.name ?: "?$id"
    val semester: SemesterDTO get() = db.semesters().first { it.name == "2026-2" }

    fun usage(id: RoomUsageId): RoomUsageDTO = db.findUsage(id) ?: error("신청 없음: $id")
    fun rules(id: RoomUsageId): List<RoomOccupancyDTO> = usage(id).roomOccupancies
    fun rule(id: RoomUsageId): RoomOccupancyDTO = rules(id).single()

    /** 신청 [id]의 실제 사용(취소된 신청은 비어 있다) */
    fun eff(id: RoomUsageId, from: LocalDate = FAR_FROM, to: LocalDate = FAR_TO): List<EffectiveOccupancyDTO> =
        db.effectiveOccupanciesBetween(from, to).filter { it.usageId == id }.sortedWith(compareBy({ it.date }, { it.startTime }))

    /** 신청 [id]가 강의실 [roomName]에서 쓰는 날짜 */
    fun datesAt(id: RoomUsageId, roomName: String): List<LocalDate> {
        val r = room(roomName).id
        return eff(id).filter { it.classroomId == r }.map { it.date }
    }

    fun count(id: RoomUsageId) = eff(id).size

    /** 강의실별 날짜·시간: A: 9/1(화) 09:00–10:30, … */
    fun placement(id: RoomUsageId): String = eff(id).groupBy { roomName(it.classroomId) }.toSortedMap().entries.joinToString(" | ") { (r, list) ->
        "$r ${list.size}회: " + list.joinToString(", ") { "${it.date.y()} ${it.startTime.hm()}–${it.endTime.hm()}" + if (it.isModified) "*" else "" }
    }.ifEmpty { "(실제 사용 없음)" }

    /** 그 날짜·강의실의 실제 사용(모든 신청) */
    fun at(roomName: String, date: LocalDate): List<EffectiveOccupancyDTO> = db.effectiveOccupancies(room(roomName).id, date, date)

    fun atText(roomName: String, date: LocalDate): String =
        at(roomName, date).joinToString("; ") { "${it.usageName} ${it.startTime.hm()}–${it.endTime.hm()}" }.ifEmpty { "비어 있음" }

    /** 일정 줄과 날짜별 변경 */
    fun describe(id: RoomUsageId): String {
        val u = db.findUsage(id) ?: return "신청 $id 없음 (삭제됨)"
        val rules = u.roomOccupancies.joinToString("; ") { r ->
            "#${r.id.value} ${roomName(r.classroomId)} ${r.days.sorted().joinToString("") { dayName(it) }} ${r.startDate.y()}~${r.endDate.y()} " +
                "${r.startTime.hm()}–${r.endTime.hm()}" + r.deltas.joinToString("") { x -> " [${deltaText(x)}]" }
        }
        return "신청 ${u.id.value} ‘${u.usageName}’ ${u.usageType.label}${if (u.isPending) "·예약" else ""}${if (u.isCanceled) "·취소됨" else ""} " +
            "${u.startDate.y()}~${u.endDate.y()} 인원 ${u.headcount} · 일정 ${u.roomOccupancies.size}줄: $rules"
    }

    fun deltaText(x: com.example.pclectmng.occupy.DTO.RoomOccupancyDeltaDTO): String =
        if (x.type == ExceptionType.CANCEL) "취소 ${x.startDate.y()}${if (x.endDate != x.startDate) "~${x.endDate.y()}" else ""}"
        else "변경 ${x.startDate.y()}${if (x.endDate != x.startDate) "~${x.endDate.y()}" else ""} → " +
            listOfNotNull(x.newClassroomId?.let { roomName(it) }, x.newStartTime?.let { "시작 ${it.hm()}" }, x.newEndTime?.let { "종료 ${it.hm()}" }).joinToString(" ") +
            (x.reason?.let { " 사유 ‘$it’" } ?: "")

    fun conflictText(c: ConflictDTO): String {
        val a = db.findUsage(c.usageId1)?.usageName ?: "?"
        val b = db.findUsage(c.usageId2)?.usageName ?: "?"
        return "${roomName(c.classroomId)} ${c.date.y()} ‘$a’ ${c.startTime1.hm()}–${c.endTime1.hm()} × ‘$b’ ${c.startTime2.hm()}–${c.endTime2.hm()}"
    }

    fun usageIds(): List<RoomUsageId> = db.allUsages().map { it.id }

    /** 모든 테이블 내용(다른 연결 없이 서비스로 읽은 것): 신청·일정·예외·프로그램·무시 */
    fun snapshot(): String = buildString {
        db.allUsages().forEach { u ->
            appendLine("${u.copy(roomOccupancies = emptyList(), usingPrograms = emptyList())} programs=${u.usingPrograms.map { it.name }}")
            u.roomOccupancies.forEach { appendLine("  $it") }
        }
        appendLine("suppressions=${db.suppressDuplicateOccupancies()}")
        appendLine("installs=${db.classroomPrograms().sortedBy { it.classroomId.value * 1000 + it.programId.value }}")
    }

    companion object {
        private fun fresh(tag: String): Env {
            val file = Files.createTempFile(Example.tempDir, "sc-$tag-", ".db").also(Files::delete)
            return Env(file, OccupyService.open(file), tag, autoDump = true)
        }

        /** 공통 예제: 다른 일정이 없는 A·B·C(정원 40)와 2026-2학기(예시 DB의 학기 값) */
        fun common(tag: String = "common", capacity: Int = 40): Env = fresh(tag).also { env ->
            val sem = Example.base.semester
            env.db.insertSemester(sem.copy(id = com.example.pclectmng.occupy.model.SemesterId(0)))
            listOf("A", "B", "C").forEach { env.db.insertClassroom(ClassroomDTO(campus = Campus.CAMPUS_1, name = it, capacity = capacity, programs = emptyList())) }
            env.state.roomId = env.room("A").id
        }

        /** 빈 테스트 DB: 예시 DB의 학기·강의실·프로그램·설치 정보만 옮기고 사용은 없다(#번호 재현용). */
        fun exampleBase(tag: String = "base"): Env = fresh(tag).also { env ->
            val b = Example.base
            env.db.insertSemester(b.semester.copy(id = com.example.pclectmng.occupy.model.SemesterId(0)))
            val programs = b.programs.associate { it.id to env.db.insertProgram(ProgramDTO(name = it.name)) }
            val rooms = b.rooms.associate { it.id to env.db.insertClassroom(it.copy(id = ClassroomId(0), programs = emptyList())) }
            b.installs.forEach { cp ->
                env.db.installProgram(cp.copy(classroomId = rooms.getValue(cp.classroomId).id, programId = programs.getValue(cp.programId).id))
            }
            env.state.roomId = env.rooms().first().id
        }

        /** 예시 DB 복사본 */
        fun exampleCopy(tag: String): Env {
            val file = Example.copy(tag)
            return Env(file, OccupyService.open(file), "예시 DB 복사본 $tag")
        }

        /** 같은 파일을 여는 두 번째 창 */
        fun second(of: Env): Env = Env(of.file, OccupyService.open(of.file))
    }
}

fun <T> Env.use2(block: (Env) -> T): T = use(block)
