package com.example.pclectmng.occupy.ui.common

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 가려진 내용이 있는 쪽 끝에서 내용이 흐려지는 길이 */
private val FadeLength = 64.dp

/**
 * 세로로 스크롤되는 영역의 끝을 흐리게 한다. 위나 아래에 가려진 내용이 남은 쪽만 흐려지고, 끝까지 가면 사라진다.
 * 색을 덮지 않고 내용을 투명하게 만들기 때문에 배경색이 무엇이든 쓸 수 있다. 스크롤 Modifier 앞에 붙인다.
 */
fun Modifier.scrollFade(state: ScrollableState, length: Dp = FadeLength): Modifier =
    graphicsLayer {
        // 투명하게 지우려면 따로 그린 뒤 합쳐야 한다. 가려진 내용이 없으면 평소대로 그린다.
        compositingStrategy = if (state.canScrollBackward || state.canScrollForward) CompositingStrategy.Offscreen else CompositingStrategy.Auto
    }.drawWithContent {
        drawContent()
        val h = fadeHeight(size.height, length)
        if (h <= 0f) return@drawWithContent
        // 끝에서 15%는 완전히 지우고, 나머지에서 서서히 또렷해진다.
        if (state.canScrollBackward) drawRect(
            Brush.verticalGradient(0f to Color.Transparent, 0.15f to Color.Transparent, 1f to Color.Black, startY = 0f, endY = h),
            size = Size(size.width, h), blendMode = BlendMode.DstIn,
        )
        if (state.canScrollForward) drawRect(
            Brush.verticalGradient(0f to Color.Black, 0.85f to Color.Transparent, 1f to Color.Transparent, startY = size.height - h, endY = size.height),
            Offset(0f, size.height - h), Size(size.width, h), blendMode = BlendMode.DstIn,
        )
    }

/** 높이가 [height]px인 영역에서 끝이 흐려지는 길이(px). 영역이 낮으면 흐려지는 길이도 줄여서 가운데는 또렷하게 남긴다. */
internal fun Density.fadeHeight(height: Float, length: Dp = FadeLength): Float = minOf(length.toPx(), height / 3)

/** 세로 스크롤 + 가려진 쪽 끝 흐리게. 화면의 모든 세로 스크롤 영역에 쓴다. */
@Composable
fun Modifier.fadingVerticalScroll(state: ScrollState = rememberScrollState()): Modifier = scrollFade(state).verticalScroll(state)
