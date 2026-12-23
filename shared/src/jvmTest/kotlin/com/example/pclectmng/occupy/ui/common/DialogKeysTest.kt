package com.example.pclectmng.occupy.ui.common

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import com.example.pclectmng.occupy.seed.MessageScenarios
import com.example.pclectmng.occupy.service.LocalOccupyApi
import com.example.pclectmng.occupy.service.OccupyService
import com.example.pclectmng.occupy.ui.App
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.OnUiThread
import com.example.pclectmng.occupy.ui.Sheet
import com.example.pclectmng.occupy.ui.PeekTarget
import com.example.pclectmng.occupy.ui.booking.UnresolvedConflictsDialog
import com.example.pclectmng.occupy.seed.Semester2026_2
import kotlinx.datetime.LocalDate
import org.junit.Rule
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * 팝업의 키보드 조작: 열리면 확인 단추(맨 오른쪽)가 골라져 있고, Tab·화살표는 옆 단추로 포커스만 옮기며(누르지 않음),
 * Enter는 골라 둔 단추를 누른다. 입력칸에 있을 때 Enter는 확인 단추를 누른다.
 */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class DialogKeysTest {
    @get:Rule val ui = OnUiThread()

    private fun ImageComposeScene.press(key: Key, shift: Boolean = false) {
        sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown, isShiftPressed = shift))
        sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp, isShiftPressed = shift))
        repeat(3) { render() }
    }

    /** 포커스가 있는 칸: 단추면 그 글자, 입력칸이면 ‘입력’ */
    private fun ImageComposeScene.focused(): String {
        fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::all)
        val node = semanticsOwners.reversed().flatMap { all(it.rootSemanticsNode) }
            .firstOrNull { it.config.getOrNull(SemanticsProperties.Focused) == true } ?: return "(없음)"
        if (node.config.getOrNull(SemanticsProperties.EditableText) != null) return "입력"
        return node.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text ?: "?"
    }

    @Test
    fun theConfirmButtonIsChosenAndArrowsOnlyMoveTheChoice() {
        val pressed = mutableListOf<String>()
        val scene = ImageComposeScene(900, 600, Density(1f)) {
            Box(Modifier.fillMaxSize()) {
                MSDialog("중복 무시 해제", "고른 5쌍의 중복 경고를 다시 표시하시겠습니까?", footer = {
                    MSButton("돌아가기", { pressed += "돌아가기" })
                    MSButton("그냥 등록", { pressed += "그냥 등록" }, kind = Btn.Danger)
                    MSButton("확인", { pressed += "확인" }, kind = Btn.Primary)
                })
            }
        }
        try {
            repeat(3) { scene.render() }
            assertEquals("확인", scene.focused(), "열리면 확인 단추가 골라져 있다")
            val moves = listOf(Key.Tab to false, Key.DirectionRight to false, Key.DirectionLeft to false, Key.Tab to true, Key.DirectionLeft to false)
            assertEquals(
                listOf("돌아가기", "그냥 등록", "돌아가기", "확인", "그냥 등록"),
                moves.map { (k, shift) -> scene.press(k, shift); scene.focused() },
                "Tab·→는 오른쪽, Shift+Tab·←는 왼쪽 단추로 가고 끝에서는 반대쪽 끝으로 돈다",
            )
            assertEquals(emptyList(), pressed, "옮기기만 하고 누르지 않는다")
            scene.press(Key.Enter)
            assertEquals(listOf("그냥 등록"), pressed, "Enter는 골라 둔 단추를 누른다")
        } finally {
            scene.close()
        }
    }

    @Test
    fun enterInAFieldPressesConfirmOnlyWhenItIsOn() {
        val pressed = mutableListOf<String>()
        var reason by mutableStateOf("")
        val scene = ImageComposeScene(900, 600, Density(1f)) {
            Box(Modifier.fillMaxSize()) {
                MSDialog("처리되지 않은 중복 1건", footer = {
                    MSButton("취소", { pressed += "취소" })
                    MSButton("사유를 입력하고 저장", { pressed += "저장" }, kind = Btn.Primary, enabled = reason.isNotBlank())
                }) {
                    val field = remember { FocusRequester() }
                    LaunchedEffect(Unit) { field.requestFocus() }
                    MSInput(reason, { reason = it }, Modifier.focusRequester(field))
                }
            }
        }
        try {
            repeat(3) { scene.render() }
            assertEquals("입력", scene.focused(), "입력칸이 먼저 포커스를 받았으면 그대로 둔다")
            scene.press(Key.DirectionLeft)
            assertEquals("입력", scene.focused(), "입력칸에서 화살표는 단추로 가지 않는다")
            scene.press(Key.Enter)
            assertEquals(emptyList(), pressed, "확인 단추가 꺼져 있으면 Enter로 아무것도 누르지 않는다")
            reason = "공동 시험"
            repeat(2) { scene.render() }
            scene.press(Key.Enter)
            assertEquals(listOf("저장"), pressed)
            scene.press(Key.Tab)
            assertEquals("취소", scene.focused(), "입력칸에서 Tab은 다음 칸(단추줄)으로 간다")
        } finally {
            scene.close()
        }
    }

    @Test
    fun whenConfirmTurnsOnLaterItIsChosenUnlessKeysWereUsed() {
        var ready by mutableStateOf(false)
        val scene = ImageComposeScene(900, 600, Density(1f)) {
            Box(Modifier.fillMaxSize()) {
                MSDialog("휴강·삭제", footer = {
                    MSButton("닫기", {})
                    MSButton("휴강 확인", {}, kind = Btn.Primary, enabled = ready)
                })
            }
        }
        try {
            repeat(3) { scene.render() }
            assertEquals("닫기", scene.focused(), "확인 단추가 꺼져 있으면 켜진 단추 중 맨 오른쪽")
            ready = true
            repeat(3) { scene.render() }
            assertEquals("휴강 확인", scene.focused(), "확인을 읽어 와 단추가 켜지면 그리로 옮긴다")
        } finally {
            scene.close()
        }
    }

    @Test
    fun tabCyclesThroughBodyAndButtonsWithoutReachingTheScreenBehind() {
        val scene = ImageComposeScene(900, 600, Density(1f)) {
            Box(Modifier.fillMaxSize()) {
                MSButton("바깥", {})
                MSDialog("수정", footer = {
                    MSButton("닫기", {})
                    MSButton("저장", {}, enabled = false)
                }) { MSInput("시간", {}) }
            }
        }
        try {
            repeat(5) { scene.render() }
            assertEquals("입력", scene.focused())
            repeat(2) { direction ->
                scene.press(Key.Tab, shift = direction == 1)
                assertEquals("닫기", scene.focused())
                scene.press(Key.Tab, shift = direction == 1)
                assertEquals("입력", scene.focused())
            }
        } finally { scene.close() }
    }

    @Test
    fun openingAConflictWarningDoesNotAcceptItOnEnter() {
        val pressed = mutableListOf<String>()
        val scene = ImageComposeScene(1440, 900, Density(1f)) {
            Box(Modifier.fillMaxSize()) {
                MSButton("바깥", {})
                UnresolvedConflictsDialog(
                    (1..38).map { "일정 $it" to "11/19" }, false, "", {},
                    { pressed += "취소" }, { pressed += "남기기" }, { pressed += "저장" },
                )
            }
        }
        try {
            repeat(6) { scene.render() }
            assertEquals("입력", scene.focused())
            scene.press(Key.Enter)
            assertEquals(emptyList(), pressed)
            scene.press(Key.Tab)
            assertEquals("등록하지 않기", scene.focused())
            scene.press(Key.Tab, true)
            assertEquals("입력", scene.focused())
            scene.press(Key.Tab)
            scene.press(Key.Tab)
            assertEquals("중복 사유를 입력하지 않고 등록", scene.focused())
            scene.press(Key.Enter)
            assertEquals(listOf("남기기"), pressed)
        } finally { scene.close() }
    }

    @Test
    fun editDialogStartsInTheDateFieldAndCanTabBackFromClose() {
        OccupyService.openInMemory().use { db ->
            val id = Semester2026_2.load(db).created.entries.single { it.key.startsWith("#28 ") }.value
            val state = AppState(LocalOccupyApi(db), Path.of("test.db"))
            state.sheet = Sheet.Edit(PeekTarget(id, db.findUsage(id)!!.roomOccupancies.single().id, LocalDate(2026, 12, 9)))
            val scene = ImageComposeScene(1440, 900, Density(1f)) { App(state, {}) }
            try {
                repeat(6) { scene.render() }
                assertEquals("입력", scene.focused())
                scene.press(Key.Tab, true)
                assertEquals("닫기", scene.focused())
                scene.press(Key.Tab)
                assertEquals("입력", scene.focused())
                scene.press(Key.Tab)
                assertEquals("입력", scene.focused())
            } finally { scene.close() }
        }
    }

    @Test
    fun theAppsConfirmPopupWorksFromTheKeyboard() {
        OccupyService.openInMemory().use { db ->
            MessageScenarios.load(db, LocalDate(2026, 12, 18))
            val state = AppState(LocalOccupyApi(db), Path.of("test.db"))
            var done = 0
            val scene = ImageComposeScene(1440, 900, Density(1f)) { App(state, {}) }
            try {
                repeat(3) { scene.render() }
                state.sheet = Sheet.Confirm("정규수업을 이동하시겠습니까?", "자료구조 · 12월 16일 → 명신관 302") { done++ }
                repeat(4) { scene.render() }
                assertEquals("확인", scene.focused())
                scene.press(Key.DirectionLeft)
                assertEquals("돌아가기", scene.focused())
                scene.press(Key.DirectionRight)
                scene.press(Key.Enter)
                assertEquals(1, done)
                assertNull(state.sheet)
            } finally {
                scene.close()
            }
        }
    }
}
