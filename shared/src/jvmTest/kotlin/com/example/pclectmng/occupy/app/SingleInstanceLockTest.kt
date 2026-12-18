package com.example.pclectmng.occupy.app

import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** 자식 JVM에서 실행: 잠금을 잡아 보고 HELD나 REFUSED를 출력한다. 잡았으면 부모 프로세스가 끝낼 때까지 잠금을 유지한다. */
object TryInstanceLock {
    @JvmStatic
    fun main(args: Array<String>) {
        val lock = SingleInstanceLock.tryAcquire(Path.of(args[0]))
        println(if (lock == null) "REFUSED" else "HELD")
        System.out.flush()
        if (lock != null) Thread.sleep(60_000)
    }
}

/**
 * 프로그램이 하나만 실행되게 하는 잠금.
 * 실제로는 두 번째로 띄운 프로세스가 거부되어야 하므로, 다른 프로세스와 잠금이 겹치는 경우는 자식 JVM을 띄워 본다.
 */
class SingleInstanceLockTest {
    private lateinit var dir: Path
    private lateinit var file: Path

    @BeforeTest
    fun setUp() {
        dir = Files.createTempDirectory("pclectmng-instance")
        file = dir.resolve("app.lock")
    }

    @AfterTest
    fun tearDown() {
        dir.toFile().deleteRecursively()
    }

    private fun child(): Process {
        val java = Path.of(System.getProperty("java.home"), "bin", "java").toString()
        return ProcessBuilder(java, "-cp", System.getProperty("java.class.path"), TryInstanceLock::class.java.name, file.toString())
            .redirectErrorStream(true)
            .start()
    }

    /** 자식 JVM이 출력한 결과. 표준 오류도 같은 스트림으로 오므로 JVM 경고 줄은 건너뛴다. */
    private fun answerOf(p: Process): String? =
        generateSequence(p.inputStream.bufferedReader()::readLine).firstOrNull { it == "HELD" || it == "REFUSED" }

    @Test
    fun secondLaunchIsRefusedWhileFirstIsRunning() {
        SingleInstanceLock.tryAcquire(file)!!.use {
            val p = child()
            assertEquals("REFUSED", answerOf(p), "먼저 실행한 프로그램이 있는데 두 번째가 잠금을 잡았다")
            assertTrue(p.waitFor(60, TimeUnit.SECONDS), "자식 프로세스가 끝나지 않았다")
        }
        // 먼저 실행한 프로그램이 끝나면 다시 실행할 수 있다.
        val p = child()
        try {
            assertEquals("HELD", answerOf(p), "먼저 실행한 프로그램이 끝났는데도 잠금을 잡지 못했다")
        } finally {
            p.destroyForcibly().waitFor(60, TimeUnit.SECONDS)
        }
    }

    @Test
    fun lockIsReleasedWhenTheRunningProgramIsKilled() {
        val p = child()
        try {
            assertEquals("HELD", answerOf(p))
            assertNull(SingleInstanceLock.tryAcquire(file), "다른 프로세스가 실행 중인데 잠금을 잡았다")
        } finally {
            // 작업 관리자의 강제 종료와 같다(종료 훅이 돌지 않는다).
            p.destroyForcibly()
            assertTrue(p.waitFor(60, TimeUnit.SECONDS), "자식 프로세스가 끝나지 않았다")
        }
        assertTrue(Files.exists(file), "잠금 파일이 남아 있는 상태에서 시험해야 한다")
        SingleInstanceLock.tryAcquire(file).use { assertNotNull(it, "강제로 끝난 프로세스의 잠금이 풀리지 않아 다시 실행할 수 없다") }
    }

    @Test
    fun sameProcessCannotTakeItTwice() {
        val first = assertNotNull(SingleInstanceLock.tryAcquire(file))
        assertNull(SingleInstanceLock.tryAcquire(file))
        first.close()

        val second = assertNotNull(SingleInstanceLock.tryAcquire(file), "닫은 뒤에는 다시 잡을 수 있어야 한다")
        second.use {
            first.close() // 이미 닫은 잠금을 또 닫아도 지금 잡힌 잠금은 그대로다.
            assertNull(SingleInstanceLock.tryAcquire(file))
            val p = child()
            assertEquals("REFUSED", answerOf(p), "같은 프로세스 안에서 잠금을 다시 시도한 뒤 운영체제 잠금이 풀렸다")
            p.waitFor(60, TimeUnit.SECONDS)
        }
    }
}
