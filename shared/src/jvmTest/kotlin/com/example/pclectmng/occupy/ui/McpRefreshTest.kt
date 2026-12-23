package com.example.pclectmng.occupy.ui

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.example.pclectmng.occupy.DTO.AiApp
import com.example.pclectmng.occupy.DTO.AiConnectionDTO
import com.example.pclectmng.occupy.DTO.AiConnectionState
import com.example.pclectmng.occupy.api.AiConnections
import com.example.pclectmng.occupy.DTO.McpActivityDTO
import com.example.pclectmng.occupy.DTO.McpOutcome
import com.example.pclectmng.occupy.api.BookingByEachDate
import com.example.pclectmng.occupy.api.BookingRequest
import com.example.pclectmng.occupy.api.SaveResult
import com.example.pclectmng.occupy.app.LocalApi
import com.example.pclectmng.occupy.app.McpActivityLog
import com.example.pclectmng.occupy.app.openLocalApi
import com.example.pclectmng.occupy.db.SqliteConnector
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.service.LocalOccupyApi
import com.example.pclectmng.occupy.service.OccupyService
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Rule

/** 다른 연결(MCP 서버)에서 등록한 사용이 열린 화면에 저절로 나타나는지 */
@OptIn(ExperimentalComposeUiApi::class)
class McpRefreshTest {
    @get:Rule val ui = OnUiThread()

    private lateinit var file: Path
    private lateinit var service: OccupyService
    private lateinit var state: AppState
    private lateinit var mcp: LocalApi
    private val day = LocalDate(2026, 12, 19)
    private var registered = 0
    private val out = System.getenv("UI_SNAPSHOT_DIR")?.takeIf { it.isNotBlank() }?.let { Path.of(it).also(Files::createDirectories) }

    @BeforeTest
    fun setUp() {
        file = Files.createTempFile("pclectmng-mcp-ui", ".sqlite").also(Files::delete)
        SqliteConnector.open(file).use { UiSmokeTest().seed(it) }
        mcp = openLocalApi(file)
        service = OccupyService.openInteractive(file)
        state = AppState(LocalOccupyApi(service), file, readMcpActivities = McpActivityLog(file)::readIfChanged, aiConnections = FakeConnections())
    }

    @AfterTest
    fun tearDown() {
        service.close()
        mcp.close()
        Files.deleteIfExists(file)
        Files.deleteIfExists(log)
    }

    private val log get() = file.resolveSibling("${file.fileName}.mcp.log")

    private fun activity(outcome: McpOutcome, summary: String, id: RoomUsageId? = null) =
        McpActivityDTO(LocalDateTime(2026, 12, 18, 9, 30), if (id == null) "신청 검색" else "사용 등록 요청", outcome, summary, id)

    /** 부를 때마다 다른 강의실에 등록해 서로 겹치지 않게 한다. */
    private fun register(name: String): RoomUsageId {
        val room = mcp.api.classrooms()[registered++]
        val request = BookingRequest(
            type = UsageType.NON_REGULAR_CLASS, semesterId = mcp.api.semesters().first().id, name = name, headcount = "", user = "시험", weekly = false,
            dates = mapOf(day to listOf(BookingByEachDate("07:00", "08:00", room.id))),
        )
        val id = assertIs<SaveResult.Saved<RoomUsageId>>(mcp.api.saveBooking(request)).value
        mcp.activityLog.append(activity(McpOutcome.REGISTERED, "‘$name’ 사용 1회가 등록됨", id))
        return id
    }

    @Test
    fun anOpenWindowShowsTheRegistrationByItself() {
        state.day = day
        state.go(View.Week, state.api.classrooms().first().id)
        val scene = ImageComposeScene(1600, 900, Density(1f)) { App(state, {}) }
        try {
            fun shot(name: String) = scene.render(System.nanoTime()).encodeToData(EncodedImageFormat.PNG)!!.bytes.also { out?.let { dir -> Files.write(dir.resolve("$name.png"), it) } }
            shot("mcp-0-before")
            mcp.activityLog.append(activity(McpOutcome.READ, "2026-2 전체: 5건"))
            val id = register("MCP 특강")
            val until = System.nanoTime() + 10_000_000_000
            while (state.revision == 0 && System.nanoTime() < until) {
                Thread.sleep(50)
                scene.render(System.nanoTime()).close()
            }
            assertEquals(1, state.revision)
            assertEquals(Sheet.AiRegistered(listOf(id)), state.sheet)
            repeat(3) { scene.render(System.nanoTime()).close() }
            shot("mcp-1-after")
            state.sheet = null
            state.go(View.Mcp)
            state.peekWhat = PeekTarget(id)
            repeat(3) { scene.render(System.nanoTime()).close() }
            shot("mcp-2-history")
        } finally {
            scene.close()
        }
    }

    @Test
    fun anOpenDialogIsNotDisturbedUntilItCloses() {
        state.sheet = Sheet.NewBooking
        val ids = mutableListOf(register("하나"), register("둘"))
        state.receiveMcp(state.inbox.pollMcp())
        assertEquals(Sheet.NewBooking to 0, state.sheet to state.revision)
        state.sheet = null
        state.receiveMcp(state.inbox.pollMcp())
        assertEquals(Sheet.AiRegistered(ids) to 1, state.sheet to state.revision)
        state.receiveMcp(state.inbox.pollMcp())
        assertEquals(1, state.revision, "한 번만 다시 읽는다")

        // 결과 창이 떠 있는 사이의 등록은 그 창에 이어 붙이고 뒤의 화면도 다시 읽는다.
        ids += register("셋")
        state.receiveMcp(state.inbox.pollMcp())
        assertEquals(Sheet.AiRegistered(ids) to 2, state.sheet to state.revision)
        val scene = ImageComposeScene(1600, 1100, Density(1f)) { App(state, {}) }
        try {
            repeat(3) { scene.render(System.nanoTime()).close() }
            val png = scene.render(System.nanoTime()).encodeToData(EncodedImageFormat.PNG)!!.bytes
            out?.let { Files.write(it.resolve("mcp-3-several.png"), png) }
        } finally {
            scene.close()
        }
    }

    @Test
    fun readingAloneDoesNotRefreshAndOldRecordsAreNotAnnounced() {
        register("먼저 등록")
        val reopened = AppState(LocalOccupyApi(service), file, readMcpActivities = McpActivityLog(file)::readIfChanged)
        mcp.activityLog.append(activity(McpOutcome.READ, "줄\n바꿈\t탭"))
        reopened.receiveMcp(reopened.inbox.pollMcp())
        assertEquals(listOf("‘먼저 등록’ 사용 1회가 등록됨", "줄 바꿈 탭"), reopened.inbox.mcpActivities.map { it.summary })
        assertNull(reopened.sheet)
        assertEquals(0, reopened.revision)

        // 기록 파일을 지운 뒤의 등록도 놓치지 않는다. 적는 중인 줄은 읽지 않는다.
        Files.delete(log)
        val id = register("다시 시작")
        Files.writeString(log, Files.readString(log) + "2026-12-18T09:31\tREAD")
        reopened.receiveMcp(reopened.inbox.pollMcp())
        assertEquals(1, reopened.inbox.mcpActivities.size)
        assertEquals(1, reopened.revision)
        assertEquals(Sheet.AiRegistered(listOf(id)), reopened.sheet)
    }
}

/** 앱마다 다른 상태를 보여 주는 연결. 단추를 누르면 상태만 바꾼다. */
private class FakeConnections : AiConnections {
    private val states = mutableMapOf(AiApp.CLAUDE to AiConnectionState.CONNECTED, AiApp.ANTIGRAVITY to AiConnectionState.DISCONNECTED, AiApp.CHATGPT to AiConnectionState.OUTDATED)
    override fun all() = states.map { (app, state) -> AiConnectionDTO(app, state) }
    override fun connect(app: AiApp) { states[app] = AiConnectionState.CONNECTED }
    override fun disconnect(app: AiApp) { states[app] = AiConnectionState.DISCONNECTED }
}
