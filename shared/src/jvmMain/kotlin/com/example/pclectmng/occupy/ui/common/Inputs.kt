package com.example.pclectmng.occupy.ui.common

import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import com.example.pclectmng.occupy.format.*
import kotlinx.datetime.DayOfWeek

// ---------------------------------------------------------------------------
//  입력
// ---------------------------------------------------------------------------

@Composable
fun MSInput(
    value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier,
    placeholder: String = "", invalid: Boolean = false, enabled: Boolean = true,
    suffix: String? = null, leading: ImageVector? = null, center: Boolean = false,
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
        value = value, onValueChange = onValueChange,
        modifier = input.onFocusChanged { focused = it.isFocused },
        enabled = enabled, singleLine = true,
        textStyle = MSType.body.tnum().copy(color = if (enabled) c.text else c.textDisabled, textAlign = if (center) TextAlign.Center else TextAlign.Start),
        cursorBrush = SolidColor(c.text),
        decorationBox = { inner ->
            Row(
                Modifier.fillMaxWidth().height(ControlHeight).clip(shape)
                    .background(if (invalid) c.dangerTint else if (enabled) c.surface else c.surfaceWindow)
                    .border(if ((focused || invalid) && enabled) 2.dp else 1.dp, border, shape)
                    .padding(horizontal = MSSpace.ml),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.sm),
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

/**
 * 여러 줄 입력(붙여 넣기용). 높이는 [lines]줄이고 넘치면 안에서 스크롤된다. Enter는 줄을 바꾸며 대화상자의 확인 단추를 누르지 않는다.
 * 자리 표시([placeholder])도 여러 줄로 쓸 수 있다.
 */
@Composable
fun MSTextArea(value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier, placeholder: String = "", lines: Int = 6, invalid: Boolean = false) {
    val c = LocalPalette.current
    var focused by remember { mutableStateOf(false) }
    val shape = MSShape.md
    @Suppress("DEPRECATION")
    BasicTextField(
        value = value, onValueChange = onValueChange,
        modifier = modifier.onFocusChanged { focused = it.isFocused },
        singleLine = false,
        textStyle = MSType.body.tnum().copy(color = c.text),
        cursorBrush = SolidColor(c.text),
        decorationBox = { inner ->
            Box(
                Modifier.fillMaxWidth().height(MSType.body.lineHeight.value.dp * lines + MSSpace.md * 2).clip(shape)
                    .background(if (invalid) c.dangerTint else c.surface)
                    .border(if (focused || invalid) 2.dp else 1.dp, if (invalid) c.danger else if (focused) c.accent else c.lineStrong, shape)
                    .padding(horizontal = MSSpace.ml, vertical = MSSpace.md),
            ) {
                if (value.isEmpty()) Txt(placeholder, MSType.body, c.textPlaceholder)
                inner()
            }
        },
    )
}

/** 시간 입력(76dp, 가운데 정렬, HH:MM) */
@Composable
fun TimeInput(value: String, onValueChange: (String) -> Unit, invalid: Boolean = false) {
    var active by remember { mutableStateOf(false) }
    MSInput(
        value,
        { raw -> onValueChange(if (raw.length == 4 && raw.all { it in '0'..'9' }) raw.take(2) + ":" + raw.drop(2) else raw) },
        Modifier.width(76.dp).onFocusChanged { focus ->
            if (active && !focus.isFocused) parseTime(value)?.hm()?.let(onValueChange)
            active = focus.isFocused
        },
        placeholder = "00:00", invalid = invalid, center = true,
    )
}

@Composable
fun TimeRangeInputs(
    start: String, onStart: (String) -> Unit, end: String, onEnd: (String) -> Unit,
    allowBlank: Boolean = false, markUnparseable: Boolean = true, spacing: Dp = MSSpace.sm,
) {
    val c = LocalPalette.current
    val s = parseTime(start)
    val e = parseTime(end)
    val badStart = markUnparseable && (if (allowBlank) start.isNotBlank() && s == null else s == null)
    val badEnd = (markUnparseable && (if (allowBlank) end.isNotBlank() && e == null else e == null)) || (s != null && e != null && s >= e)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing)) {
        TimeInput(start, onStart, badStart)
        Txt("–", MSType.table, c.textSecondary)
        TimeInput(end, onEnd, badEnd)
    }
}

@Composable
fun DateRangeInputs(
    from: String, onFrom: (String) -> Unit, to: String, onTo: (String) -> Unit,
    fromPlaceholder: String = "2026. 3. 2.", toPlaceholder: String = "2026. 3. 2.",
    fromInputModifier: Modifier = Modifier, showDayNames: Boolean = false,
    spacing: Dp = MSSpace.md, dashColor: Color = LocalPalette.current.textSecondary,
) {
    val c = LocalPalette.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing)) {
        DateField(from, onFrom, placeholder = fromPlaceholder, inputModifier = fromInputModifier)
        if (showDayNames) parseDate(from)?.let { Txt("(${dayName(it.dayOfWeek)})", MSType.table, c.textSecondary) }
        Txt("–", MSType.table, dashColor)
        DateField(to, onTo, placeholder = toPlaceholder)
        if (showDayNames) parseDate(to)?.let { Txt("(${dayName(it.dayOfWeek)})", MSType.table, c.textSecondary) }
    }
}

@Composable
fun MSField(label: String, modifier: Modifier = Modifier, optional: Boolean = false, help: String? = null, error: String? = null, content: @Composable () -> Unit) {
    val c = LocalPalette.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(MSSpace.xs)) {
        Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.xs), verticalAlignment = Alignment.CenterVertically) {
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

/** 체크박스. checked = null이면 일부 선택(가로줄). [focusable]이 false면 Tab으로 들르지 않는다(목록의 행마다 있는 체크 상자). */
@Composable
fun MSCheckbox(checked: Boolean?, onClick: () -> Unit, label: String? = null, enabled: Boolean = true, focusable: Boolean = true) {
    val c = LocalPalette.current
    val on = checked != false
    Row(
        Modifier.heightIn(min = 24.dp).pointerHoverIcon(PointerIcon.Hand)
            .thenIf(!focusable) { focusProperties { canFocus = false } }
            .clickable(remember { MutableInteractionSource() }, null, enabled = enabled, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.md),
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
fun MSOption(selected: Boolean, title: String, description: String?, onClick: () -> Unit, enabled: Boolean = true, extra: (@Composable () -> Unit)? = null) {
    val c = LocalPalette.current
    val shape = MSShape.lg
    Row(
        Modifier.fillMaxWidth()
            .interactive(onClick, shape, if (!enabled) c.surfaceWindow else if (selected) c.surfaceSelectedMuted else c.surface, c.surfaceWindow, c.surfaceWindow, enabled)
            .border(if (selected) 2.dp else 1.dp, if (selected) c.accent else c.line, shape).padding(MSSpace.lg),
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
        Modifier.clip(MSShape.md).background(c.surfaceWindow).border(MSStroke.thin, c.line, MSShape.md).padding(MSSpace.xxs),
        horizontalArrangement = Arrangement.spacedBy(MSSpace.xxs), verticalAlignment = Alignment.CenterVertically,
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
                    MSType.table.copy(fontSize = if (large) 14.sp else 13.sp, lineHeight = 18.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium),
                    if (on) c.text else c.textSecondary, maxLines = 1,
                )
            }
        }
    }
}

private val WeekdayDigitKeys = listOf(Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven)
private val WeekdayPadKeys = listOf(Key.NumPad1, Key.NumPad2, Key.NumPad3, Key.NumPad4, Key.NumPad5, Key.NumPad6, Key.NumPad7)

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
    Row(
        modifier.onFocusChanged { focused = it.isFocused }
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val n = WeekdayDigitKeys.indexOf(e.key).takeIf { it >= 0 } ?: WeekdayPadKeys.indexOf(e.key)
                when {
                    n >= 0 -> {
                        cursor = n
                        onToggle(DayOfWeek.entries[n])
                        true
                    }
                    e.key == Key.DirectionLeft -> {
                        cursor = (cursor + 6) % 7
                        true
                    }
                    e.key == Key.DirectionRight -> {
                        cursor = (cursor + 1) % 7
                        true
                    }
                    e.key == Key.Spacebar || e.key == Key.Enter || e.key == Key.NumPadEnter -> {
                        onToggle(DayOfWeek.entries[cursor])
                        true
                    }
                    else -> false
                }
            }
            .semantics { contentDescription = "요일" }.focusable().focusRing(keyboard, MSShape.md, c.accent),
        horizontalArrangement = Arrangement.spacedBy(MSSpace.xs),
    ) {
        DayOfWeek.entries.forEachIndexed { i, d ->
            val on = d in selected
            Box(
                Modifier.size(32.dp)
                    .interactive(
                        {
                            cursor = i
                            onToggle(d)
                        },
                        MSShape.md,
                        if (on) c.accent else c.surface,
                        if (on) c.accentHover else c.surfaceHover,
                        focusable = false,
                    )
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
        Modifier.height(26.dp).interactive(onClick, shape, if (selected) c.surfaceSelectedMuted else c.surface, focusable = focusable)
            .border(MSStroke.thin, if (selected) c.accent else c.lineStrong, shape)
            .padding(start = MSSpace.ml, end = if (onRemove != null) MSSpace.sm else MSSpace.ml),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.xs),
    ) {
        Txt(text, MSType.table.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal), if (selected) c.textLink else c.text, maxLines = 1)
        if (onRemove != null) {
            // 빼기 단추는 마우스로만 누른다. Tab으로 칩마다 한 번 더 들르지 않게 한다.
            Box(Modifier.size(16.dp).interactive(onRemove, CircleShape, focusable = false), contentAlignment = Alignment.Center) {
                Ic(Lucide.x, c.textSecondary, size = 12.dp)
            }
        }
    }
}
