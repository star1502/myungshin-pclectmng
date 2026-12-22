package com.example.pclectmng.occupy.ui.common

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*

// ---------------------------------------------------------------------------
//  기본 요소
// ---------------------------------------------------------------------------

inline fun Modifier.thenIf(condition: Boolean, block: Modifier.() -> Modifier): Modifier =
    if (condition) block() else this

@Composable
fun Ic(icon: ImageVector, tint: Color, modifier: Modifier = Modifier, size: Dp = 16.dp) {
    Image(icon, contentDescription = null, modifier = modifier.size(size), colorFilter = ColorFilter.tint(tint))
}

/** 진행 중임을 나타내는 도는 고리 */
@Composable
fun Spinner(color: Color, modifier: Modifier = Modifier, size: Dp = 16.dp) {
    val angle by rememberInfiniteTransition().animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing)))
    Canvas(modifier.size(size)) {
        val line = Stroke(2.dp.toPx(), cap = StrokeCap.Round)
        val inset = Offset(line.width, line.width)
        val ring = Size(this.size.width - 2 * line.width, this.size.height - 2 * line.width)
        drawArc(color.copy(alpha = 0.3f), 0f, 360f, false, inset, ring, style = line)
        drawArc(color, angle - 90f, 90f, false, inset, ring, style = line)
    }
}

@Composable
fun Txt(
    text: String, style: TextStyle = MSType.body, color: Color = Color.Unspecified,
    modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE,
    decoration: TextDecoration? = null, align: TextAlign? = null,
) {
    Text(
        text, modifier, color = if (color == Color.Unspecified) LocalPalette.current.text else color,
        style = style, maxLines = maxLines, overflow = TextOverflow.Ellipsis, textDecoration = decoration, textAlign = align,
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
fun Modifier.keyboardNavTracking(onInitialFocus: Boolean = true, onChange: (Boolean) -> Unit): Modifier {
    val change by rememberUpdatedState(onChange)
    // 마우스로 누르는 동안 들어온 포커스는 키보드로 옮긴 것이 아니다. 화면에 그리는 값이 아니어서 State로 두지 않는다.
    val pressing = remember { BooleanArray(1) }
    return pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) when (awaitPointerEvent(PointerEventPass.Initial).type) {
                PointerEventType.Press -> {
                    pressing[0] = true
                    change(false)
                }
                PointerEventType.Release -> pressing[0] = false
            }
        }
    }.thenIf(onInitialFocus) { onFocusChanged { if (it.hasFocus && !pressing[0]) change(true) } }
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
    onClick: (() -> Unit)?, shape: Shape = MSShape.md, base: Color = Color.Transparent,
    hover: Color = LocalPalette.current.surfaceHover, pressed: Color = LocalPalette.current.surfacePressed,
    enabled: Boolean = true, focusable: Boolean = true,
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
        Modifier.thenIf(!focusable) { focusProperties { canFocus = false } }
            .pointerHoverIcon(PointerIcon.Hand).clickable(source, indication = null, onClick = onClick)
    } else Modifier
    return focusRing(isFocused && LocalKeyboardNav.current, shape, LocalPalette.current.accent)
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
        Modifier.height(18.dp).clip(MSShape.sm).background(c.surface).border(MSStroke.thin, c.line, MSShape.sm).padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center,
    ) { Txt(text, MSType.micro, c.textSecondary) }
}

// ---------------------------------------------------------------------------
//  버튼
// ---------------------------------------------------------------------------

enum class Btn { Primary, Secondary, Quiet, Plain, Danger, DangerWeak }

enum class BtnSize(val height: Dp, val padding: Dp, val font: TextUnit) {
    Sm(28.dp, 10.dp, 13.sp),
    Md(32.dp, 14.dp, 14.sp),
    Lg(40.dp, 20.dp, 15.sp),
}

@Composable
fun MSButton(
    text: String?, onClick: () -> Unit, modifier: Modifier = Modifier,
    kind: Btn = Btn.Secondary, size: BtnSize = BtnSize.Md, icon: ImageVector? = null,
    enabled: Boolean = true, tooltip: String? = null, focusable: Boolean = true, busy: Boolean = false,
) {
    val c = LocalPalette.current
    // base, hover, pressed, 글자, 테두리
    val colors = when {
        !enabled -> listOf(c.surfaceWindow, c.surfaceWindow, c.surfaceWindow, c.textDisabled, c.line)
        kind == Btn.Primary -> listOf(c.accent, c.accentHover, c.accentPressed, c.textOnAccent, Color.Transparent)
        kind == Btn.Secondary -> listOf(c.surface, c.surfaceHover, c.surfacePressed, c.text, c.lineStrong)
        kind == Btn.Quiet -> listOf(Color.Transparent, c.surfaceHover, c.surfacePressed, c.text, Color.Transparent)
        kind == Btn.Plain -> listOf(Color.Transparent, c.surfaceHover, c.surfacePressed, c.textLink, Color.Transparent)
        kind == Btn.Danger -> listOf(c.danger, c.dangerHover, c.dangerHover, c.textOnAccent, Color.Transparent)
        else -> listOf(c.surface, c.dangerTint, c.dangerTint, c.danger, c.danger)
    }
    val shape = MSShape.md
    val iconOnly = text == null
    val pad = if (kind == Btn.Plain) 8.dp else size.padding
    // 팝업 아래 단추줄 안이면 자기를 적어 둔다. 팝업에서 Enter·Tab·화살표로 고르고 누를 때 쓴다.
    val group = LocalDialogButtons.current
    val entry = group?.let { remember(it) { DialogButtons.Entry() } }
    if (group != null && entry != null) {
        SideEffect {
            entry.onClick = onClick
            entry.enabled = enabled && focusable
            entry.dangerous = kind == Btn.Danger || kind == Btn.DangerWeak
        }
        DisposableEffect(group, entry) {
            group.entries += entry
            onDispose { group.entries -= entry }
        }
    }
    val placed = if (entry == null) modifier else modifier.focusRequester(entry.focus)
        .onFocusChanged { entry.focused = it.isFocused }
        .onGloballyPositioned { entry.x = it.positionInRoot().x }
    val button = @Composable {
        Row(
            placed.height(size.height)
                .then(if (iconOnly) Modifier.width(size.height) else Modifier.widthIn(min = size.height))
                .interactive(onClick, shape, colors[0], colors[1], colors[2], enabled, focusable)
                .border(MSStroke.thin, colors[4], shape)
                .padding(horizontal = if (iconOnly) 0.dp else pad),
            horizontalArrangement = Arrangement.spacedBy(MSSpace.sm, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (busy) Spinner(colors[3])
            if (icon != null) Ic(icon, colors[3])
            if (text != null) Txt(text, MSType.bodyStrong.copy(fontSize = size.font, lineHeight = 20.sp), colors[3], maxLines = 1)
        }
    }
    if (tooltip == null) button() else WithTooltip(tooltip, content = button)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WithTooltip(text: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    TooltipArea(tooltip = { Tooltip(text) }, delayMillis = 500, modifier = modifier, content = content)
}

@Composable
fun Tooltip(text: String) {
    val c = LocalPalette.current
    Box(Modifier.shadow(4.dp, MSShape.md).background(c.text, MSShape.md).padding(horizontal = MSSpace.md, vertical = MSSpace.xs)) {
        Txt(text, MSType.caption, c.surface)
    }
}

/** 가려진 내용이 있는 쪽 끝에서 내용이 흐려지는 길이 */
private val FadeLength = 64.dp

/**
 * 세로로 스크롤되는 영역의 끝을 흐리게 한다. 위나 아래에 가려진 내용이 남은 쪽만 흐려지고, 끝까지 가면 사라진다.
 * 색을 덮지 않고 내용을 투명하게 만들기 때문에 배경색이 무엇이든 쓸 수 있다. 스크롤 Modifier 앞에 붙인다.
 */
fun Modifier.scrollFade(state: ScrollableState, length: Dp = FadeLength): Modifier = graphicsLayer {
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
