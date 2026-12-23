package com.example.pclectmng.occupy.ui.find

import com.example.pclectmng.occupy.ui.tour.tourTarget
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.pclectmng.occupy.DTO.*
import com.example.pclectmng.occupy.api.*
import com.example.pclectmng.occupy.format.*
import com.example.pclectmng.occupy.model.*
import com.example.pclectmng.occupy.ui.*
import com.example.pclectmng.occupy.ui.common.*
import com.example.pclectmng.occupy.ui.week.*
import kotlinx.datetime.*

/** 강의실 이름 열의 너비 */
private val RoomColumn = 232.dp

/** 날짜·요일 열의 너비 */
private val LabelColumn = 64.dp

/** 오른쪽 사용 시간·겹치는 날 열의 너비 */
private val SumColumn = 96.dp

/** 블록 한 단의 높이와, 단 사이를 포함한 한 단의 간격 */
private val TileHeight = 18.dp
private val LevelStep = 20.dp

/** 사용이 하나도 없어 한 줄로 접은 강의실의 줄 높이 */
private val CollapsedLane = 42.dp

/** 강의실 이름 열에 판정 글자가 한 줄로 들어가는 대략의 글자 수 */
private const val StatusOneLine = 18

/** 표 머리에서 찾는 시간을 적는 알약의 가장 작은 너비 */
private val PillMin = 88.dp

/** 찾는 조건 칩에서 펼치는 칸 */
private enum class Condition { Dates, Time, People, Program }

/** 찾은 강의실의 묶음: 비어 있음, 일부 날만 겹침, 사용 중, 조건 안 맞음(정원·프로그램) */
private enum class FitGroup { Free, Partly, Busy, Unfit }

/**
 * 빈 강의실 찾기([View.FindVacant]). 화면은 하나이고 `날짜로 | 요일로`([FindState.byWeekday])로 내용만 바뀐다.
 * 강의실마다 고른 날짜(날짜로)나 기간 안의 고른 요일(요일로)을 한 줄씩 나눠 그 날의 사용을 모두 그린다.
 * 위에서부터 머리 줄, 찾는 조건 칩 한 줄([FindBar]), 표 머리, 강의실들이다.
 * 시간을 적으면 그 시간에 모든 날이 비어 있고 정원·프로그램 조건을 채우는 곳을 찾아, 강의실을 판정에 따라 묶는다
 * (비어 있음 → 일부 날만 겹침 → 사용 중 → 조건 안 맞음. 조건 안 맞음은 접어 둔다).
 */
@Composable
fun FindScreen(appState: AppState, rooms: List<ClassroomDTO>) {
    val c = LocalPalette.current
    val find = appState.find
    val byWeekday = find.byWeekday
    val (programs, semesters) = appState.screenData { programs() to semesters() } ?: return
    val semester = semesters.firstOrNull { it.id == appState.semesterId }
    val range = if (byWeekday) find.periodOf(semester) else null
    val dates = if (byWeekday) range?.let { weekdayDates(it, find.weekdays) }.orEmpty() else find.dates
    val f = parseTime(find.from)
    val t = parseTime(find.to)
    val searching = f != null && t != null && f < t && dates.isNotEmpty()
    val minPeople = find.people.toIntOrNull() ?: 0
    val program = programs.firstOrNull { it.id == find.programId }
    val campus = Campus.entries.getOrNull(find.campus - 1)
    val shown = rooms.filter { campus == null || it.campus == campus }

    // 조건에 맞는지는 받는 쪽에서 강의실마다 판단하고, 어떤 까닭을 보여 줄지만 화면에서 고른다.
    val (occurrences, fits) = appState.screenData(dates, campus, f, t, minPeople, program?.id) {
        val found = if (f == null || t == null || !searching) emptyList()
        else findRooms(RoomSearchQuery(dates, f, t, minPeople, listOfNotNull(program?.id), campus))
        occurrencesOn(dates) to found
    } ?: return
    val findings = fits.map(::judge).associateBy { it.room.id }
    val byRoom = occurrences.groupBy { it.classroomId }
    val hours = hourRange(occurrences).let { minOf(it.first, 8, f?.hour ?: 8)..maxOf(it.last, 22, (t?.hour ?: 21) + 1) }
    // 조건 안 맞음 묶음을 펼쳤는지
    var unfitOpen by remember { mutableStateOf(false) }

    /** 강의실의 묶음. 정원·프로그램이 맞지 않으면 쓰이고 있어도 조건 안 맞음이다. */
    fun groupOf(finding: RoomFinding?): FitGroup = when {
        finding == null || !finding.suitable -> FitGroup.Unfit
        finding.state == FitState.Fits -> FitGroup.Free
        finding.busyEveryDay(dates.size) -> FitGroup.Busy
        else -> FitGroup.Partly
    }

    /** 조건 안 맞음 묶음에 적는 까닭: 정원이 모자라면 정원, 아니면 없는 프로그램 */
    fun unfitReason(room: ClassroomDTO): String = if (minPeople > room.usableSeats) "정원 ${room.seatsLabel}" else "${program?.name ?: "필요한 프로그램"} 없음"

    fun slot(roomId: ClassroomId?): Sheet.NewBookingAt? {
        if (f == null || t == null || !searching) return null
        val headcount = minPeople.takeIf { it > 0 }
        val needed = setOfNotNull(program?.id)
        return if (byWeekday && range != null) {
            Sheet.NewBookingAt(range.start, f, t, roomId, headcount = headcount, programs = needed, weekdays = find.weekdays, until = range.endInclusive)
        } else {
            Sheet.NewBookingAt(dates.first(), f, t, roomId, extraDates = dates.drop(1).toSet(), headcount = headcount, programs = needed)
        }
    }

    /** 머리: 제목, 캠퍼스, 오른쪽에 범례와 사용 등록 */
    @Composable
    fun firstRow() {
        ScreenHeader(
            "빈 강의실 찾기",
            controls = { MSSegmented(listOf("전체", "1캠퍼스", "2캠퍼스"), find.campus, { find.campus = it }) },
            trailing = {
                Legend()
                ScreenActions(appState)
            },
        )
    }

    /** 강의실 한 곳. [sub]는 이름 아래의 한 줄(캠퍼스·판정)이고, [free]면 그 강의실로 바로 등록하는 버튼이 붙는다. */
    @Composable
    fun roomRow(room: ClassroomDTO, sub: String?, free: Boolean) {
        val finding = findings[room.id].takeIf { searching }
        RoomRow(
            appState, room, finding, dates, byWeekday, range, byRoom[room.id].orEmpty(), hours, f.takeIf { searching }, t.takeIf { searching },
            status = sub, free = free, onBook = { slot(room.id)?.let { appState.sheet = it } },
        )
    }

    /** 찾는 중: 판정마다 묶은 강의실. 비어 있는 곳이 없어도 그 묶음 머리는 보인다. */
    @Composable
    fun groupedRows() {
        val groups = shown.groupBy { groupOf(findings[it.id]) }
        val n = dates.size
        val free = groups[FitGroup.Free].orEmpty()
        val label = when {
            byWeekday -> "${weekly(find.weekdays)} ${n}회 등록"
            n > 1 -> "${n}일 모두 이 시간으로 등록"
            else -> "이 시간으로 등록"
        }
        ResultGroup(
            if (free.isEmpty()) "비어 있는 곳 없음" else if (n > 1) "${n}일 모두 비어 있음" else "비어 있음",
            free.size.takeIf { free.isNotEmpty() }, Lucide.circleCheck, c.textLink,
        ) { if (free.isNotEmpty()) MSButton(label, { slot(null)?.let { appState.sheet = it } }, kind = Btn.Primary, size = BtnSize.Sm, icon = Lucide.plus) }
        free.forEach { roomRow(it, it.campus.label, free = true) }
        groups[FitGroup.Partly]?.let { list ->
            ResultGroup("일부 날만 겹침", list.size, Lucide.triangleAlert, c.warningStrong)
            list.forEach { room -> roomRow(room, listOfNotNull(room.campus.label, findings[room.id]?.let { statusText(it, dates, byWeekday, program?.name) }).joinToString(" · "), free = false) }
        }
        groups[FitGroup.Busy]?.let { list ->
            ResultGroup(if (n == 1) "사용 중" else if (byWeekday) "고른 요일 모두 사용 중" else "${n}일 모두 사용 중", list.size, Lucide.calendarX, c.textSecondary)
            list.forEach { room -> roomRow(room, listOfNotNull(room.campus.label, findings[room.id]?.let { statusText(it, dates, byWeekday, program?.name) }).joinToString(" · "), free = false) }
        }
        groups[FitGroup.Unfit]?.let { list ->
            // 접혀 있으면 강의실마다의 까닭을 한 줄로 늘어놓는다. 누르면 펼쳐진다.
            ResultGroup(
                "조건 안 맞음", list.size, if (unfitOpen) Lucide.chevronDown else Lucide.chevronRight, c.textSecondary,
                detail = if (unfitOpen) null else list.joinToString(" · ") { "${it.name} ${unfitReason(it)}" },
                onClick = { unfitOpen = !unfitOpen },
            )
            if (unfitOpen) list.forEach { room -> roomRow(room, "${room.campus.label} · ${unfitReason(room)}", free = false) }
        }
    }

    Column(Modifier.fillMaxSize().background(c.surface)) {
        firstRow()
        Box(Modifier.tourTarget(appState, "find-bar")) { FindBar(appState, find, programs, semester, range, dates, f, t) }
        TableHead(hours, f.takeIf { searching }, t.takeIf { searching }, byWeekday, searching)
        MSDivider(color = c.line)
        val empty = emptyMessage(byWeekday, find, semester, range, dates)
        if (empty != null) {
            MSEmpty(empty.first, empty.second, Modifier.fillMaxWidth(), icon = Lucide.search)
            return@Column
        }
        Column(Modifier.weight(1f).fadingVerticalScroll()) {
            if (shown.isEmpty()) Txt("이 캠퍼스에 강의실이 없습니다.", MSType.table, c.textSecondary, Modifier.padding(horizontal = MSSpace.xxxl, vertical = MSSpace.lg))
            if (searching) groupedRows()
            else Campus.entries.forEach { cp ->
                val inCampus = shown.filter { it.campus == cp }
                if (inCampus.isEmpty()) return@forEach
                GroupBand("${cp.label} · ${inCampus.size}", horizontalPadding = MSSpace.xxxl, style = MSType.caption)
                inCampus.forEach { room -> roomRow(room, null, free = false) }
            }
            Txt(
                if (byWeekday) {
                    "날짜가 없는 블록은 기간 내내 매주 있는 일정이고, 날짜가 붙은 블록은 그날만 있는 일정입니다. " +
                        "‘${if (searching) "겹치는 날" else "사용한 날"}’은 ${if (f != null && t != null && searching) "찾는 시간(${timeRange(f, t)})과 겹치는" else "사용이 있는"} 날짜 수입니다. 공휴일도 날짜에 들어갑니다."
                } else {
                    "같은 날 시간이 겹치는 블록은 그 날짜 줄 안에서 한 단 아래에 그립니다. 고른 날짜에 사용이 하나도 없는 강의실은 한 줄로 접힙니다."
                } + " 블록을 누르면 상세가, 강의실 이름을 누르면 그 강의실의 주간 시간표가 열립니다.",
                MSType.caption, c.textSecondary, Modifier.padding(horizontal = MSSpace.xxxl, vertical = MSSpace.lg),
            )
        }
    }
}

/**
 * 찾은 강의실 묶음의 머리(cr-rgroup): 아이콘, [title], 곳 수([count]), 접힌 묶음이면 까닭 한 줄([detail]), 오른쪽 끝에 [action].
 * [onClick]이 있으면 눌러서 펼치고 접는다.
 */
@Composable
private fun ResultGroup(
    title: String, count: Int?, icon: ImageVector, tint: Color, detail: String? = null, onClick: (() -> Unit)? = null,
    action: @Composable RowScope.() -> Unit = {},
) {
    val c = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 40.dp).background(c.surfaceWindow)
            .then(if (onClick != null) Modifier.interactive(onClick, RectangleShape, c.surfaceWindow) else Modifier)
            .drawBehind { drawLine(c.line, Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1f) }
            .padding(horizontal = MSSpace.xxxl, vertical = MSSpace.xs),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.md),
    ) {
        Ic(icon, tint)
        Txt(title, MSType.tableStrong, if (detail != null) c.textSecondary else c.text, maxLines = 1)
        if (count != null) Txt("${count}곳", MSType.table.tnum(), c.textSecondary, maxLines = 1)
        if (detail != null) Txt("· $detail", MSType.table, c.textSecondary, Modifier.weight(1f), 1)
        else Spacer(Modifier.weight(1f))
        action()
    }
}

/**
 * 찾는 조건 한 줄(cr-findbar). 왼쪽부터 날짜·시간 칩, 적은 인원·프로그램 칩, ‘조건’ 칩(인원·프로그램 더하기), 오른쪽 끝에 지우기.
 * 칩을 누르면 그 아래에 고치는 칸이 펼쳐진다. ×로 그 조건을 뺀다(날짜는 뺄 수 없다).
 */
@Composable
private fun FindBar(
    appState: AppState, find: FindState, programs: List<ProgramDTO>, semester: SemesterDTO?, range: ClosedRange<LocalDate>?, dates: List<LocalDate>,
    f: LocalTime?, t: LocalTime?,
) {
    val c = LocalPalette.current
    var open by remember { mutableStateOf<Condition?>(null) }
    fun toggle(which: Condition) = { on: Boolean -> open = if (on) which else null }
    val program = programs.firstOrNull { it.id == find.programId }
    val timeSet = find.from.isNotBlank() || find.to.isNotBlank()
    FlowRow(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .drawBehind { drawLine(c.line, Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1f) }
            .padding(horizontal = MSSpace.xxxl, vertical = MSSpace.md),
        horizontalArrangement = Arrangement.spacedBy(MSSpace.md), verticalArrangement = Arrangement.spacedBy(MSSpace.sm), itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.sm), verticalAlignment = Alignment.CenterVertically) {
            Ic(Lucide.search, c.text)
            Txt("찾는 조건", MSType.bodyStrong, maxLines = 1)
        }
        // 날짜: 날짜로(고른 날짜) 또는 요일로(요일과 기간)
        ConditionChip(
            "날짜",
            if (find.byWeekday) listOf(if (find.weekdays.isEmpty()) "요일 없음" else weekly(find.weekdays), range?.let { period(it.start, it.endInclusive) } ?: "기간 확인 필요").joinToString(" · ")
            else if (dates.isEmpty()) "날짜 없음" else datesTitle(dates),
            open == Condition.Dates, toggle(Condition.Dates), onClear = null, width = 400.dp,
        ) {
            // 같은 화면에서 내용만 바꾼다. 시간·인원·프로그램·캠퍼스 조건은 그대로 남는다.
            MSSegmented(listOf("날짜로", "요일로"), if (find.byWeekday) 1 else 0, { find.byWeekday = it == 1 })
            if (find.byWeekday) {
                MSWeekdays(find.weekdays, onToggle = find::toggleWeekday)
                Txt("기간", MSType.tableStrong)
                PeriodSelect(find, semester)
                if (find.part == null) DateRangeInputs(find.customFrom, { find.customFrom = it }, find.customTo, { find.customTo = it }, spacing = MSSpace.sm)
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(MSSpace.sm), verticalArrangement = Arrangement.spacedBy(MSSpace.sm), itemVerticalAlignment = Alignment.CenterVertically) {
                    find.dates.forEach { date -> MSChip(date.label(), true, {}, onRemove = { find.removeDate(date) }) }
                    AddDateButton(appState, find)
                }
                Txt("날짜마다 한 줄씩 나뉘어 표시됩니다. 날짜는 ${MaxFindDates}개까지 고를 수 있습니다.", MSType.caption, c.textSecondary)
            }
        }
        // 시간: 찾는 조건의 중심이라 늘 보인다.
        ConditionChip(
            "시간", if (f != null && t != null) timeRange(f, t) else if (timeSet) "${find.from}–${find.to}" else "없음",
            open == Condition.Time, toggle(Condition.Time),
            onClear = if (timeSet) ({
                find.from = ""
                find.to = ""
            }) else null,
        ) { TimeRangeInputs(find.from, { find.from = it }, find.to, { find.to = it }, allowBlank = true, markUnparseable = false, spacing = MSSpace.md) }
        if (find.people.isNotBlank() || open == Condition.People) ConditionChip(
            "인원", if (find.people.isBlank()) "없음" else "${find.people}명 이상", open == Condition.People, toggle(Condition.People),
            onClear = { find.people = "" }, width = 200.dp,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.sm), verticalAlignment = Alignment.CenterVertically) {
                MSInput(find.people, { find.people = it.filter(Char::isDigit) }, Modifier.width(72.dp), placeholder = "0", center = true)
                Txt("명 이상", MSType.table, c.textSecondary)
            }
        }
        if (program != null || open == Condition.Program) ConditionChip(
            "프로그램", program?.name ?: "없음", open == Condition.Program, toggle(Condition.Program),
            onClear = { find.programId = null },
        ) {
            programs.forEach { p ->
                MSMenuItem(p.name, {
                    find.programId = p.id
                    open = null
                }, leading = { hovered -> Box(Modifier.width(16.dp)) { if (p.id == find.programId) Ic(Lucide.check, if (hovered) c.textOnAccent else c.accent) } })
            }
        }
        // 조건 더하기: 아직 칩이 없는 인원·프로그램
        val more = listOfNotNull(Condition.People.takeIf { find.people.isBlank() && open != it }, Condition.Program.takeIf { program == null && open != it })
        if (more.isNotEmpty()) MenuTrigger(
            trigger = { anchor, openMenu ->
                Row(
                    anchor.height(30.dp).interactive(openMenu, MSShape.pill).dashedBorder(c.lineStrong).padding(horizontal = MSSpace.lg),
                    horizontalArrangement = Arrangement.spacedBy(MSSpace.xs), verticalAlignment = Alignment.CenterVertically,
                ) {
                    Ic(Lucide.plus, c.textSecondary, size = 12.dp)
                    Txt("조건", MSType.table, c.textSecondary)
                }
            },
            menuWidth = 180.dp,
        ) { close ->
            more.forEach { which ->
                MSMenuItem(if (which == Condition.People) "인원" else "프로그램", {
                    close()
                    open = which
                })
            }
        }
        // 비어 있어 찾을 수 없는 조건: 시간대와 요일(날짜로 찾을 때는 날짜)을 빨간 글자로 알린다.
        val missing = listOfNotNull(
            "시간대".takeIf { f == null || t == null },
            (if (find.byWeekday) "요일" else "날짜").takeIf { if (find.byWeekday) find.weekdays.isEmpty() else dates.isEmpty() },
        )
        when {
            missing.isNotEmpty() -> HelpText("${missing.dropLast(1).joinToString("") { "$it·" }}${withJosa(missing.last(), "을", "를")} 입력하세요", c.danger, Lucide.circleAlert)
            f != null && t != null && f >= t -> HelpText("시간대의 끝은 시작보다 늦어야 합니다", c.danger, Lucide.circleAlert)
        }
        Spacer(Modifier.weight(1f))
        MSButton("지우기", find::clearConditions, kind = Btn.Plain, size = BtnSize.Sm, enabled = timeSet || find.people.isNotBlank() || program != null, tooltip = "시간·인원·프로그램 조건 지우기")
    }
}

/** 알약 모양의 점선 테두리(‘조건’ 칩) */
private fun Modifier.dashedBorder(color: Color): Modifier = drawBehind {
    val w = 1.dp.toPx()
    drawRoundRect(
        color, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), CornerRadius(size.height / 2),
        style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
    )
}

/**
 * 찾는 조건 하나의 칩(cr-fchip): 이름([key])과 값([value]). 누르면 그 아래에 [editor]가 펼쳐진다([open]).
 * [onClear]가 있으면 오른쪽 끝의 ×로 그 조건을 빼고, 없으면 펼침 표시(⌄)가 붙는다.
 */
@Composable
private fun ConditionChip(
    key: String, value: String, open: Boolean, onOpen: (Boolean) -> Unit, onClear: (() -> Unit)?, width: Dp = 320.dp,
    editor: @Composable ColumnScope.() -> Unit,
) {
    val c = LocalPalette.current
    val shape = MSShape.pill
    Box {
        Row(
            Modifier.height(30.dp).interactive({ onOpen(!open) }, shape, if (open) c.surfaceHover else c.surface)
                .border(MSStroke.thin, if (open) c.accent else c.lineStrong, shape).padding(start = MSSpace.lg, end = MSSpace.xs),
            horizontalArrangement = Arrangement.spacedBy(MSSpace.sm), verticalAlignment = Alignment.CenterVertically,
        ) {
            Txt(key, MSType.table, c.textSecondary, maxLines = 1)
            Txt(value, MSType.tableStrong.tnum(), if (value == "없음") c.textSecondary else c.text, maxLines = 1)
            // 빼기 버튼은 마우스로만 누른다. Tab으로 칩마다 한 번 더 들르지 않게 한다.
            Box(Modifier.size(22.dp).then(if (onClear != null) Modifier.interactive(onClear, CircleShape, focusable = false) else Modifier), contentAlignment = Alignment.Center) {
                Ic(if (onClear != null) Lucide.x else Lucide.chevronDown, c.textSecondary, size = 12.dp)
            }
        }
        MSMenu(open, { onOpen(false) }, Alignment.TopStart, offsetY = 36.dp, width = width) {
            Column(Modifier.padding(MSSpace.md), verticalArrangement = Arrangement.spacedBy(MSSpace.md), content = editor)
        }
    }
}

/** 고를 것이 남아 표를 그릴 수 없을 때의 (제목, 설명). 그릴 수 있으면 null */
private fun emptyMessage(byWeekday: Boolean, find: FindState, semester: SemesterDTO?, range: ClosedRange<LocalDate>?, dates: List<LocalDate>): Pair<String, String>? = when {
    !byWeekday && dates.isEmpty() -> "찾을 날짜를 고르세요" to "‘날짜 추가’로 날짜를 더할 수 있습니다. 날짜마다 한 줄씩 나뉘어 표시됩니다."
    !byWeekday -> null
    find.weekdays.isEmpty() -> "찾을 요일을 고르세요" to "여러 요일을 고르면 요일마다 한 줄씩 나뉘어 표시됩니다."
    range == null && find.part != null && semester == null -> "학기 없음" to "기간에서 ‘직접 입력’을 골라 시작일과 종료일을 적으세요."
    range == null -> "기간을 확인하세요" to "시작일과 종료일을 2026. 12. 22.처럼 적으세요. 종료일은 시작일과 같거나 뒤여야 합니다."
    dates.isEmpty() -> "고른 기간에 그 요일 없음" to "기간이나 요일을 바꾸세요."
    else -> null
}

/** 요일로 찾기의 기간 선택: 지금 학기의 정규학기·계절학기·방학·방학+계절학기, 또는 직접 입력 */
@Composable
private fun PeriodSelect(find: FindState, semester: SemesterDTO?) {
    val c = LocalPalette.current
    val parts = if (semester == null) emptyList() else TermPart.entries
    val labels = parts.map { p -> p.of(semester!!).let { "${partLabel(semester, p)} · ${period(it.start, it.endInclusive)}" } } + "직접 입력"
    val chosen = find.part?.let { parts.indexOf(it) }?.takeIf { it >= 0 } ?: parts.size
    MSSelect(labels[chosen], labels, { find.choosePart(parts.getOrNull(it), semester) }, Modifier.width(260.dp))
    if (semester == null && find.part != null) Txt("학기 없음", MSType.caption, c.warningText)
}

/** 날짜로 찾기의 ‘날짜 추가’: 공통 달력(주차 없음)에서 고른 날을 더한다. 달력은 마지막으로 고른 날의 달로 열린다. */
@Composable
private fun AddDateButton(appState: AppState, find: FindState) {
    CalendarButton(null, find::addDate, anchor = find.dates.lastOrNull() ?: appState.day) { open ->
        MSButton(
            "날짜 추가", open, kind = Btn.Secondary, size = BtnSize.Sm, icon = Lucide.calendarDays,
            enabled = find.dates.size < MaxFindDates, tooltip = "달력에서 날짜 고르기",
        )
    }
}

/** 표 머리: 강의실 | 날짜·요일 | 시간 축(찾는 시간은 파란 알약) | 사용 시간·겹치는 날 */
@Composable
private fun TableHead(hours: IntRange, f: LocalTime?, t: LocalTime?, byWeekday: Boolean, searching: Boolean) {
    val c = LocalPalette.current
    Row(Modifier.fillMaxWidth().height(TableHeadHeight).padding(horizontal = MSSpace.xxxl), verticalAlignment = Alignment.CenterVertically) {
        Txt("강의실", MSType.caption, c.textSecondary, Modifier.width(RoomColumn))
        Txt(if (byWeekday) "요일" else "날짜", MSType.caption, c.textSecondary, Modifier.width(LabelColumn).padding(start = MSSpace.sm))
        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
            val axis = HorizontalAxis(hours.first.toFloat(), hours.last.toFloat(), maxWidth)
            // 찾는 시간이 짧아 띠가 좁아도 시간 글자는 다 보이게, 알약은 띠 가운데에 두고 너비를 [PillMin] 이상으로 한다.
            val band = if (f != null && t != null) axis.x(f) to axis.widthOf(f, t) else null
            val pillWidth = band?.let { maxOf(it.second, PillMin) }
            val pillStart = band?.let { (x, w) -> x - (pillWidth!! - w) / 2 }
            val pillEnd = pillStart?.let { it + pillWidth!! }
            for (h in hours.first until hours.last) {
                val x = axis.x(h.toFloat())
                if (pillStart != null && pillEnd != null && x + 18.dp > pillStart && x < pillEnd + 2.dp) continue
                Txt("%02d".format(h), MSType.caption.tnum(), c.textSecondary, Modifier.offset(x = x + 2.dp, y = 8.dp))
            }
            if (f != null && t != null && pillStart != null && pillWidth != null) {
                Box(
                    Modifier.offset(x = pillStart, y = 4.dp).width(pillWidth).height(TableHeadHeight - 8.dp).background(c.accent, MSShape.sm),
                    contentAlignment = Alignment.Center,
                ) { Txt(timeRange(f, t), MSType.caption.tnum(), c.textOnAccent, maxLines = 1) }
            }
        }
        Txt(
            when {
                !byWeekday -> "사용 시간"
                searching -> "겹치는 날"
                else -> "사용한 날"
            },
            MSType.caption, c.textSecondary, Modifier.width(SumColumn), align = TextAlign.End,
        )
    }
}

/** 날짜·요일 한 줄에 그릴 블록. [tag]는 요일로 찾기에서 기간 내내 매주 있지 않은 블록 앞에 붙이는 날짜다. */
private class LaneItem(val o: EffectiveOccupancyDTO, val dates: List<LocalDate>, val tag: String?)

/** 강의실 안의 한 줄. [day]는 날짜로 찾기의 날짜(빨간 날 표시에 쓴다). [hit]이면 오른쪽 수를 강조한다. */
private class Lane(val label: String, val day: LocalDate?, val items: List<LaneItem>, val sum: String, val hit: Boolean, val emptyText: String? = null) {
    /** 시간이 겹치는 블록은 한 단 아래로: (블록, 단) */
    val placed: List<Pair<LaneItem, Int>> = packLanes(
        items.sortedWith(compareBy({ it.o.startTime }, { it.o.endTime })),
        startOf = { it.o.startTime.toSecondOfDay() },
        endOf = { it.o.endTime.toSecondOfDay() },
    ).flatten()
    val height: Dp get() = if (emptyText != null) CollapsedLane else 2.dp + LevelStep * ((placed.maxOfOrNull { it.second } ?: 0) + 1)
}

private fun minutesLabel(minutes: Int): String =
    if (minutes == 0) "없음" else "${minutes / 60}시간" + if (minutes % 60 > 0) " ${minutes % 60}분" else ""

/** 겹친 날 수: 없으면 `없음`, 그 요일의 모든 날이면 `매주`, 아니면 `1 / 3일` */
private fun dayCount(k: Int, m: Int): String = when {
    k == 0 -> "없음"
    k >= m && m >= 2 -> "매주"
    else -> "$k / ${m}일"
}

/** 강의실 한 곳의 줄들. 고른 날 모두 사용이 없으면 한 줄로 접는다. */
private fun lanesOf(
    list: List<EffectiveOccupancyDTO>, finding: RoomFinding?, dates: List<LocalDate>, byWeekday: Boolean, range: ClosedRange<LocalDate>?,
): List<Lane> {
    if (list.isEmpty()) {
        val text = when {
            byWeekday -> "고른 요일에 사용 없음"
            dates.size > 1 -> "${dates.size}일 모두 사용 없음"
            else -> "사용 없음"
        }
        return listOf(Lane("전체", null, emptyList(), "없음", false, emptyText = text))
    }
    if (!byWeekday || range == null) {
        val same = inOneMonth(dates)
        return dates.map { d ->
            val day = list.filter { it.date == d }
            val label = (if (same) "${d.day}" else "${d.month.number}/${d.day}") + " ${dayName(d.dayOfWeek)}"
            val minutes = day.sumOf { (it.endTime.toSecondOfDay() - it.startTime.toSecondOfDay()) / 60 }
            Lane(label, d, day.map { LaneItem(it, listOf(d), null) }, minutesLabel(minutes), false)
        }
    }
    // 공휴일도 고른 날짜에 들어 있으므로, 공휴일까지 매주 있어야 날짜 없이 그린다.
    val items = termItems(list, range, emptySet(), emptyList(), emptySet()).groupBy { it.day }
    return dates.groupBy { it.dayOfWeek }.toSortedMap().map { (w, days) ->
        val k = if (finding != null) finding.busyDates.count { it.dayOfWeek == w } else days.count { d -> list.any { it.date == d } }
        Lane(
            "${dayName(w)} ${days.size}일", null,
            items[w].orEmpty().map { LaneItem(it.sample, it.dates, if (it.weekly) null else termDates(it.dates)) },
            dayCount(k, days.size), finding != null && k > 0,
        )
    }
}

@Composable
private fun RoomRow(
    appState: AppState, room: ClassroomDTO, finding: RoomFinding?, dates: List<LocalDate>, byWeekday: Boolean, range: ClosedRange<LocalDate>?,
    list: List<EffectiveOccupancyDTO>, hours: IntRange, f: LocalTime?, t: LocalTime?, status: String?, free: Boolean, onBook: () -> Unit,
) {
    val c = LocalPalette.current
    val lanes = remember(list, finding, dates, byWeekday, range) { lanesOf(list, finding, dates, byWeekday, range) }
    // 이름 아래 한 줄(캠퍼스·판정)은 두 줄까지 적는다. 한 줄에 들어가지 않을 만큼 길면 그만큼 높인다.
    val roomMin = when {
        status == null -> 36.dp
        free -> 52.dp
        status.length > StatusOneLine -> 62.dp
        else -> 46.dp
    }
    val lanesHeight = lanes.fold(0.dp) { sum, lane -> sum + lane.height }
    Row(
        Modifier.fillMaxWidth().height(maxOf(lanesHeight, roomMin))
            .drawBehind { drawLine(c.line, Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1f) }
            .padding(horizontal = MSSpace.xxxl),
    ) {
        Column(Modifier.width(RoomColumn).fillMaxHeight().padding(end = MSSpace.lg), verticalArrangement = Arrangement.Center) {
            Column(
                Modifier.interactive({
                    appState.go(View.Week, room.id)
                    appState.day = dates.firstOrNull() ?: appState.day
                }).padding(MSSpace.xs),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.sm), verticalAlignment = Alignment.CenterVertically) {
                    Txt(room.name, MSType.tableStrong, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
                    Txt(room.seatsLabel, MSType.caption, c.textSecondary, maxLines = 1)
                }
                if (status != null && !free) Txt(
                    status, MSType.caption,
                    when {
                        finding == null || finding.state == FitState.Fits -> c.textSecondary
                        !finding.suitable -> c.warningText
                        finding.busyEveryDay(dates.size) -> c.textSecondary
                        else -> c.text
                    },
                    maxLines = 2,
                )
            }
            // 비어 있는 곳은 캠퍼스 옆에서 그 강의실로 바로 등록한다. 이름을 누르는 칸과 겹치지 않게 따로 둔다.
            if (free) Row(Modifier.padding(start = MSSpace.xs), horizontalArrangement = Arrangement.spacedBy(MSSpace.md), verticalAlignment = Alignment.CenterVertically) {
                Txt(status.orEmpty(), MSType.caption, c.textSecondary, maxLines = 1)
                MSButton("바로 등록", onBook, kind = Btn.Plain, size = BtnSize.Sm, icon = Lucide.plus)
            }
        }
        Column(Modifier.weight(1f).fillMaxHeight()) {
            lanes.forEachIndexed { i, lane ->
                val last = i == lanes.lastIndex
                LaneRow(appState, lane, hours, f, t, if (last) Modifier.weight(1f) else Modifier.height(lane.height), divider = !last)
            }
        }
    }
}

@Composable
private fun LaneRow(appState: AppState, lane: Lane, hours: IntRange, f: LocalTime?, t: LocalTime?, modifier: Modifier, divider: Boolean) {
    val c = LocalPalette.current
    val holidays = LocalHolidays.current
    // 한 줄로 접은 강의실은 글자를 모두 가운데 높이에, 나머지는 첫 단 높이에 맞춘다.
    val collapsed = lane.emptyText != null
    val top = if (collapsed) 0.dp else 3.dp
    Row(
        modifier.fillMaxWidth().drawBehind {
            if (divider) drawLine(c.lineSubtle, Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1f)
        },
        verticalAlignment = if (collapsed) Alignment.CenterVertically else Alignment.Top,
    ) {
        Txt(
            lane.label, MSType.caption.tnum(),
            lane.day?.let { dayTextColor(it, isHoliday = it in holidays) } ?: c.textSecondary,
            Modifier.width(LabelColumn).padding(start = MSSpace.sm, top = top), maxLines = 1,
        )
        HorizontalTimeAxis(
            hours, Modifier.weight(1f).fillMaxHeight(), showLabels = false, includeEndLine = true,
            underlay = { if (f != null && t != null) SearchBand(f, t, it) },
        ) { axis ->
            lane.emptyText?.let { Txt(it, MSType.caption, c.textSecondary, Modifier.align(Alignment.CenterStart).padding(start = MSSpace.md)) }
            lane.placed.forEach { (item, level) ->
                val o = item.o
                val x = axis.x(o.startTime)
                val w = axis.widthOf(o.startTime, o.endTime)
                val target = PeekTarget(o.usageId, o.occupancyId, item.dates.first())
                val tile = resolveTileStyle(o.usageType, o.isPending, appState.peekWhat.markOf(o.usageId) { id, day -> id == o.occupancyId && day in item.dates })
                Box(
                    // 1분짜리처럼 아주 짧은 사용도 색 띠로는 보이게 최소 폭을 둔다
                    Modifier.offset(x = minOf(x + 1.dp, axis.width - 6.dp), y = 2.dp + LevelStep * level).size(maxOf(w - 2.dp, 6.dp), TileHeight)
                        .kindTile(tile.colors, tile.mark, { appState.peekWhat = target }, onDoubleClick = { appState.sheet = Sheet.Edit(target) })
                        .padding(start = tilePaddingStart(MSSpace.md, MSSpace.sm), end = MSSpace.sm),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Txt(
                        listOfNotNull(item.tag, (if (o.isModified) "(일시적으로 변경됨) " else "") + tile.kind.prefix + o.usageName).joinToString(" "),
                        MSType.blockTitle, tile.textColor, maxLines = 1,
                    )
                }
            }
        }
        Txt(
            lane.sum, if (lane.hit) MSType.tableStrong.tnum() else MSType.table.tnum(),
            when {
                lane.hit -> c.warningText
                lane.sum == "없음" -> c.textSecondary
                else -> c.text
            },
            Modifier.width(SumColumn).padding(top = if (collapsed) 0.dp else 1.dp), align = TextAlign.End, maxLines = 1,
        )
    }
}

/** 찾는 시간의 띠: 옅은 파랑 바탕에 양쪽 점선. 줄마다 같은 x에 그려서 표를 위아래로 가로지른다. */
@Composable
private fun SearchBand(from: LocalTime, to: LocalTime, axis: HorizontalAxis) {
    val c = LocalPalette.current
    Box(
        Modifier.offset(x = axis.x(from)).width(axis.widthOf(from, to)).fillMaxHeight().background(c.surfaceSelectedMuted).drawBehind {
            val dash = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))
            drawLine(c.accent, Offset(0.5f, 0f), Offset(0.5f, size.height), 1f, pathEffect = dash)
            drawLine(c.accent, Offset(size.width - 0.5f, 0f), Offset(size.width - 0.5f, size.height), 1f, pathEffect = dash)
        },
    )
}
