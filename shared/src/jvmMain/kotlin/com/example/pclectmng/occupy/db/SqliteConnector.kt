package com.example.pclectmng.occupy.db

import com.example.pclectmng.occupy.db.entity.ClassroomEntity
import com.example.pclectmng.occupy.db.entity.ClassroomProgramEntity
import com.example.pclectmng.occupy.db.entity.ConflictView
import com.example.pclectmng.occupy.db.entity.EffectiveOccupancyView
import com.example.pclectmng.occupy.db.entity.HolidayEntity
import com.example.pclectmng.occupy.db.entity.ProgramEntity
import com.example.pclectmng.occupy.db.entity.RoomOccupancyDeltaEntity
import com.example.pclectmng.occupy.db.entity.RoomOccupancyEntity
import com.example.pclectmng.occupy.db.entity.RoomUsageEntity
import com.example.pclectmng.occupy.db.entity.RoomUsageProgramEntity
import com.example.pclectmng.occupy.db.entity.SemesterEntity
import com.example.pclectmng.occupy.db.entity.SuppressDuplicateOccupancyEntity
import com.example.pclectmng.occupy.model.Campus
import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.model.EditScope
import com.example.pclectmng.occupy.model.ExceptionType
import com.example.pclectmng.occupy.model.ProgramId
import com.example.pclectmng.occupy.model.RoomOccupancyDeltaId
import com.example.pclectmng.occupy.model.RoomOccupancyId
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.model.RuleEdit
import com.example.pclectmng.occupy.model.SemesterId
import com.example.pclectmng.occupy.model.TargetKind
import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.model.keptDeltaPeriods
import com.example.pclectmng.occupy.model.rule
import com.example.pclectmng.occupy.model.ruleEditOf
import java.nio.file.Path
import java.sql.Connection
import java.sql.DriverManager
import java.sql.SQLException
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import org.sqlite.SQLiteConfig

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
 * 저장으로 새 중복이 생기면 경고해야 하므로, 무시 사유(suppressReason) 없이 호출했다면
 * 아무것도 저장하지 않고 [Conflicted]를 돌려준다. 사유를 넣어 다시 호출하면 저장하고 중복 쌍을 무시 처리한다.
 */
sealed interface SaveResult<out T> {
    data class Saved<T>(val value: T, val suppressedConflicts: List<ConflictView>) : SaveResult<T>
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
 *   [OLDEST_SCHEMA_VERSION]보다 오래된 파일도 열지 않는다([StorageFailure.TooOld]).
 * - 스레드 안전하지 않다. 한 스레드(또는 Dispatchers.IO의 단일 코루틴)에서만 사용한다.
 *
 * ```
 * SqliteConnector.open(Path.of("data/pclectmng.db")).use { db ->
 *     val room = db.insertClassroom(ClassroomEntity(campus = Campus.CAMPUS_1, name = "301", capacity = 40))
 *     ...
 * }
 * ```
 */
class SqliteConnector private constructor(private val connection: Connection, file: Path?, busyWaitSeconds: Int) : AutoCloseable {
    private val sql = SqliteSession(connection, file, busyWaitSeconds)
    private val schedules = OccupancyQueries(sql)
    private val referenceData = ReferenceData(sql)
    private val ruleRows = RuleRows(sql)
    private val duplicateGuard = DuplicateGuard(sql, schedules)

    /** 프로그램이 [close] 없이 끝날 때 연결을 닫는다. 메모리 DB는 파일이 없으므로 null. */
    private val shutdownHook: Thread? = file?.let { Thread(::closeConnection, "pclectmng-db-close ${it.fileName}") }
    private var closed = false

    init {
        shutdownHook?.let { Runtime.getRuntime().addShutdownHook(it) }
    }

    companion object {
        const val SCHEMA_VERSION = 10

        /** 새 버전으로 올릴 수 있는 가장 오래된 버전. 올리는 스크립트는 migrate_<이 버전 + 1>.sql부터 있다. */
        const val OLDEST_SCHEMA_VERSION = 7

        /** 다른 프로그램이 파일을 쓰는 동안 잠금이 풀리기를 기다리는 시간(초) */
        const val BUSY_WAIT_SECONDS = 5

        /** 파일 DB를 연다. 파일이 없으면 만들고 스키마를 생성한다. */
        fun open(file: Path): SqliteConnector = connect(file, BUSY_WAIT_SECONDS)

        /** 화면 스레드에서는 잠금이 풀릴 때까지 멈추지 않고 즉시 사용자에게 알린다. */
        internal fun openInteractive(file: Path): SqliteConnector = connect(file, 0)

        /** 테스트용 메모리 DB. 연결을 닫으면 사라진다. */
        fun openInMemory(): SqliteConnector = connect(null, BUSY_WAIT_SECONDS)

        private fun connect(file: Path?, busyWaitSeconds: Int): SqliteConnector {
            val url = if (file == null) "jdbc:sqlite::memory:" else "jdbc:sqlite:${file.toAbsolutePath()}"
            val config = SQLiteConfig().apply {
                enforceForeignKeys(true)
                setBusyTimeout(busyWaitSeconds * 1_000)
            }
            val connection = try {
                DriverManager.getConnection(url, config.toProperties())
            } catch (e: SQLException) {
                throw e.typed(file, busyWaitSeconds)
            }
            val db = try {
                SqliteConnector(connection, file, busyWaitSeconds)
            } catch (e: Throwable) {
                connection.close()
                throw e
            }
            return try {
                db.apply { sql.migrate() }
            } catch (e: Throwable) {
                db.close()
                throw e
            }
        }
    }

    /** 지금 내용을 [target] 파일에 복사한다(되돌리기용). SQLite의 백업 기능을 쓰므로 쓰는 중인 파일도 안전하게 복사된다. */
    fun backupTo(target: Path) {
        connection.createStatement().use { it.executeUpdate("backup to '${target.toAbsolutePath()}'") }
    }

    /** [source] 파일의 내용으로 지금 내용을 바꾼다(되돌리기용). */
    fun restoreFrom(source: Path) {
        connection.createStatement().use { it.executeUpdate("restore from '${source.toAbsolutePath()}'") }
    }

    /**
     * 다른 연결(다른 창, AI 연결, 다른 컴퓨터)이 파일을 바꿀 때마다 커지는 번호. 이 연결이 바꾼 것으로는 바뀌지 않는다.
     * 되돌리기 전에 그사이 다른 곳에서 바꿨는지 보는 데 쓴다.
     */
    fun dataVersion(): Long = connection.createStatement().use { st -> st.executeQuery("PRAGMA data_version").use { it.next(); it.getLong(1) } }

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

    /**
     * [block]을 하나의 트랜잭션으로 실행한다. 예외가 나면 전부 되돌린다.
     * 이미 트랜잭션 안이면 SAVEPOINT로 중첩되어, 안쪽에서 실패하면 안쪽 변경만 되돌려진다.
     */
    fun <T> transaction(block: SqliteConnector.() -> T): T = sql.transaction { block() }

    // =====================================================================
    //  기준 정보: 학기/공휴일/강의실/프로그램
    // =====================================================================

    fun insertSemester(s: SemesterEntity): SemesterEntity = referenceData.insertSemester(s)

    fun findSemester(id: SemesterId): SemesterEntity? = referenceData.findSemester(id)

    fun holidays(): List<HolidayEntity> = referenceData.holidays()

    /** 그 날짜에 이미 공휴일이 있으면 기본 키가 겹쳐 실패한다. */
    fun insertHoliday(h: HolidayEntity) {
        referenceData.insertHoliday(h)
    }

    fun deleteHoliday(date: LocalDate) {
        referenceData.deleteHoliday(date)
    }

    fun insertClassroom(c: ClassroomEntity): ClassroomEntity = referenceData.insertClassroom(c)

    fun classrooms(campus: Campus? = null): List<ClassroomEntity> = referenceData.classrooms(campus)

    fun insertProgram(p: ProgramEntity): ProgramEntity = referenceData.insertProgram(p)

    /** 강의실에 프로그램을 설치(등록)한다. 이미 있으면 설치 정보를 덮어쓴다. */
    fun installProgram(cp: ClassroomProgramEntity) {
        referenceData.installProgram(cp)
    }

    fun installedPrograms(classroomId: ClassroomId): List<Pair<ProgramEntity, ClassroomProgramEntity>> =
        referenceData.installedPrograms(classroomId)

    /** [programIds]가 모두 설치되어 있고 정원이 [minCapacity] 이상인 강의실. 수업 입력 시 강의실 후보로 쓴다. */
    fun classroomsHavingAll(programIds: Set<ProgramId>, minCapacity: Int = 0): List<ClassroomEntity> =
        referenceData.classroomsHavingAll(programIds, minCapacity)

    // =====================================================================
    //  수업 입력(장소사용 + 세부내역)
    // =====================================================================

    /**
     * 장소사용 1건과 세부내역들을 한 번에 저장한다. 저장된 장소사용 id를 돌려준다.
     * 새 중복이 생기면 [suppressReason]이 없을 때 저장하지 않고 [SaveResult.Conflicted]를 돌려준다.
     * ([RoomOccupancyEntity.usageId]는 무시하고 새 장소사용 id로 채운다.)
     */
    fun createUsage(
        usage: RoomUsageEntity,
        occupancies: List<RoomOccupancyEntity>,
        programIds: Set<ProgramId> = emptySet(),
        suppressReason: String? = null,
        allowDuplicates: Boolean = false,
    ): SaveResult<RoomUsageId> {
        rule(usage.usageType != UsageType.BLOCK || !usage.isCanceled) { "대여불가는 취소로 등록할 수 없습니다." }
        require(usage.id.value == 0L) { "이미 저장된 장소사용입니다: ${usage.id}" }
        rule(occupancies.isNotEmpty()) { "세부내역이 하나 이상 필요합니다." }
        return duplicateGuard.saveCheckingDuplicates(suppressReason, usage.startDate, usage.endDate, allowDuplicates = allowDuplicates) {
            val usageId = sql.insert(
                """INSERT INTO room_usage (usage_type, is_pending, semester_id, applied_on, headcount, usage_name,
                                           user_name, applicant_name, department, user_contact, start_date, end_date, is_canceled, memo)
                   VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""",
                usage.usageType, usage.isPending, usage.semesterId, usage.appliedOn, usage.headcount, usage.usageName,
                usage.userName, usage.applicantName, usage.department, usage.userContact, usage.startDate, usage.endDate,
                usage.isCanceled, usage.memo,
            ) { RoomUsageId(it) }
            programIds.forEach {
                sql.execute("INSERT INTO room_usage_program (usage_id, program_id) VALUES (?, ?)", usageId, it)
            }
            occupancies.forEach { ruleRows.insertOccupancy(it.copy(id = RoomOccupancyId(0), usageId = usageId)) }
            usageId
        }
    }

    fun findUsage(id: RoomUsageId): RoomUsageEntity? =
        sql.query("SELECT * FROM room_usage WHERE id = ?", id) { it.toRoomUsage() }.singleOrNull()

    fun usagesOf(semesterId: SemesterId, includeCanceled: Boolean = false): List<RoomUsageEntity> =
        sql.query(
            "SELECT * FROM room_usage WHERE semester_id = ? AND (? OR is_canceled = 0) ORDER BY start_date, id",
            semesterId, includeCanceled,
        ) { it.toRoomUsage() }

    internal fun usages(period: ClosedRange<LocalDate>?): List<RoomUsageEntity> = schedules.usages(period)

    internal fun usageParts(ids: List<RoomUsageId>): UsageParts = schedules.parts(ids)

    fun requiredProgramIds(usageId: RoomUsageId): Set<ProgramId> =
        sql.query("SELECT program_id FROM room_usage_program WHERE usage_id = ?", usageId) { ProgramId(it.getLong(1)) }.toSet()

    /**
     * 대여불가는 취소 상태가 없어 명시적인 삭제 요청만 허용한다.
     * 취소한 신청은 더 겹치지 않으므로 그 신청의 일정에 걸린 중복 무시 기록도 함께 지운다.
     */
    fun cancelUsage(usageId: RoomUsageId) {
        transaction {
            rule(findUsage(usageId)?.usageType != UsageType.BLOCK) {
                "대여불가는 취소할 수 없습니다. 해제하려면 영구 삭제를 선택하세요."
            }
            found(sql.execute("UPDATE room_usage SET is_canceled = 1 WHERE id = ?", usageId), TargetKind.USAGE)
            sql.execute(
                """DELETE FROM suppress_duplicate_occupancy
                    WHERE occupancy_id_1 IN (SELECT id FROM room_occupancy WHERE usage_id = ?)
                       OR occupancy_id_2 IN (SELECT id FROM room_occupancy WHERE usage_id = ?)""",
                usageId, usageId,
            )
        }
    }

    /** 취소·폐강된 장소사용을 다시 활성화한다. 새 중복이 생기면 사유가 있어야 한다. */
    fun restoreUsage(usageId: RoomUsageId, suppressReason: String? = null): SaveResult<Unit> {
        val usage = findUsage(usageId) ?: missing(TargetKind.USAGE)
        rule(usage.isCanceled) { "취소된 신청이 아닙니다: ‘${usage.usageName}’" }
        return duplicateGuard.saveCheckingDuplicates(suppressReason, usage.startDate, usage.endDate) {
            found(sql.execute("UPDATE room_usage SET is_canceled = 0 WHERE id = ?", usageId), TargetKind.USAGE)
        }
    }

    fun deleteUsage(id: RoomUsageId) {
        found(sql.execute("DELETE FROM room_usage WHERE id = ?", id), TargetKind.USAGE)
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
                val original = findUsage(usage.id) ?: missing(TargetKind.USAGE)
                rule(!original.isCanceled &&
                    exceptionsOfUsage(usage.id).none { it.type == ExceptionType.CANCEL }) {
                    "취소 기록이 있는 신청은 대여불가로 바꿀 수 없습니다."
                }
                rule(original.usageType == UsageType.BLOCK) {
                    "이미 등록된 신청은 대여불가로 바꿀 수 없습니다."
                }
            }
            val updated = sql.execute(
                """UPDATE room_usage
                      SET usage_type = ?, is_pending = ?, applied_on = ?, headcount = ?, usage_name = ?,
                          user_name = ?, applicant_name = ?, department = ?, user_contact = ?, memo = ?
                    WHERE id = ?""",
                usage.usageType, usage.isPending, usage.appliedOn, usage.headcount, usage.usageName,
                usage.userName, usage.applicantName, usage.department, usage.userContact, usage.memo, usage.id,
            )
            found(updated, TargetKind.USAGE)
            if (programIds != null) {
                sql.execute("DELETE FROM room_usage_program WHERE usage_id = ?", usage.id)
                programIds.forEach {
                    sql.execute("INSERT INTO room_usage_program (usage_id, program_id) VALUES (?, ?)", usage.id, it)
                }
            }
        }
    }

    /** 확정 전(is_pending = 1) 장소사용을 확정한다. 이미 확정된 건은 그대로 둔다. 취소된 사용은 확정할 수 없다. */
    fun confirmUsage(usageId: RoomUsageId) {
        val usage = findUsage(usageId) ?: missing(TargetKind.USAGE)
        rule(!usage.isCanceled) { "취소된 사용은 확정할 수 없습니다: ‘${usage.usageName}’" }
        sql.execute("UPDATE room_usage SET is_pending = 0 WHERE id = ?", usageId)
    }

    fun findOccupancy(id: RoomOccupancyId): RoomOccupancyEntity? =
        sql.query("SELECT * FROM room_occupancy WHERE id = ?", id) { it.toRoomOccupancy() }.singleOrNull()

    fun occupanciesOf(usageId: RoomUsageId): List<RoomOccupancyEntity> =
        sql.query("SELECT * FROM room_occupancy WHERE usage_id = ? ORDER BY start_date, instr(days, '1'), start_time, id", usageId) {
            it.toRoomOccupancy()
        }

    fun exceptionsOf(occupancyId: RoomOccupancyId): List<RoomOccupancyDeltaEntity> = ruleRows.exceptionsOf(occupancyId)

    /** 규칙 단위 삭제. 여러 요일도 한 규칙이며, 다른 강의실의 규칙은 유지한다. 규칙에 할 일은 [deletionOf]에서 정한다. */
    fun deleteOccupancy(id: RoomOccupancyId, scope: EditScope) = transaction {
        val old = findOccupancy(id) ?: missing(TargetKind.OCCUPANCY)
        val usage = findUsage(old.usageId) ?: missing(TargetKind.USAGE)
        when (val deletion = deletionOf(old, scope, usage.usageType)) {
            is RuleDeletion.CancelDay -> cancelOccurrence(id, deletion.date)
            is RuleDeletion.CancelPeriod -> cancelOccurrences(id, deletion.from, deletion.to)
            is RuleDeletion.CutDay -> {
                val date = deletion.date
                if (date < old.occurrenceDates().last()) {
                    // 일정은 그대로이고 하루만 빠지므로, 뒤쪽 규칙에도 무시 기록을 이어 둔다.
                    duplicateGuard.divideSuppressDuplicates(id, ruleRows.splitOccupancy(old, date.plus(1, DateTimeUnit.DAY), ScheduleChange(days = old.days)))
                }
                if (date == old.firstOccurrence) ruleRows.removeRule(id)
                else ruleRows.shorten(old, date.minus(1, DateTimeUnit.DAY))
            }
            is RuleDeletion.CutPeriod -> {
                val last = old.occurrenceDates().last()
                if (deletion.to < last) {
                    duplicateGuard.divideSuppressDuplicates(id, ruleRows.splitOccupancy(old, deletion.to.plus(1, DateTimeUnit.DAY), ScheduleChange(days = old.days)))
                }
                if (deletion.from <= old.firstOccurrence) ruleRows.removeRule(id)
                else ruleRows.shorten(old, deletion.from.minus(1, DateTimeUnit.DAY))
            }
            is RuleDeletion.ShortenTo -> ruleRows.shorten(old, deletion.last)
            RuleDeletion.Remove -> ruleRows.removeRule(id)
        }
        val remaining = occupanciesOf(old.usageId)
        if (remaining.isEmpty()) deleteUsage(old.usageId)
        else setUsagePeriod(old.usageId, remaining.minOf { it.startDate }, remaining.maxOf { it.endDate })
    }

    /**
     * [deleteOccupancy]로 신청까지 지워지는지: 규칙을 통째로 지우고([RuleDeletion.Remove]) 그것이 신청의 마지막 규칙일 때다.
     * 지울 사용일이 없는 범위는 삭제할 때와 같이 거절한다.
     */
    fun deleteOccupancyRemovesUsage(id: RoomOccupancyId, scope: EditScope): Boolean {
        val old = findOccupancy(id) ?: missing(TargetKind.OCCUPANCY)
        val usage = findUsage(old.usageId) ?: missing(TargetKind.USAGE)
        return deletionOf(old, scope, usage.usageType) == RuleDeletion.Remove && occupanciesOf(old.usageId).size == 1
    }

    private fun setUsagePeriod(id: RoomUsageId, start: LocalDate, end: LocalDate) {
        sql.execute("UPDATE room_usage SET start_date = ?, end_date = ? WHERE id = ?", start, end, id)
    }

    /** 등록 양식에서 수정한 신청 전체를 저장한다. 같은 규칙 ID의 예외와 무시 이력은 유지한다. */
    fun replaceUsage(
        usage: RoomUsageEntity,
        rules: List<RoomOccupancyEntity>,
        programs: Set<ProgramId>,
        suppressReason: String? = null,
        allowDuplicates: Boolean = false,
        splitSources: Map<Int, RoomOccupancyId> = emptyMap(),
    ): SaveResult<RoomUsageId> = duplicateGuard.saveCheckingDuplicates(
        suppressReason, rules.minOfOrNull { it.startDate }, rules.maxOfOrNull { it.endDate }, allowDuplicates = allowDuplicates,
    ) {
        val old = findUsage(usage.id) ?: missing(TargetKind.USAGE)
        rule(!old.isCanceled || usage.usageType != UsageType.BLOCK) { "취소된 신청을 대여불가로 변경할 수 없습니다." }
        rule(rules.isNotEmpty()) { "일정이 하나 이상 필요합니다." }
        val existing = occupanciesOf(old.id).associateBy { it.id }
        val retained = rules.map { it.id }.filter { it.value != 0L }
        rule(retained.distinct().size == retained.size && existing.keys.containsAll(retained)) { "신청이 변경되었습니다. 다시 열어 주세요." }
        rule(splitSources.all { (i, source) -> rules.getOrNull(i)?.id?.value == 0L && source in existing }) {
            "나눌 일정이 변경되었습니다. 다시 열어 주세요."
        }
        // 원본을 줄이거나 지우기 전에 읽는다. 같은 원본을 여러 번 나눠도 각 줄은 최초의 변경을 기준으로 한다.
        val changes = splitSources.values.distinct().associateWith { exceptionsOf(it) }
        val start = rules.minOf { it.startDate }
        val end = rules.maxOf { it.endDate }
        setUsagePeriod(old.id, minOf(start, old.startDate), maxOf(end, old.endDate))
        updateUsageInfo(usage, programs)
        sql.execute("UPDATE room_usage SET semester_id = ? WHERE id = ?", usage.semesterId, old.id)
        (existing.keys - retained.toSet()).forEach(ruleRows::removeRule)
        rules.forEachIndexed { index, r ->
            val rule = r.copy(usageId = old.id)
            if (rule.id.value == 0L) {
                val id = ruleRows.insertOccupancy(rule)
                val source = splitSources[index] ?: return@forEachIndexed
                for (x in changes.getValue(source)) {
                    val adjusted = x.normalizedFor(rule) ?: continue
                    for (part in rule.keptDeltaPeriods(adjusted.startDate..adjusted.endDate, existing.getValue(source).days)) {
                        ruleRows.insertException(adjusted.copy(occupancyId = id, startDate = part.start, endDate = part.endInclusive))
                    }
                }
            } else if (rule != existing.getValue(rule.id)) {
                val before = existing.getValue(rule.id)
                for (x in exceptionsOf(rule.id)) {
                    val adjusted = x.normalizedFor(rule)
                    val parts = adjusted?.let { rule.keptDeltaPeriods(it.startDate..it.endDate, before.days) }.orEmpty()
                    val kept = parts.firstOrNull()
                    if (kept == null) {
                        sql.execute("DELETE FROM room_occupancy_delta WHERE id = ?", x.id)
                    } else if (x.startDate != kept.start || x.endDate != kept.endInclusive || adjusted!!.newClassroomId != x.newClassroomId) {
                        sql.execute(
                            "UPDATE room_occupancy_delta SET start_date = ?, end_date = ?, new_classroom_id = ? WHERE id = ?",
                            kept.start, kept.endInclusive, adjusted!!.newClassroomId, x.id,
                        )
                    }
                    for (part in parts.drop(1)) ruleRows.insertException(adjusted!!.copy(startDate = part.start, endDate = part.endInclusive))
                }
                ruleRows.updateOccupancy(rule)
            }
        }
        setUsagePeriod(old.id, start, end)
        old.id
    }

    /** 규칙의 강의실이 바뀌어 일시 변경의 강의실과 같아지면, 중복되는 강의실 변경을 걷어낸다(변경값이 남지 않으면 제거). */
    private fun RoomOccupancyDeltaEntity.normalizedFor(rule: RoomOccupancyEntity): RoomOccupancyDeltaEntity? {
        if (type != ExceptionType.MODIFY || newClassroomId != rule.classroomId) return this
        return if (newStartTime == null && newEndTime == null) null else copy(newClassroomId = null)
    }

    /** 신청을 수정하기 전에 생길 중복을 미리 본다. 아무것도 저장하지 않는다. */
    fun previewReplacement(
        usage: RoomUsageEntity, rules: List<RoomOccupancyEntity>, programs: Set<ProgramId>,
        splitSources: Map<Int, RoomOccupancyId> = emptyMap(),
    ): List<ConflictView> =
        duplicateGuard.previewConflicts { replaceUsage(usage, rules, programs, splitSources = splitSources) }

    /** 장소사용 [usageId]의 모든 세부내역에 걸린 예외. */
    fun exceptionsOfUsage(usageId: RoomUsageId): List<RoomOccupancyDeltaEntity> =
        sql.query(
            """SELECT x.* FROM room_occupancy_delta x JOIN room_occupancy o ON o.id = x.occupancy_id
                WHERE o.usage_id = ? ORDER BY x.start_date, x.id""",
            usageId,
        ) { it.toOccupancyException() }

    fun allExceptions(): List<RoomOccupancyDeltaEntity> = schedules.allExceptions()

    /** 장소사용 [usageId]에 필요한 프로그램(이름순). */
    fun requiredPrograms(usageId: RoomUsageId): List<ProgramEntity> =
        sql.query(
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
     * - [EditScope.From]:  규칙을 from 전날까지로 줄이고 from부터의 새 규칙을 만든다. from이 휴강한 날이면 그 휴강은 남는다.
     *                      from 이후의 예외는 새 규칙으로 옮긴다. 중복 무시 기록은 옮기지 않으므로 새 규칙의 중복은 다시 경고된다.
     *                      from 이전에 사용 날짜가 없으면 [EditScope.All]과 같다.
     * - [EditScope.OnlyDate]:  그 날짜의 사용분을 ‘규칙의 값 + [change]’로 만드는 MODIFY 예외를 둔다.
     *                      그 날짜에 이미 예외(변경·취소)가 있으면 새 예외가 대신한다. [change]는 규칙의 값을 기준으로 적는다.
     *                      요일은 바꿀 수 없다(취소 후 새 세부내역 추가).
     *
     * 범위마다 규칙에 할 일은 [ruleEditOf]에서 정한다. 일정 수정 대화상자의 저장 전 검사도 같은 결과를 쓴다.
     */
    fun editOccupancy(
        occupancyId: RoomOccupancyId,
        scope: EditScope,
        change: ScheduleChange,
        suppressReason: String? = null,
        alignModified: Boolean = false,
        resetFirst: Boolean = false,
    ): SaveResult<Unit> = duplicateGuard.saveCheckingDuplicates<Unit>(suppressReason) {
        val old = findOccupancy(occupancyId) ?: missing(TargetKind.OCCUPANCY)
        // 휴강한 날은 걷을 변경이 있는 사용일로 보지 않는다. 그날부터 바꾸는 수정으로 휴강이 풀려 수업이 다시 생기지 않게 한다.
        val canceled = exceptionsOf(old.id).filter { it.type == ExceptionType.CANCEL }
        val held: (LocalDate) -> Boolean = { day -> old.occursOn(day) && canceled.none { day >= it.startDate && day <= it.endDate } }
        when (val edit = ruleEditOf(scope, old.firstOccurrence, held, alignModified, resetFirst)) {
            is RuleEdit.Whole -> {
                if (edit.dropModified) sql.execute("DELETE FROM room_occupancy_delta WHERE occupancy_id = ? AND exception_type = 'MODIFY'", old.id)
                edit.clearDay?.let { ruleRows.clearExceptionOn(old, it) }
                ruleRows.updateOccupancy(change.applyTo(old))
            }
            is RuleEdit.SplitFrom -> {
                if (edit.clearFrom) ruleRows.clearExceptionOn(old, edit.from)
                ruleRows.splitOccupancy(old, edit.from, change)
            }
            is RuleEdit.OneDay -> {
                rule(change.days == null) { "하루치 변경으로는 요일을 옮길 수 없습니다. 그 날짜를 취소하고 새 세부내역을 추가하세요." }
                ruleRows.clearExceptionOn(old, edit.date)
                ruleRows.insertException(
                    RoomOccupancyDeltaEntity.modify(
                        occupancyId = occupancyId,
                        startDate = edit.date,
                        newStartTime = change.startTime,
                        newEndTime = change.endTime,
                        newClassroomId = change.classroomId,
                    ).copy(reason = change.reason),
                )
            }
            is RuleEdit.Period -> {
                rule(change.days == null) { "기간 일시 변경으로는 요일을 옮길 수 없습니다." }
                rule(edit.from <= edit.to) { "적용 기간의 시작일과 종료일을 확인하세요." }
                ruleRows.clearExceptionsIn(old, edit.from..edit.to, setOf(ExceptionType.MODIFY))
                if (change.startTime != null || change.endTime != null || change.classroomId != null) {
                    val blocked = exceptionsOf(old.id)
                        .filter { it.type == ExceptionType.CANCEL && it.endDate >= edit.from && it.startDate <= edit.to }
                        .sortedBy { it.startDate }
                    var cursor = edit.from
                    val segments = mutableListOf<ClosedRange<LocalDate>>()
                    for (c in blocked) {
                        if (cursor < c.startDate) segments += cursor..c.startDate.minus(1, DateTimeUnit.DAY)
                        cursor = maxOf(cursor, c.endDate.plus(1, DateTimeUnit.DAY))
                    }
                    if (cursor <= edit.to) segments += cursor..edit.to
                    for (seg in segments) {
                        if (old.hasOccurrenceIn(seg)) {
                            ruleRows.insertException(
                                RoomOccupancyDeltaEntity.modify(
                                    occupancyId = occupancyId,
                                    startDate = seg.start,
                                    endDate = seg.endInclusive,
                                    newStartTime = change.startTime,
                                    newEndTime = change.endTime,
                                    newClassroomId = change.classroomId,
                                ).copy(reason = change.reason),
                            )
                        }
                    }
                }
            }
        }
    }

    /**
     * 기간 단위 예외를 추가한다(예: 시험 주간 전체 취소, 공사 기간 동안 다른 강의실 사용).
     * 기간은 세부내역 기간 안이어야 하고, 같은 세부내역의 다른 예외와 겹칠 수 없다(트리거).
     */
    fun addException(x: RoomOccupancyDeltaEntity, suppressReason: String? = null): SaveResult<RoomOccupancyDeltaId> {
        require(x.id.value == 0L) { "이미 저장된 예외입니다: ${x.id}" }
        return duplicateGuard.saveCheckingDuplicates(suppressReason, x.startDate, x.endDate) {
            val target = findOccupancy(x.occupancyId) ?: missing(TargetKind.OCCUPANCY)
            rule(target.hasOccurrenceIn(x.startDate..x.endDate)) { "선택한 기간에 일정이 없습니다." }
            if (x.type == ExceptionType.CANCEL) {
                rule(findUsage(target.usageId)?.usageType != UsageType.BLOCK) { "대여불가는 취소할 수 없습니다." }
            }
            ruleRows.insertException(x)
        }
    }

    /**
     * [occupancyId]의 [sourceDate] 하루를 [targetDate] 날짜([classroomId], [startTime]~[endTime])로 옮긴다.
     * - 단발 일정이면 기존 일정 자체를 새 날짜·강의실·시간으로 옮기고 날짜별 변경은 남기지 않는다.
     * - 반복 일정이면 원래 날짜를 휴강(대여불가는 제외)하고 [targetDate]에 1회성 보강 일정을 추가한다.
     *   원래 날짜와 새 날짜의 처리는 하나의 트랜잭션으로 묶여, 새 날짜에 중복이 있으면 둘 다 되돌린다.
     */
    fun moveOccurrenceToDate(
        occupancyId: RoomOccupancyId,
        sourceDate: LocalDate,
        targetDate: LocalDate,
        startTime: LocalTime,
        endTime: LocalTime,
        classroomId: ClassroomId,
        reason: String? = null,
        suppressReason: String? = null,
    ): SaveResult<Unit> = duplicateGuard.saveCheckingDuplicates<Unit>(
        suppressReason, minOf(sourceDate, targetDate), maxOf(sourceDate, targetDate),
    ) {
        val old = findOccupancy(occupancyId) ?: missing(TargetKind.OCCUPANCY)
        val usage = findUsage(old.usageId) ?: missing(TargetKind.USAGE)
        rule(old.occursOn(sourceDate)) { "선택한 날짜에 일정이 없습니다." }
        rule(startTime < endTime) { "종료 시간은 시작 시간보다 늦어야 합니다." }
        val cleanReason = reason?.trim()?.ifEmpty { null }
        val single = !old.isRepeated
        setUsagePeriod(usage.id, minOf(usage.startDate, targetDate), maxOf(usage.endDate, targetDate))
        if (single) {
            ruleRows.clearExceptionOn(old, sourceDate)
            ruleRows.updateOccupancy(
                old.copy(
                    days = setOf(targetDate.dayOfWeek),
                    startDate = targetDate,
                    endDate = targetDate,
                    classroomId = classroomId,
                    startTime = startTime,
                    endTime = endTime,
                ),
            )
        } else {
            if (usage.usageType == UsageType.BLOCK) {
                deleteOccupancy(old.id, EditScope.OnlyDate(sourceDate))
            } else {
                ruleRows.clearExceptionOn(old, sourceDate)
                ruleRows.insertException(RoomOccupancyDeltaEntity.cancel(old.id, sourceDate).copy(reason = cleanReason))
            }
            ruleRows.insertOccupancy(
                RoomOccupancyEntity(
                    usageId = usage.id,
                    days = setOf(targetDate.dayOfWeek),
                    startDate = targetDate,
                    endDate = targetDate,
                    classroomId = classroomId,
                    startTime = startTime,
                    endTime = endTime,
                    headcount = old.headcount,
                ),
            )
        }
        val remaining = occupanciesOf(usage.id)
        setUsagePeriod(usage.id, remaining.minOf { it.startDate }, remaining.maxOf { it.endDate })
    }

    /** 세부내역 [occupancyId]의 [date] 하루 사용분을 취소한다. 그 날짜에 이미 예외(변경)가 있으면 취소가 대신한다. */
    fun cancelOccurrence(occupancyId: RoomOccupancyId, date: LocalDate) {
        transaction {
            val occupancy = findOccupancy(occupancyId) ?: missing(TargetKind.OCCUPANCY)
            rule(findUsage(occupancy.usageId)?.usageType != UsageType.BLOCK) { "대여불가는 취소할 수 없습니다." }
            ruleRows.clearExceptionOn(occupancy, date)
            ruleRows.insertException(RoomOccupancyDeltaEntity.cancel(occupancyId, date))
        }
    }

    /** 세부내역 [occupancyId]의 [from]~[to] 기간 사용분을 취소(휴강)한다. 그 기간에 있던 예외는 새 기간 취소가 대신한다. */
    fun cancelOccurrences(occupancyId: RoomOccupancyId, from: LocalDate, to: LocalDate) {
        transaction {
            rule(from <= to) { "기간의 시작일과 종료일을 확인하세요." }
            val occupancy = findOccupancy(occupancyId) ?: missing(TargetKind.OCCUPANCY)
            rule(occupancy.hasOccurrenceIn(from..to)) { "선택한 기간에 일정이 없습니다." }
            rule(findUsage(occupancy.usageId)?.usageType != UsageType.BLOCK) { "대여불가는 취소할 수 없습니다." }
            ruleRows.clearExceptionsIn(occupancy, from..to)
            ruleRows.insertException(RoomOccupancyDeltaEntity.cancel(occupancyId, from, to))
        }
    }

    /**
     * 세부내역 [occupancyId]의 [date] 하루를 규칙대로 되돌린다. 그 날짜에 걸린 예외(변경·취소)를 걷는다. 예외가 없으면 그대로 둔다.
     *
     * 되돌린 시간이 그 날짜에 이미 ‘처리할 중복’으로 올라 있는 상대와 여전히 겹쳐도 새 중복으로 보지 않는다.
     * 그 중복은 되돌린 뒤에도 처리할 중복에 남으므로, 시간 변경을 걷은 다음 강의실을 옮기는 순서로 풀 수 있다.
     * 그날 겹치지 않던 상대나 무시해 둔 상대와 겹치면 다른 저장과 같이 사유가 있어야 한다.
     */
    fun restoreOccurrence(occupancyId: RoomOccupancyId, date: LocalDate, suppressReason: String? = null) =
        duplicateGuard.saveCheckingDuplicates<Unit>(suppressReason, date, date, keepUnresolved = true) {
            val occupancy = findOccupancy(occupancyId) ?: missing(TargetKind.OCCUPANCY)
            ruleRows.clearExceptionOn(occupancy, date)
        }

    /** 세부내역 [occupancyId]의 [from]~[to] 기간에서 [types]에 속하는 예외를 걷어 규칙대로 되돌린다. */
    fun restoreExceptionsIn(
        occupancyId: RoomOccupancyId,
        from: LocalDate,
        to: LocalDate,
        types: Set<ExceptionType> = ExceptionType.entries.toSet(),
        suppressReason: String? = null,
    ) = duplicateGuard.saveCheckingDuplicates<Unit>(suppressReason, from, to, keepUnresolved = true) {
        rule(from <= to) { "기간의 시작일과 종료일을 확인하세요." }
        val occupancy = findOccupancy(occupancyId) ?: missing(TargetKind.OCCUPANCY)
        ruleRows.clearExceptionsIn(occupancy, from..to, types)
    }

    fun deleteException(exceptionId: RoomOccupancyDeltaId) = duplicateGuard.saveCheckingDuplicates<Unit>(null) {
        found(sql.execute("DELETE FROM room_occupancy_delta WHERE id = ?", exceptionId), TargetKind.DATE_CHANGE)
    }

    // =====================================================================
    //  사용현황/중복
    // =====================================================================

    /** [classroomId] 강의실의 [from]~[to] 실제 사용분(예외 적용, 취소 제외). 사용현황표의 원본 데이터. */
    fun effectiveOccupancies(classroomId: ClassroomId, from: LocalDate, to: LocalDate): List<EffectiveOccupancyView> =
        schedules.effective(from, to, classroomId)

    /** [anyDayInWeek]가 속한 주(월~일)의 사용분(주간 사용현황표). */
    fun weekEffectiveOccupancies(classroomId: ClassroomId, anyDayInWeek: LocalDate): List<EffectiveOccupancyView> {
        val monday = anyDayInWeek.minus(anyDayInWeek.dayOfWeek.isoDayNumber - 1, DateTimeUnit.DAY)
        return effectiveOccupancies(classroomId, monday, monday.plus(6, DateTimeUnit.DAY))
    }

    /** 무시 처리되지 않은 중복. 인자를 주면 그 강의실/기간으로 좁힌다. */
    fun conflicts(classroomId: ClassroomId? = null, from: LocalDate? = null, to: LocalDate? = null): List<ConflictView> =
        schedules.conflicts(classroomId, from, to)

    /** 두 세부내역의 중복 경고를 사유와 함께 무시한다. */
    fun suppressDuplicate(suppression: SuppressDuplicateOccupancyEntity) {
        duplicateGuard.suppressDuplicate(suppression)
    }

    fun suppressDuplicateOccupancies(): List<SuppressDuplicateOccupancyEntity> = schedules.suppressDuplicateOccupancies()

    // 무시된 두 규칙도 다른 날짜 또는 시간에 새로 겹치면 다시 검토한다.
    fun allDuplicates(): List<ConflictView> = schedules.duplicates()

    // =====================================================================
    //  화면용 목록·수정(설정 화면, 사용 목록, 전체 현황)
    // =====================================================================

    fun semesters(): List<SemesterEntity> = referenceData.semesters()

    fun updateSemester(s: SemesterEntity) {
        referenceData.updateSemester(s)
    }

    /** 사용이 남아 있으면 FK(RESTRICT) 때문에 실패한다. */
    fun deleteSemester(id: SemesterId) {
        referenceData.deleteSemester(id)
    }

    fun updateClassroom(c: ClassroomEntity) {
        referenceData.updateClassroom(c)
    }

    /** 일정이 남아 있으면 FK(RESTRICT) 때문에 실패한다. */
    fun deleteClassroom(id: ClassroomId) {
        referenceData.deleteClassroom(id)
    }

    fun programs(): List<ProgramEntity> = referenceData.programs()

    fun renameProgram(id: ProgramId, name: String) {
        referenceData.renameProgram(id, name)
    }

    /** 설치 정보와 신청의 필요한 프로그램 기록도 함께 지워진다(ON DELETE CASCADE). 쓰이는지는 [programInUse]로 먼저 확인한다. */
    fun deleteProgram(id: ProgramId) {
        referenceData.deleteProgram(id)
    }

    /** 프로그램 [id]를 설치한 강의실이나 필요로 하는 신청(취소된 것 포함)이 있는지 */
    fun programInUse(id: ProgramId): Boolean = referenceData.programInUse(id)

    fun uninstallProgram(classroomId: ClassroomId, programId: ProgramId) {
        referenceData.uninstallProgram(classroomId, programId)
    }

    fun classroomPrograms(): List<ClassroomProgramEntity> = referenceData.classroomPrograms()

    fun usagePrograms(): List<RoomUsageProgramEntity> =
        sql.query("SELECT * FROM room_usage_program") { RoomUsageProgramEntity(RoomUsageId(it.getLong("usage_id")), ProgramId(it.getLong("program_id"))) }

    fun allOccupancies(): List<RoomOccupancyEntity> = schedules.allOccupancies()

    /** 모든 강의실의 [from]~[to] 실제 사용분. */
    fun effectiveOccupanciesBetween(from: LocalDate, to: LocalDate): List<EffectiveOccupancyView> =
        schedules.effective(from, to)

    internal fun effectiveOccupanciesFrom(from: LocalDate): List<EffectiveOccupancyView> = schedules.effective(from = from)

    fun unsuppressDuplicate(occupancyIdA: RoomOccupancyId, occupancyIdB: RoomOccupancyId) {
        duplicateGuard.unsuppressDuplicate(occupancyIdA, occupancyIdB)
    }

    /** 등록하기 전에 생길 중복을 미리 본다. 아무것도 저장하지 않는다. */
    fun previewUsageConflicts(usage: RoomUsageEntity, occupancies: List<RoomOccupancyEntity>): List<ConflictView> =
        duplicateGuard.previewConflicts { createUsage(usage, occupancies) }
}
