package com.example.pclectmng.occupy.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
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
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties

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

internal val LocalDialogButtons = compositionLocalOf<DialogButtons?> { null }
internal val LocalInputDialog = compositionLocalOf<DialogButtons?> { null }

/** [content] 안의 단추를 [buttons]에 적는다. 단추줄에서는 키보드로 고른 단추가 보이도록 포커스 테두리를 늘 그린다. */
@Composable
fun ProvideDialogButtons(buttons: DialogButtons, content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalDialogButtons provides buttons, LocalKeyboardNav provides true, content = content)

internal fun FocusRequester.tryFocus(): Boolean = runCatching { requestFocus() }.getOrDefault(false)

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
        if (!inside && !touched && body?.tryFocus() == true) return@LaunchedEffect
        snapshotFlow { buttons.confirm ?: buttons.usable().lastOrNull { !it.dangerous } }.collect { target ->
            // 입력칸처럼 단추가 아닌 칸에 포커스가 있으면 빼앗지 않는다.
            val elsewhere = inside && buttons.focused == null
            if (!touched && !elsewhere && target != null) target.focus.tryFocus()
        }
    }
    return this.onFocusChanged { inside = it.hasFocus }
        .focusProperties {
            onExit = {
                when (requestedFocusDirection) {
                    FocusDirection.Previous -> buttons.usable().lastOrNull()?.focus?.tryFocus()
                    FocusDirection.Next -> if (body?.tryFocus() != true) buttons.usable().firstOrNull()?.focus?.tryFocus()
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
                    next.focus.tryFocus()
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
