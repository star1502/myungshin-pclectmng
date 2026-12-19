package com.example.pclectmng.occupy.ui.common

import com.example.pclectmng.occupy.format.hm

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.TooltipArea
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.focusable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.example.pclectmng.occupy.format.dayName
import com.example.pclectmng.occupy.format.parseTime
import kotlinx.datetime.DayOfWeek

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

// ---------------------------------------------------------------------------
//  버튼
// ---------------------------------------------------------------------------

enum class Btn { Primary, Secondary, Quiet, Plain, Danger, DangerWeak }

enum class BtnSize(val height: Dp, val padding: Dp, val font: TextUnit) {
    Sm(28.dp, 10.dp, 13.sp),
    Md(32.dp, 14.dp, 14.sp),
    Lg(40.dp, 20.dp, 15.sp),
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MSButton(
    text: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: Btn = Btn.Secondary,
    size: BtnSize = BtnSize.Md,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    tooltip: String? = null,
    focusable: Boolean = true,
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
    val entry = if (group != null) remember(group) { DialogButtons.Entry() } else null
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
            if (icon != null) Ic(icon, colors[3])
            if (text != null) {
                Txt(text, MSType.bodyStrong.copy(fontSize = size.font, lineHeight = 20.sp), colors[3], maxLines = 1)
            }
        }
    }
    if (tooltip == null) button() else {
        TooltipArea(tooltip = { Tooltip(tooltip) }, delayMillis = 500) { button() }
    }
}

@Composable
fun Tooltip(text: String) {
    val c = LocalPalette.current
    Box(
        Modifier.shadow(4.dp, MSShape.md).background(c.text, MSShape.md)
            .padding(horizontal = MSSpace.md, vertical = MSSpace.xs),
    ) { Txt(text, MSType.caption, c.surface) }
}

// ---------------------------------------------------------------------------
//  입력
// ---------------------------------------------------------------------------

@Composable
fun MSInput(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    invalid: Boolean = false,
    enabled: Boolean = true,
    suffix: String? = null,
    leading: ImageVector? = null,
    center: Boolean = false,
) {
    val c = LocalPalette.current
    var focused by remember { mutableStateOf(false) }
    val shape = MSShape.md
    val border = when {
        !enabled -> c.line
        invalid -> c.danger
        focused -> c.accent
        else -> c.lineStrong
    }
    val dialog = LocalInputDialog.current
    val input = if (dialog == null) modifier else modifier.onPreviewKeyEvent { e ->
        if (e.type == KeyEventType.KeyDown && (e.key == Key.Enter || e.key == Key.NumPadEnter)) {
            dialog.confirm?.onClick?.invoke()
            true
        } else false
    }
    // 값 기반 BasicTextField는 이 Compose 버전에서 deprecated지만, 바깥 상태와 바로 묶이는 가장 단순한 형태라 그대로 쓴다.
    @Suppress("DEPRECATION")
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = input.onFocusChanged { focused = it.isFocused },
        enabled = enabled,
        singleLine = true,
        textStyle = MSType.body.tnum().copy(
            color = if (enabled) c.text else c.textDisabled,
            textAlign = if (center) TextAlign.Center else TextAlign.Start,
        ),
        cursorBrush = SolidColor(c.text),
        decorationBox = { inner ->
            Row(
                Modifier.fillMaxWidth().height(ControlHeight).clip(shape)
                    .background(if (invalid) c.dangerTint else if (enabled) c.surface else c.surfaceWindow)
                    .border(if ((focused || invalid) && enabled) 2.dp else 1.dp, border, shape)
                    .padding(horizontal = MSSpace.ml),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MSSpace.sm),
            ) {
                if (leading != null) Ic(leading, c.textSecondary)
                Box(Modifier.weight(1f), contentAlignment = if (center) Alignment.Center else Alignment.CenterStart) {
                    if (value.isEmpty()) Txt(placeholder, MSType.body, c.textPlaceholder, maxLines = 1)
                    inner()
                }
                if (suffix != null) Txt(suffix, MSType.table, c.textSecondary)
            }
        },
    )
}

/** 시간 입력(76dp, 가운데 정렬, HH:MM) */
@Composable
fun TimeInput(value: String, onValueChange: (String) -> Unit, invalid: Boolean = false) {
    var active by remember { mutableStateOf(false) }
    MSInput(value, { raw ->
        onValueChange(if (raw.length == 4 && raw.all { it in '0'..'9' }) raw.take(2) + ":" + raw.drop(2) else raw)
    }, Modifier.width(76.dp).onFocusChanged { focus ->
        if (active && !focus.isFocused) parseTime(value)?.hm()?.let(onValueChange)
        active = focus.isFocused
    }, placeholder = "00:00", invalid = invalid, center = true)
}

@Composable
fun MSField(
    label: String,
    modifier: Modifier = Modifier,
    optional: Boolean = false,
    help: String? = null,
    error: String? = null,
    content: @Composable () -> Unit,
) {
    val c = LocalPalette.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(MSSpace.xs)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(MSSpace.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Txt(label, MSType.tableStrong.copy(lineHeight = 18.sp))
            if (optional) Txt("(선택)", MSType.caption.copy(lineHeight = 18.sp), c.textSecondary)
        }
        content()
        when {
            error != null -> HelpText(error, c.danger, Lucide.circleAlert)
            help != null -> HelpText(help, c.textSecondary, null)
        }
    }
}

@Composable
fun HelpText(text: String, color: Color, icon: ImageVector? = null) {
    Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.xs), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) Ic(icon, color, size = 14.dp)
        Txt(text, MSType.caption.copy(fontWeight = FontWeight.Normal), color)
    }
}

/** 체크박스. checked = null이면 일부 선택(가로줄). */
@Composable
fun MSCheckbox(checked: Boolean?, onClick: () -> Unit, label: String? = null, enabled: Boolean = true) {
    val c = LocalPalette.current
    val on = checked != false
    Row(
        Modifier.heightIn(min = 24.dp).pointerHoverIcon(PointerIcon.Hand)
            .clickable(remember { MutableInteractionSource() }, null, enabled = enabled, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MSSpace.md),
    ) {
        Box(
            Modifier.size(16.dp).clip(MSShape.sm)
                .background(if (!enabled) c.surfaceWindow else if (on) c.accent else c.surface)
                .border(MSStroke.thin, if (!enabled) c.line else if (on) c.accent else c.lineStrong, MSShape.sm),
            contentAlignment = Alignment.Center,
        ) {
            when (checked) {
                true -> Ic(Lucide.check, c.textOnAccent, size = 12.dp)
                null -> Box(Modifier.size(width = 8.dp, height = 2.dp).background(c.textOnAccent))
                false -> Unit
            }
        }
        if (label != null) Txt(label, MSType.body, if (enabled) c.text else c.textDisabled)
    }
}

@Composable
fun MSRadio(selected: Boolean) {
    val c = LocalPalette.current
    Box(
        Modifier.size(16.dp).clip(CircleShape).background(if (selected) c.accent else c.surface)
            .border(MSStroke.thin, if (selected) c.accent else c.lineStrong, CircleShape),
        contentAlignment = Alignment.Center,
    ) { if (selected) Box(Modifier.size(8.dp).clip(CircleShape).background(c.surface)) }
}

/** 고르기 카드(cr-option). */
@Composable
fun MSOption(
    selected: Boolean,
    title: String,
    description: String?,
    onClick: () -> Unit,
    enabled: Boolean = true,
    extra: (@Composable () -> Unit)? = null,
) {
    val c = LocalPalette.current
    val shape = MSShape.lg
    Row(
        Modifier.fillMaxWidth()
            .interactive(onClick, shape, if (!enabled) c.surfaceWindow else if (selected) c.surfaceSelectedMuted else c.surface, c.surfaceWindow, c.surfaceWindow, enabled)
            .border(if (selected) 2.dp else 1.dp, if (selected) c.accent else c.line, shape)
            .padding(MSSpace.lg),
        horizontalArrangement = Arrangement.spacedBy(MSSpace.lg),
    ) {
        Box(Modifier.padding(top = 3.dp)) { MSRadio(selected) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MSSpace.xs)) {
            Txt(title, MSType.bodyStrong, if (enabled) c.text else c.textDisabled)
            if (description != null) Txt(description, MSType.table, if (enabled) c.textSecondary else c.textDisabled)
            if (extra != null) Box(Modifier.padding(top = MSSpace.xs)) { extra() }
        }
    }
}

@Composable
fun MSSegmented(items: List<String>, selected: Int, onSelect: (Int) -> Unit, large: Boolean = false, focusable: Boolean = true) {
    val c = LocalPalette.current
    Row(
        Modifier.clip(MSShape.md).background(c.surfaceWindow)
            .border(MSStroke.thin, c.line, MSShape.md).padding(MSSpace.xxs),
        horizontalArrangement = Arrangement.spacedBy(MSSpace.xxs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { i, item ->
            val on = i == selected
            Box(
                Modifier.height(if (large) 32.dp else 28.dp)
                    .interactive({ onSelect(i) }, MSShape.sm, if (on) c.surface else Color.Transparent, focusable = focusable)
                    .border(MSStroke.thin, if (on) c.lineStrong else Color.Transparent, MSShape.sm)
                    .padding(horizontal = if (large) MSSpace.xl else MSSpace.lg),
                contentAlignment = Alignment.Center,
            ) {
                Txt(
                    item,
                    MSType.table.copy(
                        fontSize = if (large) 14.sp else 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                    if (on) c.text else c.textSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * 요일 고르기. 일곱 칸 전체가 Tab 한 번에 들르는 칸 하나다.
 * 포커스가 있을 때 숫자 1~7(월~일)로 바로 켜고 끄거나, ←·→로 옮겨 Space·Enter로 켜고 끈다.
 */
@Composable
fun MSWeekdays(selected: Set<DayOfWeek>, invalid: Boolean = selected.isEmpty(), modifier: Modifier = Modifier, onToggle: (DayOfWeek) -> Unit) {
    val c = LocalPalette.current
    var focused by remember { mutableStateOf(false) }
    var cursor by remember { mutableStateOf(0) }
    val keyboard = focused && LocalKeyboardNav.current
    val digits = listOf(Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven)
    val pad = listOf(Key.NumPad1, Key.NumPad2, Key.NumPad3, Key.NumPad4, Key.NumPad5, Key.NumPad6, Key.NumPad7)
    Row(
        modifier.onFocusChanged { focused = it.isFocused }
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val n = digits.indexOf(e.key).takeIf { it >= 0 } ?: pad.indexOf(e.key)
                when {
                    n >= 0 -> { cursor = n; onToggle(DayOfWeek.entries[n]); true }
                    e.key == Key.DirectionLeft -> { cursor = (cursor + 6) % 7; true }
                    e.key == Key.DirectionRight -> { cursor = (cursor + 1) % 7; true }
                    e.key == Key.Spacebar || e.key == Key.Enter || e.key == Key.NumPadEnter -> { onToggle(DayOfWeek.entries[cursor]); true }
                    else -> false
                }
            }
            .semantics { contentDescription = "요일" }
            .focusable()
            .focusRing(keyboard, MSShape.md, c.accent),
        horizontalArrangement = Arrangement.spacedBy(MSSpace.xs),
    ) {
        DayOfWeek.entries.forEachIndexed { i, d ->
            val on = d in selected
            Box(
                Modifier.size(32.dp)
                    .interactive({ cursor = i; onToggle(d) }, MSShape.md, if (on) c.accent else c.surface, if (on) c.accentHover else c.surfaceHover, focusable = false)
                    .border(if (keyboard && i == cursor) 2.dp else MSStroke.thin, if (keyboard && i == cursor) c.text else if (invalid) c.danger else if (on) c.accent else c.lineStrong, MSShape.md),
                contentAlignment = Alignment.Center,
            ) { Txt(dayName(d), MSType.tableStrong, if (on) c.textOnAccent else c.text) }
        }
    }
}

@Composable
fun MSChip(text: String, selected: Boolean, onClick: () -> Unit, onRemove: (() -> Unit)? = null, focusable: Boolean = true) {
    val c = LocalPalette.current
    val shape = MSShape.pill
    Row(
        Modifier.height(26.dp)
            .interactive(onClick, shape, if (selected) c.surfaceSelectedMuted else c.surface, focusable = focusable)
            .border(MSStroke.thin, if (selected) c.accent else c.lineStrong, shape)
            .padding(start = MSSpace.ml, end = if (onRemove != null) MSSpace.sm else MSSpace.ml),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MSSpace.xs),
    ) {
        Txt(
            text,
            MSType.table.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal),
            if (selected) c.textLink else c.text,
            maxLines = 1,
        )
        if (onRemove != null) {
            // 빼기 단추는 마우스로만 누른다. Tab으로 칩마다 한 번 더 들르지 않게 한다.
            Box(Modifier.size(16.dp).interactive(onRemove, CircleShape, focusable = false), contentAlignment = Alignment.Center) {
                Ic(Lucide.x, c.textSecondary, size = 12.dp)
            }
        }
    }
}

// ---------------------------------------------------------------------------
//  표시
// ---------------------------------------------------------------------------

enum class Badge { Warning, Neutral, Muted, Danger, Info }

@Composable
fun MSBadge(text: String, style: Badge, icon: ImageVector? = null, count: Boolean = false) {
    val c = LocalPalette.current
    val (bg, fg, line) = when (style) {
        Badge.Warning -> Triple(c.warning, c.onWarning, Color.Transparent)
        Badge.Neutral -> Triple(c.surface, c.textSecondary, c.lineStrong)
        Badge.Muted -> Triple(c.surfaceWindow, c.textSecondary, c.line)
        Badge.Danger -> Triple(c.surface, c.danger, c.danger)
        Badge.Info -> Triple(c.surfaceSelectedMuted, c.textLink, c.accent)
    }
    val shape = if (count) MSShape.pill else MSShape.sm
    Row(
        Modifier.height(if (count) 18.dp else 20.dp).widthIn(min = if (count) 18.dp else 0.dp)
            .clip(shape).background(bg).border(MSStroke.thin, line, shape)
            .padding(horizontal = if (count) 5.dp else MSSpace.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MSSpace.xs, Alignment.CenterHorizontally),
    ) {
        if (icon != null) Ic(icon, fg, size = 12.dp)
        Txt(
            text,
            MSType.caption.copy(
                fontSize = if (count) 11.sp else 12.sp,
                lineHeight = if (count) 14.sp else 16.sp,
                fontWeight = FontWeight.SemiBold,
            ).tnum(),
            fg,
            maxLines = 1,
        )
    }
}

enum class Tone { Info, Warning, Danger }

@Composable
fun MSBanner(tone: Tone, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val c = LocalPalette.current
    val (bg, line, icon) = when (tone) {
        Tone.Info -> Triple(c.surfaceSelectedMuted, c.accent, c.textLink)
        Tone.Warning -> Triple(c.warningTint, c.warningStrong, c.warningStrong)
        Tone.Danger -> Triple(c.dangerTint, c.danger, c.danger)
    }
    Row(
        modifier.fillMaxWidth().clip(MSShape.lg).background(bg)
            .border(MSStroke.thin, line, MSShape.lg).padding(horizontal = MSSpace.lg, vertical = MSSpace.ml),
        horizontalArrangement = Arrangement.spacedBy(MSSpace.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Ic(if (tone == Tone.Info) Lucide.info else Lucide.triangleAlert, icon, size = 16.dp)
        content()
    }
}

@Composable
fun MSBannerText(tone: Tone, text: String, modifier: Modifier = Modifier) {
    MSBanner(tone, modifier) { Txt(text, MSType.table, modifier = Modifier.weight(1f)) }
}

/** 설명 목록 한 줄(cr-dl) */
@Composable
fun DlRow(label: String, value: String, valueColor: Color = Color.Unspecified) {
    DlRow(label) { Txt(value, MSType.table.tnum(), valueColor) }
}

@Composable
fun DlRow(label: String, content: @Composable () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.lg), verticalAlignment = Alignment.Top) {
        Txt(label, MSType.table.copy(lineHeight = 20.sp), LocalPalette.current.textSecondary, Modifier.width(84.dp))
        Box(Modifier.weight(1f)) { content() }
    }
}

@Composable
fun MSPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val c = LocalPalette.current
    Column(
        modifier.clip(MSShape.lg).background(c.surface).border(MSStroke.thin, c.line, MSShape.lg),
        content = content,
    )
}

@Composable
fun SectionTitle(text: String, trailing: String? = null) {
    Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.md), verticalAlignment = Alignment.CenterVertically) {
        Txt(text, MSType.title3)
        if (trailing != null) Txt(trailing, MSType.table, LocalPalette.current.textSecondary)
    }
}

@Composable
fun MSEmpty(
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = Lucide.calendarRange,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val c = LocalPalette.current
    Column(
        modifier.padding(horizontal = MSSpace.xxxl, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(MSSpace.md),
    ) {
        if (icon != null) {
            Box(
                Modifier.size(48.dp).clip(CircleShape).background(c.surfaceWindow).border(MSStroke.thin, c.line, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Ic(icon, c.textSecondary, size = 20.dp) }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(MSSpace.xs)) {
            Txt(title, MSType.title3, align = TextAlign.Center)
            Txt(description, MSType.table, c.textSecondary, Modifier.widthIn(max = 360.dp), align = TextAlign.Center)
        }
        if (actionLabel != null && onAction != null) {
            Box(Modifier.padding(top = MSSpace.xs)) {
                MSButton(actionLabel, onAction, kind = Btn.Primary, icon = Lucide.plus)
            }
        }
    }
}

@Composable
fun Head(text: String, modifier: Modifier, align: TextAlign = TextAlign.Start) {
    Txt(text, MSType.caption.copy(fontWeight = FontWeight.SemiBold), LocalPalette.current.textSecondary, modifier, 1, align = align)
}

@Composable
fun ConflictCard(title: String, ignored: Boolean = false, content: @Composable () -> Unit) {
    val c = LocalPalette.current
    val shape = MSShape.lg
    Column(Modifier.fillMaxWidth().background(c.surface, shape).border(MSStroke.thin, if (ignored) c.line else c.warningStrong, shape)) {
        Row(
            Modifier.fillMaxWidth().background(if (ignored) c.surfaceWindow else c.warningTint, RoundedCornerShape(topStart = MSRadius.lg, topEnd = MSRadius.lg))
                .padding(horizontal = MSSpace.lg, vertical = MSSpace.ml),
            horizontalArrangement = Arrangement.spacedBy(MSSpace.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Ic(Lucide.triangleAlert, if (ignored) c.textSecondary else c.warningStrong)
            Txt(title, MSType.bodyStrong, modifier = Modifier.weight(1f))
        }
        Column(Modifier.padding(MSSpace.lg), verticalArrangement = Arrangement.spacedBy(MSSpace.md)) { content() }
    }
}

// ---------------------------------------------------------------------------
//  떠 있는 것: 메뉴, 대화상자, 시트, 토스트. 그림자와 line 테두리를 함께 쓴다.
// ---------------------------------------------------------------------------

/**
 * 팝업 아래 단추들. [ProvideDialogButtons] 안의 [MSButton]이 누를 일·켜짐·가로 위치·포커스를 스스로 적고,
 * 팝업의 키 처리([dialogKeys])에서 그것을 보고 단추를 고르거나 누른다.
 */
class DialogButtons {
    class Entry {
        val focus = FocusRequester()
        var onClick: () -> Unit = {}
        var enabled by mutableStateOf(true)
        var dangerous by mutableStateOf(false)
        var x by mutableStateOf(0f)
        var focused by mutableStateOf(false)
    }

    internal val entries = mutableStateListOf<Entry>()

    /** 켜진 단추를 왼쪽부터 */
    internal fun usable(): List<Entry> = entries.filter { it.enabled }.sortedBy { it.x }

    /** 위험한 동작은 그 단추를 직접 골라야 한다. */
    internal val confirm: Entry? get() = entries.maxByOrNull { it.x }?.takeIf { it.enabled && !it.dangerous }

    internal val focused: Entry? get() = entries.firstOrNull { it.focused }
}

private val LocalDialogButtons = compositionLocalOf<DialogButtons?> { null }
private val LocalInputDialog = compositionLocalOf<DialogButtons?> { null }

/** [content] 안의 단추를 [buttons]에 적는다. 단추줄에서는 키보드로 고른 단추가 보이도록 포커스 테두리를 늘 그린다. */
@Composable
fun ProvideDialogButtons(buttons: DialogButtons, content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalDialogButtons provides buttons, LocalKeyboardNav provides true, content = content)

/**
 * 팝업의 키보드 조작([buttons]는 그 팝업의 단추줄).
 *  - 본문의 입력칸·선택지가 우선이다. 단추만 있을 때는 위험한 동작을 빼고 확인 단추부터 고른다.
 *  - Tab은 본문과 단추 사이를 순회한다. 좌우 화살표는 단추 사이에서만 순환한다.
 *  - 본문에서의 Enter는 각 항목에 맡긴다. 입력칸은 [MSInput]에서 안전한 확인 단추만 누른다.
 */
@Composable
fun Modifier.dialogKeys(buttons: DialogButtons, body: FocusRequester? = null): Modifier {
    var inside by remember { mutableStateOf(false) }
    var touched by remember { mutableStateOf(false) }
    LaunchedEffect(buttons) {
        // 팝업이 처음 그려지고, 안의 칸들이 저마다 요청한 포커스가 [inside]에 반영된 뒤에 본다.
        repeat(2) { withFrameNanos { } }
        if (!inside && !touched && body?.requestFocus() == true) return@LaunchedEffect
        snapshotFlow { buttons.confirm ?: buttons.usable().lastOrNull { !it.dangerous } }.collect { target ->
            // 입력칸처럼 단추가 아닌 칸에 포커스가 있으면 빼앗지 않는다.
            val elsewhere = inside && buttons.focused == null
            if (!touched && !elsewhere && target != null) target.focus.requestFocus()
        }
    }
    return this.onFocusChanged { inside = it.hasFocus }
        .focusProperties {
            onExit = {
                when (requestedFocusDirection) {
                    FocusDirection.Previous -> buttons.usable().lastOrNull()?.focus?.requestFocus()
                    FocusDirection.Next -> if (body?.requestFocus() != true) buttons.usable().firstOrNull()?.focus?.requestFocus()
                }
            }
        }.focusGroup()
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    if (awaitPointerEvent(PointerEventPass.Initial).type == PointerEventType.Press) touched = true
                }
            }
        }
        .onPreviewKeyEvent { e ->
            if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            touched = true
            val on = buttons.focused ?: return@onPreviewKeyEvent false
            when (e.key) {
                Key.Enter, Key.NumPadEnter -> {
                    if (on.enabled) on.onClick()
                    true
                }
                Key.Tab, Key.DirectionLeft, Key.DirectionRight -> {
                    val row = buttons.usable()
                    if (row.isEmpty() || (body != null && e.key == Key.Tab)) return@onPreviewKeyEvent false
                    val back = e.key == Key.DirectionLeft || e.key == Key.Tab && e.isShiftPressed
                    val next = row[(row.indexOf(on).coerceAtLeast(0) + if (back) -1 else 1).mod(row.size)]
                    next.focus.requestFocus()
                    true
                }
                else -> false
            }
        }
}

/**
 * 떠 있는 메뉴. ↑·↓로 항목을 옮기고 Enter로 고른다. [focusFirst]면 열리자마자 첫 항목에 포커스를 둔다(키보드로 연 경우).
 */
@Composable
fun MSMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    alignment: Alignment = Alignment.TopEnd,
    offsetY: Dp = 36.dp,
    width: Dp = 264.dp,
    focusFirst: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!expanded) return
    val c = LocalPalette.current
    val y = with(LocalDensity.current) { offsetY.roundToPx() }
    Popup(alignment = alignment, offset = IntOffset(0, y), onDismissRequest = onDismiss, properties = PopupProperties(focusable = true)) {
        val focus = LocalFocusManager.current
        // 포커스를 받을 수 없는 칸에 요청하면 그 안의 첫 항목이 포커스를 받는다.
        // 메뉴 층은 처음 그려진 뒤에야 포커스를 받을 수 있으므로 한 장면을 기다린다.
        val first = remember { FocusRequester() }
        if (focusFirst) LaunchedEffect(Unit) {
            withFrameNanos { }
            first.requestFocus()
        }
        Column(
            Modifier.focusRequester(first).width(width).heightIn(max = 360.dp).shadow(8.dp, MSShape.lg)
                .background(c.surface, MSShape.lg)
                .border(MSStroke.thin, c.line, MSShape.lg)
                .onPreviewKeyEvent { e ->
                    when {
                        e.type != KeyEventType.KeyDown -> false
                        e.key == Key.DirectionDown -> focus.moveFocus(FocusDirection.Next).let { true }
                        e.key == Key.DirectionUp -> focus.moveFocus(FocusDirection.Previous).let { true }
                        e.key == Key.Escape -> { onDismiss(); true }
                        else -> false
                    }
                }
                .fadingVerticalScroll().padding(MSSpace.xs),
            content = content,
        )
    }
}

@Composable
fun MSMenuItem(text: String, onClick: () -> Unit, danger: Boolean = false, trailing: String? = null) {
    val c = LocalPalette.current
    val source = remember { MutableInteractionSource() }
    // 키보드로 옮겨 온 항목도 마우스를 올린 항목과 같이 칠한다.
    val hovered = source.collectIsHoveredAsState().value || source.collectIsFocusedAsState().value
    Row(
        Modifier.fillMaxWidth().height(ControlHeight).clip(MSShape.sm)
            .background(if (hovered) c.surfaceSelected else Color.Transparent)
            .hoverable(source).pointerHoverIcon(PointerIcon.Hand).clickable(source, null, onClick = onClick)
            .padding(horizontal = MSSpace.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MSSpace.md),
    ) {
        Txt(text, MSType.body, if (hovered) c.textOnAccent else if (danger) c.danger else c.text, Modifier.weight(1f), 1)
        if (trailing != null) Txt(trailing, MSType.caption, if (hovered) c.textOnAccent else c.textSecondary, maxLines = 1)
    }
}

/** 드롭다운 입력(cr-input--select) */
@Composable
fun MSSelect(value: String, options: List<String>, onSelect: (Int) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, invalid: Boolean = false) {
    val c = LocalPalette.current
    var open by remember { mutableStateOf(false) }
    // 키보드로 연 메뉴는 첫 항목에 포커스를 두고, 닫히면 포커스를 이 칸으로 돌려 Tab이 이어지게 한다.
    var byKey by remember { mutableStateOf(false) }
    var refocus by remember { mutableStateOf(false) }
    val anchor = remember { FocusRequester() }
    LaunchedEffect(refocus) {
        if (refocus) {
            anchor.requestFocus()
            refocus = false
        }
    }
    fun close() {
        open = false
        if (byKey) refocus = true
    }
    var fieldWidth by remember { mutableStateOf(200.dp) }
    val density = LocalDensity.current
    Box(modifier.onSizeChanged { fieldWidth = with(density) { it.width.toDp() } }) {
        Row(
            Modifier.fillMaxWidth().height(ControlHeight)
                .onPreviewKeyEvent { e ->
                    val opens = e.key == Key.Enter || e.key == Key.NumPadEnter || e.key == Key.Spacebar || e.key == Key.DirectionDown || e.key == Key.DirectionUp
                    if (e.type == KeyEventType.KeyDown && enabled && opens) {
                        byKey = true
                        open = true
                        true
                    } else false
                }
                .focusRequester(anchor)
                .interactive({ byKey = false; open = true }, MSShape.md, if (invalid) c.dangerTint else if (enabled) c.surface else c.surfaceWindow, enabled = enabled)
                .border(MSStroke.thin, if (invalid) c.danger else if (enabled) c.lineStrong else c.line, MSShape.md)
                .padding(horizontal = MSSpace.ml),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Txt(value, MSType.body, if (enabled) c.text else c.textDisabled, Modifier.weight(1f), 1)
            Ic(Lucide.chevronDown, c.textSecondary, size = 14.dp)
        }
        val longest = options.maxOfOrNull { it.length } ?: 0
        MSMenu(open, ::close, Alignment.TopStart, width = maxOf(fieldWidth, (longest * 13 + 52).dp).coerceIn(180.dp, 440.dp), focusFirst = byKey) {
            options.forEachIndexed { i, o -> MSMenuItem(o, { close(); onSelect(i) }, trailing = if (o == value) "✓" else null) }
        }
    }
}

/** 창 가운데 모달. 바깥(scrim)을 눌러도 닫히지 않고, 닫기 버튼이나 Esc로 닫힌다. */
@Composable
fun MSModal(width: Dp, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val c = LocalPalette.current
    BoxWithConstraints(
        // 바깥 누름을 막기만 하는 칸이라 Tab으로 들르지 않는다.
        Modifier.fillMaxSize().background(c.scrim)
            .focusProperties { canFocus = false }
            .clickable(remember { MutableInteractionSource() }, null) {},
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier.width(minOf(width, maxWidth - 48.dp)).heightIn(max = maxHeight - 80.dp)
                .shadow(24.dp, MSShape.xl)
                .background(c.surface, MSShape.xl)
                .border(MSStroke.thin, c.line, MSShape.xl)
                .clip(MSShape.xl),
            content = content,
        )
    }
}

/**
 * 확인·오류 대화상자(cr-dialog).
 * [warning]이면 경고 대화상자(alertdialog)로, 제목 왼쪽에 경고 아이콘을 둔다. 경고 대화상자의 문장은 명사형으로 쓴다.
 * [dialogKeys]로 본문과 [footer]의 단추를 키보드로 오간다.
 */
@Composable
fun MSDialog(
    title: String,
    subtitle: String? = null,
    width: Dp = 480.dp,
    warning: Boolean = false,
    modifier: Modifier = Modifier,
    footer: @Composable RowScope.() -> Unit,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val c = LocalPalette.current
    val buttons = remember { DialogButtons() }
    val body = if (content != null) remember { FocusRequester() } else null
    MSModal(width, modifier.dialogKeys(buttons, body)) {
        Row(Modifier.padding(start = MSSpace.xxxl, end = MSSpace.xxxl, top = MSSpace.xxxl, bottom = MSSpace.md), horizontalArrangement = Arrangement.spacedBy(MSSpace.lg)) {
            if (warning) Ic(Lucide.triangleAlert, c.warningStrong, Modifier.padding(top = 5.dp), 18.dp)
            Column(verticalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
                Txt(title, MSType.title2)
                if (subtitle != null) Txt(subtitle, MSType.body, c.textSecondary)
            }
        }
        if (content != null) {
            Column(
                Modifier.focusRequester(checkNotNull(body)).weight(1f, fill = false).fadingVerticalScroll()
                    .padding(start = MSSpace.xxxl, end = MSSpace.xxxl, top = MSSpace.md, bottom = MSSpace.xl),
                verticalArrangement = Arrangement.spacedBy(MSSpace.lg),
            ) {
                CompositionLocalProvider(LocalInputDialog provides buttons, LocalKeyboardNav provides true) { content() }
            }
        } else Spacer(Modifier.height(MSSpace.md))
        MSDivider()
        Row(
            Modifier.fillMaxWidth().padding(horizontal = MSSpace.xxxl, vertical = MSSpace.xl),
            horizontalArrangement = Arrangement.spacedBy(MSSpace.md, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) { ProvideDialogButtons(buttons) { footer() } }
    }
}

@Composable
fun MSToast(text: String) {
    val c = LocalPalette.current
    Row(
        Modifier.heightIn(min = 44.dp).shadow(12.dp, MSShape.xl)
            .background(c.text, MSShape.xl).padding(start = MSSpace.xl, end = MSSpace.xl),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MSSpace.lg),
    ) {
        Ic(Lucide.check, c.accentOnDark)
        Txt(text, MSType.body.copy(lineHeight = 20.sp), c.surface)
    }
}
