package com.example.pclectmng.occupy.db

import org.sqlite.SQLiteErrorCode
import org.sqlite.SQLiteException
import java.nio.file.Path
import java.sql.SQLException

/**
 * SQLite의 제약(외래 키·UNIQUE·트리거)에 걸려 쓰기가 거부되었다. 화면에서는 오류 문구 대신 이 타입으로 갈래를 나눈다.
 * 원래 예외의 메시지·SQLState·오류 코드가 그대로 들어 있고, 원래 예외가 cause로 들어간다.
 */
sealed class ConstraintViolation(cause: SQLException) : SQLException(cause.message, cause.sqlState, cause.errorCode, cause) {
    /** 외래 키: 없는 항목을 가리키는 쓰기이거나, 다른 기록에서 쓰고 있는 항목을 지우는 쓰기다. */
    class ForeignKey(cause: SQLException) : ConstraintViolation(cause)

    /** UNIQUE: 이름 등이 겹친다. 기본 키가 겹친 경우도 여기에 든다. */
    class Unique(cause: SQLException) : ConstraintViolation(cause)

    /** 세부내역 기간이 장소사용 기간을 벗어났다(트리거). */
    class OccupancyOutsideUsage(cause: SQLException) : ConstraintViolation(cause)

    /** 같은 세부내역의 날짜별 변경(예외) 기간이 겹친다(트리거). */
    class ExceptionOverlap(cause: SQLException) : ConstraintViolation(cause)

    /** 날짜별 변경에 적힌 시각과 세부내역의 시각을 합치면 시작이 종료보다 늦거나 같다(트리거). */
    class ExceptionTimeInverted(cause: SQLException) : ConstraintViolation(cause)
}

/**
 * sqlite-jdbc의 확장 결과 코드로 제약 위반을 [ConstraintViolation]으로, 파일의 상태 때문에 난 실패를 [StorageFailure]로 바꾼다.
 * 해당하지 않으면 그대로 돌려준다. [file]과 [busyWaitSeconds]는 [StorageFailure]에 담을 파일과 잠금을 기다린 시간이다.
 * 트리거의 RAISE는 모두 SQLITE_CONSTRAINT_TRIGGER라서 문구로 구별한다. 문구를 보는 곳은 여기뿐이다.
 *  - ON DELETE RESTRICT는 SQLite 안에서 RAISE로 처리되어, 지울 수 없는 외래 키 오류도 이 코드와 SQLite의 문구로 온다.
 *  - 나머지는 schema.sql·migrate_*.sql 트리거의 RAISE 문구다.
 */
internal fun SQLException.typed(file: Path? = null, busyWaitSeconds: Int = 0): SQLException {
    val code = (this as? SQLiteException)?.resultCode ?: return this
    val message = message.orEmpty()
    // 확장 결과 코드의 아래 8비트가 기본 코드다(SQLITE_BUSY_SNAPSHOT → SQLITE_BUSY).
    when (code.code and 0xff) {
        SQLiteErrorCode.SQLITE_READONLY.code -> return StorageFailure.ReadOnly(this, file)
        SQLiteErrorCode.SQLITE_BUSY.code -> return StorageFailure.Busy(this, file, busyWaitSeconds)
        SQLiteErrorCode.SQLITE_CORRUPT.code -> return StorageFailure.Corrupt(this, file)
        SQLiteErrorCode.SQLITE_FULL.code, SQLiteErrorCode.SQLITE_IOERR.code -> return StorageFailure.FullOrDisconnected(this, file)
        SQLiteErrorCode.SQLITE_NOTADB.code -> return StorageFailure.NotDatabase(this, file)
        SQLiteErrorCode.SQLITE_CANTOPEN.code -> return StorageFailure.CannotOpen(this, file)
    }
    return when (code) {
        SQLiteErrorCode.SQLITE_CONSTRAINT_FOREIGNKEY -> ConstraintViolation.ForeignKey(this)
        SQLiteErrorCode.SQLITE_CONSTRAINT_UNIQUE,
        SQLiteErrorCode.SQLITE_CONSTRAINT_PRIMARYKEY,
        SQLiteErrorCode.SQLITE_CONSTRAINT_ROWID -> ConstraintViolation.Unique(this)
        SQLiteErrorCode.SQLITE_CONSTRAINT_TRIGGER -> when {
            "FOREIGN KEY constraint failed" in message -> ConstraintViolation.ForeignKey(this)
            "within room_usage period" in message -> ConstraintViolation.OccupancyOutsideUsage(this)
            "overlaps another exception" in message -> ConstraintViolation.ExceptionOverlap(this)
            "room_occupancy_delta start >= end" in message || "effective start_time must be before end_time" in message ->
                ConstraintViolation.ExceptionTimeInverted(this)
            else -> this
        }
        else -> this
    }
}
