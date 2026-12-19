package com.example.pclectmng.occupy.ui

import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.model.Campus
import com.example.pclectmng.occupy.service.LocalOccupyApi
import com.example.pclectmng.occupy.service.OccupyService
import java.nio.file.Path
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.swing.SwingUtilities
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** 오래 걸리는 작업은 화면 스레드 밖에서 실행되고, 결과는 화면 스레드에 전달된다. 그동안 저장소 호출은 하나씩 차례로 실행된다. */
class LongWorkTest {
    private lateinit var service: OccupyService
    private lateinit var api: LocalOccupyApi
    private val worker = Executors.newSingleThreadExecutor()

    @BeforeTest
    fun setUp() {
        service = OccupyService.openInMemory()
        api = LocalOccupyApi(service)
    }

    @AfterTest
    fun tearDown() {
        worker.shutdownNow()
        service.close()
    }

    @Test
    fun longWorkRunsOffTheCallingThreadAndReportsBackOnTheUiThread() {
        val state = AppState(api, Path.of("long-work.db"), worker)
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val finished = CountDownLatch(1)
        var workThread: Thread? = null
        var doneOnUiThread = false
        var result: Result<Int>? = null
        val caller = Thread.currentThread()

        state.runLong("PDF 3장 저장 중…", {
            workThread = Thread.currentThread()
            started.countDown()
            release.await()
            3
        }) {
            doneOnUiThread = SwingUtilities.isEventDispatchThread()
            result = it
            finished.countDown()
        }
        // 부른 쪽은 기다리지 않고 돌아온다. 작업이 끝나기 전에는 이름이 남아 있고 다른 긴 작업은 시작되지 않는다.
        assertTrue(started.await(5, TimeUnit.SECONDS))
        assertEquals("PDF 3장 저장 중…", state.busy)
        var second = false
        state.runLong("Excel 저장 중…", { second = true }) {}
        release.countDown()
        assertTrue(finished.await(5, TimeUnit.SECONDS))
        SwingUtilities.invokeAndWait {}

        assertTrue(workThread != null && workThread != caller)
        assertTrue(doneOnUiThread)
        assertEquals(3, result?.getOrNull())
        assertNull(state.busy)
        assertEquals(false, second)
    }

    @Test
    fun aFailureInLongWorkIsDeliveredAsAResult() {
        val state = AppState(api, Path.of("long-work.db"), worker)
        val finished = CountDownLatch(1)
        var message: String? = null
        state.runLong<Unit>("PDF 저장 중…", { error("디스크 공간 부족") }) {
            message = it.exceptionOrNull()?.message
            finished.countDown()
        }
        assertTrue(finished.await(5, TimeUnit.SECONDS))
        assertEquals("디스크 공간 부족", message)
        assertNull(state.busy)
    }

    @Test
    fun withoutAWorkerLongWorkRunsInPlace() {
        val state = AppState(api, Path.of("long-work.db"))
        var result: Result<String>? = null
        state.runLong("Excel 저장 중…", { "완료" }) { result = it }
        assertEquals("완료", result?.getOrNull())
        assertNull(state.busy)
    }

    @Test
    fun storageCallsFromTwoThreadsRunOneAtATime() {
        val threads = (0 until 2).map { n ->
            Thread {
                repeat(100) { i ->
                    api.saveClassroom(ClassroomDTO(campus = Campus.CAMPUS_1, name = "방 $n-$i", capacity = 30, programs = emptyList()), emptyList())
                    api.classrooms()
                }
            }
        }
        val failures = mutableListOf<Throwable>()
        threads.forEach { t -> t.setUncaughtExceptionHandler { _, e -> synchronized(failures) { failures += e } }; t.start() }
        threads.forEach { it.join() }
        assertEquals(emptyList(), failures)
        assertEquals(200, api.classrooms().size)
    }
}
