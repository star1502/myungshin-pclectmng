package com.example.pclectmng.occupy.db

import org.sqlite.SQLiteErrorCode
import org.sqlite.SQLiteException
import java.sql.SQLException

/**
 * SQLite 가 제약(외래 키·UNIQUE·트리거)으로 쓰기를 거부했다. 화면은 오류 문구 대신 이 타입으로 갈래를 나눈다.
 * 원래 예외의 메시지·SQLState·오류 코드를 그대로 갖고, 원래 예외를 cause 로 둔다.
 */
sealed class ConstraintViolation(cause: SQLException) : SQLException(cause.message, cause.sqlState, cause.errorCode, cause) {
    /** 외래 키 — 없는 항목을 가리키거나, 다른 기록이 쓰고 있는 항목을 지우려 했다. */
    class ForeignKey(cause: SQLException) : ConstraintViolation(cause)

    /** UNIQUE — 이름 등이 겹친다. 기본 키가 겹친 경우도 여기에 든다. */
    class Unique(cause: SQLException) : ConstraintViolation(cause)

    /** 세부내역 기간이 장소사용 기간을 벗어났다 (트리거). */
    class OccupancyOutsideUsage(cause: SQLException) : ConstraintViolation(cause)

    /** 같은 세부내역의 날짜별 변경(예외) 기간이 겹친다 (트리거). */
    class ExceptionOverlap(cause: SQLException) : ConstraintViolation(cause)
}

/**
 * sqlite-jdbc 의 확장 결과 코드로 제약 위반을 [ConstraintViolation] 으로 바꾼다. 해당하지 않으면 그대로 돌려준다.
 * 트리거의 RAISE 는 모두 SQLITE_CONSTRAINT_TRIGGER 라서 문구로 구별한다 — 문구를 보는 곳은 여기뿐이다.
 *  - ON DELETE RESTRICT 는 SQLite 안에서 RAISE 로 처리되어, 지울 수 없는 외래 키 오류도 이 코드와 SQLite 의 문구로 온다.
 *  - 나머지는 schema.sql·migrate_*.sql 트리거의 RAISE 문구다.
 */
internal fun SQLException.typed(): SQLException {
    val code = (this as? SQLiteException)?.resultCode ?: return this
    val message = message.orEmpty()
    return when (code) {
        SQLiteErrorCode.SQLITE_CONSTRAINT_FOREIGNKEY -> ConstraintViolation.ForeignKey(this)
        SQLiteErrorCode.SQLITE_CONSTRAINT_UNIQUE,
        SQLiteErrorCode.SQLITE_CONSTRAINT_PRIMARYKEY,
        SQLiteErrorCode.SQLITE_CONSTRAINT_ROWID -> ConstraintViolation.Unique(this)
        SQLiteErrorCode.SQLITE_CONSTRAINT_TRIGGER -> when {
            "FOREIGN KEY constraint failed" in message -> ConstraintViolation.ForeignKey(this)
            "within room_usage period" in message -> ConstraintViolation.OccupancyOutsideUsage(this)
            "overlaps another exception" in message -> ConstraintViolation.ExceptionOverlap(this)
            else -> this
        }
        else -> this
    }
}
