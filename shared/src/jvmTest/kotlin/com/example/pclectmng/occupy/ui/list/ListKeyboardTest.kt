package com.example.pclectmng.occupy.ui.list

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerKeyboardModifiers
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import com.example.pclectmng.occupy.DTO.UsageRowDTO
import com.example.pclectmng.occupy.api.UsageListQuery
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.seed.Semester2026_2
import com.example.pclectmng.occupy.service.LocalOccupyApi
import com.example.pclectmng.occupy.service.OccupyService
import com.example.pclectmng.occupy.ui.App
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.OnUiThread
import com.example.pclectmng.occupy.ui.Sheet
import com.example.pclectmng.occupy.ui.View
import com.example.pclectmng.occupy.ui.common.PeekWidth
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Rule
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 수업 목록을 2026-2 예시 데이터로 그려, 키와 마우스로 엑셀처럼 고르는지 본다.
 * 창 단축키(Esc 등)는 창에서 처리하므로, 화면에서 쓰지 않은 키는 [AppState.onKey]에 넘긴다(main.kt의 창과 같다).
 * UI_SNAPSHOT_DIR을 주면 단계마다 PNG를 남긴다.
 */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class ListKeyboardTest {
    @get:Rule val ui = OnUiThread()

    private val out = System.getenv("UI_SNAPSHOT_DIR")?.let { Path.of(it).also(Files::createDirectories) }
    private val db = OccupyService.openInMemory().also { Semester2026_2.load(it) }
    private val api = LocalOccupyApi(db)
    private val state = AppState(api, Path.of("test.db")).apply { go(View.Classes) }
    private val rows: List<UsageRowDTO> = api.usageList(UsageListQuery(state.semesterId, classes = true)).shown
    private val ids: List<RoomUsageId> = rows.map { it.usage.id }
    private var width = 1600

    @AfterTest
    fun close() = db.close()

    private fun scene(width: Int = 1600, height: Int = 900): ImageComposeScene {
        this.width = width
        return ImageComposeScene(width, height, Density(1f)) { App(state, {}) }.also { s -> repeat(3) { s.render() } }
    }

    private fun ImageComposeScene.press(key: Key, shift: Boolean = false, ctrl: Boolean = false) {
        val down = KeyEvent(key, KeyEventType.KeyDown, isCtrlPressed = ctrl, isShiftPressed = shift)
        if (!sendKeyEvent(down)) state.onKey(down, wide = width >= 1280)
        sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp, isCtrlPressed = ctrl, isShiftPressed = shift))
        repeat(3) { render() }
    }

    private fun ImageComposeScene.nodes(): List<SemanticsNode> {
        fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::all)
        return semanticsOwners.flatMap { all(it.rootSemanticsNode) }
    }

    private fun SemanticsNode.text() = config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }.orEmpty()

    /** 목록에서 [index]번 행(그 행 전체를 덮는 누를 수 있는 칸) */
    private fun ImageComposeScene.row(index: Int): SemanticsNode {
        val r = rows[index]
        val found = nodes().filter { SemanticsActions.OnClick in it.config && r.usage.usageName in it.text() && r.usage.userName in it.text() }
        assertTrue(found.isNotEmpty(), "${index}번 행(${r.usage.usageName})이 화면에 없음")
        return found.maxBy { it.boundsInRoot.width }
    }

    /** [index]번 행의 맨 앞 체크 상자 */
    private fun ImageComposeScene.checkbox(index: Int): SemanticsNode =
        row(index).children.first { SemanticsActions.OnClick in it.config }

    private fun ImageComposeScene.click(node: SemanticsNode, shift: Boolean = false, ctrl: Boolean = false) {
        val at = node.boundsInRoot.center
        val keys = PointerKeyboardModifiers(isCtrlPressed = ctrl, isShiftPressed = shift)
        sendPointerEvent(PointerEventType.Move, at, keyboardModifiers = keys)
        sendPointerEvent(PointerEventType.Press, at, keyboardModifiers = keys)
        sendPointerEvent(PointerEventType.Release, at, keyboardModifiers = keys)
        repeat(3) { render() }
    }

    private fun ImageComposeScene.clickText(prefix: String) {
        val node = nodes().filter { it.text().startsWith(prefix) && SemanticsActions.OnClick in it.config }.minBy { it.boundsInRoot.top }
        click(node)
    }

    /** 선택 막대의 ‘N건 선택’. 없으면 0 */
    private fun ImageComposeScene.checkedCount(): Int =
        nodes().firstNotNullOfOrNull { Regex("""^(\d+)건 선택$""").find(it.text())?.groupValues?.get(1)?.toInt() } ?: 0

    private fun ImageComposeScene.focused(): SemanticsNode? =
        nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.Focused) == true }

    private fun ImageComposeScene.focusedText(): String = focused()?.text() ?: "(없음)"

    private fun ImageComposeScene.focusInPeek(): Boolean = (focused()?.boundsInRoot?.left ?: 0f) >= width - PeekWidth.value

    private val open: RoomUsageId? get() = state.peekWhat?.usageId

    private fun ImageComposeScene.snapshot(name: String) {
        val png = render().encodeToData(EncodedImageFormat.PNG)?.bytes ?: return
        out?.let { Files.write(it.resolve("$name.png"), png) }
    }

    @Test
    fun arrowsMoveTheOpenRowAndModifiersCheckLikeASpreadsheet() {
        assertTrue(rows.size > 12, "예시 데이터의 수업 목록이 충분히 길어야 한다")
        val scene = scene()
        try {
            scene.click(scene.row(2))
            assertEquals(ids[2], open)
            assertEquals(0, scene.checkedCount(), "그냥 누르면 체크하지 않는다")

            scene.press(Key.DirectionDown)
            assertEquals(ids[3], open, "↓로 아래 행의 상세가 열린다")
            scene.press(Key.DirectionDown)
            scene.press(Key.DirectionUp)
            assertEquals(ids[3], open)

            scene.click(scene.row(6), shift = true)
            assertEquals(ids[6], open)
            assertEquals(4, scene.checkedCount(), "기준점(3)부터 누른 행(6)까지")
            scene.snapshot("l01-shift-click")

            scene.click(scene.row(0), ctrl = true)
            assertEquals(5, scene.checkedCount(), "Ctrl은 그 행만 더한다")
            scene.press(Key.Spacebar)
            assertEquals(4, scene.checkedCount(), "Space는 현재 행의 체크를 켜고 끈다")
            scene.press(Key.DirectionDown, shift = true)
            scene.press(Key.DirectionDown, shift = true)
            assertEquals(ids[2], open)
            assertEquals(7, scene.checkedCount(), "Shift+↓로 0~2를 더해 0~6")

            // 체크 상자를 Shift로 누르면 상세 패널은 그대로 두고 범위를 체크한다.
            scene.click(scene.checkbox(9))
            assertEquals(8, scene.checkedCount())
            scene.click(scene.checkbox(11), shift = true)
            assertEquals(10, scene.checkedCount())
            assertEquals(ids[2], open, "체크 상자는 상세 패널을 옮기지 않는다")

            scene.press(Key.A, ctrl = true)
            assertEquals(rows.size, scene.checkedCount(), "Ctrl+A는 보이는 행을 모두 체크한다")
            scene.clickText("선택한 신청 처리")
            assertEquals(ids.toSet(), assertIs<Sheet.BulkCancel>(state.sheet).usageIds.toSet(), "선택 막대의 일괄 처리는 체크한 행으로 열린다")
        } finally {
            scene.close()
        }
    }

    @Test
    fun tabGoesIntoTheDetailPanelAndBack() {
        val scene = scene()
        try {
            scene.click(scene.row(1))
            assertEquals(ids[1], open)
            scene.press(Key.Tab)
            assertTrue(scene.focusInPeek(), "Tab으로 상세 패널의 첫 단추(닫기)에 간다")
            scene.snapshot("l02-tab-into-peek")
            scene.press(Key.Tab, shift = true)
            scene.press(Key.DirectionDown)
            assertEquals(ids[2], open, "Shift+Tab으로 목록에 돌아와 ↓가 먹는다")

            // 패널 안에서 Tab으로 단추를 옮기고 Space로 누른다. 대화상자를 닫으면 포커스는 목록으로 돌아온다.
            scene.press(Key.Tab)
            repeat(6) { if (scene.focusedText() != "수업 전체 수정") scene.press(Key.Tab) }
            assertEquals("수업 전체 수정", scene.focusedText())
            scene.press(Key.Spacebar)
            assertEquals(Sheet.EditInfo(ids[2]), state.sheet)
            scene.press(Key.Escape)
            assertNull(state.sheet)
            scene.press(Key.DirectionDown)
            assertEquals(ids[3], open, "대화상자를 닫은 뒤 목록에서 이어서 옮긴다")

            // 패널의 닫기 단추를 Enter로 누르면 패널이 닫히고 포커스는 목록에 남는다.
            scene.press(Key.Tab)
            assertTrue(scene.focusInPeek())
            scene.press(Key.Enter)
            assertNull(open)
            scene.press(Key.DirectionDown)
            assertEquals(ids[0], open, "현재 행이 없으면 ↓는 첫 행")

            // 패널 안에서 Esc를 눌러 닫아도 포커스는 목록으로 돌아온다.
            scene.press(Key.Tab)
            assertTrue(scene.focusInPeek())
            scene.press(Key.Escape)
            assertNull(open)
            scene.press(Key.DirectionDown)
            assertEquals(ids[0], open)

            // 목록에서 Esc로 닫으면 포커스는 목록에 남는다. ↑는 마지막 행으로 가고 그 행이 보이도록 스크롤된다.
            scene.press(Key.Escape)
            assertNull(open)
            scene.snapshot("l03-closed")
            scene.press(Key.DirectionUp)
            assertEquals(ids.last(), open)
            val last = scene.row(ids.lastIndex).boundsInRoot
            assertTrue(last.bottom <= 900, "마지막 행이 화면 안에 있다")
            scene.snapshot("l03-end")
            scene.press(Key.MoveHome)
            assertEquals(ids[0], open)
            scene.press(Key.PageDown)
            val page = ids.indexOf(open)
            assertTrue(page > 1, "PageDown은 한 화면만큼 옮긴다")
            scene.row(page)
            scene.press(Key.PageUp)
            assertTrue(ids.indexOf(open) < page, "PageUp은 위로 한 화면")
        } finally {
            scene.close()
        }
    }

    @Test
    fun tabFromTheControlsAboveReachesTheListThenThePanel() {
        val scene = scene()
        try {
            scene.click(scene.row(4))
            scene.click(scene.nodes().first { it.config.getOrNull(SemanticsProperties.EditableText) != null })
            // 검색 칸부터 Tab을 누르면 필터 단추들과 머리 체크 상자를 지나 목록(스크롤되는 칸)에 온다. 행마다 들르지 않는다.
            var tabs = 0
            while (scene.focused()?.config?.contains(SemanticsProperties.VerticalScrollAxisRange) != true && tabs < 20) {
                scene.press(Key.Tab)
                tabs++
            }
            assertTrue(tabs < 20, "Tab으로 목록에 닿지 못함")
            scene.press(Key.DirectionDown)
            assertEquals(ids[5], open)
            scene.press(Key.Tab)
            assertTrue(scene.focusInPeek(), "목록 다음은 상세 패널")
        } finally {
            scene.close()
        }
    }

    @Test
    fun typingFieldsAndOpenDialogsKeepTheirKeys() {
        val scene = scene()
        try {
            scene.click(scene.row(0))
            // 검색 칸에 포커스가 있으면 ↓·Ctrl+A·Space는 목록이 쓰지 않는다.
            scene.click(scene.nodes().first { it.config.getOrNull(SemanticsProperties.EditableText) != null })
            scene.press(Key.DirectionDown)
            scene.press(Key.A, ctrl = true)
            scene.press(Key.Spacebar)
            assertEquals(ids[0], open)
            assertEquals(0, scene.checkedCount())

            // 대화상자가 뜬 동안에는 목록이 키를 쓰지 않는다(대화상자가 포커스를 가져가기 전이라도).
            scene.click(scene.row(0))
            state.sheet = Sheet.Export
            val down = KeyEvent(Key.DirectionDown, KeyEventType.KeyDown)
            assertEquals(false, scene.sendKeyEvent(down))
            assertEquals(ids[0], open)
            state.sheet = null
            repeat(3) { scene.render() }
        } finally {
            scene.close()
        }
    }

    @Test
    fun aFilterThatHidesTheAnchorDropsIt() {
        val conflicted = rows.withIndex().filter { it.value.conflictCount > 0 }.map { it.index }
        val plain = rows.indices.first { it !in conflicted }
        assertTrue(conflicted.size >= 2, "예시 데이터에 중복 있는 수업이 있어야 한다")
        val scene = scene()
        try {
            scene.click(scene.row(plain))
            scene.clickText("중복 있는 것만")
            scene.click(scene.row(conflicted[1]), shift = true)
            assertEquals(1, scene.checkedCount(), "기준점이 필터로 가려져 버려졌으니 누른 행만 체크한다")
            assertEquals(ids[conflicted[1]], open)
            scene.click(scene.row(conflicted[0]), shift = true)
            assertEquals(2, scene.checkedCount(), "그 행이 새 기준점이 된다")
        } finally {
            scene.close()
        }
    }

    @Test
    fun narrowWindowsShowTheDetailOverTheListAndKeysStillWork() {
        for (w in listOf(1100, 900)) {
            state.peekWhat = null
            val scene = scene(width = w, height = 800)
            try {
                scene.click(scene.row(0))
                assertEquals(ids[0], open)
                scene.press(Key.DirectionDown)
                scene.press(Key.DirectionDown, shift = true)
                assertEquals(ids[2], open, "패널이 목록을 덮어도 ↓로 다음 행의 상세로 넘어간다 ($w)")
                assertEquals(2, scene.checkedCount())
                scene.press(Key.Tab)
                assertTrue(scene.focusInPeek(), "Tab으로 패널에 간다 ($w)")
                scene.press(Key.Tab, shift = true)
                scene.press(Key.MoveEnd)
                assertEquals(ids.last(), open)
                scene.snapshot("l04-narrow-$w")
                scene.press(Key.Escape)
                assertNull(open)
                scene.press(Key.DirectionUp)
                assertEquals(ids.last(), open)
            } finally {
                scene.close()
            }
        }
    }
}
