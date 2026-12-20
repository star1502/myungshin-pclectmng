package com.example.pclectmng.occupy.ui.export

import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import org.jetbrains.skia.EncodedImageFormat
import javax.swing.SwingUtilities

/**
 * 한 장을 [scale] 배 해상도로 그린다. 어느 스레드에서 불러도 장면은 화면 스레드(Swing 이벤트 스레드)에서 그려진다.
 *
 * Compose Desktop에서는 scene의 위치 목록을 정리하는 일(RectManager.dispatchCallbacks)이 늘 화면 스레드에 예약된다.
 * scene을 작업 스레드에서 그리면 그 일과 배치에서 같은 목록을 함께 고치게 되어 "LayoutNode … not found in RectList"로 실패할 수 있다.
 * 작업 스레드에서 부르면 한 장을 그리는 동안만 화면 스레드가 쓰이고, 그린 결과는 부른 스레드에 전달된다.
 */
@OptIn(ExperimentalComposeUiApi::class)
fun renderSheet(scale: Float, portrait: Boolean = false, content: @Composable () -> Unit): org.jetbrains.skia.Image = onUiThread {
    val scene = ImageComposeScene(((if (portrait) PageH else PageW) * scale).toInt(), ((if (portrait) PageW else PageH) * scale).toInt(), Density(scale), content = content)
    try {
        scene.render()
    } finally {
        scene.close()
    }
}

/** 한 장을 PNG로(2배 해상도 ≈ 192dpi). 장면만 화면 스레드에서 그려지고 PNG 변환은 부른 스레드에서 실행된다. */
fun renderPng(portrait: Boolean = false, content: @Composable () -> Unit): ByteArray =
    renderSheet(2f, portrait, content).use { image ->
        image.encodeToData(EncodedImageFormat.PNG)?.use { it.bytes } ?: error("PNG 변환 실패")
    }

/** [block]을 화면 스레드에서 실행하고 끝날 때까지 기다린다. 실패하면 [block]에서 난 예외가 그대로 전달된다. */
private fun <T> onUiThread(block: () -> T): T {
    if (SwingUtilities.isEventDispatchThread()) return block()
    var result: Result<T>? = null
    SwingUtilities.invokeAndWait { result = runCatching(block) }
    return checkNotNull(result).getOrThrow()
}
