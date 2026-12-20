package com.example.pclectmng.occupy.ui.common

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// ---------------------------------------------------------------------------
//  기본 요소
// ---------------------------------------------------------------------------

@Composable
fun Ic(icon: ImageVector, tint: Color, modifier: Modifier = Modifier, size: Dp = 16.dp) {
    Image(icon, contentDescription = null, modifier = modifier.size(size), colorFilter = ColorFilter.tint(tint))
}

@Composable
fun Txt(
    text: String,
    style: TextStyle = MSType.body,
    color: Color = Color.Unspecified,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    decoration: TextDecoration? = null,
    align: TextAlign? = null,
) {
    Text(
        text,
        modifier,
        color = if (color == Color.Unspecified) LocalPalette.current.text else color,
        style = style,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        textDecoration = decoration,
        textAlign = align,
    )
}

/**
 * 키보드(Tab)로 칸을 옮겨 다니는 중인지. 그동안에만 포커스 테두리([focusRing])를 그린다.
 * 마우스로 누를 때에도 포커스가 옮겨지므로, 늘 그리면 누른 버튼마다 테두리가 남는다. 사용 등록 양식에서 Tab을 누르면 켜지고 마우스를 누르면 꺼진다.
 */
val LocalKeyboardNav = compositionLocalOf { false }

/**
 * 이 칸 안에서 키보드로 옮겨 다니는 중인지([LocalKeyboardNav]에 넣을 값)가 정해질 때마다 [onChange]가 불린다.
 * 마우스를 누르면 false, 마우스를 누르지 않았는데 포커스가 들어오거나(Tab) 안에서 Tab을 누르면 true다.
 */
@Composable
fun Modifier.keyboardNavTracking(onChange: (Boolean) -> Unit): Modifier {
    val change by rememberUpdatedState(onChange)
    // 마우스로 누르는 동안 들어온 포커스는 키보드로 옮긴 것이 아니다. 화면에 그리는 값이 아니어서 State로 두지 않는다.
    val pressing = remember { BooleanArray(1) }
    return this.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                when (awaitPointerEvent(PointerEventPass.Initial).type) {
                    PointerEventType.Press -> {
                        pressing[0] = true
                        change(false)
                    }
                    PointerEventType.Release -> pressing[0] = false
                }
            }
        }
    }.onFocusChanged { if (it.hasFocus && !pressing[0]) change(true) }
        .onPreviewKeyEvent { e ->
            if (e.type == KeyEventType.KeyDown && e.key == Key.Tab) change(true)
            false
        }
}

/** [show]일 때 [shape] 바깥으로 2dp 띄워 포커스 테두리를 그린다. 강조색 바탕 위에서도 보이도록 칸 바깥에 그린다. */
fun Modifier.focusRing(show: Boolean, shape: Shape, color: Color): Modifier = if (!show) this else drawWithContent {
    drawContent()
    val gap = 2.dp.toPx()
    val outline = shape.createOutline(Size(size.width + gap * 2, size.height + gap * 2), layoutDirection, this)
    translate(-gap, -gap) { drawOutline(outline, color, style = Stroke(2.dp.toPx())) }
}

/**
 * hover·누름 바탕색이 바뀌는 클릭 영역(움직임은 배경색 전환뿐).
 * [focusable]이 false면 Tab으로 들르지 않는다. 입력 양식에서 입력란 사이를 바로 옮겨 가게 보조 버튼에 쓴다.
 */
@Composable
fun Modifier.interactive(
    onClick: (() -> Unit)?,
    shape: Shape = MSShape.md,
    base: Color = Color.Transparent,
    hover: Color = LocalPalette.current.surfaceHover,
    pressed: Color = LocalPalette.current.surfacePressed,
    enabled: Boolean = true,
    focusable: Boolean = true,
): Modifier {
    val source = remember { MutableInteractionSource() }
    val isHovered by source.collectIsHoveredAsState()
    val isPressed by source.collectIsPressedAsState()
    val isFocused by source.collectIsFocusedAsState()
    val bg = when {
        !enabled || onClick == null -> base
        isPressed -> pressed
        isHovered -> hover
        else -> base
    }
    val click = if (onClick != null && enabled) {
        (if (focusable) Modifier else Modifier.focusProperties { canFocus = false })
            .pointerHoverIcon(PointerIcon.Hand).clickable(source, indication = null, onClick = onClick)
    } else Modifier
    return this.focusRing(isFocused && LocalKeyboardNav.current, shape, LocalPalette.current.accent)
        .clip(shape).background(bg).hoverable(source, enabled).then(click)
}

@Composable
fun MSDivider(modifier: Modifier = Modifier, color: Color = LocalPalette.current.lineSubtle) {
    Box(modifier.fillMaxWidth().height(1.dp).background(color))
}

@Composable
fun Kbd(text: String) {
    val c = LocalPalette.current
    Box(
        Modifier.height(18.dp).clip(MSShape.sm).background(c.surface)
            .border(MSStroke.thin, c.line, MSShape.sm).padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center,
    ) { Txt(text, MSType.micro, c.textSecondary) }
}
