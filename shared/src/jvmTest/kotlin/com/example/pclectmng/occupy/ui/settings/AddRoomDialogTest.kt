package com.example.pclectmng.occupy.ui.settings

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Density
import com.example.pclectmng.occupy.seed.MessageScenarios
import com.example.pclectmng.occupy.service.LocalOccupyApi
import com.example.pclectmng.occupy.service.OccupyService
import com.example.pclectmng.occupy.ui.App
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.OnUiThread
import com.example.pclectmng.occupy.ui.View
import kotlinx.datetime.LocalDate
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Rule
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** 설정 → 강의실의 새 강의실 창: 팝업으로 열리고, Ctrl+Enter(맥에서는 ⌘+Enter)로 추가되고, Esc로 닫힌다. */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class AddRoomDialogTest {
    @get:Rule val ui = OnUiThread()

    private val title = "새 강의실의 정보를 입력하세요"

    private fun ImageComposeScene.nodes(): List<SemanticsNode> {
        fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::all)
        return semanticsOwners.flatMap { all(it.rootSemanticsNode) }
    }

    private fun ImageComposeScene.has(text: String) =
        nodes().any { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text } }

    private fun ImageComposeScene.settle() = repeat(5) { render().close() }

    private fun ImageComposeScene.press(key: Key, ctrl: Boolean = false, meta: Boolean = false) {
        sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown, isCtrlPressed = ctrl, isMetaPressed = meta))
        sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp, isCtrlPressed = ctrl, isMetaPressed = meta))
        settle()
    }

    private fun ImageComposeScene.open() = click("강의실 추가")

    private fun ImageComposeScene.click(text: String) {
        val button = nodes().first { n ->
            n.config.getOrNull(SemanticsActions.OnClick) != null && n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text }
        }
        button.config[SemanticsActions.OnClick].action!!.invoke()
        settle()
    }

    /** 포커스가 있는 입력칸에 적는다. */
    private fun ImageComposeScene.type(text: String) {
        val field = nodes().single { it.config.getOrNull(SemanticsProperties.Focused) == true && it.config.getOrNull(SemanticsProperties.EditableText) != null }
        field.config[SemanticsActions.SetText].action!!.invoke(AnnotatedString(text))
        settle()
    }

    private fun withRooms(test: (ImageComposeScene, AppState) -> Unit) = OccupyService.openInMemory().use { db ->
        MessageScenarios.load(db, LocalDate(2026, 12, 18))
        val state = AppState(LocalOccupyApi(db), Path.of("test.db"))
        state.go(View.Rooms)
        val scene = ImageComposeScene(1440, 900, Density(1f)) { App(state, {}) }
        try {
            scene.settle()
            test(scene, state)
        } finally {
            scene.close()
        }
    }

    private fun addsWith(ctrl: Boolean, meta: Boolean) = withRooms { scene, state ->
        val before = state.api.classrooms().size
        scene.open()
        assertTrue(scene.has(title))
        scene.type("시험관 101")
        scene.press(Key.Enter, ctrl, meta)
        assertEquals(before, state.api.classrooms().size, "정원이 비어 있으면 추가되지 않는다")
        assertTrue(scene.has(title))
        // 이름 → 캠퍼스 → 정원
        var tabs = 0
        while (scene.nodes().none { it.config.getOrNull(SemanticsProperties.Focused) == true && it.config.getOrNull(SemanticsProperties.EditableText)?.text == "" }) {
            check(tabs++ < 5) { "정원 칸으로 가지 못함" }
            scene.press(Key.Tab)
        }
        scene.type("40")
        System.getenv("UI_SNAPSHOT_DIR")?.let { dir ->
            Files.write(Files.createDirectories(Path.of(dir)).resolve("add-room.png"), scene.render().use { it.encodeToData(EncodedImageFormat.PNG)!!.bytes })
        }
        scene.press(Key.Enter, ctrl, meta)
        assertEquals(40, state.api.classrooms().single { it.name == "시험관 101" }.capacity)
        assertEquals(before + 1, state.api.classrooms().size)
        assertFalse(scene.has(title), "추가되면 창이 닫힌다")
    }

    @Test
    fun ctrlEnterAddsTheRoom() = addsWith(ctrl = true, meta = false)

    @Test
    fun commandEnterAddsTheRoom() = addsWith(ctrl = false, meta = true)

    @Test
    fun escapeClosesWithoutAdding() = withRooms { scene, state ->
        val before = state.api.classrooms()
        scene.open()
        scene.type("시험관 101")
        // 입력한 내용이 있으면 Esc는 먼저 묻는다. ‘아니요’(기본값)면 창이 남는다.
        scene.press(Key.Escape)
        assertTrue(scene.has("입력하던 내용이 삭제됩니다."))
        scene.press(Key.Escape)
        assertTrue(scene.has(title))
        // 다시 Esc → ‘예’를 누르면 닫힌다.
        scene.press(Key.Escape)
        scene.click("예")
        assertFalse(scene.has(title))
        assertEquals(before, state.api.classrooms())
    }
}
