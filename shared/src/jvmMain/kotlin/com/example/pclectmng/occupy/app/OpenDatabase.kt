package com.example.pclectmng.occupy.app

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import kotlin.math.abs

/**
 * 데스크톱 앱에서 지금 열어 둔 데이터베이스 파일. 앱에서 적고 MCP 서버에서 읽어, 앱이 켜져 있는 동안 같은 파일을 쓰게 한다.
 *
 * [state]에 앱의 프로세스 번호와 시작 시각, 파일 경로를 적는다. 앱이 강제로 끝나 기록이 남아도, 그 프로세스가 없으면 닫힌 것으로 본다.
 * 프로세스 번호는 다른 프로그램에 다시 쓰일 수 있으므로 시작 시각도 함께 견준다.
 */
class OpenDatabase(private val state: Path = defaultState()) {

    fun publish(database: Path, process: ProcessHandle = ProcessHandle.current()) {
        Files.createDirectories(state.parent)
        // 읽는 쪽에서 쓰다 만 내용을 보지 않도록 다 적은 파일로 바꿔 놓는다.
        val draft = state.resolveSibling("${state.fileName}.${process.pid()}.tmp")
        Files.writeString(draft, "${process.pid()}\n${process.startedAt()}\n${database.toAbsolutePath().normalize()}")
        Files.move(draft, state, REPLACE_EXISTING, ATOMIC_MOVE)
    }

    fun clear() {
        Files.deleteIfExists(state)
    }

    /** 앱에서 열어 둔 파일. 앱이 꺼져 있거나 열어 둔 파일이 없으면 null */
    fun current(): Path? = runCatching {
        val (pid, startedAt, database) = Files.readString(state).split('\n', limit = 3)
        val app = ProcessHandle.of(pid.toLong()).orElse(null)?.takeIf { it.isAlive } ?: return null
        Path.of(database).takeIf { abs(app.startedAt() - startedAt.toLong()) <= START_TOLERANCE_MS }
    }.getOrNull()

    private companion object {
        /** 운영체제에 따라 시작 시각이 조금 다르게 계산될 수 있다. */
        const val START_TOLERANCE_MS = 2_000L

        /** 임시 폴더는 오래 켜 둔 사이에 운영체제가 비울 수 있어 사용자 폴더에 둔다. */
        fun defaultState(): Path = Path.of(System.getProperty("user.home"), ".pclectmng", "open-database")

        fun ProcessHandle.startedAt(): Long = info().startInstant().map { it.toEpochMilli() }.orElse(0L)
    }
}
