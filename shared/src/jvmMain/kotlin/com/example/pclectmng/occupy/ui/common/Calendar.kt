package com.example.pclectmng.occupy.ui.common

import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.format.*
import kotlinx.datetime.*

/** 열린 파일에 등록된 공휴일(날짜 → 이름). 달력과 시간표 머리글에서 공휴일을 표시할 때 쓴다. */
val LocalHolidays = compositionLocalOf<Map<LocalDate, String>> { emptyMap() }

/** 화면에서 날짜를 옮길 수 있는 범위(선택된 학기). 제한이 없으면 null. 시간표·전체 현황·수업 목록의 날짜 단추와 달력에서 쓴다. */
val LocalDayLimit = compositionLocalOf<ClosedRange<LocalDate>?> { null }

/** 선택된 학기 밖이라 흐리게 표시된 날짜·단추에 마우스를 올렸을 때의 도움말 */
const val OutOfTermTip = "이 학기의 범위를 벗어납니다"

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
 * [canStep]·[canToday]가 false인 칸은 흐리게 표시되고 눌리지 않는다.
 */
@Composable
fun DateNav(
    unit: NavUnit, onStep: (forward: Boolean, big: Boolean) -> Unit, onToday: () -> Unit,
    pickerOpen: Boolean, onPickerOpen: (Boolean) -> Unit,
    canStep: (forward: Boolean, big: Boolean) -> Boolean = { _, _ -> true }, canToday: Boolean = true,
    picker: @Composable () -> Unit,
) {
    val c = LocalPalette.current
    Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.sm), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.height(ControlHeight).clip(MSShape.md).background(c.surface).border(MSStroke.thin, c.lineStrong, MSShape.md)) {
            NavCell(Lucide.chevronsLeft, null, "이전 ${unit.big} (Shift+←)", canStep(false, true)) { onStep(false, true) }
            NavSeparator()
            NavCell(Lucide.chevronLeft, null, "이전 ${unit.small} (←)", canStep(false, false)) { onStep(false, false) }
            NavSeparator()
            NavCell(null, "오늘", "오늘로 (T)", canToday, onToday)
            NavSeparator()
            NavCell(Lucide.chevronRight, null, "다음 ${unit.small} (→)", canStep(true, false)) { onStep(true, false) }
            NavSeparator()
            NavCell(Lucide.chevronsRight, null, "다음 ${unit.big} (Shift+→)", canStep(true, true)) { onStep(true, true) }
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
                Popup(alignment = Alignment.TopStart, offset = IntOffset(0, y), onDismissRequest = { onPickerOpen(false) }, properties = PopupProperties(focusable = true)) { picker() }
            }
        }
    }
}

@Composable
private fun NavCell(icon: ImageVector?, text: String?, tooltip: String, enabled: Boolean, onClick: () -> Unit) {
    val c = LocalPalette.current
    val color = if (enabled) c.text else c.textDisabled
    // 학기 밖으로 넘어가 꺼진 칸은 그 까닭을 알린다.
    WithTooltip(if (enabled) tooltip else OutOfTermTip) {
        Box(
            Modifier.fillMaxHeight().widthIn(min = 30.dp).interactive(onClick, RoundedCornerShape(0.dp), enabled = enabled)
                .padding(horizontal = if (text != null) MSSpace.lg else MSSpace.sm),
            contentAlignment = Alignment.Center,
        ) {
            if (icon != null) Ic(icon, color)
            if (text != null) Txt(text, MSType.tableStrong.copy(lineHeight = 18.sp), color, maxLines = 1)
        }
    }
}

@Composable
private fun NavSeparator() = Box(Modifier.width(1.dp).fillMaxHeight().background(LocalPalette.current.line))

// ---------------------------------------------------------------------------
//  MiniCalendar: 사이드바 아래(칸 22dp)와 달력 버튼 팝업(칸 32dp, 학기 주차 열·안내·단축키)
// ---------------------------------------------------------------------------

val WeekdayLabels = listOf("일", "월", "화", "수", "목", "금", "토")

/** 달력에 그리는 6주(일요일 시작). [first]는 그 달 1일. */
fun gridDays(first: LocalDate, trimTrailingWeeks: Boolean = false): List<List<LocalDate>> {
    val start = first.minus(first.dayOfWeek.isoDayNumber % 7, DateTimeUnit.DAY)
    return (0 until 6)
        .map { w -> (0 until 7).map { start.plus(w * 7 + it, DateTimeUnit.DAY) } }
        .let { weeks -> if (trimTrailingWeeks) weeks.filterIndexed { w, days -> w == 0 || days.first().month == first.month } else weeks }
}

@Composable
fun WeekdayHeader(
    modifier: Modifier = Modifier, style: TextStyle = MSType.caption, sundayDanger: Boolean = false,
    cellModifier: @Composable RowScope.(index: Int) -> Modifier = { Modifier.weight(1f) },
    leading: (@Composable RowScope.() -> Unit)? = null, align: TextAlign = TextAlign.Center,
) {
    val c = LocalPalette.current
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        leading?.invoke(this)
        WeekdayLabels.forEachIndexed { i, w -> Txt(w, style, if (sundayDanger && i == 0) c.danger else c.textSecondary, cellModifier(i), align = align) }
    }
}

@Composable
fun dayTextColor(date: LocalDate, inMonth: Boolean = true, selected: Boolean = false, isHoliday: Boolean = false): Color {
    val c = LocalPalette.current
    return when {
        selected -> c.textOnAccent
        !inMonth -> c.textDisabled
        isHoliday || date.dayOfWeek == DayOfWeek.SUNDAY -> c.danger
        else -> c.text
    }
}

private fun LocalDate.firstOfMonth() = LocalDate(year, month, 1)

/** 2026년 12월 */
fun monthTitle(d: LocalDate) = "${d.year}년 ${d.month.number}월"

/**
 * 사이드바 아래 미니 달력. 날짜를 누르면 [onPick]. 지금 보고 있는 범위([range])는 파란 띠, 오늘은 빨간 동그라미.
 * 보여 주는 달은 [anchor]가 바뀌면 그 달로 돌아가고, ‹ ›로 따로 넘길 수 있다. [limit] 밖의 날짜는 흐리게 표시되고 눌리지 않는다.
 */
@Composable
fun MiniCalendar(
    anchor: LocalDate, range: ClosedRange<LocalDate>?, onPick: (LocalDate) -> Unit,
    modifier: Modifier = Modifier, holidays: Map<LocalDate, String> = LocalHolidays.current,
    limit: ClosedRange<LocalDate>? = null,
) {
    var month by remember(anchor.year, anchor.month) { mutableStateOf(anchor.firstOfMonth()) }
    Column(modifier.fillMaxWidth().padding(start = MSSpace.xs, end = MSSpace.xs, top = MSSpace.md, bottom = MSSpace.xs), verticalArrangement = Arrangement.spacedBy(MSSpace.xxs)) {
        Row(Modifier.fillMaxWidth().height(26.dp).padding(start = MSSpace.xs), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.xxs)) {
            Txt(monthTitle(month), MSType.tableStrong.copy(fontWeight = FontWeight.Bold, lineHeight = 18.sp).tnum(), modifier = Modifier.weight(1f), maxLines = 1)
            SmallIconButton(Lucide.chevronLeft, "이전 달", limit == null || month > limit.start) { month = month.minus(1, DateTimeUnit.MONTH) }
            SmallIconButton(Lucide.chevronRight, "다음 달", limit == null || month.plus(1, DateTimeUnit.MONTH) <= limit.endInclusive) { month = month.plus(1, DateTimeUnit.MONTH) }
        }
        CalendarGrid(month, range, cell = 22.dp, onPick = onPick, holidays = holidays, limit = limit)
    }
}

/**
 * 달력 버튼 팝업. 왼쪽에 학기 주차 열, 아래에 안내와 단축키.
 * [hoverRows]면(주 보기) 마우스를 올린 줄 전체를 회색 띠로 짚어 ‘주 단위로 고른다’는 걸 보여 준다.
 * [limit]이 있으면 그 밖의 날짜와 달로는 갈 수 없다.
 * 키보드: ←→↑↓ 날짜, PgUp/PgDn 달, Home/End 주의 처음·끝, Enter 이동, Esc 닫기.
 * 위에서부터:
 *  1. 머리: 보고 있는 달, ‘오늘’, 이전 달·다음 달
 *  2. 달력([CalendarGrid])
 *  3. 안내([PickerGuide]): 그 달의 공휴일, 날짜를 누르면 어디로 옮기는지, 단축키
 */
@Composable
fun DatePickerPopup(
    anchor: LocalDate, range: ClosedRange<LocalDate>?, semesters: List<SemesterDTO>, unit: NavUnit,
    hoverRows: Boolean, onPick: (LocalDate) -> Unit, onClose: () -> Unit,
    holidays: Map<LocalDate, String> = LocalHolidays.current,
    limit: ClosedRange<LocalDate>? = null,
) {
    val c = LocalPalette.current
    var focus by remember { mutableStateOf(anchor) }
    var month by remember { mutableStateOf(anchor.firstOfMonth()) }
    var keyboard by remember { mutableStateOf(false) }
    fun moveFocus(to: LocalDate) {
        focus = if (limit != null) to.coerceIn(limit) else to
        month = focus.firstOfMonth()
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

    /** 팝업에 포커스가 있을 때의 키. 처리한 키면 true다. */
    fun onKey(e: KeyEvent): Boolean {
        if (e.type != KeyEventType.KeyDown) return false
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
            else -> return false
        }
        return true
    }

    /** 머리: 보고 있는 달, ‘오늘’(오늘을 바로 고른다), 이전 달·다음 달 */
    @Composable
    fun firstRow() {
        Row(Modifier.fillMaxWidth().height(32.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.xs)) {
            Txt(monthTitle(month), MSType.title3.copy(fontWeight = FontWeight.Bold).tnum(), modifier = Modifier.weight(1f).padding(start = MSSpace.xs), maxLines = 1)
            MSButton("오늘", { onPick(today()) }, kind = Btn.Plain, size = BtnSize.Sm, enabled = limit == null || today() in limit)
            SmallIconButton(Lucide.chevronLeft, "이전 달", limit == null || month > limit.start) { month = month.minus(1, DateTimeUnit.MONTH) }
            SmallIconButton(Lucide.chevronRight, "다음 달", limit == null || month.plus(1, DateTimeUnit.MONTH) <= limit.endInclusive) { month = month.plus(1, DateTimeUnit.MONTH) }
        }
    }

    Column(
        Modifier.width(312.dp).shadow(8.dp, MSShape.lg).background(c.surface, MSShape.lg)
            .border(MSStroke.thin, c.line, MSShape.lg).clip(MSShape.lg).focusRequester(requester).focusable()
            .onPreviewKeyEvent(::onKey)
            .padding(start = MSSpace.lg, end = MSSpace.lg, top = MSSpace.lg),
        verticalArrangement = Arrangement.spacedBy(MSSpace.xs),
    ) {
        // 열면 포커스는 지금 보고 있는 날짜에(키보드로 바로 옮길 수 있게)
        LaunchedEffect(Unit) { requester.tryFocus() }
        // 1. 머리
        firstRow()
        // 2. 달력
        CalendarGrid(month, range, cell = 32.dp, onPick = onPick, weekLabels = labels.takeIf { semesters.isNotEmpty() }, hoverRows = hoverRows, focus = focus.takeIf { keyboard }, holidays = holidays, limit = limit)
        // 3. 안내
        val monthHolidays = remember(month, holidays) {
            holidays.entries.filter { it.key.year == month.year && it.key.month == month.month }.sortedBy { it.key }
        }
        PickerGuide(monthHolidays, target, seasonal = labels.any { it.startsWith("계절") })
    }
}

/**
 * 달력 팝업 아래의 안내. 위에 구분선을 긋고, 위에서부터:
 *  1. 그 달의 공휴일([monthHolidays]): 있을 때만
 *  2. 날짜를 누르면 [target] 이동한다는 안내. 계절학기 주차가 보이면([seasonal]) 그 뜻도 붙인다.
 *  3. 단축키
 */
@Composable
private fun PickerGuide(monthHolidays: List<Map.Entry<LocalDate, String>>, target: String, seasonal: Boolean) {
    val c = LocalPalette.current
    Column(
        Modifier.fillMaxWidth().padding(top = MSSpace.xs)
            .drawBehind { drawLine(c.lineSubtle, Offset(-12.dp.toPx(), 0f), Offset(size.width + 12.dp.toPx(), 0f), 1f) }
            .padding(top = MSSpace.md, bottom = MSSpace.ml),
        verticalArrangement = Arrangement.spacedBy(MSSpace.sm),
    ) {
        // 1. 공휴일
        if (monthHolidays.isNotEmpty()) {
            Txt("공휴일 · " + monthHolidays.joinToString(", ") { "${it.key.day}일 ${it.value}" }, MSType.caption.copy(fontWeight = FontWeight.Medium).tnum(), c.danger, maxLines = 2)
        }
        // 2. 누르면 어디로
        Txt("날짜를 누르면 $target 이동합니다." + if (seasonal) " 계절1·계절2는 계절학기 주차입니다." else "", MSType.caption.copy(fontWeight = FontWeight.Normal), c.textSecondary)
        // 3. 단축키
        FlowRow(horizontalArrangement = Arrangement.spacedBy(MSSpace.md), verticalArrangement = Arrangement.spacedBy(MSSpace.xs), itemVerticalAlignment = Alignment.CenterVertically) {
            KeyGroup("날짜", "←", "→")
            KeyGroup("달", "PgUp", "PgDn")
            KeyGroup("이동", "Enter")
            KeyGroup("닫기", "Esc")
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
private fun SmallIconButton(icon: ImageVector, tooltip: String, enabled: Boolean = true, onClick: () -> Unit) {
    WithTooltip(tooltip) {
        Box(Modifier.size(24.dp).interactive(onClick, MSShape.md, enabled = enabled), contentAlignment = Alignment.Center) {
            Ic(icon, if (enabled) LocalPalette.current.text else LocalPalette.current.textDisabled, size = 14.dp)
        }
    }
}

/**
 * 6주 × 7일 격자. [weekLabels]가 있으면 왼쪽에 학기 주차 열(36dp)을 둔다.
 * 날짜 칸에는 일정 점·숫자를 넣지 않는다. 작은 달력은 이동용이다.
 * 위에서부터:
 *  1. 요일 머리(주차 열이 있으면 ‘주차’부터)
 *  2. 주 줄 여섯 개: 주차, 날짜 칸 일곱 개. 날짜 칸은 띠 위에 날짜 숫자 동그라미를 얹는다.
 */
@Composable
private fun CalendarGrid(
    month: LocalDate, range: ClosedRange<LocalDate>?, cell: Dp, onPick: (LocalDate) -> Unit,
    weekLabels: List<String>? = null, hoverRows: Boolean = false, focus: LocalDate? = null,
    holidays: Map<LocalDate, String> = emptyMap(), limit: ClosedRange<LocalDate>? = null,
) {
    val c = LocalPalette.current
    val todayDate = today()
    val big = cell > 24.dp
    // 날짜 숫자 동그라미의 지름
    val dot = if (big) 28.dp else 22.dp
    val dayStyle = MSType.caption.copy(fontSize = if (big) 13.sp else 12.sp, fontWeight = FontWeight.Normal).tnum()

    /**
     * 날짜 숫자 동그라미: 오늘은 빨간 바탕에 굵은 글자, [hoverFill]이면(마우스를 올린 날) 회색 바탕,
     * 키보드로 짚은 날([focus])은 파란 테두리
     */
    @Composable
    fun dayCircle(d: LocalDate, hoverFill: Boolean, isHoliday: Boolean) {
        val isToday = d == todayDate
        val out = d.month != month.month
        Box(
            Modifier.widthIn(min = dot).height(dot).clip(CircleShape)
                .background(
                    when {
                        isToday -> c.gridNow
                        hoverFill -> c.surfaceHover
                        else -> Color.Transparent
                    },
                )
                .thenIf(d == focus) { border(MSStroke.thick, c.accent, CircleShape) },
            contentAlignment = Alignment.Center,
        ) {
            Txt(
                "${d.day}", if (isToday) dayStyle.copy(fontWeight = FontWeight.Bold) else dayStyle,
                dayTextColor(d, inMonth = !out && (limit == null || d in limit), selected = isToday, isHoliday = isHoliday), maxLines = 1,
            )
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(MSSpace.xxs)) {
        // 1. 요일 머리
        WeekdayHeader(
            Modifier.fillMaxWidth().height(18.dp),
            style = MSType.caption.copy(fontSize = 11.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold),
            leading = weekLabels?.let { { Txt("주차", MSType.caption.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold), c.textSecondary, Modifier.width(36.dp).padding(start = MSSpace.xxs)) } },
        )
        // 2. 주 줄
        gridDays(month).forEachIndexed { r, week ->
            val rowSource = remember(month, r) { MutableInteractionSource() }
            val rowHovered by rowSource.collectIsHoveredAsState()
            Row(Modifier.fillMaxWidth().height(cell).hoverable(rowSource), verticalAlignment = Alignment.CenterVertically) {
                if (weekLabels != null) Txt(weekLabels[r], MSType.micro.tnum(), c.textSecondary, Modifier.width(36.dp).padding(start = MSSpace.xxs), maxLines = 1)
                week.forEachIndexed { i, d ->
                    // 띠: 보고 있는 범위([range])는 파란 띠, 주 단위로 고를 때([hoverRows]) 마우스를 올린 줄은 회색 띠.
                    // 띠는 범위의 처음·끝과 줄의 처음·끝에서 둥글게 깎는다.
                    val inRange = range != null && d in range
                    val rowBand = hoverRows && rowHovered && !inRange
                    val radius = dot / 2
                    val startRadius = if ((inRange && (d == range.start || i == 0)) || (rowBand && i == 0)) radius else 0.dp
                    val endRadius = if ((inRange && (d == range.endInclusive || i == 6)) || (rowBand && i == 6)) radius else 0.dp
                    val band = when {
                        inRange -> c.surfaceSelectedMuted
                        rowBand -> c.surfaceHover
                        else -> Color.Transparent
                    }
                    val enabled = limit == null || d in limit
                    val cellSource = remember(d) { MutableInteractionSource() }
                    val cellHovered by cellSource.collectIsHoveredAsState()
                    val holiday = holidays[d]
                    // 회색 띠가 있는 줄에서는 동그라미를 따로 칠하지 않는다.
                    val circle: @Composable () -> Unit = { dayCircle(d, hoverFill = cellHovered && !rowBand && enabled, isHoliday = holiday != null) }
                    Box(
                        Modifier.weight(1f).height(dot).background(band, RoundedCornerShape(startRadius, endRadius, endRadius, startRadius))
                            .hoverable(cellSource).thenIf(enabled) { pointerHoverIcon(PointerIcon.Hand).clickable(cellSource, null) { onPick(d) } },
                        contentAlignment = Alignment.Center,
                    ) {
                        when {
                            !enabled -> WithTooltip(OutOfTermTip) { circle() }
                            holiday != null -> WithTooltip("공휴일 · $holiday") { circle() }
                            else -> circle()
                        }
                    }
                }
            }
        }
    }
}

/**
 * 누르면 달력 팝업이 열리는 단추. 달력에는 주차 열이 없고, 날짜를 고르면 팝업이 닫힌 뒤 [onPick]에 전달된다.
 * [selected]는 파란 띠로 짚는 날, [anchor]는 처음 보여 줄 달의 날이다. 단추 모양은 [button]에서 정하고, 받은 함수로 팝업을 연다.
 * 날짜 입력칸 옆의 달력 단추와 빈 강의실 찾기의 ‘날짜 추가’에서 함께 쓴다.
 */
@Composable
fun CalendarButton(
    selected: LocalDate?, onPick: (LocalDate) -> Unit, anchor: LocalDate = selected ?: today(),
    button: @Composable (open: () -> Unit) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        button { open = true }
        if (open) Popup(onDismissRequest = { open = false }, properties = PopupProperties(focusable = true)) {
            DatePickerPopup(
                anchor,
                selected?.let { it..it },
                emptyList(),
                NavUnit.Day,
                false,
                {
                    open = false
                    onPick(it)
                },
                { open = false },
            )
        }
    }
}

/** 직접 입력과 달력 선택을 함께 제공한다. */
@Composable
fun DateField(
    value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier.width(162.dp),
    placeholder: String = "2026. 3. 2.", invalid: Boolean = parseDate(value) == null, inputModifier: Modifier = Modifier,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.xs)) {
        MSInput(value, onChange, inputModifier.weight(1f), invalid = invalid, placeholder = placeholder)
        CalendarButton(parseDate(value), { onChange(it.input()) }) { open ->
            // 키보드로는 날짜를 바로 적으므로 달력 단추는 Tab으로 들르지 않는다.
            MSButton(null, open, icon = Lucide.calendarDays, kind = Btn.Quiet, size = BtnSize.Sm, tooltip = "날짜 선택", focusable = false)
        }
    }
}
