package com.example.pclectmng.occupy.db

import java.nio.file.Path
import java.sql.SQLException

/**
 * 파일의 상태 때문에 읽거나 쓰지 못했다(제약 위반과 달리 요청의 내용과는 상관이 없다).
 * 어느 파일인지([file], 메모리 DB는 null)와 갈래가 함께 담긴다. 원래 예외가 cause로 들어간다.
 */
sealed class StorageFailure(cause: SQLException, val file: Path?) : SQLException(cause.message, cause.sqlState, cause.errorCode, cause) {
    /** 읽기 전용 파일에 쓰려 했다. */
    class ReadOnly(cause: SQLException, file: Path?) : StorageFailure(cause, file)

    /** 잠금이 풀리지 않았다. 대기 설정 [waitedSeconds]가 0이면 기다리지 않는다. */
    class Busy(cause: SQLException, file: Path?, val waitedSeconds: Int) : StorageFailure(cause, file)

    /** 파일의 내용이 손상됐다. */
    class Corrupt(cause: SQLException, file: Path?) : StorageFailure(cause, file)

    /** 디스크가 가득 찼거나 파일을 읽고 쓰는 중에 입출력 오류가 났다(공유 폴더 연결 끊김 등). */
    class FullOrDisconnected(cause: SQLException, file: Path?) : StorageFailure(cause, file)

    /** SQLite 파일이 아니다. */
    class NotDatabase(cause: SQLException, file: Path?) : StorageFailure(cause, file)

    /** 파일을 열 수 없다(권한이 없거나 폴더가 없다). */
    class CannotOpen(cause: SQLException, file: Path?) : StorageFailure(cause, file)

    /** 파일에 적힌 형식 버전([fileVersion])의 구조가 아니어서 새 버전으로 올리지 못했다. */
    class VersionMismatch(cause: SQLException, file: Path?, val fileVersion: Int) : StorageFailure(cause, file)

    /** 파일에 적힌 형식 버전([fileVersion])이 [SqliteConnector.OLDEST_SCHEMA_VERSION]보다 낮아 새 버전으로 올릴 수 없다. 파일은 바뀌지 않는다. */
    class TooOld(file: Path?, val fileVersion: Int) :
        StorageFailure(SQLException("schema $fileVersion is older than ${SqliteConnector.OLDEST_SCHEMA_VERSION}"), file)
}
