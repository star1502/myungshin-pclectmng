package com.example.pclectmng.occupy.ui.common

import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import com.example.pclectmng.occupy.ui.OnUiThread
import org.jetbrains.skia.Data
import org.jetbrains.skia.Font
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.FontVariation
import org.jetbrains.skia.Typeface
import org.junit.Rule
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * 앱에 넣은 Pretendard Variable이 [MSFont]로 쓰이고, 굵기마다 가변 축(wght)이 그 굵기로 맞춰지는지 확인한다.
 * 축이 적용되지 않으면 모든 굵기가 기본값(400)으로 그려져서 굵은 글자가 보통 글자와 같아진다.
 */
class PretendardFontTest {
    @get:Rule val ui = OnUiThread()

    private val sample = "Pretendard 2026-2 강의실 사용관리 09:00–12:50"

    private val typeface: Typeface by lazy {
        val bytes = MSType::class.java.getResourceAsStream(PretendardResource)?.use { it.readAllBytes() }
        assertNotNull(bytes, "$PretendardResource 리소스 없음")
        FontMgr.default.makeFromData(Data.makeFromBytes(bytes)) ?: error("Skia에서 글꼴을 읽지 못함")
    }

    /** 앱 화면과 같은 방법(Compose 글꼴 해석)으로 그려서 잰 한 줄 너비 */
    @OptIn(ExperimentalComposeUiApi::class)
    private fun composeWidth(weight: FontWeight): Float {
        var width = -1f
        val scene = ImageComposeScene(1000, 100, Density(1f)) {
            BasicText(sample, style = MSType.body.copy(fontWeight = weight), softWrap = false, onTextLayout = { width = it.multiParagraph.width })
        }
        try {
            scene.render()
        } finally {
            scene.close()
        }
        return width
    }

    /** 글꼴 파일을 Skia로 직접 열어 wght만 바꿔 잰 너비 */
    private fun skiaWidth(weight: FontWeight): Float {
        val face = typeface.makeClone(arrayOf(FontVariation("wght", weight.weight.toFloat())))
        return Font(face, 14f).measureTextWidth(sample)
    }

    @Test
    fun resourceIsPretendardVariable() {
        assertEquals("Pretendard Variable", typeface.familyName)
        val wght = typeface.variationAxes?.firstOrNull { it.tag == "wght" }
        assertNotNull(wght, "굵기 축(wght) 없음")
        assertTrue(wght.minValue <= 100f && wght.maxValue >= 900f, "굵기 축 범위가 100~900을 덮지 않음: ${wght.minValue}~${wght.maxValue}")
    }

    @Test
    fun eachWeightIsDrawnWithItsOwnAxisValue() {
        val weights = listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold)
        val widths = weights.map { w ->
            val compose = composeWidth(w)
            val skia = skiaWidth(w)
            // 글리프 위치를 맞추는 방식이 조금 달라도 같은 글꼴이면 1px 안에 든다.
            assertTrue(abs(compose - skia) <= 1f, "${w.weight}: Compose ${compose}px, Pretendard wght=${w.weight} ${skia}px")
            compose
        }
        assertEquals(widths.sorted(), widths, "굵을수록 글자 폭이 넓어져야 함: $widths")
        assertTrue(widths.first() < widths.last(), "보통과 굵게의 폭이 같음: 가변 축이 적용되지 않음")
    }
}
