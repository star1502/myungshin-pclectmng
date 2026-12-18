package com.example.pclectmng.occupy.db

import com.example.pclectmng.occupy.model.ruleDates

import com.example.pclectmng.occupy.model.effectiveDates

import com.example.pclectmng.occupy.model.TargetKind

import com.example.pclectmng.occupy.model.violation

import com.example.pclectmng.occupy.model.rule

import com.example.pclectmng.occupy.model.toDayBits

import com.example.pclectmng.occupy.model.EditScope

import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.model.ExceptionType
import com.example.pclectmng.occupy.model.Campus
import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.model.EntityId
import com.example.pclectmng.occupy.model.ProgramId
import com.example.pclectmng.occupy.model.RoomOccupancyDeltaId
import com.example.pclectmng.occupy.model.RoomOccupancyId
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.model.SemesterId
import com.example.pclectmng.occupy.db.entity.ClassroomEntity
import com.example.pclectmng.occupy.db.entity.ClassroomProgramEntity
import com.example.pclectmng.occupy.db.entity.ConflictView
import com.example.pclectmng.occupy.db.entity.RoomOccupancyDeltaEntity
import com.example.pclectmng.occupy.db.entity.EffectiveOccupancyView
import com.example.pclectmng.occupy.db.entity.HolidayEntity
import com.example.pclectmng.occupy.db.entity.SuppressDuplicateOccupancyEntity
import com.example.pclectmng.occupy.db.entity.ProgramEntity
import com.example.pclectmng.occupy.db.entity.RoomOccupancyEntity
import com.example.pclectmng.occupy.db.entity.RoomUsageEntity
import com.example.pclectmng.occupy.db.entity.RoomUsageProgramEntity
import com.example.pclectmng.occupy.db.entity.SemesterEntity
import com.example.pclectmng.occupy.model.dayBitsToSet
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import org.sqlite.SQLiteConfig
import java.nio.file.Path
import java.sql.Connection
import java.sql.DriverManager
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.sql.SQLException

/** 세부내역에서 바꿀 값. null인 값은 그대로 둔다. [days]를 주면 반복 요일 전체가 그 묶음으로 바뀐다. */
data class ScheduleChange(
    val days: Set<DayOfWeek>? = null,
    val reason: String? = null,
    val classroomId: ClassroomId? = null,
    val startTime: LocalTime? = null,
    val endTime: LocalTime? = null,
) {
    init {
        require(days != null || classroomId != null || startTime != null || endTime != null) { "바꿀 값이 없습니다." }
        rule(days == null || days.isNotEmpty()) { "반복 요일을 하나 이상 골라야 합니다." }
    }

    fun applyTo(o: RoomOccupancyEntity, startDate: LocalDate = o.startDate): RoomOccupancyEntity = o.copy(
        days = days ?: o.days,
        startDate = startDate,
        classroomId = classroomId ?: o.classroomId,
        startTime = startTime ?: o.startTime,
        endTime = endTime ?: o.endTime,
    )
}

/**
 * 저장 결과.
 * 저장으로 새 중복이 생기면 경고해야 하므로, 무시 사유(overlapReason) 없이 호출했다면
 * 아무것도 저장하지 않고 [Conflicted]를 돌려준다. 사유를 넣어 다시 호출하면 저장하고 중복 쌍을 무시 처리한다.
 */
sealed interface SaveResult<out T> {
    data class Saved<T>(val value: T, val ignoredConflicts: List<ConflictView>) : SaveResult<T>
    data class Conflicted(val conflicts: List<ConflictView>) : SaveResult<Nothing>
}

/**
 * pclectmng SQLite DB 예시 커넥터(JDBC, org.xerial:sqlite-jdbc).
 *
 * - 연결 하나를 열어 두고 사용한다(SQLite는 쓰기 연결이 하나일 때 가장 단순하고 안전하다).
 * - 파일 DB는 프로그램이 끝날 때 반드시 연결을 닫는다. [close]를 부르지 못하고 끝나도
 *   (System.exit, 처리되지 않은 예외로 끝남, Ctrl+C·SIGTERM, 로그오프·시스템 종료) JVM 종료 훅이 닫는다.
 *   닫을 때 끝나지 않은 트랜잭션은 SQLite가 되돌린다.
 *   강제 종료(SIGKILL, 작업 관리자의 프로세스 끝내기)나 전원 차단처럼 JVM이 아무것도 실행하지 못하는 경우에는
 *   운영체제가 파일 핸들과 잠금을 풀고, 남은 저널은 다음에 파일을 열 때 SQLite가 되돌린다.
 * - 연결마다 foreign_keys를 켠다.
 * - DB가 비어 있으면(PRAGMA user_version = 0이고 테이블이 하나도 없음) 클래스패스의 /db/schema.sql로 스키마를 만들고,
 *   이전 버전이면 /db/migrate_<버전>.sql로 올린다. user_version = 0인데 내용이 있는 파일(다른 프로그램의 DB)은 열지 않는다.
 * - 스레드 안전하지 않다. 한 스레드(또는 Dispatchers.IO의 단일 코루틴)에서만 사용한다.
 *
 * ```
 * SqliteConnector.open(Path.of("data/pclectmng.db")).use { db ->
 *     val room = db.insertClassroom(ClassroomEntity(campus = Campus.CAMPUS_1, name = "301", capacity = 40))
 *     ...
 * }
 * ```
 */
class SqliteConnector private constructor(private val connection: Connection, private val file: Path?) : AutoCloseable {

    /** 프로그램이 [close] 없이 끝날 때 연결을 닫는다. 메모리 DB는 파일이 없으므로 null. */
    private val shutdownHook: Thread? = file?.let { Thread(::closeConnection, "pclectmng-db-close ${it.fileName}") }
    private var closed = false

    init {
        shutdownHook?.let { Runtime.getRuntime().addShutdownHook(it) }
    }

    companion object {
        const val SCHEMA_VERSION = 7

        /** 다른 프로그램이 파일을 쓰는 동안 잠금이 풀리기를 기다리는 시간(초) */
        const val BUSY_WAIT_SECONDS = 5
        private const val SCHEMA_RESOURCE = "/db/schema.sql"

        /** 파일 DB를 연다. 파일이 없으면 만들고 스키마를 생성한다. */
        fun open(file: Path): SqliteConnector = connect("jdbc:sqlite:${file.toAbsolutePath()}", file)

        /** 테스트용 메모리 DB. 연결을 닫으면 사라진다. */
        fun openInMemory(): SqliteConnector = connect("jdbc:sqlite::memory:", null)

        private fun connect(url: String, file: Path?): SqliteConnector {
            val config = SQLiteConfig().apply {
                enforceForeignKeys(true)
                setBusyTimeout(BUSY_WAIT_SECONDS * 1_000)
            }
            val connection = try {
                DriverManager.getConnection(url, config.toProperties())
            } catch (e: SQLException) {
                throw e.typed(file, BUSY_WAIT_SECONDS)
            }
            val db = try {
                SqliteConnector(connection, file)
            } catch (e: Throwable) {
                connection.close()
                throw e
            }
            return try {
                db.apply { migrate() }
            } catch (e: Throwable) {
                db.close()
                throw e
            }
        }
    }

    /** 연결을 닫는다. 여러 번 불러도 된다. 끝나지 않은 트랜잭션이 있으면 SQLite가 되돌린다. */
    override fun close() {
        shutdownHook?.let {
            try {
                Runtime.getRuntime().removeShutdownHook(it)
            } catch (_: IllegalStateException) {
                // 이미 프로그램이 끝나는 중이다. 종료 훅이 닫거나 아래에서 닫는다.
            }
        }
        closeConnection()
    }

    /** 종료 훅(다른 스레드)과 [close]에서 함께 호출되어도 한 번만 닫는다. */
    @Synchronized
    private fun closeConnection() {
        if (closed) return
        closed = true
        connection.close()
    }

    // =====================================================================
    //  스키마/트랜잭션
    // =====================================================================

    private fun migrate() {
        val version = query("PRAGMA user_version") { it.getInt(1) }.single()
        when {
            version == SCHEMA_VERSION -> Unit
            version == 0 -> {
                // user_version은 다른 프로그램이 만든 SQLite 파일에서도 대개 0이다.
                // 아무것도 없는 파일일 때만 새 DB로 보고, 그렇지 않으면 남의 파일에 테이블을 만들지 않도록 열지 않는다.
                val objects = query("SELECT count(*) FROM sqlite_master") { it.getInt(1) }.single()
                check(objects == 0) { "이 데이터베이스는 다른 프로그램이 생성했습니다." }
                transaction { runScript(SCHEMA_RESOURCE) }
            }
            // 이전 버전 DB는 /db/migrate_<다음 버전>.sql을 차례로 실행해 올린다. 각 스크립트가 user_version을 올린다.
            // 테이블을 새로 만들어 옮기는 스크립트가 있으므로 외래 키를 끈 채로 실행하고, 커밋 전에 참조가 맞는지 확인한다.
            version in 1 until SCHEMA_VERSION -> withoutForeignKeys {
                transaction {
                    try {
                        for (next in version + 1..SCHEMA_VERSION) runScript("/db/migrate_$next.sql")
                    } catch (e: SQLException) {
                        // 파일의 상태 때문에 난 실패는 그대로 두고, 스크립트가 맞지 않아 난 SQL 오류는 구조가 그 버전의 것이 아니라는 뜻이다.
                        throw e as? StorageFailure ?: StorageFailure.VersionMismatch(e, file, version)
                    }
                    val broken = query("PRAGMA foreign_key_check") { it.getString("table") }.distinct()
                    check(broken.isEmpty()) { "데이터베이스 업데이트 후 FOREIGN KEY 불일치" }
                }
            }
            else -> error("지원되지 않는 데이터베이스 스키마 버전입니다.")
        }
    }

    /**
     * 외래 키를 끈 채로 [block]을 실행하고 다시 켠다.
     * SQLite에서는 트랜잭션 안에서 foreign_keys를 바꿀 수 없으므로 트랜잭션 밖에서 불러야 한다.
     */
    private fun <T> withoutForeignKeys(block: () -> T): T {
        check(connection.autoCommit) { "트랜잭션 안에서는 외래 키를 끌 수 없습니다." }
        connection.createStatement().use { it.execute("PRAGMA foreign_keys = OFF") }
        try {
            return block()
        } finally {
            connection.createStatement().use { it.execute("PRAGMA foreign_keys = ON") }
        }
    }

    private fun runScript(resource: String) {
        val script = SqliteConnector::class.java.getResource(resource)?.readText()
            ?: error("$resource 리소스를 찾을 수 없습니다.")
        // sqlite-jdbc의 Statement.executeUpdate는 sqlite3_exec를 사용하므로 여러 문장(트리거 포함)을 한 번에 실행한다.
        typedErrors { connection.createStatement().use { it.executeUpdate(script) } }
    }

    /**
     * [block]을 하나의 트랜잭션으로 실행한다. 예외가 나면 전부 되돌린다.
     * 이미 트랜잭션 안이면 SAVEPOINT로 중첩되어, 안쪽에서 실패하면 안쪽 변경만 되돌려진다.
     */
    fun <T> transaction(block: SqliteConnector.() -> T): T {
        if (connection.autoCommit) {
            connection.autoCommit = false
            try {
                return block().also { connection.commit() }
            } catch (e: Throwable) {
                connection.rollback()
                // 커밋에서 난 잠금·입출력 오류도 갈래를 붙여 던진다.
                throw (e as? SQLException)?.typed(file, BUSY_WAIT_SECONDS) ?: e
            } finally {
                connection.autoCommit = true
            }
        }
        val savepoint = connection.setSavepoint()
        try {
            return block().also { connection.releaseSavepoint(savepoint) }
        } catch (e: Throwable) {
            connection.rollback(savepoint)
            connection.releaseSavepoint(savepoint)
            throw e
        }
    }

    // =====================================================================
    //  기준 정보: 학기/공휴일/강의실/프로그램
    // =====================================================================

    // 과거 파일의 잘못된 기간도 읽어서 고칠 수 있도록 쓰기 시점에 검사한다.
    private fun validateOrder(s: SemesterEntity) {
        rule(s.regularEndDate < s.seasonalStartDate) { "계절학기는 정규학기 종료 후 시작해야 합니다." }
        rule(s.seasonalEndDate < s.vacationStartDate) { "방학은 계절학기 종료 후 시작해야 합니다." }
    }

    fun insertSemester(s: SemesterEntity): SemesterEntity {
        validateOrder(s)
        require(s.id.value == 0L) { "이미 저장된 학기입니다: ${s.id}" }
        val id = insert(
            """INSERT INTO semester (name, regular_start_date, regular_end_date, seasonal_start_date, seasonal_end_date,
                                     vacation_start_date, vacation_end_date)
               VALUES (?, ?, ?, ?, ?, ?, ?)""",
            s.name, s.regularStartDate, s.regularEndDate, s.seasonalStartDate, s.seasonalEndDate,
            s.vacationStartDate, s.vacationEndDate,
        ) { SemesterId(it) }
        return s.copy(id = id)
    }

    fun findSemester(id: SemesterId): SemesterEntity? =
        query("SELECT * FROM semester WHERE id = ?", id) { it.toSemester() }.singleOrNull()

    fun holidays(): List<HolidayEntity> =
        query("SELECT * FROM holiday ORDER BY holiday_date") { HolidayEntity(it.date("holiday_date"), it.getString("name")) }

    /** 그 날짜에 이미 공휴일이 있으면 기본 키가 겹쳐 실패한다. */
    fun insertHoliday(h: HolidayEntity) {
        execute("INSERT INTO holiday (holiday_date, name) VALUES (?, ?)", h.holidayDate, h.name)
    }

    fun deleteHoliday(date: LocalDate) {
        found(execute("DELETE FROM holiday WHERE holiday_date = ?", date), TargetKind.HOLIDAY)
    }

    fun insertClassroom(c: ClassroomEntity): ClassroomEntity {
        require(c.id.value == 0L) { "이미 저장된 강의실입니다: ${c.id}" }
        val id = insert("INSERT INTO classroom (campus, name, capacity) VALUES (?, ?, ?)", c.campus, c.name, c.capacity) { ClassroomId(it) }
        return c.copy(id = id)
    }

    fun classrooms(campus: Campus? = null): List<ClassroomEntity> =
        query(
            "SELECT * FROM classroom WHERE ?1 IS NULL OR campus = ?1 ORDER BY campus, name",
            campus,
        ) { it.toClassroom() }

    fun insertProgram(p: ProgramEntity): ProgramEntity {
        require(p.id.value == 0L) { "이미 저장된 프로그램입니다: ${p.id}" }
        return p.copy(id = insert("INSERT INTO program (name) VALUES (?)", p.name) { ProgramId(it) })
    }

    /** 강의실에 프로그램을 설치(등록)한다. 이미 있으면 설치 정보를 덮어쓴다. */
    fun installProgram(cp: ClassroomProgramEntity) {
        execute(
            """INSERT INTO classroom_program (classroom_id, program_id, install_type, installed_on, installer_name)
               VALUES (?, ?, ?, ?, ?)
               ON CONFLICT (classroom_id, program_id) DO UPDATE SET
                   install_type = excluded.install_type,
                   installed_on = excluded.installed_on,
                   installer_name = excluded.installer_name""",
            cp.classroomId, cp.programId, cp.installType, cp.installedOn, cp.installerName,
        )
    }

    fun installedPrograms(classroomId: ClassroomId): List<Pair<ProgramEntity, ClassroomProgramEntity>> =
        query(
            """SELECT p.id, p.name, cp.*
                 FROM classroom_program cp JOIN program p ON p.id = cp.program_id
                WHERE cp.classroom_id = ?
                ORDER BY p.name""",
            classroomId,
        ) { ProgramEntity(ProgramId(it.getLong("id")), it.getString("name")) to it.toClassroomProgram() }

    /** [programIds]가 모두 설치되어 있고 정원이 [minCapacity] 이상인 강의실. 수업 입력 시 강의실 후보로 쓴다. */
    fun classroomsHavingAll(programIds: Set<ProgramId>, minCapacity: Int = 0): List<ClassroomEntity> {
        if (programIds.isEmpty()) {
            return query("SELECT * FROM classroom WHERE capacity >= ? ORDER BY campus, name", minCapacity) { it.toClassroom() }
        }
        val placeholders = programIds.joinToString(",") { "?" }
        return query(
            """SELECT c.* FROM classroom c
                WHERE c.capacity >= ?
                  AND (SELECT count(*) FROM classroom_program cp
                        WHERE cp.classroom_id = c.id AND cp.program_id IN ($placeholders)) = ?
                ORDER BY c.campus, c.name""",
            minCapacity, *programIds.toTypedArray(), programIds.size,
        ) { it.toClassroom() }
    }

    // =====================================================================
    //  수업 입력(장소사용 + 세부내역)
    // =====================================================================

    /**
     * 장소사용 1건과 세부내역들을 한 번에 저장한다. 저장된 장소사용 id를 돌려준다.
     * 새 중복이 생기면 [overlapReason]이 없을 때 저장하지 않고 [SaveResult.Conflicted]를 돌려준다.
     * ([RoomOccupancyEntity.usageId]는 무시하고 새 장소사용 id로 채운다.)
     */
    fun createUsage(
        usage: RoomUsageEntity,
        occupancies: List<RoomOccupancyEntity>,
        programIds: Set<ProgramId> = emptySet(),
        overlapReason: String? = null,
    ): SaveResult<RoomUsageId> {
        rule(usage.usageType != UsageType.BLOCK || !usage.isCanceled) { "대여불가는 취소로 등록할 수 없습니다." }
        require(usage.id.value == 0L) { "이미 저장된 장소사용입니다: ${usage.id}" }
        rule(occupancies.isNotEmpty()) { "세부내역이 하나 이상 필요합니다." }
        return saveCheckingOverlaps(overlapReason) {
            val usageId = insert(
                """INSERT INTO room_usage (usage_type, is_pending, semester_id, applied_on, headcount, usage_name,
                                           user_name, applicant_name, department, user_contact, start_date, end_date, is_canceled, memo)
                   VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""",
                usage.usageType, usage.isPending, usage.semesterId, usage.appliedOn, usage.headcount, usage.usageName,
                usage.userName, usage.applicantName, usage.department, usage.userContact, usage.startDate, usage.endDate,
                usage.isCanceled, usage.memo,
            ) { RoomUsageId(it) }
            programIds.forEach {
                execute("INSERT INTO room_usage_program (usage_id, program_id) VALUES (?, ?)", usageId, it)
            }
            occupancies.forEach { insertOccupancy(it.copy(id = RoomOccupancyId(0), usageId = usageId)) }
            usageId
        }
    }

    fun findUsage(id: RoomUsageId): RoomUsageEntity? =
        query("SELECT * FROM room_usage WHERE id = ?", id) { it.toRoomUsage() }.singleOrNull()

    fun usagesOf(semesterId: SemesterId, includeCanceled: Boolean = false): List<RoomUsageEntity> =
        query(
            "SELECT * FROM room_usage WHERE semester_id = ? AND (? OR is_canceled = 0) ORDER BY start_date, id",
            semesterId, includeCanceled,
        ) { it.toRoomUsage() }

    fun requiredProgramIds(usageId: RoomUsageId): Set<ProgramId> =
        query("SELECT program_id FROM room_usage_program WHERE usage_id = ?", usageId) { ProgramId(it.getLong(1)) }.toSet()

    /**
     * 대여불가는 취소 상태가 없으므로 삭제한다.
     * 취소한 신청은 더 겹치지 않으므로 그 신청의 일정에 걸린 중복 무시 기록도 함께 지운다.
     */
    fun cancelUsage(usageId: RoomUsageId) {
        transaction {
            if (findUsage(usageId)?.usageType == UsageType.BLOCK) deleteUsage(usageId)
            else {
                found(execute("UPDATE room_usage SET is_canceled = 1 WHERE id = ?", usageId), TargetKind.USAGE)
                execute(
                    """DELETE FROM overlap_ignore
                        WHERE occupancy_id_1 IN (SELECT id FROM room_occupancy WHERE usage_id = ?)
                           OR occupancy_id_2 IN (SELECT id FROM room_occupancy WHERE usage_id = ?)""",
                    usageId, usageId,
                )
            }
        }
    }

    fun deleteUsage(id: RoomUsageId) {
        found(execute("DELETE FROM room_usage WHERE id = ?", id), TargetKind.USAGE)
    }

    /**
     * 장소사용의 기본 정보(유형·확정 여부·신청일·인원·사용 이름·사용자·신청서 작성자·부서·연락처·메모)를 [usage]의 값으로 바꾼다.
     * [programIds]를 주면 필요한 프로그램도 그 목록으로 바꾼다.
     *
     * 학기·기간·취소 여부는 바꾸지 않는다. 기간은 세부내역에 따라 정해지고, 취소는 [cancelUsage]로 한다.
     * 기본 정보는 중복 계산에 쓰이지 않으므로 중복 검사 없이 저장한다.
     */
    fun updateUsageInfo(usage: RoomUsageEntity, programIds: Set<ProgramId>? = null) {
        require(usage.id.value != 0L) { "아직 저장되지 않은 장소사용입니다." }
        transaction {
            if (usage.usageType == UsageType.BLOCK) {
                rule(findUsage(usage.id)?.isCanceled != true &&
                    exceptionsOfUsage(usage.id).none { it.type == ExceptionType.CANCEL }) {
                    "취소 기록이 있는 신청은 대여불가로 바꿀 수 없습니다."
                }
            }
            val updated = execute(
                """UPDATE room_usage
                      SET usage_type = ?, is_pending = ?, applied_on = ?, headcount = ?, usage_name = ?,
                          user_name = ?, applicant_name = ?, department = ?, user_contact = ?, memo = ?
                    WHERE id = ?""",
                usage.usageType, usage.isPending, usage.appliedOn, usage.headcount, usage.usageName,
                usage.userName, usage.applicantName, usage.department, usage.userContact, usage.memo, usage.id,
            )
            found(updated, TargetKind.USAGE)
            if (programIds != null) {
                execute("DELETE FROM room_usage_program WHERE usage_id = ?", usage.id)
                programIds.forEach {
                    execute("INSERT INTO room_usage_program (usage_id, program_id) VALUES (?, ?)", usage.id, it)
                }
            }
        }
    }

    /** 확정 전(is_pending = 1) 장소사용을 확정한다. 이미 확정된 건은 그대로 둔다. 취소된 사용은 확정할 수 없다. */
    fun confirmUsage(usageId: RoomUsageId) {
        val usage = findUsage(usageId) ?: missing(TargetKind.USAGE)
        rule(!usage.isCanceled) { "취소된 사용은 확정할 수 없습니다: ‘${usage.usageName}’" }
        execute("UPDATE room_usage SET is_pending = 0 WHERE id = ?", usageId)
    }

    fun findOccupancy(id: RoomOccupancyId): RoomOccupancyEntity? =
        query("SELECT * FROM room_occupancy WHERE id = ?", id) { it.toRoomOccupancy() }.singleOrNull()

    fun occupanciesOf(usageId: RoomUsageId): List<RoomOccupancyEntity> =
        query("SELECT * FROM room_occupancy WHERE usage_id = ? ORDER BY start_date, instr(days, '1'), start_time, id", usageId) {
            it.toRoomOccupancy()
        }

    fun exceptionsOf(occupancyId: RoomOccupancyId): List<RoomOccupancyDeltaEntity> =
        query("SELECT * FROM room_occupancy_delta WHERE occupancy_id = ? ORDER BY start_date", occupancyId) {
            it.toOccupancyException()
        }

    /** 규칙 단위 삭제. 여러 요일도 한 규칙이며, 다른 강의실의 규칙은 유지한다. */
    fun deleteOccupancy(id: RoomOccupancyId, scope: EditScope) = transaction {
        val old = findOccupancy(id) ?: missing(TargetKind.OCCUPANCY)
        val usage = findUsage(old.usageId) ?: missing(TargetKind.USAGE)
        val last = old.occurrenceDates().last()
        when {
            scope is EditScope.Only && !old.occursOn(scope.date) -> violation("선택한 날짜에 일정이 없습니다.")
            scope is EditScope.From && scope.from > last -> violation("삭제할 일정이 없습니다.")
            scope is EditScope.Only && old.firstOccurrence != last -> {
                if (usage.usageType != UsageType.BLOCK) {
                    cancelOccurrence(id, scope.date)
                } else {
                    // 대여불가에는 CANCEL을 남기지 않고 해당 날짜를 전후 규칙에서 제외한다.
                    val date = scope.date
                    if (date < last) {
                        // 일정은 그대로이고 하루만 빠지므로, 뒤쪽 규칙에도 무시 기록을 이어 둔다.
                        splitOccupancy(old, date.plus(1, DateTimeUnit.DAY), ScheduleChange(days = old.days))?.let { divideOverlapIgnores(id, it) }
                    }
                    if (date == old.firstOccurrence) removeRule(id)
                    else shorten(id, date.minus(1, DateTimeUnit.DAY))
                }
            }
            scope is EditScope.From && scope.from > old.firstOccurrence ->
                shorten(id, scope.from.minus(1, DateTimeUnit.DAY))
            else -> removeRule(id)
        }
        val remaining = occupanciesOf(old.usageId)
        if (remaining.isEmpty()) deleteUsage(old.usageId)
        else setUsagePeriod(old.usageId, remaining.minOf { it.startDate }, remaining.maxOf { it.endDate })
    }

    /**
     * [deleteOccupancy]가 신청 자체를 없애는지: 규칙이 통째로 지워지고 그것이 신청의 마지막 규칙일 때다.
     * 규칙이 통째로 지워지는 것은 전체 삭제, 첫 사용일부터의 삭제, 한 번뿐인 일정의 하루 삭제다.
     */
    fun deleteOccupancyRemovesUsage(id: RoomOccupancyId, scope: EditScope): Boolean {
        val old = findOccupancy(id) ?: missing(TargetKind.OCCUPANCY)
        val whole = when (scope) {
            is EditScope.Only -> old.firstOccurrence == old.occurrenceDates().last()
            is EditScope.From -> scope.from <= old.firstOccurrence
            EditScope.All -> true
        }
        return whole && occupanciesOf(old.usageId).size == 1
    }

    private fun shorten(id: RoomOccupancyId, last: LocalDate) {
        execute("DELETE FROM room_occupancy_delta WHERE occupancy_id = ? AND start_date > ?", id, last)
        execute("UPDATE room_occupancy_delta SET end_date = ? WHERE occupancy_id = ? AND end_date > ?", last, id, last)
        execute("UPDATE room_occupancy SET end_date = ? WHERE id = ?", last, id)
    }

    private fun removeRule(id: RoomOccupancyId) {
        found(execute("DELETE FROM room_occupancy WHERE id = ?", id), TargetKind.OCCUPANCY)
    }

    private fun setUsagePeriod(id: RoomUsageId, start: LocalDate, end: LocalDate) {
        execute("UPDATE room_usage SET start_date = ?, end_date = ? WHERE id = ?", start, end, id)
    }

    /** 등록 양식에서 수정한 신청 전체를 저장한다. 같은 규칙 ID의 예외와 무시 이력은 유지한다. */
    fun replaceUsage(
        usage: RoomUsageEntity,
        rules: List<RoomOccupancyEntity>,
        programs: Set<ProgramId>,
        overlapReason: String? = null,
    ): SaveResult<RoomUsageId> = saveCheckingOverlaps(overlapReason) {
        val old = findUsage(usage.id) ?: missing(TargetKind.USAGE)
        rule(!old.isCanceled || usage.usageType != UsageType.BLOCK) { "취소된 신청을 대여불가로 변경할 수 없습니다." }
        rule(rules.isNotEmpty()) { "일정이 하나 이상 필요합니다." }
        val existing = occupanciesOf(old.id).associateBy { it.id }
        val retained = rules.map { it.id }.filter { it.value != 0L }
        rule(retained.distinct().size == retained.size && existing.keys.containsAll(retained)) { "신청이 변경되었습니다. 다시 열어 주세요." }
        val start = rules.minOf { it.startDate }
        val end = rules.maxOf { it.endDate }
        setUsagePeriod(old.id, minOf(start, old.startDate), maxOf(end, old.endDate))
        updateUsageInfo(usage, programs)
        execute("UPDATE room_usage SET semester_id = ? WHERE id = ?", usage.semesterId, old.id)
        (existing.keys - retained.toSet()).forEach(::removeRule)
        rules.forEach { r ->
            val rule = r.copy(usageId = old.id)
            if (rule.id.value == 0L) insertOccupancy(rule)
            else if (rule != existing.getValue(rule.id)) {
                val before = existing.getValue(rule.id)
                for (x in exceptionsOf(rule.id)) {
                    val from = maxOf(x.startDate, rule.startDate)
                    val to = minOf(x.endDate, rule.endDate)
                    if (from > to || rule.days.intersect(before.days).none {
                            com.example.pclectmng.occupy.model.firstOnOrAfter(from, it) <= to
                        }) {
                        execute("DELETE FROM room_occupancy_delta WHERE id = ?", x.id)
                    } else if (x.startDate != from || x.endDate != to) {
                        execute("UPDATE room_occupancy_delta SET start_date = ?, end_date = ? WHERE id = ?", from, to, x.id)
                    }
                }
                updateOccupancy(rule)
            }
        }
        setUsagePeriod(old.id, start, end)
        old.id
    }

    fun previewReplacement(usage: RoomUsageEntity, rules: List<RoomOccupancyEntity>, programs: Set<ProgramId>): List<ConflictView> {
        var found = emptyList<ConflictView>()
        try {
            transaction {
                found = (replaceUsage(usage, rules, programs) as? SaveResult.Conflicted)?.conflicts.orEmpty()
                throw PreviewRollback()
            }
        } catch (_: PreviewRollback) {
        }
        return found
    }

    /** 장소사용 [usageId]의 모든 세부내역에 걸린 예외. */
    fun exceptionsOfUsage(usageId: RoomUsageId): List<RoomOccupancyDeltaEntity> =
        query(
            """SELECT x.* FROM room_occupancy_delta x JOIN room_occupancy o ON o.id = x.occupancy_id
                WHERE o.usage_id = ? ORDER BY x.start_date, x.id""",
            usageId,
        ) { it.toOccupancyException() }

    fun allExceptions(): List<RoomOccupancyDeltaEntity> =
        query("SELECT * FROM room_occupancy_delta ORDER BY start_date, id") { it.toOccupancyException() }

    /** 장소사용 [usageId]에 필요한 프로그램(이름순). */
    fun requiredPrograms(usageId: RoomUsageId): List<ProgramEntity> =
        query(
            """SELECT p.* FROM room_usage_program up JOIN program p ON p.id = up.program_id
                WHERE up.usage_id = ? ORDER BY p.name""",
            usageId,
        ) { ProgramEntity(ProgramId(it.getLong("id")), it.getString("name")) }

    // =====================================================================
    //  강의실 사용 수정(모든 건 / 특정일 이후 / 특정 날짜만) + 취소
    // =====================================================================

    /**
     * 세부내역 [occupancyId]를 [scope] 범위에서 [change]대로 바꾼다.
     *
     * - [EditScope.All]:   규칙 자체를 UPDATE. 기존 예외·중복 무시 기록은 유지된다.
     * - [EditScope.From]:  규칙을 from 전날까지로 줄이고 from부터의 새 규칙을 만든다.
     *                      from 이후의 예외는 새 규칙으로 옮긴다. 중복 무시 기록은 옮기지 않으므로 새 규칙의 중복은 다시 경고된다.
     *                      from 이전에 사용 날짜가 없으면 [EditScope.All]과 같다.
     * - [EditScope.Only]:  그 날짜의 사용분을 ‘규칙의 값 + [change]’로 만드는 MODIFY 예외를 둔다.
     *                      그 날짜에 이미 예외(변경·취소)가 있으면 새 예외가 대신한다. [change]는 규칙의 값을 기준으로 적는다.
     *                      요일은 바꿀 수 없다(취소 후 새 세부내역 추가).
     */
    fun editOccupancy(
        occupancyId: RoomOccupancyId,
        scope: EditScope,
        change: ScheduleChange,
        overlapReason: String? = null,
        alignModified: Boolean = false,
        resetFirst: Boolean = false,
    ): SaveResult<Unit> = saveCheckingOverlaps<Unit>(overlapReason) {
        val old = findOccupancy(occupancyId) ?: missing(TargetKind.OCCUPANCY)
        when (scope) {
            EditScope.All -> {
                if (alignModified) execute("DELETE FROM room_occupancy_delta WHERE occupancy_id = ? AND exception_type = 'MODIFY'", old.id)
                updateOccupancy(change.applyTo(old))
            }
            is EditScope.From -> {
                if (resetFirst && old.occursOn(scope.from)) clearExceptionOn(old, scope.from)
                splitOccupancy(old, scope.from, change)
            }
            is EditScope.Only -> {
                rule(change.days == null) { "하루치 변경으로는 요일을 옮길 수 없습니다. 그 날짜를 취소하고 새 세부내역을 추가하세요." }
                rule(change.classroomId == null || (change.startTime == null && change.endTime == null)) {
                    "하루만 변경할 때는 시간과 강의실 중 하나만 변경할 수 있습니다."
                }
                clearExceptionOn(old, scope.date)
                insertException(
                    RoomOccupancyDeltaEntity.modify(
                        occupancyId = occupancyId,
                        startDate = scope.date,
                        newStartTime = change.startTime,
                        newEndTime = change.endTime,
                        newClassroomId = change.classroomId,
                    ).copy(reason = change.reason),
                )
            }
        }
    }

    /**
     * 기간 단위 예외를 추가한다(예: 시험 주간 전체 취소, 공사 기간 동안 다른 강의실 사용).
     * 기간은 세부내역 기간 안이어야 하고, 같은 세부내역의 다른 예외와 겹칠 수 없다(트리거).
     */
    fun addException(x: RoomOccupancyDeltaEntity, overlapReason: String? = null): SaveResult<RoomOccupancyDeltaId> {
        require(x.id.value == 0L) { "이미 저장된 예외입니다: ${x.id}" }
        return saveCheckingOverlaps(overlapReason) {
            if (x.type == ExceptionType.CANCEL) {
                val target = findOccupancy(x.occupancyId) ?: missing(TargetKind.OCCUPANCY)
                rule(findUsage(target.usageId)?.usageType != UsageType.BLOCK) { "대여불가는 취소할 수 없습니다." }
            }
            insertException(x)
        }
    }

    /** 세부내역 [occupancyId]의 [date] 하루 사용분을 취소한다. 그 날짜에 이미 예외(변경)가 있으면 취소가 대신한다. */
    fun cancelOccurrence(occupancyId: RoomOccupancyId, date: LocalDate) {
        transaction {
            val occupancy = findOccupancy(occupancyId) ?: missing(TargetKind.OCCUPANCY)
            rule(findUsage(occupancy.usageId)?.usageType != UsageType.BLOCK) { "대여불가는 취소할 수 없습니다." }
            clearExceptionOn(occupancy, date)
            insertException(RoomOccupancyDeltaEntity.cancel(occupancyId, date))
        }
    }

    /**
     * 세부내역 [occupancyId]의 [date] 하루를 규칙대로 되돌린다. 그 날짜에 걸린 예외(변경·취소)를 걷는다. 예외가 없으면 그대로 둔다.
     *
     * 되돌린 시간이 그 날짜에 이미 ‘처리할 중복’으로 올라 있는 상대와 여전히 겹쳐도 새 중복으로 보지 않는다.
     * 그 중복은 되돌린 뒤에도 처리할 중복에 남으므로, 시간 변경을 걷은 다음 강의실을 옮기는 순서로 풀 수 있다.
     * 그날 겹치지 않던 상대나 무시해 둔 상대와 겹치면 다른 저장과 같이 사유가 있어야 한다.
     */
    fun restoreOccurrence(occupancyId: RoomOccupancyId, date: LocalDate, overlapReason: String? = null) =
        saveCheckingOverlaps<Unit>(overlapReason, keepUnresolved = true) {
            val occupancy = findOccupancy(occupancyId) ?: missing(TargetKind.OCCUPANCY)
            clearExceptionOn(occupancy, date)
        }

    fun deleteException(exceptionId: RoomOccupancyDeltaId) = saveCheckingOverlaps<Unit>(null) {
        found(execute("DELETE FROM room_occupancy_delta WHERE id = ?", exceptionId), TargetKind.DATE_CHANGE)
    }

    /**
     * [date] 하루를 예외가 없는 날로 만든다. 하루치 변경·취소가 그 날짜의 기존 예외를 대신할 수 있게 먼저 부른다.
     * 그 날짜만의 예외는 지우고, 기간 예외는 [date] 하루만 빼고 앞뒤로 나눠 다른 날짜의 예외는 그대로 둔다.
     */
    private fun clearExceptionOn(occupancy: RoomOccupancyEntity, date: LocalDate) {
        require(occupancy.occursOn(date)) { "$date 은(는) 세부내역 ${occupancy.id} 의 사용 날짜가 아닙니다." }
        val x = exceptionsOf(occupancy.id).firstOrNull { date >= it.startDate && date <= it.endDate } ?: return
        val dayBefore = date.minus(1, DateTimeUnit.DAY)
        val dayAfter = date.plus(1, DateTimeUnit.DAY)
        when {
            x.startDate == date && x.endDate == date -> execute("DELETE FROM room_occupancy_delta WHERE id = ?", x.id)
            x.startDate == date -> execute("UPDATE room_occupancy_delta SET start_date = ? WHERE id = ?", dayAfter, x.id)
            x.endDate == date -> execute("UPDATE room_occupancy_delta SET end_date = ? WHERE id = ?", dayBefore, x.id)
            else -> {
                execute("UPDATE room_occupancy_delta SET end_date = ? WHERE id = ?", dayBefore, x.id)
                insertException(x.copy(id = RoomOccupancyDeltaId(0), startDate = dayAfter))
            }
        }
    }

    /**
     * [old]를 [from] 전날까지로 줄이고 [from]부터는 [change]를 적용한 새 규칙으로 나눈다. 반환값은 새 규칙의 ID다.
     * [from]이 첫 사용일 이전이면 나누지 않고 [old]에 [change]를 적용하며, 이때는 null이 반환된다.
     * 중복 무시 기록은 새 규칙으로 옮기지 않는다.
     */
    private fun splitOccupancy(old: RoomOccupancyEntity, from: LocalDate, change: ScheduleChange): RoomOccupancyId? {
        require(from <= old.endDate) { "$from 은(는) 세부내역 종료일(${old.endDate}) 이후입니다." }
        if (from <= old.firstOccurrence) {
            updateOccupancy(change.applyTo(old))
            return null
        }
        val dayBefore = from.minus(1, DateTimeUnit.DAY)
        // 1) from부터의 새 규칙(트리거가 예외 기간을 검사하므로 새 규칙을 먼저 만든다)
        val newId = insertOccupancy(change.applyTo(old, startDate = from))
        // 2) 예외를 기간에 맞게 나누거나 옮긴다.
        for (x in exceptionsOf(old.id)) {
            when {
                x.endDate < from -> Unit
                x.startDate >= from -> execute("UPDATE room_occupancy_delta SET occupancy_id = ? WHERE id = ?", newId, x.id)
                else -> {
                    execute("UPDATE room_occupancy_delta SET end_date = ? WHERE id = ?", dayBefore, x.id)
                    insertException(x.copy(id = RoomOccupancyDeltaId(0), occupancyId = newId, startDate = from))
                }
            }
        }
        // 3) 기존 규칙을 from 전날까지로 줄인다.
        execute("UPDATE room_occupancy SET end_date = ? WHERE id = ?", dayBefore, old.id)
        return newId
    }

    /** [from]의 중복 무시 기록 가운데 [to]와 실제로 겹치는 상대의 것만 같은 사유로 [to]에도 남긴다. */
    private fun divideOverlapIgnores(from: RoomOccupancyId, to: RoomOccupancyId) {
        val overlapping = overlaps().mapNotNull {
            when (to) {
                it.occupancyId1 -> it.occupancyId2
                it.occupancyId2 -> it.occupancyId1
                else -> null
            }
        }.toSet()
        for (ig in overlapIgnores()) {
            val partner = when (from) {
                ig.occupancyId1 -> ig.occupancyId2
                ig.occupancyId2 -> ig.occupancyId1
                else -> continue
            }
            if (partner in overlapping) ignoreOverlap(SuppressDuplicateOccupancyEntity.of(to, partner, ig.reason))
        }
    }

    private fun insertOccupancy(o: RoomOccupancyEntity): RoomOccupancyId = insert(
        """INSERT INTO room_occupancy (usage_id, days, start_date, end_date, classroom_id, start_time, end_time)
           VALUES (?, ?, ?, ?, ?, ?, ?)""",
        o.usageId, o.days.toDayBits(), o.startDate, o.endDate, o.classroomId, o.startTime, o.endTime,
    ) { RoomOccupancyId(it) }

    private fun updateOccupancy(o: RoomOccupancyEntity) {
        execute(
            """UPDATE room_occupancy
                  SET usage_id = ?, days = ?, start_date = ?, end_date = ?, classroom_id = ?, start_time = ?, end_time = ?
                WHERE id = ?""",
            o.usageId, o.days.toDayBits(), o.startDate, o.endDate, o.classroomId, o.startTime, o.endTime, o.id,
        )
    }

    private fun insertException(x: RoomOccupancyDeltaEntity): RoomOccupancyDeltaId = insert(
        """INSERT INTO room_occupancy_delta (occupancy_id, exception_type, start_date, end_date,
                                            new_start_time, new_end_time, new_classroom_id, reason)
           VALUES (?, ?, ?, ?, ?, ?, ?, ?)""",
        x.occupancyId, x.type, x.startDate, x.endDate, x.newStartTime, x.newEndTime, x.newClassroomId, x.reason,
    ) { RoomOccupancyDeltaId(it) }

    // =====================================================================
    //  사용현황/중복
    // =====================================================================

    /**
     * 취소되지 않은 모든 신청의 실제 사용(날짜 → 시작 시각 → 세부내역순). [from]~[to]를 주면 그 기간만 펼친다.
     * 규칙을 날짜로 펼치고 예외를 적용하는 일은 화면용 계산과 같은 [effectiveDates]에서 한다.
     * (스키마의 뷰 v_effective_occupancy·v_overlap·v_conflict는 같은 내용을 SQL로 볼 수 있게 남겨 둔 것이고, 앱에서는 읽지 않는다.)
     */
    private fun effective(from: LocalDate? = null, to: LocalDate? = null): List<EffectiveOccupancyView> {
        val usages = query("SELECT * FROM room_usage WHERE is_canceled = 0") { it.toRoomUsage() }.associateBy { it.id }
        val exceptions = allExceptions().groupBy { it.occupancyId }
        return allOccupancies().flatMap { o ->
            val u = usages[o.usageId] ?: return@flatMap emptyList()
            effectiveDates(
                ruleDates(o.days, o.startDate, o.endDate, from, to),
                exceptions[o.id].orEmpty(), { it.startDate..it.endDate }, { it.type == ExceptionType.CANCEL },
            ).map { (date, x) ->
                EffectiveOccupancyView(
                    occupancyId = o.id, usageId = u.id, date = date,
                    classroomId = x?.newClassroomId ?: o.classroomId, startTime = x?.newStartTime ?: o.startTime, endTime = x?.newEndTime ?: o.endTime,
                    exceptionId = x?.id, usageType = u.usageType, usageName = u.usageName, userName = u.userName,
                    department = u.department, headcount = u.headcount, isPending = u.isPending,
                )
            }.toList()
        }.sortedWith(compareBy({ it.date }, { it.startTime }, { it.occupancyId }))
    }

    /**
     * 같은 강의실·같은 날짜에 시간이 조금이라도 겹치는 실제 사용의 쌍(무시한 쌍 포함).
     * 날짜 → 강의실 → 세부내역순이고, 쌍은 항상 occupancyId1 < occupancyId2다. 끝 시각이 다음의 시작 시각과 같으면 겹치지 않는다.
     */
    private fun overlaps(from: LocalDate? = null, to: LocalDate? = null): List<ConflictView> =
        effective(from, to).groupBy { it.classroomId to it.date }.values.flatMap { sameRoomAndDay ->
            val uses = sameRoomAndDay.sortedBy { it.occupancyId }
            uses.flatMapIndexed { i, a ->
                uses.drop(i + 1).filter { b -> b.occupancyId > a.occupancyId && b.startTime < a.endTime && a.startTime < b.endTime }.map { b ->
                    ConflictView(a.classroomId, a.date, a.occupancyId, a.usageId, a.startTime, a.endTime, b.occupancyId, b.usageId, b.startTime, b.endTime)
                }
            }
        }.sortedWith(compareBy({ it.date }, { it.classroomId.value }, { it.occupancyId1 }, { it.occupancyId2 }))

    /** [classroomId] 강의실의 [from]~[to] 실제 사용분(예외 적용, 취소 제외). 사용현황표의 원본 데이터. */
    fun effectiveOccupancies(classroomId: ClassroomId, from: LocalDate, to: LocalDate): List<EffectiveOccupancyView> =
        effective(from, to).filter { it.classroomId == classroomId }

    /** [anyDayInWeek]가 속한 주(월~일)의 사용분(주간 사용현황표). */
    fun weekEffectiveOccupancies(classroomId: ClassroomId, anyDayInWeek: LocalDate): List<EffectiveOccupancyView> {
        val monday = anyDayInWeek.minus(anyDayInWeek.dayOfWeek.isoDayNumber - 1, DateTimeUnit.DAY)
        return effectiveOccupancies(classroomId, monday, monday.plus(6, DateTimeUnit.DAY))
    }

    /** 무시 처리되지 않은 중복. 인자를 주면 그 강의실/기간으로 좁힌다. */
    fun conflicts(classroomId: ClassroomId? = null, from: LocalDate? = null, to: LocalDate? = null): List<ConflictView> {
        val ignored = overlapIgnores().map { it.occupancyId1 to it.occupancyId2 }.toSet()
        return overlaps(from, to).filter { (classroomId == null || it.classroomId == classroomId) && (it.occupancyId1 to it.occupancyId2) !in ignored }
    }

    /** 두 세부내역의 중복 경고를 사유와 함께 무시한다. */
    fun ignoreOverlap(ignore: SuppressDuplicateOccupancyEntity) {
        execute(
            """INSERT INTO overlap_ignore (occupancy_id_1, occupancy_id_2, reason) VALUES (?, ?, ?)
               ON CONFLICT (occupancy_id_1, occupancy_id_2) DO UPDATE SET reason = excluded.reason""",
            ignore.occupancyId1, ignore.occupancyId2, ignore.reason,
        )
    }

    fun overlapIgnores(): List<SuppressDuplicateOccupancyEntity> =
        query("SELECT * FROM overlap_ignore ORDER BY occupancy_id_1, occupancy_id_2") {
            SuppressDuplicateOccupancyEntity(RoomOccupancyId(it.getLong("occupancy_id_1")), RoomOccupancyId(it.getLong("occupancy_id_2")), it.getString("reason"))
        }

    // 무시된 두 규칙도 다른 날짜 또는 시간에 새로 겹치면 다시 검토한다.
    fun allOverlaps(): List<ConflictView> = overlaps()

    /**
     * [block]을 트랜잭션으로 실행하고, 실행 전에 없던 중복이 생겼는지 본다.
     * 새 중복이 있는데 [overlapReason]이 없으면 되돌리고 [SaveResult.Conflicted],
     * 사유가 있으면 새 중복 쌍을 모두 그 사유로 무시 처리하고 [SaveResult.Saved].
     *
     * 같은 쌍이 같은 날짜에 겹치더라도 시간이 달라지면 새 중복으로 본다(무시해 둔 쌍도 다시 검토하도록).
     * [keepUnresolved]를 켜면 실행 전에 무시되지 않은 중복이던 쌍·날짜는 시간이 달라져도 새 중복으로 보지 않는다.
     */
    private fun <T> saveCheckingOverlaps(overlapReason: String?, keepUnresolved: Boolean = false, block: () -> T): SaveResult<T> {
        rule(overlapReason == null || overlapReason.isNotBlank()) { "무시 사유가 비어 있습니다." }
        return try {
            transaction {
                val before = allOverlaps().toSet()
                val unresolved = if (keepUnresolved) conflicts().map { it.pairOnDate() }.toSet() else emptySet()
                val value = block()
                val introduced = allOverlaps().filterNot { it in before || it.pairOnDate() in unresolved }
                if (introduced.isNotEmpty()) {
                    if (overlapReason == null) throw OverlapDetected(introduced)
                    introduced.map { it.occupancyId1 to it.occupancyId2 }.distinct().forEach { (a, b) ->
                        ignoreOverlap(SuppressDuplicateOccupancyEntity(a, b, overlapReason))
                    }
                }
                SaveResult.Saved(value, introduced)
            }
        } catch (e: OverlapDetected) {
            SaveResult.Conflicted(e.conflicts)
        }
    }

    private class OverlapDetected(val conflicts: List<ConflictView>) : RuntimeException(null, null, false, false)

    /** 시간을 뺀 중복의 정체: 어느 강의실에서 어느 날짜에 어느 두 세부내역이 겹치는지 */
    private fun ConflictView.pairOnDate() = listOf(classroomId, date, occupancyId1, occupancyId2)

    // =====================================================================
    //  화면용 목록·수정(설정 화면, 사용 목록, 전체 현황)
    // =====================================================================

    fun semesters(): List<SemesterEntity> =
        query("SELECT * FROM semester ORDER BY regular_start_date DESC") { it.toSemester() }

    fun updateSemester(s: SemesterEntity) {
        validateOrder(s)
        found(
            execute(
                """UPDATE semester SET name = ?, regular_start_date = ?, regular_end_date = ?, seasonal_start_date = ?,
                          seasonal_end_date = ?, vacation_start_date = ?, vacation_end_date = ?
                    WHERE id = ?""",
                s.name, s.regularStartDate, s.regularEndDate, s.seasonalStartDate, s.seasonalEndDate,
                s.vacationStartDate, s.vacationEndDate, s.id,
            ),
            TargetKind.SEMESTER,
        )
    }

    /** 사용이 남아 있으면 FK(RESTRICT) 때문에 실패한다. */
    fun deleteSemester(id: SemesterId) {
        found(execute("DELETE FROM semester WHERE id = ?", id), TargetKind.SEMESTER)
    }

    fun updateClassroom(c: ClassroomEntity) {
        found(execute("UPDATE classroom SET campus = ?, name = ?, capacity = ? WHERE id = ?", c.campus, c.name, c.capacity, c.id), TargetKind.CLASSROOM)
    }

    /** 일정이 남아 있으면 FK(RESTRICT) 때문에 실패한다. */
    fun deleteClassroom(id: ClassroomId) {
        found(execute("DELETE FROM classroom WHERE id = ?", id), TargetKind.CLASSROOM)
    }

    fun programs(): List<ProgramEntity> = query("SELECT * FROM program ORDER BY name") { ProgramEntity(ProgramId(it.getLong("id")), it.getString("name")) }

    fun renameProgram(id: ProgramId, name: String) {
        found(execute("UPDATE program SET name = ? WHERE id = ?", ProgramEntity(id, name).name, id), TargetKind.PROGRAM)
    }

    fun deleteProgram(id: ProgramId) {
        found(execute("DELETE FROM program WHERE id = ?", id), TargetKind.PROGRAM)
    }

    fun uninstallProgram(classroomId: ClassroomId, programId: ProgramId) {
        execute("DELETE FROM classroom_program WHERE classroom_id = ? AND program_id = ?", classroomId, programId)
    }

    fun classroomPrograms(): List<ClassroomProgramEntity> = query("SELECT * FROM classroom_program") { it.toClassroomProgram() }

    fun usagePrograms(): List<RoomUsageProgramEntity> =
        query("SELECT * FROM room_usage_program") { RoomUsageProgramEntity(RoomUsageId(it.getLong("usage_id")), ProgramId(it.getLong("program_id"))) }

    fun allOccupancies(): List<RoomOccupancyEntity> = query("SELECT * FROM room_occupancy ORDER BY id") { it.toRoomOccupancy() }

    /** 모든 강의실의 [from]~[to] 실제 사용분. */
    fun effectiveOccupanciesBetween(from: LocalDate, to: LocalDate): List<EffectiveOccupancyView> =
        effective(from, to)

    fun unignoreOverlap(occupancyIdA: RoomOccupancyId, occupancyIdB: RoomOccupancyId) {
        found(
            execute(
                "DELETE FROM overlap_ignore WHERE occupancy_id_1 = ? AND occupancy_id_2 = ?",
                minOf(occupancyIdA, occupancyIdB), maxOf(occupancyIdA, occupancyIdB),
            ),
            TargetKind.OVERLAP_IGNORE,
        )
    }

    /** 등록하기 전에 생길 중복을 미리 본다. 아무것도 저장하지 않는다. */
    fun previewUsageConflicts(usage: RoomUsageEntity, occupancies: List<RoomOccupancyEntity>): List<ConflictView> {
        var found = emptyList<ConflictView>()
        try {
            transaction {
                found = (createUsage(usage, occupancies) as? SaveResult.Conflicted)?.conflicts.orEmpty()
                throw PreviewRollback()
            }
        } catch (_: PreviewRollback) {
        }
        return found
    }

    private class PreviewRollback : RuntimeException(null, null, false, false)

    // =====================================================================
    //  JDBC 도우미
    // =====================================================================

    private fun <T> query(sql: String, vararg args: Any?, map: (ResultSet) -> T): List<T> = typedErrors {
        connection.prepareStatement(sql).use { statement ->
            statement.bind(args)
            statement.executeQuery().use { rs -> buildList { while (rs.next()) add(map(rs)) } }
        }
    }

    /** 고치거나 지운 행이 없으면 대상이 없는 것이다. 조용히 넘어가지 않고 [MissingTargetException]으로 알린다. */
    private fun found(changed: Int, kind: TargetKind) {
        if (changed == 0) missing(kind)
    }

    /** 찾는 대상이 없다. */
    private fun missing(kind: TargetKind): Nothing = throw MissingTargetException(kind)

    private fun execute(sql: String, vararg args: Any?): Int = typedErrors {
        connection.prepareStatement(sql).use { statement ->
            statement.bind(args)
            statement.executeUpdate()
        }
    }

    /** 제약 위반을 [ConstraintViolation]으로, 파일의 상태 때문에 난 실패를 [StorageFailure]로 바꿔 던진다. */
    private inline fun <T> typedErrors(block: () -> T): T =
        try {
            block()
        } catch (e: SQLException) {
            throw e.typed(file, BUSY_WAIT_SECONDS)
        }

    /** INSERT … RETURNING id를 실행하고, 새 행 id를 [id]로 감싸 돌려준다. */
    private fun <I : EntityId> insert(sql: String, vararg args: Any?, id: (Long) -> I): I =
        id(query("$sql RETURNING id", *args) { it.getLong(1) }.single())

    /** Kotlin 값을 schema.sql의 표기 규칙대로 바인딩한다. */
    private fun PreparedStatement.bind(args: Array<out Any?>) {
        args.forEachIndexed { i, arg ->
            val index = i + 1
            when (arg) {
                null -> setObject(index, null)
                is Long -> setLong(index, arg)
                is EntityId -> setLong(index, arg.value)
                is Int -> setInt(index, arg)
                is String -> setString(index, arg)
                is Boolean -> setInt(index, if (arg) 1 else 0)
                is LocalDate -> setString(index, arg.toString())                    // YYYY-MM-DD
                is LocalTime -> setString(index, arg.toHhMm())                       // HH:MM
                is Enum<*> -> setString(index, arg.name)
                else -> throw IllegalArgumentException("바인딩할 수 없는 타입: ${arg::class}")
            }
        }
    }
}

// =========================================================================
//  ResultSet → 엔티티
// =========================================================================

private fun LocalTime.toHhMm(): String = "%02d:%02d".format(hour, minute)

private fun ResultSet.date(column: String): LocalDate = LocalDate.parse(getString(column))
private fun ResultSet.dateOrNull(column: String): LocalDate? = getString(column)?.let { LocalDate.parse(it) }
private fun ResultSet.time(column: String): LocalTime = LocalTime.parse(getString(column))
private fun ResultSet.timeOrNull(column: String): LocalTime? = getString(column)?.let { LocalTime.parse(it) }
private fun ResultSet.longOrNull(column: String): Long? = getLong(column).takeUnless { wasNull() }
private fun ResultSet.bool(column: String): Boolean = getInt(column) != 0
private inline fun <reified E : Enum<E>> ResultSet.enum(column: String): E = enumValueOf(getString(column))

private fun ResultSet.toSemester() = SemesterEntity(
    id = SemesterId(getLong("id")),
    name = getString("name"),
    regularStartDate = date("regular_start_date"),
    regularEndDate = date("regular_end_date"),
    seasonalStartDate = date("seasonal_start_date"),
    seasonalEndDate = date("seasonal_end_date"),
    vacationStartDate = date("vacation_start_date"),
    vacationEndDate = date("vacation_end_date"),
)

private fun ResultSet.toClassroom() = ClassroomEntity(
    id = ClassroomId(getLong("id")),
    campus = enum("campus"),
    name = getString("name"),
    capacity = getInt("capacity"),
)

private fun ResultSet.toClassroomProgram() = ClassroomProgramEntity(
    classroomId = ClassroomId(getLong("classroom_id")),
    programId = ProgramId(getLong("program_id")),
    installType = enum("install_type"),
    installedOn = dateOrNull("installed_on"),
    installerName = getString("installer_name"),
)

private fun ResultSet.toRoomUsage() = RoomUsageEntity(
    id = RoomUsageId(getLong("id")),
    usageType = enum("usage_type"),
    isPending = bool("is_pending"),
    semesterId = SemesterId(getLong("semester_id")),
    appliedOn = date("applied_on"),
    headcount = getInt("headcount"),
    usageName = getString("usage_name"),
    userName = getString("user_name"),
    applicantName = getString("applicant_name"),
    department = getString("department"),
    userContact = getString("user_contact"),
    startDate = date("start_date"),
    endDate = date("end_date"),
    isCanceled = bool("is_canceled"),
    memo = getString("memo"),
)

private fun ResultSet.toRoomOccupancy() = RoomOccupancyEntity(
    id = RoomOccupancyId(getLong("id")),
    usageId = RoomUsageId(getLong("usage_id")),
    days = dayBitsToSet(getString("days")),
    startDate = date("start_date"),
    endDate = date("end_date"),
    classroomId = ClassroomId(getLong("classroom_id")),
    startTime = time("start_time"),
    endTime = time("end_time"),
)

private fun ResultSet.toOccupancyException() = RoomOccupancyDeltaEntity(
    id = RoomOccupancyDeltaId(getLong("id")),
    occupancyId = RoomOccupancyId(getLong("occupancy_id")),
    type = enum("exception_type"),
    startDate = date("start_date"),
    endDate = date("end_date"),
    newStartTime = timeOrNull("new_start_time"),
    newEndTime = timeOrNull("new_end_time"),
    newClassroomId = longOrNull("new_classroom_id")?.let(::ClassroomId),
    reason = getString("reason"),
)

