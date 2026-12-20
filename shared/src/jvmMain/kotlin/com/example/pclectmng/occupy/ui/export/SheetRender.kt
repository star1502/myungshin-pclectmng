package com.example.pclectmng.occupy.ui.export

import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import org.jetbrains.skia.EncodedImageFormat

/** 한 장을 [scale] 배 해상도로 그린다. */
@OptIn(ExperimentalComposeUiApi::class)
fun renderSheet(scale: Float, portrait: Boolean = false, content: @Composable () -> Unit): org.jetbrains.skia.Image {
    val scene = ImageComposeScene(((if (portrait) PageH else PageW) * scale).toInt(), ((if (portrait) PageW else PageH) * scale).toInt(), Density(scale), content = content)
    try {
        return scene.render()
    } finally {
        scene.close()
    }
}

/** 한 장을 PNG로(2배 해상도 ≈ 192dpi). */
fun renderPng(portrait: Boolean = false, content: @Composable () -> Unit): ByteArray =
    renderSheet(2f, portrait, content).use { image ->
        image.encodeToData(EncodedImageFormat.PNG)?.use { it.bytes } ?: error("PNG 변환 실패")
    }
