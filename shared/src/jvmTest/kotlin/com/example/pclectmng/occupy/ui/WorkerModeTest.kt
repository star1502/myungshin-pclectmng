package com.example.pclectmng.occupy.ui

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.example.pclectmng.occupy.db.SqliteConnector
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.service.LocalOccupyApi
import com.example.pclectmng.occupy.service.OccupyService
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Rule
import java.io.ByteArrayInputStream
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * 조회·저장을 작업 스레드에서 실행할 때의 화면. 같은 자료를 그 자리에서 읽어 그린 화면과 점 하나까지 같아야 한다.
 * 화면 스레드로 돌아오는 일([AppState]의 post)은 대기열에 모아 테스트 스레드에서 실행한다.
 */
@OptIn(ExperimentalComposeUiApi::class)
class WorkerModeTest {
    @get:Rule val ui = OnUiThread()

    private val worker = Executors.newSingleThreadExecutor()
    private val posts = ConcurrentLinkedQueue<() -> Unit>()
    private lateinit var files: List<Path>
    private lateinit var services: List<OccupyService>
    private lateinit var direct: AppState
    private lateinit var async: AppState

    private fun d(s: String) = LocalDate.parse(s)

    @BeforeTest
    fun setUp() {
        files = List(2) { Files.createTempFile("pclectmng-worker", ".sqlite").also(Files::delete) }
        files.forEach { file -> SqliteConnector.open(file).use { UiSmokeTest().seed(it) } }
        services = files.map { OccupyService.openInteractive(it) }
        direct = AppState(LocalOccupyApi(services[0]), files[0])
        async = AppState(LocalOccupyApi(services[1]), files[0], worker, post = { posts += it })
    }

    @AfterTest
    fun tearDown() {
        worker.shutdownNow()
        services.forEach { it.close() }
        files.forEach(Files::deleteIfExists)
    }

    /** 작업 스레드의 일이 끝나고 화면 스레드로 돌아올 일도 없을 때까지 돌린다. [frame]은 그사이 화면을 다시 그린다. */
    private fun settle(frame: () -> Unit = {}) {
        var quiet = 0
        repeat(200) {
            frame()
            worker.submit {}.get()
            if (posts.isEmpty()) {
                if (++quiet == 3) return
            } else {
                quiet = 0
                while (true) (posts.poll() ?: break)()
            }
        }
        fail("조회가 끝나지 않습니다.")
    }

    private fun shot(state: AppState, width: Int, height: Int, wait: Boolean): ByteArray {
        val scene = ImageComposeScene(width, height, Density(1f)) { App(state, {}) }
        try {
            var time = 0L
            if (wait) settle { scene.render(time); time += 16_000_000 }
            // 그 자리에서 읽은 화면도 몇 장면을 넘긴다. 열리자마자 입력칸에 포커스를 두는 화면(사용 등록)은 한 장면 뒤에 포커스가 그려진다.
            else repeat(3) { scene.render(time); time += 16_000_000 }
            return checkNotNull(scene.render(time).encodeToData(EncodedImageFormat.PNG)).bytes
        } finally {
            scene.close()
        }
    }

    private fun same(name: String, width: Int = 1600, height: Int = 900, arrange: AppState.() -> Unit) {
        listOf(direct, async).forEach { it.arrange() }
        settle()
        // 저장 시각은 두 화면을 만든 때가 달라 다를 수 있다.
        async.savedAt = direct.savedAt
        val expected = shot(direct, width, height, wait = false)
        val actual = shot(async, width, height, wait = true)
        assertNull(async.error, "$name: ${async.error}")
        assertNull(async.readError, "$name: ${async.readError}")
        assertContentEquals(expected, actual, "$name 화면이 그 자리에서 읽어 그린 화면과 다릅니다.")
    }

    @Test
    fun everyScreenLooksTheSameWhenItIsLoadedOnTheWorker() {
        val usage = direct.api.semesters().first().let { sem -> direct.api.usagesOf(sem.id).first { it.usageName == "자료구조 (02분반)" } }
        val wed = usage.roomOccupancies.first { DayOfWeek.WEDNESDAY in it.days }
        val pending = direct.api.semesters().first().let { sem -> direct.api.usagesOf(sem.id).first { it.isPending } }
        val room = direct.api.classrooms().first { it.name == "명신관 301 PC실" }
        val target = PeekTarget(usage.id, wed.id, d("2026-12-16"))

        same("주간 시간표와 상세") { day = d("2026-12-16"); go(View.Week, room.id); peekWhat = target }
        same("좁은 창", 1024, 720) {}
        same("하루 보기", 720, 720) { peekWhat = null }
        same("월 보기") { timetableMode = TimetableMode.MONTH }
        same("일정 수정") { timetableMode = TimetableMode.WEEK; sheet = Sheet.Edit(target) }
        same("일정 휴강·삭제") { sheet = Sheet.Cancel(target) }
        same("사용 등록") { sheet = Sheet.NewBooking }
        same("내보내기") { sheet = Sheet.Export }
        same("일시 변경 내역") { sheet = Sheet.Changes(listOf(usage.id)) }
        listOf(View.Overview, View.List, View.Classes, View.Conflicts, View.Rooms, View.Programs, View.Semesters, View.About, View.Holidays).forEach { v ->
            same(v.name) { sheet = null; go(v) }
        }
        same("목록에서 연 예약") { go(View.List); peekWhat = PeekTarget(pending.id) }
        same("신청 수정") { sheet = Sheet.EditInfo(pending.id) }
        same("선택한 신청 처리") { sheet = Sheet.BulkCancel(listOf(pending.id, usage.id)) }
    }

    @Test
    fun aSaveRunsOnTheWorkerAndTheScreenFollowsIt() {
        val pending = direct.api.semesters().first().let { sem -> direct.api.usagesOf(sem.id).first { it.isPending } }
        same("저장 전") { go(View.List); peekWhat = PeekTarget(pending.id) }

        // 작업 스레드를 붙잡아 두고 저장을 두 번 누른다. 결과가 오기 전에는 저장 중이고, 두 번째는 시작되지 않는다.
        val hold = CountDownLatch(1)
        worker.execute { hold.await() }
        var done = 0
        async.write("예약 확정 완료", then = { done++ }) { confirmUsages(listOf(pending.id)) }
        assertTrue(async.saving)
        async.write("예약 확정 완료", then = { done++ }) { confirmUsages(listOf(pending.id)) }
        assertEquals(0, done)
        hold.countDown()
        settle()
        assertEquals(1, done)
        assertEquals(false, async.saving)
        assertEquals("예약 확정 완료", async.toast)
        assertEquals(false, async.api.findUsage(pending.id)!!.isPending)

        // 같은 저장을 그 자리에서 실행한 화면과 같아진다(확정 버튼이 없어지고 유형 표시가 바뀐다).
        direct.write("예약 확정 완료") { confirmUsages(listOf(pending.id)) }
        same("저장 후") {}
    }

    @Test
    fun aFailedSaveShowsTheSentenceFromTheApi() {
        var failed = false
        var then = false
        async.write<Unit>("취소됨", then = { then = true }, failed = { failed = true }) { cancelUsages(listOf(RoomUsageId(999_999))) }
        assertNull(async.error)
        settle()
        assertTrue(failed && !then)
        assertNotNull(async.error)
        assertEquals(false, async.saving)
        assertEquals(runCatching { direct.api.cancelUsages(listOf(RoomUsageId(999_999))) }.exceptionOrNull()?.message, async.error)
    }

    @Test
    fun readsStartedTogetherAreAppliedTogether() {
        val applied = mutableListOf<String>()
        async.load({ "강의실" }) { applied += it }
        async.load({ "일정" }) { applied += it }
        worker.submit {}.get()
        // 첫 결과만 화면 스레드에 도착했을 때는 아무것도 반영되지 않는다.
        posts.poll()!!()
        assertEquals(emptyList(), applied)
        posts.poll()!!()
        assertEquals(listOf("강의실", "일정"), applied)

        // 버린 조회의 결과는 반영되지 않는다.
        val drop = async.load({ "낡은 값" }) { applied += it }
        drop()
        settle()
        assertEquals(listOf("강의실", "일정"), applied)
    }

    @Test
    fun movingTheDayDoesNotWaitForTheStorage() {
        // 작업 스레드가 막혀 있어도 날짜와 학기는 읽어 둔 학기 목록으로 바로 바뀐다.
        val hold = CountDownLatch(1)
        worker.execute { hold.await() }
        async.day = d("2026-12-25")
        assertEquals(d("2026-12-25"), async.day)
        assertEquals(direct.also { it.day = d("2026-12-25") }.semesterId, async.semesterId)
        hold.countDown()
        settle()
    }

    @Test
    fun switchingTilesKeepsPeekPanelAndGridLayoutStableWhileLoading() {
        val room = direct.api.classrooms().first { it.name == "명신관 301 PC실" }
        val occurrences = direct.api.effectiveOccupancies(room.id, d("2026-12-14"), d("2026-12-20"))
        val first = occurrences.first()
        val second = occurrences.first { it.occupancyId != first.occupancyId || it.date != first.date }
        val targetA = PeekTarget(first.usageId, first.occupancyId, first.date)
        val targetB = PeekTarget(second.usageId, second.occupancyId, second.date)

        fun renderPngBytes(scene: ImageComposeScene, time: Long): ByteArray =
            checkNotNull(scene.render(time).encodeToData(EncodedImageFormat.PNG)).bytes

        fun regionPixels(png: ByteArray, xRange: IntRange, yRange: IntRange): IntArray {
            val image = ImageIO.read(ByteArrayInputStream(png))
            val out = IntArray(xRange.count() * yRange.count())
            var idx = 0
            for (y in yRange) {
                for (x in xRange) out[idx++] = image.getRGB(x, y)
            }
            return out
        }

        async.day = d("2026-12-16")
        async.go(View.Week, room.id)
        async.peekWhat = targetA
        val scene = ImageComposeScene(1600, 900, Density(1f)) { App(async, {}) }
        try {
            var time = 0L
            settle { scene.render(time); time += 16_000_000 }
            val settledA = renderPngBytes(scene, time)

            // 작업 스레드를 멈춰 두고 다른 타일로 전환한다.
            // 새 상세가 올 때까지 오른쪽 상세 패널(폭 360dp)이 사라지거나 빈 화면으로 깜빡이지 않아야 한다.
            val hold = CountDownLatch(1)
            worker.execute { hold.await() }
            async.peekWhat = targetB
            time += 16_000_000
            val duringSwitch = renderPngBytes(scene, time)

            val peekX = 1260 until 1600
            val peekY = 60 until 900
            assertContentEquals(
                regionPixels(settledA, peekX, peekY),
                regionPixels(duringSwitch, peekX, peekY),
                "타일 전환 중 상세 패널이 사라지거나 빈 화면으로 깜빡였습니다.",
            )

            hold.countDown()
            settle { scene.render(time); time += 16_000_000 }
            val settledB = renderPngBytes(scene, time)

            direct.day = d("2026-12-16")
            direct.go(View.Week, room.id)
            direct.peekWhat = targetB
            async.savedAt = direct.savedAt
            val expectedB = shot(direct, 1600, 900, wait = false)
            assertContentEquals(expectedB, settledB, "타일 전환이 끝난 뒤 화면이 동기 렌더링과 다릅니다.")
        } finally {
            scene.close()
        }
    }
}
