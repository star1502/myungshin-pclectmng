package com.example.pclectmng.occupy.db

import com.example.pclectmng.occupy.db.entity.Campus
import com.example.pclectmng.occupy.db.entity.ClassroomEntity
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** 자식 JVM 에서 실행: DB 를 열고 쓰기 트랜잭션 도중에 System.exit 으로 끝난다. close 는 부르지 않는다. */
object ExitMidTransaction {
    @JvmStatic
    fun main(args: Array<String>) {
        val db = SqliteConnector.open(Path.of(args[0]))
        db.transaction {
            insertClassroom(ClassroomEntity(campus = Campus.CAMPUS_1, name = "끝나기 직전", capacity = 1))
            exitProcess(0)
        }
    }
}

/** 자식 JVM 에서 실행: 쓰기 트랜잭션 도중에 READY 를 알리고 멈춰 기다린다. 부모가 SIGTERM 으로 끝낸다. */
object WaitMidTransaction {
    @JvmStatic
    fun main(args: Array<String>) {
        val db = SqliteConnector.open(Path.of(args[0]))
        db.transaction {
            insertClassroom(ClassroomEntity(campus = Campus.CAMPUS_1, name = "끝나기 직전", capacity = 1))
            println("READY")
            System.out.flush()
            Thread.sleep(60_000)
        }
    }
}

/**
 * 프로그램이 close 없이 끝나도 DB 연결이 닫히는지 본다.
 *
 * 쓰기 트랜잭션 도중에 연결이 닫히면 SQLite 가 트랜잭션을 되돌리고 저널 파일(-journal)을 지운다.
 * 연결을 닫지 못하고 프로세스가 사라지면 저널이 그대로 남는다(다음에 열 때 되돌려진다).
 * 그래서 끝난 뒤 저널이 없으면 종료 훅이 연결을 닫은 것이다.
 */
class ShutdownReleaseTest {
    private lateinit var dir: Path
    private lateinit var file: Path
    private val journal get() = dir.resolve("${file.fileName}-journal")

    @BeforeTest
    fun setUp() {
        dir = Files.createTempDirectory("pclectmng-exit")
        file = dir.resolve("exit.db")
        SqliteConnector.open(file).close() // 스키마만 만들어 둔다
    }

    @AfterTest
    fun tearDown() {
        dir.toFile().deleteRecursively()
    }

    private fun child(main: Any): Process {
        val java = Path.of(System.getProperty("java.home"), "bin", "java").toString()
        return ProcessBuilder(java, "-cp", System.getProperty("java.class.path"), main::class.java.name, file.toString())
            .redirectErrorStream(true)
            .start()
    }

    private fun assertReleasedAndRolledBack(output: String) {
        assertFalse(Files.exists(journal), "프로그램이 끝날 때 연결이 닫히지 않아 저널이 남았다\n$output")
        SqliteConnector.open(file).use { assertEquals(emptyList(), it.classrooms(), "끝나지 않은 쓰기가 남았다") }
    }

    @Test
    fun connectionIsClosedWhenProgramExitsMidTransaction() {
        val p = child(ExitMidTransaction)
        val output = p.inputStream.bufferedReader().readText()
        assertTrue(p.waitFor(60, TimeUnit.SECONDS), "자식 프로세스가 끝나지 않았다")
        assertEquals(0, p.exitValue(), output)
        assertReleasedAndRolledBack(output)
    }

    @Test
    fun connectionIsClosedWhenProgramIsTerminatedMidTransaction() {
        // Windows 의 Process.destroy 는 TerminateProcess 라 종료 훅이 돌지 않는다 (SIGKILL 과 같다)
        if (System.getProperty("os.name").startsWith("Windows")) return
        val p = child(WaitMidTransaction)
        val reader = p.inputStream.bufferedReader()
        // 표준 오류도 같은 스트림으로 오므로 READY 앞에 JVM 경고 줄이 올 수 있다
        // (JDK 24 부터 sqlite-jdbc 가 네이티브 라이브러리를 읽을 때 경고가 찍힌다). READY 가 나올 때까지 읽는다.
        val ready = generateSequence(reader::readLine).firstOrNull { it == "READY" }
        assertEquals("READY", ready, "자식 프로세스가 트랜잭션에 들어가지 못했다")
        assertTrue(Files.exists(journal), "쓰기 트랜잭션 도중에는 저널이 있어야 한다")
        p.destroy() // SIGTERM — Ctrl+C·kill·로그오프와 같이 JVM 이 종료 훅을 돌린다
        assertTrue(p.waitFor(60, TimeUnit.SECONDS), "자식 프로세스가 끝나지 않았다")
        assertReleasedAndRolledBack("(destroy 가 출력 스트림을 닫으므로 출력 없음)")
    }
}
