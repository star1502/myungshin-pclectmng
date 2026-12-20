package com.example.pclectmng.occupy.ui.export

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onLayoutRectChanged
import androidx.compose.ui.unit.dp
import java.util.concurrent.ConcurrentLinkedQueue
import javax.swing.SwingUtilities
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * PDF·PNG 저장은 작업 스레드에서 실행되지만 시간표 한 장 한 장은 화면 스레드에서 그려진다.
 * 이 테스트들은 화면 스레드 밖(테스트 스레드)에서 부르므로 OnUiThread 규칙을 쓰지 않는다.
 */
class SheetRenderThreadTest {
    @Test
    fun aSheetRequestedOffTheUiThreadIsDrawnOnTheUiThread() {
        assertFalse(SwingUtilities.isEventDispatchThread())
        // 조합한 곳과 위치 콜백이 불린 곳이 화면 스레드인지 적어 둔다.
        val onUiThread = ConcurrentLinkedQueue<Boolean>()
        val sheet = @Composable {
            onUiThread += SwingUtilities.isEventDispatchThread()
            Box(Modifier.size(200.dp).background(Color.Red).onLayoutRectChanged(0, 0) { onUiThread += SwingUtilities.isEventDispatchThread() })
        }
        val png = renderPng(content = sheet)
        assertTrue(onUiThread.size >= 2, "조합과 위치 콜백이 모두 실행되어야 한다")
        assertTrue(onUiThread.all { it }, "장면이 화면 스레드 밖에서 그려졌습니다.")

        // 화면 스레드에서 바로 부른 그림과 같다.
        var direct: ByteArray? = null
        SwingUtilities.invokeAndWait { direct = renderPng(content = sheet) }
        assertContentEquals(direct, png)
    }

    @Test
    fun aFailureWhileDrawingReachesTheCallerAsItIs() {
        val failure = assertFailsWith<IllegalStateException> { renderPng { error("그릴 수 없는 장") } }
        assertEquals("그릴 수 없는 장", failure.message)
    }
}
