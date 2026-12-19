package com.example.pclectmng.occupy.ui.common

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.TooltipArea
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.format.parseDate
import com.example.pclectmng.occupy.format.today
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.number
import kotlinx.datetime.plus

/** 열린 파일에 등록된 공휴일(날짜 → 이름). 달력과 시간표 머리글에서 공휴일을 표시할 때 쓴다. */
val LocalHolidays = compositionLocalOf<Map<LocalDate, String>> { emptyMap() }

/** 날짜 이동 단위: ‹ ›는 [small], « »는 [big]만큼 움직인다. 툴팁 글자에도 쓴다. */
enum class NavUnit(val small: String, val big: String) {
    Day("날", "주"),
    Week("주", "달"),
    Month("달", "해"),
}

// ---------------------------------------------------------------------------
//  DateNav: | « | ‹ | 오늘 | › | » | 한 묶음 + 달력 버튼(Ctrl+G)
// ---------------------------------------------------------------------------

/**
 * 시간표 툴바의 날짜 이동 묶음. 다섯 칸은 늘 한 덩어리이고, 달력 버튼은 묶음 오른쪽 6dp에 따로 둔다.
 * 달력 버튼을 누르면 [picker]로 MiniCalendar 팝업이 열린다(버튼 바로 아래 6dp).
 */
@Composable
fun DateNav(
    unit: NavUnit,
    onStep: (forward: Boolean, big: Boolean) -> Unit,
    onToday: () -> Unit,
    pickerOpen: Boolean,
    onPickerOpen: (Boolean) -> Unit,
    picker: @Composable () -> Unit,
) {
    val c = LocalPalette.current
    Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.sm), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.height(ControlHeight).clip(MSShape.md).background(c.surface)
                .border(MSStroke.thin, c.lineStrong, MSShape.md),
        ) {
            NavCell(Lucide.chevronsLeft, null, "이전 ${unit.big} (Shift+←)") { onStep(false, true) }
            NavSeparator()
            NavCell(Lucide.chevronLeft, null, "이전 ${unit.small} (←)") { onStep(false, false) }
            NavSeparator()
            NavCell(null, "오늘", "오늘로 (T)", onToday)
            NavSeparator()
            NavCell(Lucide.chevronRight, null, "다음 ${unit.small} (→)") { onStep(true, false) }
            NavSeparator()
            NavCell(Lucide.chevronsRight, null, "다음 ${unit.big} (Shift+→)") { onStep(true, true) }
        }
        Box {
            WithTooltip("날짜 고르기 (Ctrl+G)") {
                Box(
                    Modifier.size(ControlHeight)
                        .interactive({ onPickerOpen(!pickerOpen) }, MSShape.md, if (pickerOpen) c.surfacePressed else c.surface)
                        .border(MSStroke.thin, c.lineStrong, MSShape.md),
                    contentAlignment = Alignment.Center,
                ) { Ic(Lucide.calendarDays, c.text) }
            }
            if (pickerOpen) {
                val y = with(LocalDensity.current) { (ControlHeight + 6.dp).roundToPx() }
                Popup(
                    alignment = Alignment.TopStart,
                    offset = IntOffset(0, y),
                    onDismissRequest = { onPickerOpen(false) },
                    properties = PopupProperties(focusable = true),
                ) { picker() }
            }
        }
    }
}

@Composable
private fun NavCell(icon: ImageVector?, text: String?, tooltip: String, onClick: () -> Unit) {
    val c = LocalPalette.current
    WithTooltip(tooltip) {
        Box(
            Modifier.fillMaxHeight().widthIn(min = 30.dp).interactive(onClick, RoundedCornerShape(0.dp))
                .padding(horizontal = if (text != null) MSSpace.lg else MSSpace.sm),
            contentAlignment = Alignment.Center,
        ) {
            if (icon != null) Ic(icon, c.text)
            if (text != null) Txt(text, MSType.tableStrong.copy(lineHeight = 18.sp), c.text, maxLines = 1)
        }
    }
}

@Composable
private fun NavSeparator() = Box(Modifier.width(1.dp).fillMaxHeight().background(LocalPalette.current.line))

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WithTooltip(text: String, content: @Composable () -> Unit) {
    TooltipArea(tooltip = { Tooltip(text) }, delayMillis = 500) { content() }
}

// ---------------------------------------------------------------------------
//  MiniCalendar: 사이드바 아래(칸 22dp)와 달력 버튼 팝업(칸 32dp, 학기 주차 열·안내·단축키)
// ---------------------------------------------------------------------------

/** 달력에 그리는 6주(일요일 시작). [first]는 그 달 1일. */
private fun gridDays(first: LocalDate): List<List<LocalDate>> {
    val start = first.minus(first.dayOfWeek.isoDayNumber % 7, DateTimeUnit.DAY)
    return (0 until 6).map { w -> (0 until 7).map { start.plus(w * 7 + it, DateTimeUnit.DAY) } }
}

private fun LocalDate.firstOfMonth() = LocalDate(year, month, 1)

/** 2026년 12월 */
fun monthTitle(d: LocalDate) = "${d.year}년 ${d.month.number}월"

/**
 * 사이드바 아래 미니 달력. 날짜를 누르면 [onPick]. 지금 보고 있는 범위([range])는 파란 띠, 오늘은 빨간 동그라미.
 * 보여 주는 달은 [anchor]가 바뀌면 그 달로 돌아가고, ‹ ›로 따로 넘길 수 있다.
 */
@Composable
fun MiniCalendar(
    anchor: LocalDate,
    range: ClosedRange<LocalDate>?,
    onPick: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    holidays: Map<LocalDate, String> = LocalHolidays.current,
) {
    var month by remember(anchor.year, anchor.month) { mutableStateOf(anchor.firstOfMonth()) }
    Column(modifier.fillMaxWidth().padding(start = MSSpace.xs, end = MSSpace.xs, top = MSSpace.md, bottom = MSSpace.xs), verticalArrangement = Arrangement.spacedBy(MSSpace.xxs)) {
        Row(Modifier.fillMaxWidth().height(26.dp).padding(start = MSSpace.xs), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.xxs)) {
            Txt(monthTitle(month), MSType.tableStrong.copy(fontWeight = FontWeight.Bold, lineHeight = 18.sp).tnum(), modifier = Modifier.weight(1f), maxLines = 1)
            SmallIconButton(Lucide.chevronLeft, "이전 달") { month = month.minus(1, DateTimeUnit.MONTH) }
            SmallIconButton(Lucide.chevronRight, "다음 달") { month = month.plus(1, DateTimeUnit.MONTH) }
        }
        CalendarGrid(month, range, cell = 22.dp, onPick = onPick, holidays = holidays)
    }
}

/**
 * 달력 버튼 팝업. 왼쪽에 학기 주차 열, 아래에 안내와 단축키.
 * [hoverRows]면(주 보기) 마우스를 올린 줄 전체를 회색 띠로 짚어 ‘주 단위로 고른다’는 걸 보여 준다.
 * 키보드: ←→↑↓ 날짜, PgUp/PgDn 달, Home/End 주의 처음·끝, Enter 이동, Esc 닫기.
 */
@Composable
fun DatePickerPopup(
    anchor: LocalDate,
    range: ClosedRange<LocalDate>?,
    semesters: List<SemesterDTO>,
    unit: NavUnit,
    hoverRows: Boolean,
    onPick: (LocalDate) -> Unit,
    onClose: () -> Unit,
    holidays: Map<LocalDate, String> = LocalHolidays.current,
) {
    val c = LocalPalette.current
    var focus by remember { mutableStateOf(anchor) }
    var month by remember { mutableStateOf(anchor.firstOfMonth()) }
    var keyboard by remember { mutableStateOf(false) }
    fun moveFocus(to: LocalDate) {
        focus = to
        month = to.firstOfMonth()
        keyboard = true
    }
    val rows = gridDays(month)
    val labels = rows.map { weekLabel(semesters, it) }
    val target = when {
        unit == NavUnit.Month -> "그 달로"
        hoverRows -> "그 주로"
        else -> "그 날로"
    }
    val requester = remember { FocusRequester() }
    Column(
        Modifier.width(312.dp).shadow(8.dp, MSShape.lg).background(c.surface, MSShape.lg)
            .border(MSStroke.thin, c.line, MSShape.lg).clip(MSShape.lg)
            .focusRequester(requester).focusable()
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (e.key) {
                    Key.DirectionLeft -> moveFocus(focus.minus(1, DateTimeUnit.DAY))
                    Key.DirectionRight -> moveFocus(focus.plus(1, DateTimeUnit.DAY))
                    Key.DirectionUp -> moveFocus(focus.minus(7, DateTimeUnit.DAY))
                    Key.DirectionDown -> moveFocus(focus.plus(7, DateTimeUnit.DAY))
                    Key.PageUp -> moveFocus(focus.minus(1, DateTimeUnit.MONTH))
                    Key.PageDown -> moveFocus(focus.plus(1, DateTimeUnit.MONTH))
                    Key.MoveHome -> moveFocus(focus.minus(focus.dayOfWeek.isoDayNumber % 7, DateTimeUnit.DAY))
                    Key.MoveEnd -> moveFocus(focus.plus(6 - focus.dayOfWeek.isoDayNumber % 7, DateTimeUnit.DAY))
                    Key.Enter, Key.NumPadEnter -> onPick(focus)
                    Key.Escape -> onClose()
                    else -> return@onPreviewKeyEvent false
                }
                true
            }
            .padding(start = MSSpace.lg, end = MSSpace.lg, top = MSSpace.lg),
        verticalArrangement = Arrangement.spacedBy(MSSpace.xs),
    ) {
        // 열면 포커스는 지금 보고 있는 날짜에(키보드로 바로 옮길 수 있게)
        LaunchedEffect(Unit) {
            try {
                requester.requestFocus()
            } catch (_: IllegalStateException) {
                // 아직 화면에 붙지 않았으면 키보드 대신 마우스로 고르면 된다.
            }
        }
        Row(Modifier.fillMaxWidth().height(32.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.xs)) {
            Txt(monthTitle(month), MSType.title3.copy(fontWeight = FontWeight.Bold).tnum(), modifier = Modifier.weight(1f).padding(start = MSSpace.xs), maxLines = 1)
            MSButton("오늘", { onPick(today()) }, kind = Btn.Plain, size = BtnSize.Sm)
            SmallIconButton(Lucide.chevronLeft, "이전 달") { month = month.minus(1, DateTimeUnit.MONTH) }
            SmallIconButton(Lucide.chevronRight, "다음 달") { month = month.plus(1, DateTimeUnit.MONTH) }
        }
        CalendarGrid(month, range, cell = 32.dp, onPick = onPick, weekLabels = labels.takeIf { semesters.isNotEmpty() }, hoverRows = hoverRows, focus = focus.takeIf { keyboard }, holidays = holidays)
        val monthHolidays = remember(month, holidays) {
            holidays.entries.filter { it.key.year == month.year && it.key.month == month.month }.sortedBy { it.key }
        }
        Column(
            Modifier.fillMaxWidth().padding(top = MSSpace.xs)
                .drawBehind { drawLine(c.lineSubtle, Offset(-12.dp.toPx(), 0f), Offset(size.width + 12.dp.toPx(), 0f), 1f) }
                .padding(top = MSSpace.md, bottom = MSSpace.ml),
            verticalArrangement = Arrangement.spacedBy(MSSpace.sm),
        ) {
            if (monthHolidays.isNotEmpty()) {
                Txt(
                    "공휴일 · " + monthHolidays.joinToString(", ") { "${it.key.day}일 ${it.value}" },
                    MSType.caption.copy(fontWeight = FontWeight.Medium).tnum(),
                    c.danger,
                    maxLines = 2,
                )
            }
            val seasonal = labels.any { it.startsWith("계절") }
            Txt(
                "날짜를 누르면 $target 이동해요." + if (seasonal) " 계절1·계절2는 계절학기 주차예요." else "",
                MSType.caption.copy(fontWeight = FontWeight.Normal),
                c.textSecondary,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(MSSpace.md),
                verticalArrangement = Arrangement.spacedBy(MSSpace.xs),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                KeyGroup("날짜", "←", "→")
                KeyGroup("달", "PgUp", "PgDn")
                KeyGroup("이동", "Enter")
                KeyGroup("닫기", "Esc")
            }
        }
    }
}

/** 단축키 묶음: [←][→] 날짜. 줄이 모자라면 묶음째 다음 줄로 */
@Composable
private fun KeyGroup(text: String, vararg keys: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.xs)) {
        keys.forEach { Kbd(it) }
        Txt(text, MSType.caption.copy(fontWeight = FontWeight.Normal), LocalPalette.current.textSecondary, maxLines = 1)
    }
}

/** 24dp 아이콘 버튼(미니 달력 머리의 ‹ ›) */
@Composable
private fun SmallIconButton(icon: ImageVector, tooltip: String, onClick: () -> Unit) {
    val c = LocalPalette.current
    WithTooltip(tooltip) {
        Box(Modifier.size(24.dp).interactive(onClick, MSShape.md), contentAlignment = Alignment.Center) {
            Ic(icon, c.text, size = 14.dp)
        }
    }
}

/**
 * 6주 × 7일 격자. [weekLabels]가 있으면 왼쪽에 학기 주차 열(36dp)을 둔다.
 * 날짜 칸에는 일정 점·숫자를 넣지 않는다. 작은 달력은 이동용이다.
 */
@Composable
private fun CalendarGrid(
    month: LocalDate,
    range: ClosedRange<LocalDate>?,
    cell: Dp,
    onPick: (LocalDate) -> Unit,
    weekLabels: List<String>? = null,
    hoverRows: Boolean = false,
    focus: LocalDate? = null,
    holidays: Map<LocalDate, String> = emptyMap(),
) {
    val c = LocalPalette.current
    val todayDate = today()
    val big = cell > 24.dp
    val dot = if (big) 28.dp else 22.dp
    val dayStyle = MSType.caption.copy(fontSize = if (big) 13.sp else 12.sp, fontWeight = FontWeight.Normal).tnum()
    Column(verticalArrangement = Arrangement.spacedBy(MSSpace.xxs)) {
        Row(Modifier.fillMaxWidth().height(18.dp), verticalAlignment = Alignment.CenterVertically) {
            if (weekLabels != null) Txt("주차", MSType.caption.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold), c.textSecondary, Modifier.width(36.dp).padding(start = MSSpace.xxs))
            listOf("일", "월", "화", "수", "목", "금", "토").forEach {
                Txt(it, MSType.caption.copy(fontSize = 11.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold), c.textSecondary, Modifier.weight(1f), align = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
        gridDays(month).forEachIndexed { r, week ->
            val rowSource = remember(month, r) { MutableInteractionSource() }
            val rowHovered by rowSource.collectIsHoveredAsState()
            Row(Modifier.fillMaxWidth().height(cell).hoverable(rowSource), verticalAlignment = Alignment.CenterVertically) {
                if (weekLabels != null) {
                    Txt(weekLabels[r], MSType.micro.tnum(), c.textSecondary, Modifier.width(36.dp).padding(start = MSSpace.xxs), maxLines = 1)
                }
                week.forEachIndexed { i, d ->
                    val inRange = range != null && d in range
                    val rowBand = hoverRows && rowHovered && !inRange
                    val round = dot / 2
                    val bandShape = when {
                        inRange -> RoundedCornerShape(
                            topStart = if (d == range.start || i == 0) round else 0.dp,
                            bottomStart = if (d == range.start || i == 0) round else 0.dp,
                            topEnd = if (d == range.endInclusive || i == 6) round else 0.dp,
                            bottomEnd = if (d == range.endInclusive || i == 6) round else 0.dp,
                        )
                        rowBand -> RoundedCornerShape(
                            topStart = if (i == 0) round else 0.dp, bottomStart = if (i == 0) round else 0.dp,
                            topEnd = if (i == 6) round else 0.dp, bottomEnd = if (i == 6) round else 0.dp,
                        )
                        else -> RoundedCornerShape(0.dp)
                    }
                    val band = when {
                        inRange -> c.surfaceSelectedMuted
                        rowBand -> c.surfaceHover
                        else -> Color.Transparent
                    }
                    val source = remember(d) { MutableInteractionSource() }
                    val hovered by source.collectIsHoveredAsState()
                    val isToday = d == todayDate
                    val out = d.month != month.month
                    val holiday = holidays[d]
                    val dayBox: @Composable () -> Unit = {
                        Box(
                            Modifier.widthIn(min = dot).height(dot).clip(CircleShape)
                                .background(
                                    when {
                                        isToday -> c.gridNow
                                        hovered && !rowBand -> c.surfaceHover
                                        else -> Color.Transparent
                                    },
                                )
                                .then(if (d == focus) Modifier.border(MSStroke.thick, c.accent, CircleShape) else Modifier),
                            contentAlignment = Alignment.Center,
                        ) {
                            Txt(
                                "${d.day}",
                                if (isToday) dayStyle.copy(fontWeight = FontWeight.Bold) else dayStyle,
                                when {
                                    isToday -> c.textOnAccent
                                    out -> c.textDisabled
                                    holiday != null || d.dayOfWeek == DayOfWeek.SUNDAY -> c.danger
                                    else -> c.text
                                },
                                maxLines = 1,
                            )
                        }
                    }
                    Box(
                        Modifier.weight(1f).height(dot).background(band, bandShape)
                            .hoverable(source).pointerHoverIcon(PointerIcon.Hand)
                            .clickable(source, indication = null) { onPick(d) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (holiday != null) WithTooltip("공휴일 · $holiday") { dayBox() } else dayBox()
                    }
                }
            }
        }
    }
}

/** 직접 입력과 달력 선택을 함께 제공한다. */
@Composable
fun DateField(
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier.width(162.dp),
    placeholder: String = "2026. 3. 2.",
    invalid: Boolean = parseDate(value) == null,
    inputModifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    val date = parseDate(value)
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.xs)) {
        MSInput(value, onChange, inputModifier.weight(1f), invalid = invalid, placeholder = placeholder)
        Box {
            // 키보드로는 날짜를 바로 적으므로 달력 단추는 Tab으로 들르지 않는다.
            MSButton(null, { open = true }, icon = Lucide.calendarDays, kind = Btn.Quiet, size = BtnSize.Sm, tooltip = "날짜 선택", focusable = false)
            if (open) Popup(onDismissRequest = { open = false }, properties = PopupProperties(focusable = true)) {
                DatePickerPopup(date ?: today(), date?.let { it..it }, emptyList(), NavUnit.Day, false,
                    { open = false; onChange(it.input()) }, { open = false })
            }
        }
    }
}
