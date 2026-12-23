package com.example.pclectmng.occupy.db

import com.example.pclectmng.occupy.model.EntityId
import java.nio.file.Path
import java.sql.Connection
import java.sql.ResultSet
import java.sql.SQLException

/** 하나의 연결에서 스키마 준비, 트랜잭션과 SQL 실행을 담당한다. 연결의 수명은 [SqliteConnector]가 관리한다. */
internal class SqliteSession(
    private val connection: Connection,
    private val file: Path?,
    private val busyWaitSeconds: Int,
) {
    fun migrate() {
        val version = query("PRAGMA user_version") { it.getInt(1) }.single()
        when {
            version == SqliteConnector.SCHEMA_VERSION -> Unit
            version == 0 -> {
                // user_version은 다른 프로그램이 만든 SQLite 파일에서도 대개 0이다.
                // 아무것도 없는 파일일 때만 새 DB로 보고, 그렇지 않으면 남의 파일에 테이블을 만들지 않도록 열지 않는다.
                val objects = query("SELECT count(*) FROM sqlite_master") { it.getInt(1) }.single()
                check(objects == 0) { "이 데이터베이스는 다른 프로그램이 생성했습니다." }
                transaction { runScript("/db/schema.sql") }
            }
            // 올리는 스크립트가 없는 오래된 파일은 바꾸지 않고 거부한다.
            version in 1 until SqliteConnector.OLDEST_SCHEMA_VERSION -> throw StorageFailure.TooOld(file, version)
            // 이전 버전 DB는 /db/migrate_<다음 버전>.sql을 차례로 실행해 올린다. 각 스크립트가 user_version을 올린다.
            // 테이블을 새로 만들어 옮기는 스크립트가 있으므로 외래 키를 끈 채로 실행하고, 커밋 전에 참조가 맞는지 확인한다.
            version in SqliteConnector.OLDEST_SCHEMA_VERSION until SqliteConnector.SCHEMA_VERSION -> withoutForeignKeys {
                transaction {
                    try {
                        for (next in version + 1..SqliteConnector.SCHEMA_VERSION) runScript("/db/migrate_$next.sql")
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
        // 구버전에서 설치한 단일 변경 제한만 제거한다. 기존 테이블과 날짜·시각 검사는 유지한다.
        if (version != 0 && query("SELECT 1 FROM sqlite_master WHERE type='trigger' AND name='trg_delta_change_kind_insert' AND tbl_name='room_occupancy_delta'") { true }.isNotEmpty()) {
            try {
                execute("DROP TRIGGER IF EXISTS trg_delta_change_kind_insert")
            } catch (_: StorageFailure.ReadOnly) {
                // 읽기 전용 파일은 그대로 열고 다음에 쓰기 권한으로 열 때 반영한다.
            }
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
    fun <T> transaction(block: () -> T): T {
        if (connection.autoCommit) {
            connection.autoCommit = false
            try {
                return block().also { connection.commit() }
            } catch (e: Throwable) {
                connection.rollback()
                // 커밋에서 난 잠금·입출력 오류도 갈래를 붙여 던진다.
                throw (e as? SQLException)?.typed(file, busyWaitSeconds) ?: e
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

    fun <T> query(sql: String, vararg args: Any?, map: (ResultSet) -> T): List<T> = typedErrors {
        connection.prepareStatement(sql).use { statement ->
            statement.bind(args)
            statement.executeQuery().use { rs -> buildList { while (rs.next()) add(map(rs)) } }
        }
    }

    fun execute(sql: String, vararg args: Any?): Int = typedErrors {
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
            throw e.typed(file, busyWaitSeconds)
        }

    /** INSERT … RETURNING id를 실행하고, 새 행 id를 [id]로 감싸 돌려준다. */
    fun <I : EntityId> insert(sql: String, vararg args: Any?, id: (Long) -> I): I =
        id(query("$sql RETURNING id", *args) { it.getLong(1) }.single())
}
