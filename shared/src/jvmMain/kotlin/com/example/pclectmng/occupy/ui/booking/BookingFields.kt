package com.example.pclectmng.occupy.ui.booking

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.TooltipArea
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.ProgramDTO
import com.example.pclectmng.occupy.api.BookingDate
import com.example.pclectmng.occupy.api.BookingReview
import com.example.pclectmng.occupy.api.BookingRule
import com.example.pclectmng.occupy.format.dayName
import com.example.pclectmng.occupy.format.label
import com.example.pclectmng.occupy.format.parseDate
import com.example.pclectmng.occupy.format.parseTime
import com.example.pclectmng.occupy.format.period
import com.example.pclectmng.occupy.format.short
import com.example.pclectmng.occupy.format.today
import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.model.ruleDates
import com.example.pclectmng.occupy.ui.common.Btn
import com.example.pclectmng.occupy.ui.common.BtnSize
import com.example.pclectmng.occupy.ui.common.DateField
import com.example.pclectmng.occupy.ui.common.LocalHolidays
import com.example.pclectmng.occupy.ui.common.LocalPalette
import com.example.pclectmng.occupy.ui.common.Lucide
import com.example.pclectmng.occupy.ui.common.Badge
import com.example.pclectmng.occupy.ui.common.MSBadge
import com.example.pclectmng.occupy.ui.common.MSButton
import com.example.pclectmng.occupy.ui.common.MSCheckbox
import com.example.pclectmng.occupy.ui.common.MSChip
import com.example.pclectmng.occupy.ui.common.MSDivider
import com.example.pclectmng.occupy.ui.common.MSField
import com.example.pclectmng.occupy.ui.common.MSInput
import com.example.pclectmng.occupy.ui.common.MSMenu
import com.example.pclectmng.occupy.ui.common.MSMenuItem
import com.example.pclectmng.occupy.ui.common.MSPanel
import com.example.pclectmng.occupy.ui.common.MSSegmented
import com.example.pclectmng.occupy.ui.common.MSSelect
import com.example.pclectmng.occupy.ui.common.MSShape
import com.example.pclectmng.occupy.ui.common.MSSpace
import com.example.pclectmng.occupy.ui.common.MSStroke
import com.example.pclectmng.occupy.ui.common.MSType
import com.example.pclectmng.occupy.ui.common.MSWeekdays
import com.example.pclectmng.occupy.ui.common.SectionTitle
import com.example.pclectmng.occupy.ui.common.TimeInput
import com.example.pclectmng.occupy.ui.common.Tooltip
import com.example.pclectmng.occupy.ui.common.Txt
import com.example.pclectmng.occupy.ui.common.interactive
import com.example.pclectmng.occupy.ui.common.tnum
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.number
import kotlinx.datetime.plus

@Composable
internal fun BookingFields(
    form: BookingFormState,
    rooms: List<ClassroomDTO>,
    programs: List<ProgramDTO>,
    review: BookingReview,
) = with(form) {
    // 필요한 프로그램을 골랐을 때만, 인원과 프로그램을 채우는 강의실에 ‘추천’을 붙인다.
    val recommended = if (required.isEmpty()) emptySet() else review.suitableRooms.map { it.id }.toSet()
    BasicFields(form, review.people)
    MSDivider()
    ProgramFields(form, programs, recommended)
    MSDivider()
    Column(verticalArrangement = Arrangement.spacedBy(MSSpace.lg)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(MSSpace.lg), verticalArrangement = Arrangement.spacedBy(MSSpace.sm), itemVerticalAlignment = Alignment.CenterVertically) {
            SectionTitle("일정")
            MSSegmented(listOf("매주 반복", "날짜 지정"), mode, { form.selectMode(it) }, focusable = false)
            if (editing != null) Txt("확인 시 표시된 일정으로 저장", MSType.caption, LocalPalette.current.textSecondary)
            if (mode == 0) Txt("요일 칸: 숫자 1~7로 월~일 선택", MSType.caption, LocalPalette.current.textSecondary)
        }
        if (mode == 0) WeeklyFields(form, rooms, recommended) else DateFields(form, rooms, recommended)
    }
}

@Composable
private fun ProgramFields(form: BookingFormState, programs: List<ProgramDTO>, recommended: Set<ClassroomId>) = with(form) {
    Column(verticalArrangement = Arrangement.spacedBy(MSSpace.md)) {
        Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.sm), verticalAlignment = Alignment.CenterVertically) {
            SectionTitle("필요한 프로그램")
            Txt("(선택 · 고르면 맞는 강의실에 ‘추천’이 붙어요)", MSType.caption, LocalPalette.current.textSecondary)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(MSSpace.sm), verticalArrangement = Arrangement.spacedBy(MSSpace.sm), itemVerticalAlignment = Alignment.CenterVertically) {
            required.forEach { pid -> MSChip(programs.firstOrNull { it.id == pid }?.name ?: "삭제된 프로그램", true, {}, onRemove = { required = required - pid }, focusable = false) }
            val rest = programs.filter { it.id !in required }
            MenuButton("프로그램 추가", Lucide.plus, Btn.Secondary, enabled = rest.isNotEmpty()) { close ->
                rest.forEach { p -> MSMenuItem(p.name, { close(); required = required + p.id }) }
            }
        }
        if (required.isNotEmpty() && recommended.isEmpty()) {
            Txt("인원과 프로그램을 모두 채우는 강의실이 없어요.", MSType.caption, LocalPalette.current.warningText)
        }
    }
}

@Composable
private fun BasicFields(form: BookingFormState, people: Int) = with(form) {
    val semester = form.semester
    Column(verticalArrangement = Arrangement.spacedBy(MSSpace.lg)) {
        SectionTitle("기본 정보")
        Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.lg)) {
            MSField("사용 이름", Modifier.weight(1f)) {
                // 새로 등록할 때에는 사용 이름에서 바로 적기 시작해 Tab으로 다음 칸으로 옮겨 간다.
                val first = remember { FocusRequester() }
                if (editing == null) LaunchedEffect(Unit) { first.requestFocus() }
                MSInput(name, { name = it }, Modifier.fillMaxWidth().focusRequester(first), invalid = attempted && name.isBlank(), placeholder = "예: 데이터베이스설계 (01분반)")
            }
            MSField("학기", Modifier.width(168.dp)) {
                MSSelect(semester?.name ?: "학기 선택", semesters.map { it.name }, { termId = semesters[it].id }, Modifier.fillMaxWidth(), invalid = semester == null)
            }
            MSField("사용 인원", Modifier.width(116.dp), optional = true) {
                MSInput(headcount, form::typeHeadcount, Modifier.fillMaxWidth(), suffix = "명", invalid = headcount.isNotBlank() && people <= 0)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.lg)) {
            MSField("사용자", Modifier.weight(1f)) {
                MSInput(user, { user = it }, Modifier.fillMaxWidth(), invalid = attempted && user.isBlank(), placeholder = "담당 교수 등 실제 사용자")
            }
            // 지난 신청서를 옮겨 적을 때 받은 날짜를 적는다. 비워 두면 저장한 날이 신청일이 된다.
            MSField("신청일", Modifier.width(200.dp), optional = editing == null) {
                DateField(applied, { applied = it }, Modifier.fillMaxWidth(), placeholder = "비우면 오늘", invalid = applied.isNotBlank() && parseDate(applied) == null)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.md), verticalAlignment = Alignment.CenterVertically) {
            MSButton("추가 정보", { moreInfo = !moreInfo }, kind = Btn.Plain, size = BtnSize.Sm, icon = if (moreInfo) Lucide.chevronDown else Lucide.chevronRight)
            if (!moreInfo) Txt("사용 부서 · 신청서 작성자 · 연락처 · 메모", MSType.caption, LocalPalette.current.textSecondary)
        }
        if (moreInfo) {
            Column(verticalArrangement = Arrangement.spacedBy(MSSpace.lg)) {
                Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.lg)) {
                    MSField("사용 부서", Modifier.weight(1f), optional = true) { MSInput(dept, { dept = it }, Modifier.fillMaxWidth()) }
                    MSField("신청서 작성자", Modifier.weight(1f), optional = true) { MSInput(applicant, { applicant = it }, Modifier.fillMaxWidth(), placeholder = "사용자와 다를 때") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.lg)) {
                    MSField("연락처", Modifier.weight(1f), optional = true) { MSInput(contact, { contact = it }, Modifier.fillMaxWidth(), placeholder = "02-710-9312") }
                    MSField("메모", Modifier.weight(1f), optional = true) { MSInput(memo, { memo = it }, Modifier.fillMaxWidth()) }
                }
            }
        }
    }
}

@Composable
private fun WeeklyFields(form: BookingFormState, rooms: List<ClassroomDTO>, recommended: Set<ClassroomId>) = with(form) {
    val c = LocalPalette.current
    val semester = form.semester
    val choice = if (periodButtonsShown) periodChoice else 2
    if (editing == null || periodButtonsShown) FlowRow(horizontalArrangement = Arrangement.spacedBy(MSSpace.md), verticalArrangement = Arrangement.spacedBy(MSSpace.sm), itemVerticalAlignment = Alignment.CenterVertically) {
        Txt("기간", MSType.tableStrong, modifier = Modifier.width(40.dp))
        if (periodButtonsShown) MSSegmented(listOf("정규학기", "계절학기", "직접 입력"), choice, { choosePeriod(it) }, focusable = false)
        when {
            editing != null -> Unit
            choice == 2 -> {
                DateField(from, { from = it }, placeholder = "시작일")
                Txt("–", MSType.table, c.textSecondary)
                DateField(to, { to = it }, placeholder = "종료일")
            }
            semester != null -> Txt(
                if (choice == 0) period(semester.regularStartDate, semester.regularEndDate) else period(semester.seasonalStartDate, semester.seasonalEndDate),
                MSType.table.tnum(), c.textSecondary,
            )
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(MSSpace.md)) {
        rules.forEachIndexed { i, r ->
            val own = editing != null || r.from != null || r.to != null
            RuleRow(
                i, r, rooms, recommended, attempted, parseDate(r.from ?: from), parseDate(r.to ?: to),
                onChange = { updateRule(i, it) },
                onRemove = if (rules.size > 1) ({ removeRule(i) }) else null,
                period = if (own) (r.from ?: from) to (r.to ?: to) else null,
                onOwnPeriod = { updateRule(i, r.copy(from = from, to = to)) },
                onBasePeriod = if (editing == null) ({ updateRule(i, r.copy(from = null, to = null)) }) else null,
                onDuplicate = { duplicateRule(i) },
                fresh = editing != null && r.originalId == null,
                focusNow = focusRule == i,
                onFocused = { focusRule = null },
            )
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(MSSpace.lg), verticalArrangement = Arrangement.spacedBy(MSSpace.sm), itemVerticalAlignment = Alignment.CenterVertically) {
        MSButton("일정 추가", { addRule() }, size = BtnSize.Sm, icon = Lucide.plus)
        if (editing != null) SplitControls(form)
    }
}

/** 신청 수정에서 어느 날부터 요일·강의실·시간이 바뀔 때, 그 날짜에 걸친 일정 줄을 한꺼번에 전날까지와 그날부터로 나눈다. */
@Composable
private fun SplitControls(form: BookingFormState) = with(form) {
    val c = LocalPalette.current
    val day = parseDate(splitDay)
    val count = day?.let { splittable(it) } ?: 0
    Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.sm), verticalAlignment = Alignment.CenterVertically) {
        Txt("이날부터 바꾸기", MSType.tableStrong)
        DateField(splitDay, { splitDay = it }, placeholder = "바뀌는 날짜", invalid = splitDay.isNotBlank() && day == null)
        MSButton(if (count > 0) "일정 ${count}개 나누기" else "나누기", {
            if (day != null && splitFrom(day).isNotEmpty()) splitDay = ""
        }, size = BtnSize.Sm, enabled = count > 0)
    }
    Txt(
        when {
            day == null -> "날짜를 적으면 그 날짜에 걸친 일정이 전날까지와 그날부터로 나뉘어요. 그날부터의 새 일정만 고치면 돼요."
            count == 0 -> "${day.short()}에 걸친 일정이 없어요."
            else -> "${day.short()} 전날까지와 ${day.short()}부터로 나뉘어요. 새 일정의 요일·강의실·시간을 고치세요."
        },
        MSType.caption, c.textSecondary,
    )
}

@Composable
private fun DateFields(form: BookingFormState, rooms: List<ClassroomDTO>, recommended: Set<ClassroomId>) = with(form) {
    val c = LocalPalette.current
    val holidays = LocalHolidays.current
    val dateFocus = remember { FocusRequester() }
    LaunchedEffect(unreadable) {
        if (unreadable) dateFocus.requestFocus()
    }
    Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.xs), verticalAlignment = Alignment.CenterVertically) {
        MSButton(null, { month = month.minus(1, DateTimeUnit.MONTH) }, kind = Btn.Quiet, size = BtnSize.Sm, icon = Lucide.chevronLeft, tooltip = "이전 달", focusable = false)
        MSButton(null, { month = month.plus(1, DateTimeUnit.MONTH) }, kind = Btn.Quiet, size = BtnSize.Sm, icon = Lucide.chevronRight, tooltip = "다음 달", focusable = false)
        // 날짜를 적고 Enter나 Tab을 누르면 더해지고 입력란이 비워져 다음 날짜를 바로 적을 수 있다. 비어 있으면 Tab은 다음 칸으로 간다.
        MSInput(
            dateText, { dateText = it },
            Modifier.width(220.dp).padding(start = MSSpace.sm).focusRequester(dateFocus).onPreviewKeyEvent { e ->
                val commit = e.key == Key.Enter || e.key == Key.NumPadEnter || (e.key == Key.Tab && !e.isShiftPressed)
                if (e.type != KeyEventType.KeyDown || !commit || dateText.isBlank()) false
                else {
                    addTypedDates()
                    true
                }
            },
            placeholder = "날짜 입력(예: 9/3, 9/10)", invalid = unreadable,
        )
        Txt(
            if (unreadable) "날짜를 읽지 못했어요. 9/3, 2026-09-03처럼 적어 주세요."
            else "Enter·Tab 또는 저장 시 날짜를 추가해요. 연도를 생략하면 선택한 학기를 기준으로 읽어요.",
            MSType.caption, if (unreadable) c.danger else c.textSecondary, Modifier.padding(start = MSSpace.sm),
        )
    }
    FlowRow(Modifier.then(if (attempted && picked.isEmpty()) Modifier.border(MSStroke.thin, c.danger, MSShape.md) else Modifier).padding(MSSpace.xs),
        horizontalArrangement = Arrangement.spacedBy(MSSpace.xl)) {
        MonthGrid(month, picked, form::selectDate, holidays)
        MonthGrid(month.plus(1, DateTimeUnit.MONTH), picked, form::selectDate, holidays)
    }
    val labels = rooms.map { "${it.name} · ${it.campus.label}" + if (it.id in recommended) " · 추천" else "" }
    MSPanel(Modifier.fillMaxWidth()) {
        FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = MSSpace.lg, vertical = MSSpace.md),
            horizontalArrangement = Arrangement.spacedBy(MSSpace.md),
            verticalArrangement = Arrangement.spacedBy(MSSpace.sm),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Txt("기본 시간·강의실", MSType.tableStrong)
            TimeInput(defaults.start, { defaults = defaults.copy(start = it) }, parseTime(defaults.start) == null)
            Txt("–", MSType.table, c.textSecondary)
            TimeInput(defaults.end, { defaults = defaults.copy(end = it) }, parseTime(defaults.end).let { end -> end == null || parseTime(defaults.start)?.let { it >= end } == true })
            MSSelect(rooms.find { it.id == defaults.room }?.name ?: "강의실", labels, { defaults = defaults.copy(room = rooms[it].id) }, Modifier.width(180.dp), invalid = attempted && !separateDates && defaults.room == null)
            if (separateDates && picked.isNotEmpty()) {
                MSButton("선택한 ${picked.size}일에 일괄 적용", { splitByDate(false) }, kind = Btn.Plain, size = BtnSize.Sm, focusable = false)
            }
        }
    }
    if (picked.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
            picked.sorted().forEach { d ->
                val items = perDate.getValue(d)
                MSPanel(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(MSSpace.md), verticalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
                            Txt(d.label(), MSType.tableStrong.tnum())
                            holidays[d]?.let { MSBadge("공휴일 · $it", Badge.Danger) }
                            Spacer(Modifier.weight(1f))
                            MSButton("교시 추가", { addLine(d) }, kind = Btn.Plain, size = BtnSize.Sm, icon = Lucide.plus, focusable = false)
                        }
                        items.forEachIndexed { i, dd ->
                            fun set(v: BookingDate) = updateLine(d, i, v)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(MSSpace.md),
                                verticalArrangement = Arrangement.spacedBy(MSSpace.sm),
                                itemVerticalAlignment = Alignment.CenterVertically,
                            ) {
                                TimeInput(dd.start, { set(dd.copy(start = it)) }, parseTime(dd.start) == null)
                                Txt("–", MSType.table, c.textSecondary)
                                TimeInput(dd.end, { set(dd.copy(end = it)) }, parseTime(dd.end).let { end -> end == null || parseTime(dd.start)?.let { it >= end } == true })
                                MSSelect(rooms.find { it.id == dd.room }?.name ?: "강의실", labels, { set(dd.copy(room = rooms[it].id)) }, Modifier.width(180.dp), invalid = attempted && dd.room == null)
                                MSInput(dd.people, { set(dd.copy(people = it.filter(Char::isDigit))) }, Modifier.width(96.dp), suffix = "명", placeholder = "배정 인원", invalid = dd.people.toIntOrNull() == 0)
                                MSButton(null, { removeLine(d, i) }, kind = Btn.Quiet, size = BtnSize.Sm, icon = Lucide.x, tooltip = "빼기", focusable = false)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 매주 반복 일정 한 줄. [period]는 이 일정만의 기간(없으면 양식의 기간을 따른다)이다.
 * [onBasePeriod]는 양식의 기간으로 되돌리기로, 신청을 수정할 때에는 없다.
 */
@Composable
private fun RuleRow(
    index: Int, r: BookingRule, rooms: List<ClassroomDTO>, recommended: Set<ClassroomId>, attempted: Boolean, from: LocalDate?, to: LocalDate?,
    onChange: (BookingRule) -> Unit, onRemove: (() -> Unit)?,
    period: Pair<String, String>?, onOwnPeriod: () -> Unit, onBasePeriod: (() -> Unit)?, onDuplicate: () -> Unit,
    fresh: Boolean = false,
    focusNow: Boolean = false,
    onFocused: () -> Unit = {},
) {
    val c = LocalPalette.current
    // 줄을 더하면 그 줄의 요일 칸에, ‘기간 따로 지정’을 누르면 시작일 칸에 포커스를 둔다.
    val daysFocus = remember { FocusRequester() }
    val periodFocus = remember { FocusRequester() }
    var toPeriod by remember { mutableStateOf(false) }
    LaunchedEffect(focusNow) {
        if (focusNow) {
            daysFocus.requestFocus()
            onFocused()
        }
    }
    LaunchedEffect(toPeriod, period != null) {
        if (toPeriod && period != null) {
            periodFocus.requestFocus()
            toPeriod = false
        }
    }
    val count = if (from != null && to != null && from <= to && r.days.isNotEmpty()) {
        ruleDates(r.days, from, to).count()
    } else 0
    val chosen = r.rooms.mapNotNull { id -> rooms.firstOrNull { it.id == id } }
    MSPanel(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(MSSpace.lg), horizontalArrangement = Arrangement.spacedBy(MSSpace.lg)) {
            Column(Modifier.padding(top = MSSpace.sm), verticalArrangement = Arrangement.spacedBy(MSSpace.xs), horizontalAlignment = Alignment.CenterHorizontally) {
                Txt("${index + 1}", MSType.tableStrong, c.textSecondary)
                // 신청을 수정하면서 더한 줄. 저장하면 새 일정으로 들어간다.
                if (fresh) MSBadge("새 일정", Badge.Info)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MSSpace.md)) {
                Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.md), verticalAlignment = Alignment.CenterVertically) {
                    // 창이 좁으면 시간 입력란이 요일 아래로 내려간다.
                    FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(MSSpace.xl), verticalArrangement = Arrangement.spacedBy(MSSpace.md), itemVerticalAlignment = Alignment.CenterVertically) {
                        MSWeekdays(r.days, invalid = attempted && r.days.isEmpty(), modifier = Modifier.focusRequester(daysFocus)) { d -> onChange(r.copy(days = if (d in r.days) r.days - d else r.days + d)) }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
                            TimeInput(r.start, { onChange(r.copy(start = it)) }, invalid = parseTime(r.start) == null)
                            Txt("–", MSType.table, c.textSecondary)
                            TimeInput(r.end, { onChange(r.copy(end = it)) }, invalid = parseTime(r.end).let { et -> et == null || parseTime(r.start)?.let { it >= et } == true })
                        }
                    }
                    MSButton(null, onDuplicate, kind = Btn.Quiet, size = BtnSize.Sm, icon = Lucide.copy, tooltip = "이 일정 복제", focusable = false)
                    if (onRemove != null) MSButton(null, onRemove, kind = Btn.Quiet, size = BtnSize.Sm, icon = Lucide.x, tooltip = "이 일정 빼기", focusable = false)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(MSSpace.sm), verticalArrangement = Arrangement.spacedBy(MSSpace.sm), itemVerticalAlignment = Alignment.CenterVertically) {
                    chosen.forEach { room ->
                        MSChip(room.name, false, {}, onRemove = { onChange(r.copy(rooms = r.rooms - room.id, people = r.people - room.id)) }, focusable = false)
                        // 여러 강의실에 나눠 쓸 때 강의실마다 배정한 인원을 적는다. 비우면 사용 인원 전체와 정원을 비교한다.
                        if (chosen.size > 1 || r.people[room.id] != null) {
                            MSInput(
                                r.people[room.id].orEmpty(),
                                { text -> onChange(r.copy(people = text.filter(Char::isDigit).let { if (it.isEmpty()) r.people - room.id else r.people + (room.id to it) })) },
                                Modifier.width(88.dp), suffix = "명", placeholder = "배정", invalid = r.people[room.id]?.toIntOrNull() == 0,
                            )
                        }
                    }
                    MenuButton("강의실", Lucide.plus, if (attempted && chosen.isEmpty()) Btn.DangerWeak else Btn.Plain) { close ->
                        rooms.filter { it.id !in r.rooms }.forEach { room ->
                            MSMenuItem(room.name, { close(); onChange(r.copy(rooms = r.rooms + room.id)) }, trailing = if (room.id in recommended) "추천 · ${room.seatsLabel}" else room.seatsLabel)
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Txt("${count}회 × 강의실 ${chosen.size}곳 · 정원 합계 ${chosen.sumOf { it.usableSeats }}석", MSType.caption.tnum(), c.textSecondary)
                }
                if (period == null) {
                    MSButton("기간 따로 지정", { toPeriod = true; onOwnPeriod() }, kind = Btn.Plain, size = BtnSize.Sm)
                } else FlowRow(horizontalArrangement = Arrangement.spacedBy(MSSpace.sm), verticalArrangement = Arrangement.spacedBy(MSSpace.sm), itemVerticalAlignment = Alignment.CenterVertically) {
                    Txt(if (onBasePeriod != null) "이 일정만의 기간" else "기간", MSType.tableStrong)
                    DateField(period.first, { onChange(r.copy(from = it)) }, placeholder = "시작일", inputModifier = Modifier.focusRequester(periodFocus))
                    Txt("–", MSType.table, c.textSecondary)
                    DateField(period.second, { onChange(r.copy(to = it)) }, placeholder = "종료일")
                    if (onBasePeriod != null) MSButton("기본 기간으로", onBasePeriod, kind = Btn.Plain, size = BtnSize.Sm, focusable = false)
                }
            }
        }
    }
}

/** 한 달 달력(일요일 시작). 누르면 날짜를 추가하거나 이미 고른 날짜에 일정을 더 추가한다. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MonthGrid(first: LocalDate, picked: Set<LocalDate>, onSelect: (LocalDate) -> Unit, holidays: Map<LocalDate, String> = emptyMap()) {
    val c = LocalPalette.current
    val start = first.minus(first.dayOfWeek.isoDayNumber % 7, DateTimeUnit.DAY)
    val todayDate = today()
    Column(verticalArrangement = Arrangement.spacedBy(MSSpace.xxs)) {
        Txt("${first.year}년 ${first.month.number}월", MSType.tableStrong)
        Row { (listOf(DayOfWeek.SUNDAY) + DayOfWeek.entries.dropLast(1)).forEach { Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) { Txt(dayName(it), MSType.caption, c.textSecondary) } } }
        for (week in 0 until 6) {
            val weekStart = start.plus(week * 7, DateTimeUnit.DAY)
            if (week > 0 && weekStart.month != first.month) break
            Row {
                for (i in 0 until 7) {
                    val d = weekStart.plus(i, DateTimeUnit.DAY)
                    val inMonth = d.month == first.month
                    val on = d in picked
                    val holiday = holidays[d].takeIf { inMonth }
                    val cell: @Composable () -> Unit = {
                        Box(
                            Modifier.size(32.dp).padding(1.dp)
                                .then(if (inMonth) Modifier.interactive({ onSelect(d) }, MSShape.sm, if (on) c.accent else Color.Transparent, if (on) c.accentHover else c.surfaceHover, focusable = false) else Modifier)
                                .then(if (d == todayDate && !on) Modifier.border(MSStroke.thin, c.accent, MSShape.sm) else Modifier),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (inMonth) Txt("${d.day}", MSType.table.tnum(), if (on) c.textOnAccent else if (holiday != null || d.dayOfWeek == DayOfWeek.SUNDAY) c.danger else c.text)
                        }
                    }
                    if (holiday != null) TooltipArea(tooltip = { Tooltip("공휴일 · $holiday") }, delayMillis = 500) { cell() } else cell()
                }
            }
        }
    }
}

/**
 * 메뉴를 여는 단추. 키보드(Enter·Space·↓)로 열면 첫 항목에 포커스를 두고, 고르거나 닫으면 포커스를 단추로 돌려 Tab이 이어지게 한다.
 * [items]에는 메뉴를 닫는 함수가 전달된다. 항목을 고를 때 먼저 닫는다.
 */
@Composable
private fun MenuButton(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, kind: Btn, enabled: Boolean = true, items: @Composable (close: () -> Unit) -> Unit) {
    var open by remember { mutableStateOf(false) }
    var byKey by remember { mutableStateOf(false) }
    var refocus by remember { mutableStateOf(false) }
    val anchor = remember { FocusRequester() }
    LaunchedEffect(refocus) {
        if (refocus) {
            anchor.requestFocus()
            refocus = false
        }
    }
    val close = {
        open = false
        if (byKey) refocus = true
    }
    Box(
        Modifier.onPreviewKeyEvent { e ->
            val opens = e.key == Key.Enter || e.key == Key.NumPadEnter || e.key == Key.Spacebar || e.key == Key.DirectionDown
            if (e.type == KeyEventType.KeyDown && enabled && opens) {
                byKey = true
                open = true
                true
            } else false
        },
    ) {
        MSButton(text, { byKey = false; open = true }, Modifier.focusRequester(anchor), kind = kind, size = BtnSize.Sm, icon = icon, enabled = enabled)
        MSMenu(open, close, Alignment.TopStart, focusFirst = byKey) { items(close) }
    }
}
