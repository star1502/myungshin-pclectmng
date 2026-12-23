package com.example.pclectmng.occupy.ui.common

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*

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
    return onFocusChanged { inside = it.hasFocus }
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
                while (true) if (awaitPointerEvent(PointerEventPass.Initial).type == PointerEventType.Press) touched = true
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
                    row[(row.indexOf(on).coerceAtLeast(0) + if (back) -1 else 1).mod(row.size)].focus.tryFocus()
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
    expanded: Boolean, onDismiss: () -> Unit, alignment: Alignment = Alignment.TopEnd,
    offsetY: Dp = 36.dp, width: Dp = 264.dp, focusFirst: Boolean = false,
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
                .background(c.surface, MSShape.lg).border(MSStroke.thin, c.line, MSShape.lg)
                .onPreviewKeyEvent { e ->
                    when {
                        e.type != KeyEventType.KeyDown -> false
                        e.key == Key.DirectionDown -> focus.moveFocus(FocusDirection.Next).let { true }
                        e.key == Key.DirectionUp -> focus.moveFocus(FocusDirection.Previous).let { true }
                        e.key == Key.Escape -> {
                            onDismiss()
                            true
                        }
                        else -> false
                    }
                }
                .fadingVerticalScroll().padding(MSSpace.xs),
            content = content,
        )
    }
}

@Composable
fun MSMenuItem(
    text: String, onClick: () -> Unit, danger: Boolean = false, trailing: String? = null,
    modifier: Modifier = Modifier.fillMaxWidth(),
    leading: (@Composable (hovered: Boolean) -> Unit)? = null,
    trailingContent: (@Composable (hovered: Boolean) -> Unit)? = null,
) {
    val c = LocalPalette.current
    val source = remember { MutableInteractionSource() }
    // 키보드로 옮겨 온 항목도 마우스를 올린 항목과 같이 칠한다.
    val hovered = source.collectIsHoveredAsState().value || source.collectIsFocusedAsState().value
    Row(
        modifier.height(ControlHeight).clip(MSShape.sm)
            .background(if (hovered) c.surfaceSelected else Color.Transparent)
            .hoverable(source).pointerHoverIcon(PointerIcon.Hand).clickable(source, null, onClick = onClick)
            .padding(horizontal = MSSpace.md),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.md),
    ) {
        leading?.invoke(hovered)
        Txt(text, MSType.body, if (hovered) c.textOnAccent else if (danger) c.danger else c.text, Modifier.weight(1f), 1)
        if (trailingContent != null) trailingContent(hovered)
        else if (trailing != null) Txt(trailing, MSType.caption, if (hovered) c.textOnAccent else c.textSecondary, maxLines = 1)
    }
}

@Composable
fun MenuTrigger(
    enabled: Boolean = true, opensOnUp: Boolean = false, modifier: Modifier = Modifier,
    alignment: Alignment = Alignment.TopStart, offsetY: Dp = 36.dp, menuWidth: Dp = 264.dp,
    trigger: @Composable (anchorModifier: Modifier, openMenu: () -> Unit) -> Unit,
    menu: @Composable (close: () -> Unit) -> Unit,
) {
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
    Box(
        modifier.onPreviewKeyEvent { e ->
            val opens = e.key == Key.Enter || e.key == Key.NumPadEnter || e.key == Key.Spacebar ||
                e.key == Key.DirectionDown || (opensOnUp && e.key == Key.DirectionUp)
            if (e.type == KeyEventType.KeyDown && enabled && opens) {
                byKey = true
                open = true
                true
            } else false
        },
    ) {
        trigger(Modifier.focusRequester(anchor)) {
            byKey = false
            open = true
        }
        MSMenu(open, ::close, alignment, offsetY = offsetY, width = menuWidth, focusFirst = byKey) { menu(::close) }
    }
}

/** 드롭다운 입력(cr-input--select) */
@Composable
fun MSSelect(value: String, options: List<String>, onSelect: (Int) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, invalid: Boolean = false) {
    val c = LocalPalette.current
    var fieldWidth by remember { mutableStateOf(200.dp) }
    val density = LocalDensity.current
    val longest = options.maxOfOrNull { it.length } ?: 0
    MenuTrigger(
        enabled = enabled, opensOnUp = true,
        modifier = modifier.onSizeChanged { fieldWidth = with(density) { it.width.toDp() } },
        menuWidth = maxOf(fieldWidth, (longest * 13 + 52).dp).coerceIn(180.dp, 440.dp),
        trigger = { anchorMod, openMenu ->
            Row(
                Modifier.fillMaxWidth().height(ControlHeight).then(anchorMod)
                    .interactive(openMenu, MSShape.md, if (invalid) c.dangerTint else if (enabled) c.surface else c.surfaceWindow, enabled = enabled)
                    .border(MSStroke.thin, if (invalid) c.danger else if (enabled) c.lineStrong else c.line, MSShape.md)
                    .padding(horizontal = MSSpace.ml),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Txt(value, MSType.body, if (enabled) c.text else c.textDisabled, Modifier.weight(1f), 1)
                Ic(Lucide.chevronDown, c.textSecondary, size = 14.dp)
            }
        },
    ) { close ->
        options.forEachIndexed { i, o ->
            MSMenuItem(
                o,
                {
                    close()
                    onSelect(i)
                },
                trailing = if (o == value) "✓" else null,
            )
        }
    }
}

/**
 * 창 맨 위에 팝업을 모아 그리는 곳. 화면 안 어디서(목록 칸, 상세 패널, 설정 화면) 연 팝업이든 사이드바까지 창 전체를 덮는다.
 * App이 [LocalModalHost]로 건네고 맨 바깥 칸에서 [ModalLayers]로 그린다. 없으면(시간표 그림 만들기 등) 팝업은 연 자리에 그려진다.
 */
class ModalHost {
    /** 팝업 하나. 연 자리에서 사라지면(잊히면) 목록에서도 빠진다. */
    internal class Layer(private val host: ModalHost) : RememberObserver {
        var content by mutableStateOf<(@Composable () -> Unit)?>(null)
        override fun onRemembered() = Unit
        override fun onForgotten() { host.layers.remove(this) }
        override fun onAbandoned() { host.layers.remove(this) }
    }

    internal val layers = mutableStateListOf<Layer>()
}

val LocalModalHost = staticCompositionLocalOf<ModalHost?> { null }

/** [host]에 모인 팝업을 연 순서대로 그린다. 나중에 연 팝업(버릴지 묻는 창, 오류 창)이 위에 온다. */
@Composable
fun ModalLayers(host: ModalHost) {
    host.layers.forEach { layer -> key(layer) { layer.content?.invoke() } }
}

/** 창 가운데 모달. 바깥(scrim)을 눌러도 닫히지 않고, 닫기 버튼이나 Esc로 닫힌다. 창 전체를 덮도록 [ModalHost]에서 그린다. */
@Composable
fun MSModal(width: Dp, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val host = LocalModalHost.current
    if (host == null) {
        ModalFrame(width, modifier, content)
        return
    }
    // 연 자리의 CompositionLocal(키보드 이동 표시, 날짜 범위 등)을 그대로 가지고 맨 위에서 그린다.
    val locals = currentCompositionLocalContext
    val layer = remember(host) { ModalHost.Layer(host) }
    // 같은 프레임에 그려지도록 그리는 중에 바로 넣는다(ModalLayers는 화면보다 뒤에 그려진다).
    layer.content = { CompositionLocalProvider(locals) { ModalFrame(width, modifier, content) } }
    if (layer !in host.layers) host.layers += layer
}

@Composable
private fun ModalFrame(width: Dp, modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    val c = LocalPalette.current
    BoxWithConstraints(
        // 바깥 누름을 막기만 하는 칸이라 Tab으로 들르지 않는다.
        Modifier.fillMaxSize().background(c.scrim).focusProperties { canFocus = false }
            .clickable(remember { MutableInteractionSource() }, null) {},
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier.width(minOf(width, maxWidth - 48.dp)).heightIn(max = maxHeight - 80.dp)
                .shadow(24.dp, MSShape.xl).background(c.surface, MSShape.xl)
                .border(MSStroke.thin, c.line, MSShape.xl).clip(MSShape.xl),
            content = content,
        )
    }
}

/**
 * 확인·오류 대화상자(cr-dialog).
 * [warning]이면 경고 대화상자(alertdialog)로, 제목 왼쪽에 경고 아이콘을 둔다. 경고 대화상자의 문장은 명사형으로 쓴다.
 * [done]이면 제목 왼쪽에 완료 표시를 둔다.
 * [saving]이면 위쪽 끝에 끝을 알 수 없는 진행 막대를 그린다.
 * [dialogKeys]로 본문과 [footer]의 단추를 키보드로 오간다.
 */
@Composable
fun MSDialog(
    title: String, subtitle: String? = null, width: Dp = 480.dp, warning: Boolean = false, saving: Boolean = false, done: Boolean = false,
    modifier: Modifier = Modifier, footer: @Composable RowScope.() -> Unit,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val c = LocalPalette.current
    val buttons = remember { DialogButtons() }
    val body = content?.let { remember { FocusRequester() } }
    MSModal(width, modifier.dialogKeys(buttons, body)) {
        if (saving) SavingBar()
        Row(Modifier.padding(start = MSSpace.xxxl, end = MSSpace.xxxl, top = MSSpace.xxxl - if (saving) SavingBarHeight else 0.dp, bottom = MSSpace.md), horizontalArrangement = Arrangement.spacedBy(MSSpace.lg)) {
            if (warning) Ic(Lucide.triangleAlert, c.warningStrong, Modifier.padding(top = 5.dp), 18.dp)
            if (done) Box(Modifier.size(32.dp).background(c.accent, MSShape.pill), contentAlignment = Alignment.Center) { Ic(Lucide.check, c.textOnAccent, size = 18.dp) }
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
            ) { CompositionLocalProvider(LocalInputDialog provides buttons, LocalKeyboardNav provides true) { content() } }
        } else Spacer(Modifier.height(MSSpace.md))
        MSDivider()
        Row(
            Modifier.fillMaxWidth().padding(horizontal = MSSpace.xxxl, vertical = MSSpace.xl),
            horizontalArrangement = Arrangement.spacedBy(MSSpace.md, Alignment.End), verticalAlignment = Alignment.CenterVertically,
        ) { ProvideDialogButtons(buttons) { footer() } }
    }
}

private val SavingBarHeight = 4.dp

@Composable
private fun SavingBar() {
    val c = LocalPalette.current
    val at by rememberInfiniteTransition().animateFloat(-0.4f, 1f, infiniteRepeatable(tween(1_400)))
    Box(
        Modifier.fillMaxWidth().height(SavingBarHeight).background(c.surfaceSelectedMuted)
            .drawBehind { drawRect(c.accent, Offset(size.width * at, 0f), Size(size.width * 0.4f, size.height)) },
    )
}

@Composable
fun MSSheet(
    width: Dp, title: String? = null, modifier: Modifier = Modifier,
    headerDividerColor: Color = LocalPalette.current.line,
    header: (@Composable () -> Unit)? = null, footer: (@Composable () -> Unit)? = null,
    body: @Composable ColumnScope.() -> Unit,
) {
    val c = LocalPalette.current
    MSModal(width, modifier) {
        if (header != null) {
            header()
            MSDivider(color = headerDividerColor)
        } else if (title != null) {
            Row(Modifier.fillMaxWidth().padding(horizontal = MSSpace.xxxl, vertical = MSSpace.xl), verticalAlignment = Alignment.CenterVertically) {
                Txt(title, MSType.title2, modifier = Modifier.weight(1f))
                Txt("Esc 닫기", MSType.caption, c.textSecondary)
            }
            MSDivider(color = headerDividerColor)
        }
        body()
        if (footer != null) {
            MSDivider()
            footer()
        }
    }
}

@Composable
fun MSSheetFooter(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = MSSpace.xxxl, vertical = MSSpace.xl),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.md), content = content,
    )
}

@Composable
fun MSConfirmDialog(
    title: String, subtitle: String? = null, confirmLabel: String = "확인", cancelLabel: String = "돌아가기",
    confirmKind: Btn = Btn.Primary, confirmEnabled: Boolean = true, spacerBeforeButtons: Boolean = false,
    width: Dp = 480.dp, warning: Boolean = false, onDismiss: () -> Unit, onConfirm: (() -> Unit)? = null,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) = MSDialog(
    title = title, subtitle = subtitle, width = width, warning = warning,
    footer = {
        if (spacerBeforeButtons) Spacer(Modifier.weight(1f))
        MSButton(cancelLabel, onDismiss)
        if (onConfirm != null) MSButton(confirmLabel, onConfirm, kind = confirmKind, enabled = confirmEnabled)
    },
    content = content,
)

@Composable
fun MSRetryDialog(title: String, error: String, onClose: () -> Unit, onRetry: (() -> Unit)? = null) =
    MSConfirmDialog(title, confirmLabel = "다시 확인", cancelLabel = "닫기", confirmKind = Btn.Secondary, onDismiss = onClose, onConfirm = onRetry) {
        HelpText(error, LocalPalette.current.danger, Lucide.circleAlert)
    }

/**
 * 이 창이나 양식에 입력한 내용이 있는지([dirty])를 앱에 알린다. 닫거나 다른 곳으로 옮길 때 버릴지 묻는 데 쓴다.
 * [form]이면 설정 화면의 양식([AppState.formDirty]), 아니면 열린 창([AppState.sheetDirty])이다. 사라지면 알림을 거둔다.
 */
@Composable
fun ReportUnsaved(appState: com.example.pclectmng.occupy.ui.AppState, dirty: Boolean, form: Boolean = false) {
    SideEffect { if (form) appState.formDirty = dirty else appState.sheetDirty = dirty }
    DisposableEffect(appState, form) { onDispose { if (form) appState.formDirty = false else appState.sheetDirty = false } }
}

@Composable
fun MSToast(text: String, action: String? = null, onAction: () -> Unit = {}) {
    val c = LocalPalette.current
    Row(
        Modifier.heightIn(min = 44.dp).shadow(12.dp, MSShape.xl).background(c.text, MSShape.xl).padding(start = MSSpace.xl, end = MSSpace.xl),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.lg),
    ) {
        Ic(Lucide.check, c.accentOnDark)
        Txt(text, MSType.body.copy(lineHeight = 20.sp), c.surface)
        // 방금 저장한 작업을 되돌리는 단추(어두운 바탕 위의 밝은 글자)
        if (action != null) Box(Modifier.interactive(onAction, MSShape.md).padding(horizontal = MSSpace.md, vertical = MSSpace.xs)) {
            Txt(action, MSType.bodyStrong.copy(lineHeight = 20.sp), c.accentOnDark)
        }
    }
}
