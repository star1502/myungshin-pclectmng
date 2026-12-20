package com.example.pclectmng.occupy.ui.common

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.TooltipArea
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
