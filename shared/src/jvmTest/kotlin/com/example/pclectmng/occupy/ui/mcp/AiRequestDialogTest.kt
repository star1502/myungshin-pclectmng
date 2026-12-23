package com.example.pclectmng.occupy.ui.mcp

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import com.example.pclectmng.occupy.api.AiAnswer
import com.example.pclectmng.occupy.api.AiRequest
import com.example.pclectmng.occupy.api.AiRequests
import com.example.pclectmng.occupy.api.BookingByEachDate
import com.example.pclectmng.occupy.api.BookingByWeeklyPeriodicalRule
import com.example.pclectmng.occupy.api.BookingRequest
import com.example.pclectmng.occupy.db.SqliteConnector
import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.service.LocalOccupyApi
import com.example.pclectmng.occupy.service.OccupyService
import com.example.pclectmng.occupy.ui.App
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.OnUiThread
import com.example.pclectmng.occupy.ui.Sheet
import com.example.pclectmng.occupy.ui.UiSmokeTest
import java.nio.file.Files
import java.nio.file.Path
import java.sql.DriverManager
import java.util.concurrent.Executor
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Rule

/** AI의 등록 요청이 ‘등록’을 눌러야만, 고른 것만 저장되는지 */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class AiRequestDialogTest {
    @get:Rule val ui = OnUiThread()

    private lateinit var file: Path
    private lateinit var service: OccupyService
    private lateinit var api: LocalOccupyApi
    private lateinit var state: AppState
    private val asked = Asked()
    private val out = System.getenv("UI_SNAPSHOT_DIR")?.takeIf { it.isNotBlank() }?.let { Path.of(it).also(Files::createDirectories) }

    private class Asked : AiRequests {
        val list = mutableListOf<AiRequest>()
        val answers = mutableMapOf<String, AiAnswer>()
        override fun waiting() = list.filter { it.id !in answers }
        override fun answer(request: AiRequest, answer: AiAnswer) { answers[request.id] = answer }
    }

    @BeforeTest
    fun setUp() {
        file = Files.createTempFile("pclectmng-ask-ui", ".sqlite").also(Files::delete)
        SqliteConnector.open(file).use { UiSmokeTest().seed(it) }
        service = OccupyService.openInteractive(file)
        api = LocalOccupyApi(service)
        state = AppState(api, file, aiRequests = asked)
    }

    @AfterTest
    fun tearDown() {
        service.close()
        Files.deleteIfExists(file)
    }

    private val rooms get() = api.classrooms()
    private val day = LocalDate(2026, 12, 19)

    private fun booking(name: String, room: Int = 0, start: String = "07:00", end: String = "08:00", date: LocalDate = day, headcount: String = "") = BookingRequest(
        type = UsageType.NON_REGULAR_CLASS, semesterId = api.semesters().first().id, name = name, headcount = headcount, user = "시험", department = "교무팀", contact = "0100000000",
        weekly = false, dates = mapOf(date to listOf(BookingByEachDate(start, end, rooms[room].id))),
    )

    private fun weekly(name: String) = booking(name).copy(
        weekly = true, dates = emptyMap(),
        rules = listOf(BookingByWeeklyPeriodicalRule(setOf(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY), "06:00", "07:00", listOf(rooms[0].id), sinceDate = "2026-11-03", untilDate = "2026-11-26")),
    )

    private fun ask(vararg bookings: BookingRequest) = bookings.forEach { asked.list += AiRequest("r${asked.list.size}", it.copy(user = "", contact = "")) }
    private fun fill(rows: List<AiRow>) = rows.onEach { approval.enter(it, AiPerson("시험", "0100000000")) }
    private fun poll(times: Int = 2) = repeat(times) { state.receiveMcp(state.inbox.pollMcp()) }
    private val approval get() = assertIs<Sheet.AiRequests>(state.sheet).approval
    private fun rows() = api.readAiRows(approval.requests)
    private fun names() = api.allUsages().map { it.usageName }.toSet()

    private fun <T> scene(height: Int = 900, body: (ImageComposeScene) -> T): T {
        val scene = ImageComposeScene(1600, height, Density(1f)) { App(state, {}) }
        return try { body(scene) } finally { scene.close() }
    }

    private fun ImageComposeScene.shot(name: String) {
        repeat(4) { render(System.nanoTime()).close() }
        val png = render(System.nanoTime()).encodeToData(EncodedImageFormat.PNG)!!.bytes
        out?.let { Files.write(it.resolve("$name.png"), png) }
    }

    private fun ImageComposeScene.press(key: Key) {
        sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown))
        sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp))
        repeat(3) { render(System.nanoTime()).close() }
    }

    @Test
    fun oneRequestIsSavedOnlyAfterRegister() = scene { scene ->
        ask(weekly("보충수업"))
        poll()
        scene.shot("ai-1-single")
        // 창이 뜨는 순간에 누른 Enter로 등록되지 않는다.
        scene.press(Key.Enter)
        assertTrue("보충수업" !in names())
        assertEquals(emptyMap(), asked.answers)

        approval.register(fill(rows()))
        assertTrue("보충수업" in names())
        val answer = assertIs<AiAnswer.Registered>(asked.answers["r0"])
        assertEquals(8, answer.total)
        assertEquals(Sheet.AiRegistered(listOf(answer.usageId)), state.sheet)
        scene.shot("ai-9-done")
        state.sheet = null
        poll()
        assertNull(state.sheet, "처리한 요청은 다시 뜨지 않는다")
    }

    @Test
    fun nothingIsSavedUntilTheUserIsEntered() = scene { scene ->
        ask(booking("하나"), booking("둘", room = 1), booking("셋", start = "05:00", end = "06:00"))
        poll()
        val rows = rows()
        assertTrue(rows.all { it.state == AiRowState.Ready }, "사용자가 비어 있어도 입력 오류로 보지 않는다")
        approval.enter(rows[0], AiPerson("김교수", "0212345678", "박조교"))
        approval.register(rows)
        assertEquals(emptyMap(), asked.answers, "한 건이라도 비어 있으면 저장하지 않는다")
        assertNull(approval.progress)
        scene.shot("ai-10-missing")

        approval.enter(rows[1], AiPerson("이강사"))
        approval.choose(rows, listOf(rows[2]), false)
        approval.register(approval.chosen(rows))
        val saved = api.allUsages().associate { it.usageName to (it.userName to it.userContact) }
        assertEquals("김교수" to "0212345678", saved["하나"])
        assertEquals("박조교", api.allUsages().single { it.usageName == "하나" }.applicantName)
        assertEquals("이강사", saved.getValue("둘").first)
        assertTrue("셋" !in saved)
    }

    /** 누르는 바탕이 내용 아래에 있어도, 내용을 누르면 펼쳐지고 입력란을 누르면 펼쳐지지 않는다. */
    @Test
    fun pressingTheRowOpensItsDetailButPressingAnInputDoesNot() = scene { scene ->
        ask(booking("하나"), booking("둘", room = 1))
        poll()
        scene.shot("ai-12-closed")
        fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::all)
        fun nodes() = scene.semanticsOwners.flatMap { all(it.unmergedRootSemanticsNode) }
        fun click(node: SemanticsNode) {
            val at = node.boundsInRoot.center
            listOf(PointerEventType.Move, PointerEventType.Press, PointerEventType.Release).forEach { scene.sendPointerEvent(it, at, button = PointerButton.Primary.takeIf { _ -> it != PointerEventType.Move }) }
            repeat(4) { scene.render(System.nanoTime()).close() }
        }
        fun text(text: String) = nodes().filter { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true }
        click(nodes().first { it.config.contains(SemanticsActions.SetText) })
        assertEquals(0, text("등록할 날짜").size)
        click(text("하나").single())
        assertEquals(1, text("등록할 날짜").size)
    }

    @Test
    fun oneRequestWithoutTheUserIsNotSaved() = scene { scene ->
        ask(booking("한 건"))
        poll()
        approval.register(rows())
        assertEquals(emptyMap(), asked.answers)
        scene.shot("ai-11-single-missing")
    }

    @Test
    fun decliningSavesNothing() {
        ask(booking("거절"))
        poll()
        approval.decline()
        assertEquals<Map<String, AiAnswer>>(mapOf("r0" to AiAnswer.Declined), asked.answers)
        assertNull(state.sheet)
        assertTrue("거절" !in names())
    }

    @Test
    fun aWindowThatIsOpenIsNotReplaced() {
        state.sheet = Sheet.NewBooking
        ask(booking("나중"))
        poll()
        assertEquals<Sheet?>(Sheet.NewBooking, state.sheet)
        state.sheet = null
        poll()
        assertEquals(1, approval.requests.size)
        // 보는 사이에 들어온 요청은 불러와야 목록에 더해진다.
        ask(booking("더", room = 1))
        poll()
        assertEquals(1 to 1, approval.requests.size to approval.more.size)
        approval.showMore()
        assertEquals(2 to 0, approval.requests.size to approval.more.size)
        assertTrue(approval.several)
    }

    @Test
    fun manyRequestsAreSavedTogetherExceptTheOnesToCheck() = scene { scene ->
        api.saveBooking(booking("먼저 있던 일정", room = 1, start = "05:00", end = "06:00"))
        val plain = (0 until 34).map { i -> booking("특강 ${i + 1}", room = i % 2, start = "%02d:00".format(6 + i % 2), end = "%02d:00".format(7 + i % 2), date = LocalDate(2026, 11, 1 + i / 4 * 2 + (i % 4) / 2)) }
        ask(*plain.toTypedArray())
        ask(booking("정원 초과", room = 0, start = "04:00", end = "05:00", headcount = "999"), booking("중복", room = 1, start = "05:30", end = "06:30"))
        ask(booking("서로 겹침 1", start = "03:00", end = "04:00"), booking("서로 겹침 2", start = "03:30", end = "04:30"))
        poll()
        scene.shot("ai-2-several")
        val rows = rows()
        assertEquals(listOf(34, 3, 1, 0), AiRowState.entries.map { s -> rows.count { it.state == s } })
        assertEquals(34, approval.chosen(rows).size, "확인할 사항이 있는 요청은 직접 골라야 한다")

        approval.register(fill(approval.chosen(rows)))
        assertEquals(34, asked.answers.values.count { it is AiAnswer.Registered })
        assertEquals(4, approval.requests.size)
        assertTrue("중복" !in names() && "정원 초과" !in names())
        scene.shot("ai-3-left")

        // 모두 고르면 이미 있는 일정과 겹치는 것도, 서로 겹치는 둘도 저장되고 중복은 ‘처리할 중복’에 남는다.
        val left = rows()
        assertEquals(0, approval.chosen(left).size)
        approval.choose(left, left, true)
        approval.register(fill(approval.chosen(left)))
        assertTrue(names().containsAll(listOf("서로 겹침 1", "서로 겹침 2", "정원 초과", "중복")))
        assertEquals(1, assertIs<AiAnswer.Registered>(asked.answers["r35"]).conflicts)
        assertEquals(2, assertIs<AiAnswer.Registered>(asked.answers["r37"]).conflicts, "‘정원 초과’와 ‘서로 겹침 1’")
        val result = assertIs<Sheet.AiRegistered>(state.sheet)
        assertEquals(listOf(38, 0, 0), listOf(result.ids.size, result.declined, result.blocked))
        scene.shot("ai-4-result")
    }

    @Test
    fun aLockedFileStopsAndKeepsTheRest() = scene { scene ->
        ask(booking("하나"), booking("둘", room = 1))
        poll()
        val rows = rows()
        DriverManager.getConnection("jdbc:sqlite:$file").use { other ->
            other.createStatement().use { it.execute("BEGIN IMMEDIATE") }
            approval.register(fill(rows))
            other.createStatement().use { it.execute("ROLLBACK") }
        }
        assertNotNull(approval.failure)
        assertEquals(2, approval.requests.size)
        scene.shot("ai-5-failed")
        approval.register(fill(rows()))
        assertTrue(names().containsAll(listOf("하나", "둘")))
    }

    @Test
    fun aConflictCanBeRegisteredAndStaysUnresolved() = scene { scene ->
        api.saveBooking(booking("먼저"))
        ask(booking("뒤늦은 요청"))
        poll()
        scene.shot("ai-6-conflict")
        val before = api.conflicts().size
        assertEquals(AiRowState.Conflict, rows().single().state)
        assertEquals(0, approval.chosen(rows()).size, "중복이 있는 요청은 직접 골라야 한다")
        approval.register(fill(rows()))
        assertEquals(1, assertIs<AiAnswer.Registered>(asked.answers["r0"]).conflicts)
        assertEquals(before + 1, api.conflicts().size)
    }

    @Test
    fun aConflictThatWasNotShownStopsTheSave() {
        ask(booking("요청"))
        poll()
        val shown = rows()
        api.saveBooking(booking("그사이 등록"))
        approval.register(fill(shown))
        assertTrue("요청" !in names())
        assertEquals(1, approval.requests.size)
        assertEquals(AiRowState.Conflict, rows().single().state)
    }

    @Test
    fun anInputErrorCannotBeRegistered() {
        ask(booking("거꾸로", start = "08:00", end = "07:00"))
        poll()
        val rows = rows()
        assertEquals(AiRowState.Blocked, rows.single().state)
        approval.choose(rows, rows, true)
        assertEquals(0, approval.chosen(rows).size)
        approval.decline(rows)
        assertIs<AiAnswer.Blocked>(asked.answers["r0"])
    }

    /** 저장을 붙잡아 두고 ‘저장 중’ 화면을 본다. 붙잡은 일을 하나씩 풀면 한 건씩 저장된다. */
    @Test
    fun theSavingScreenFollowsEachRequestAndCanBeStopped() {
        val held = ArrayDeque<Runnable>()
        val worker = Executor { held += it }
        fun runAll() { while (held.isNotEmpty()) held.removeFirst().run() }
        state = AppState(api, file, worker, post = { it() }, aiRequests = asked)
        ask(*(0 until 5).map { booking("저장 $it", room = 0, start = "%02d:00".format(it + 1), end = "%02d:00".format(it + 2)) }.toTypedArray())
        poll()
        scene { scene ->
            repeat(5) { runAll(); scene.render(System.nanoTime()).close() }
            approval.register(fill(rows()))
            held.removeFirst().run()
            held.removeFirst().run()
            Thread.sleep(400)
            scene.shot("ai-7-saving")
            assertEquals(2, approval.progress?.saved?.size)
            assertEquals("r2", approval.progress?.current)
            approval.stop()
            held.removeFirst().run()
            assertNull(approval.progress)
            runAll()
            assertEquals(3, asked.answers.size, "저장 중이던 한 건까지만 저장한다")
            assertEquals(2, approval.requests.size)
        }
    }

    @Test
    fun theSavingScreenOfOneRequest() {
        val held = ArrayDeque<Runnable>()
        state = AppState(api, file, { held += it }, post = { it() }, aiRequests = asked)
        ask(weekly("보충수업"))
        poll()
        scene { scene ->
            repeat(5) { while (held.isNotEmpty()) held.removeFirst().run(); scene.render(System.nanoTime()).close() }
            approval.register(fill(rows()))
            scene.shot("ai-8-before")
            Thread.sleep(450)
            scene.shot("ai-8-saving")
            while (held.isNotEmpty()) held.removeFirst().run()
            assertIs<Sheet.AiRegistered>(state.sheet)
        }
    }
}
