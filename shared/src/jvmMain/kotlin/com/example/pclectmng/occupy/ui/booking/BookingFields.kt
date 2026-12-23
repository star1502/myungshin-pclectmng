package com.example.pclectmng.occupy.ui.booking

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.*
import androidx.compose.ui.unit.dp
import com.example.pclectmng.occupy.DTO.*
import com.example.pclectmng.occupy.api.*
import com.example.pclectmng.occupy.format.*
import com.example.pclectmng.occupy.model.*
import com.example.pclectmng.occupy.ui.common.*
import kotlinx.datetime.*

@Composable
internal fun BookingFields(form: BookingFormState, rooms: List<ClassroomDTO>, programs: List<ProgramDTO>, review: BookingReview) = with(form) {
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
            AdvancedToggle(form)
        }
        if (mode == 0) WeeklyFields(form, rooms, recommended) else DateFields(form, rooms, recommended)
    }
}

/** 고급 입력 펼치기·접기 버튼. 접혀 있으면 옆에 들어 있는 항목 이름이 보인다. */
@Composable
private fun AdvancedToggle(form: BookingFormState) = with(form) {
    Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.md), verticalAlignment = Alignment.CenterVertically) {
        MSButton("고급", { advanced = !advanced }, kind = Btn.Plain, size = BtnSize.Sm, icon = if (advanced) Lucide.chevronDown else Lucide.chevronRight)
        if (!advanced) Txt(
            if (mode == 1) "날짜별 배정 인원" else listOfNotNull("기간 따로 지정", "강의실별 배정 인원", "이날부터 바꾸기".takeIf { editing != null }).joinToString(" · "),
            MSType.caption, LocalPalette.current.textSecondary,
        )
    }
}

@Composable
private fun ProgramFields(form: BookingFormState, programs: List<ProgramDTO>, recommended: Set<ClassroomId>) = with(form) {
    Column(verticalArrangement = Arrangement.spacedBy(MSSpace.md)) {
        Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.sm), verticalAlignment = Alignment.CenterVertically) {
            SectionTitle("필요한 프로그램")
            Txt("(선택 · 고르면 정원·프로그램이 맞고 그 시간에 비어 있는 강의실에 ‘추천’ 표시)", MSType.caption, LocalPalette.current.textSecondary)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(MSSpace.sm), verticalArrangement = Arrangement.spacedBy(MSSpace.sm), itemVerticalAlignment = Alignment.CenterVertically) {
            required.forEach { pid -> MSChip(programs.firstOrNull { it.id == pid }?.name ?: "삭제된 프로그램", true, {}, onRemove = { required = required - pid }, focusable = false) }
            val rest = programs.filter { it.id !in required }
            MenuButton("프로그램 추가", Lucide.plus, Btn.Secondary, enabled = rest.isNotEmpty()) { close ->
                rest.forEach { p ->
                    MSMenuItem(p.name, {
                        close()
                        required = required + p.id
                    })
                }
            }
        }
        if (required.isNotEmpty() && recommended.isEmpty()) Txt("정원·프로그램이 맞으면서 그 시간에 비어 있는 강의실 없음", MSType.caption, LocalPalette.current.warningText)
    }
}

/** 기본 정보: 제목 아래에 위에서부터 사용 이름 줄, 사용자 줄, 추가 정보 단추, 펼쳤을 때만 추가 정보 두 줄 */
@Composable
private fun BasicFields(form: BookingFormState, people: Int) = with(form) {
    val semester = form.semester

    /** 사용 이름, 학기, 사용 인원 */
    @Composable
    fun firstRow() {
        Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.lg)) {
            MSField("사용 이름", Modifier.weight(1f)) {
                // 새로 등록할 때에는 사용 이름에서 바로 적기 시작해 Tab으로 다음 칸으로 옮겨 간다.
                val nameFocus = remember { FocusRequester() }
                if (editing == null) LaunchedEffect(Unit) { nameFocus.requestFocus() }
                MSInput(name, { name = it }, Modifier.fillMaxWidth().focusRequester(nameFocus), invalid = attempted && name.isBlank(), placeholder = "예: 데이터베이스설계 (01분반)")
            }
            MSField("학기", Modifier.width(168.dp)) {
                MSSelect(semester?.name ?: "학기 선택", semesters.map { it.name }, { form.selectSemester(semesters[it].id) }, Modifier.fillMaxWidth(), invalid = semester == null)
            }
            MSField("사용 인원", Modifier.width(116.dp), optional = true) {
                MSInput(headcount, form::typeHeadcount, Modifier.fillMaxWidth(), suffix = "명", invalid = headcount.isNotBlank() && people <= 0)
            }
        }
    }

    /** 사용자, 신청일 */
    @Composable
    fun secondRow() {
        Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.lg)) {
            MSField("사용자", Modifier.weight(1f)) {
                MSInput(user, { user = it }, Modifier.fillMaxWidth(), invalid = attempted && user.isBlank(), placeholder = "담당 교수 등 실제 사용자")
            }
            // 지난 신청서를 옮겨 적을 때 받은 날짜를 적는다. 비워 두면 저장한 날이 신청일이 된다.
            MSField("신청일", Modifier.width(200.dp), optional = editing == null) {
                DateField(applied, { applied = it }, Modifier.fillMaxWidth(), placeholder = "비우면 오늘", invalid = applied.isNotBlank() && parseDate(applied) == null)
            }
        }
    }

    /** 추가 정보 펼치기·접기 단추. 접혀 있으면 옆에 들어 있는 항목 이름이 보인다. */
    @Composable
    fun thirdRow() {
        Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.md), verticalAlignment = Alignment.CenterVertically) {
            MSButton("추가 정보", { moreInfo = !moreInfo }, kind = Btn.Plain, size = BtnSize.Sm, icon = if (moreInfo) Lucide.chevronDown else Lucide.chevronRight)
            if (!moreInfo) Txt("사용 부서 · 신청서 작성자 · 연락처 · 메모", MSType.caption, LocalPalette.current.textSecondary)
        }
    }

    /** 추가 정보(펼쳤을 때만): 사용 부서·신청서 작성자, 연락처·메모 */
    @Composable
    fun moreInfoRows() {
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

    Column(verticalArrangement = Arrangement.spacedBy(MSSpace.lg)) {
        SectionTitle("기본 정보")
        firstRow()
        secondRow()
        thirdRow()
        if (moreInfo) moreInfoRows()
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
            choice == 2 -> DateRangeInputs(from, { from = it }, to, { to = it }, fromPlaceholder = "시작일", toPlaceholder = "종료일")
            semester != null -> Txt(if (choice == 0) period(semester.regularStartDate, semester.regularEndDate) else period(semester.seasonalStartDate, semester.seasonalEndDate), MSType.table.tnum(), c.textSecondary)
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(MSSpace.md)) {
        rules.forEachIndexed { i, r ->
            val own = editing != null || r.sinceDate != null || r.untilDate != null
            RuleRow(
                i, r, rooms, recommended, attempted, parseDate(r.sinceDate ?: from), parseDate(r.untilDate ?: to),
                onChange = { updateRule(i, it) }, onRemove = if (rules.size > 1) ({ removeRule(i) }) else null,
                period = if (own) (r.sinceDate ?: from) to (r.untilDate ?: to) else null,
                onOwnPeriod = { updateRule(i, r.copy(sinceDate = from, untilDate = to)) },
                onBasePeriod = if (editing == null) ({ updateRule(i, r.copy(sinceDate = null, untilDate = null)) }) else null,
                onDuplicate = { duplicateRule(i) }, fresh = editing != null && r.originalId == null,
                focusNow = focusRule == i, onFocused = { focusRule = null }, advanced = advanced,
            )
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(MSSpace.lg), verticalArrangement = Arrangement.spacedBy(MSSpace.sm), itemVerticalAlignment = Alignment.CenterVertically) {
        MSButton("일정 추가", { addRule() }, size = BtnSize.Sm, icon = Lucide.plus)
        if (editing != null && advanced) SplitControls(form)
    }
}

/** 신청 수정에서 어느 날부터 요일·강의실·시간이 바뀔 때, 그 날짜에 걸친 일정 줄을 한꺼번에 전날까지와 그날부터로 나눈다. */
@Composable
private fun SplitControls(form: BookingFormState) = with(form) {
    val day = parseDate(splitDay)
    val count = day?.let { splittable(it) } ?: 0
    Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.sm), verticalAlignment = Alignment.CenterVertically) {
        Txt("이날부터 바꾸기", MSType.tableStrong)
        DateField(splitDay, { splitDay = it }, placeholder = "바뀌는 날짜", invalid = splitDay.isNotBlank() && day == null)
        MSButton(if (count > 0) "일정 ${count}개 나누기" else "나누기", { if (day != null && splitFrom(day).isNotEmpty()) splitDay = "" }, size = BtnSize.Sm, enabled = count > 0)
    }
    Txt(
        when {
            day == null -> "날짜를 입력하면 그 날짜에 걸친 일정이 전날까지와 그날부터로 나뉩니다. 그날부터의 새 일정만 변경하세요."
            count == 0 -> "${day.short()}에 걸친 일정이 없습니다."
            else -> "${day.short()} 전날까지와 ${day.short()}부터로 나뉩니다. 새 일정의 요일·강의실·시간을 변경하세요."
        },
        MSType.caption, LocalPalette.current.textSecondary,
    )
}

/**
 * 날짜 지정 일정. 위에서부터 네 부분이다.
 *  1. 날짜 입력 줄: 이전 달·다음 달, 날짜 입력란, 도움말
 *  2. 두 달 달력
 *  3. 기본 시간·강의실
 *  4. 고른 날짜마다 한 칸
 */
@Composable
private fun DateFields(form: BookingFormState, rooms: List<ClassroomDTO>, recommended: Set<ClassroomId>) = with(form) {
    val c = LocalPalette.current
    val holidays = LocalHolidays.current
    val dateFocus = remember { FocusRequester() }
    LaunchedEffect(unreadable) { if (unreadable) dateFocus.requestFocus() }
    // 강의실 선택 목록의 항목. 필요한 프로그램을 골랐으면 맞는 강의실에 ‘추천’이 붙는다.
    val roomLabels = rooms.map { classroomOptionLabel(it, if (it.id in recommended) "추천" else null) }

    /** 날짜 입력 줄: 이전 달·다음 달, 날짜 입력란, 도움말(날짜를 읽지 못했으면 오류 문구) */
    @Composable
    fun firstRow() {
        Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.xs), verticalAlignment = Alignment.CenterVertically) {
            IconOnlyButton(Lucide.chevronLeft, "이전 달") { month = month.minus(1, DateTimeUnit.MONTH) }
            IconOnlyButton(Lucide.chevronRight, "다음 달") { month = month.plus(1, DateTimeUnit.MONTH) }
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
                if (unreadable) "날짜를 읽지 못했습니다. 9/3, 2026-09-03처럼 적으세요."
                else "Enter·Tab을 누르거나 저장하면 날짜가 추가됩니다. 연도를 생략하면 선택한 학기의 연도로 처리됩니다.",
                MSType.caption, if (unreadable) c.danger else c.textSecondary, Modifier.padding(start = MSSpace.sm),
            )
        }
    }

    /** 두 달 달력. 날짜를 고르지 않고 저장을 누르면 빨간 테두리가 그려진다. */
    @Composable
    fun secondRow() {
        FlowRow(Modifier.thenIf(attempted && picked.isEmpty()) { border(MSStroke.thin, c.danger, MSShape.md) }.padding(MSSpace.xs), horizontalArrangement = Arrangement.spacedBy(MSSpace.xl)) {
            MonthGrid(month, picked, form::selectDate, holidays)
            MonthGrid(month.plus(1, DateTimeUnit.MONTH), picked, form::selectDate, holidays)
        }
        dateHint?.let { HelpText("이미 고른 날짜(${it.label()})입니다. 이 날짜를 삭제하려면 아래에서 X 버튼을 누르세요.", c.warningText, Lucide.info) }
    }

    /** 기본 시간·강의실. 날짜별로 다르게 적지 않는 동안에는 고른 날짜 모두에 적용된다. 다르게 적은 뒤에는 ‘선택한 n일에 일괄 적용’ 단추가 나온다. */
    @Composable
    fun thirdRow() {
        MSPanel(Modifier.fillMaxWidth()) {
            FlowRow(Modifier.fillMaxWidth().padding(horizontal = MSSpace.lg, vertical = MSSpace.md), horizontalArrangement = Arrangement.spacedBy(MSSpace.md), verticalArrangement = Arrangement.spacedBy(MSSpace.sm), itemVerticalAlignment = Alignment.CenterVertically) {
                Txt("기본 시간·강의실", MSType.tableStrong)
                DateRoomInputs(defaults, rooms, roomLabels, invalidRoom = attempted && !separateDates && defaults.room == null) { defaults = it }
                if (separateDates && picked.isNotEmpty()) MSButton("선택한 ${picked.size}일에 일괄 적용", { splitByDate(false) }, kind = Btn.Plain, size = BtnSize.Sm, focusable = false)
            }
        }
    }

    /** 고른 날짜 하나의 칸: 날짜·공휴일, 오른쪽 끝에 교시 추가, 그 아래 교시마다 시간·강의실·배정 인원(고급)·빼기 */
    @Composable
    fun datePanel(date: LocalDate) {
        MSPanel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(MSSpace.md), verticalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
                    Txt(date.label(), MSType.tableStrong.tnum())
                    holidays[date]?.let { MSBadge("공휴일 · $it", Badge.Danger) }
                    Spacer(Modifier.weight(1f))
                    MSButton("교시 추가", { addLine(date) }, kind = Btn.Plain, size = BtnSize.Sm, icon = Lucide.plus, focusable = false)
                }
                perDate.getValue(date).forEachIndexed { i, line ->
                    fun set(v: BookingByEachDate) = updateLine(date, i, v)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(MSSpace.md), verticalArrangement = Arrangement.spacedBy(MSSpace.sm), itemVerticalAlignment = Alignment.CenterVertically) {
                        DateRoomInputs(line, rooms, roomLabels, invalidRoom = attempted && line.room == null, onChange = ::set)
                        if (advanced || line.people.isNotEmpty()) {
                            MSInput(line.people, { set(line.copy(people = it.filter(Char::isDigit))) }, Modifier.width(96.dp), suffix = "명", placeholder = "배정 인원", invalid = line.people.toIntOrNull() == 0)
                        }
                        IconOnlyButton(Lucide.x, "빼기") { removeLine(date, i) }
                    }
                }
            }
        }
    }

    firstRow()
    secondRow()
    thirdRow()
    if (picked.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
        picked.sorted().forEach { date -> datePanel(date) }
    }
}

/** 글자 없이 아이콘만 있는 작은 단추. [tooltip]은 마우스를 올리면 보인다. Tab으로는 건너뛴다. */
@Composable
private fun IconOnlyButton(icon: ImageVector, tooltip: String, onClick: () -> Unit) =
    MSButton(null, onClick, kind = Btn.Quiet, size = BtnSize.Sm, icon = icon, tooltip = tooltip, focusable = false)

@Composable
private fun DateRoomInputs(v: BookingByEachDate, rooms: List<ClassroomDTO>, labels: List<String>, invalidRoom: Boolean, onChange: (BookingByEachDate) -> Unit) {
    TimeRangeInputs(v.startDate, { onChange(v.copy(startDate = it)) }, v.endDate, { onChange(v.copy(endDate = it)) })
    MSSelect(rooms.find { it.id == v.room }?.name ?: "강의실", labels, { onChange(v.copy(room = rooms[it].id)) }, Modifier.width(180.dp), invalid = invalidRoom)
}

/**
 * 매주 반복 일정 한 줄. [period]는 이 일정만의 기간(없으면 양식의 기간을 따른다)이다.
 * [onBasePeriod]는 양식의 기간으로 되돌리기로, 신청을 수정할 때에는 없다.
 * [advanced]가 아니면 고급 입력(기간 따로 지정, 강의실별 배정 인원)은 값이 적혀 있을 때만 보인다.
 * 왼쪽에 줄 번호, 오른쪽에 위에서부터 세 줄이 놓인다.
 *  1. 요일·시간, 복제·빼기 단추
 *  2. 강의실과 배정 인원(고급), 강의실 추가, 횟수·정원 합계
 *  3. 기간(고급): ‘기간 따로 지정’ 단추 또는 이 일정만의 기간
 */
@Composable
private fun RuleRow(
    index: Int, r: BookingByWeeklyPeriodicalRule, rooms: List<ClassroomDTO>, recommended: Set<ClassroomId>, attempted: Boolean, from: LocalDate?, to: LocalDate?,
    onChange: (BookingByWeeklyPeriodicalRule) -> Unit, onRemove: (() -> Unit)?,
    period: Pair<String, String>?, onOwnPeriod: () -> Unit, onBasePeriod: (() -> Unit)?, onDuplicate: () -> Unit,
    fresh: Boolean = false, focusNow: Boolean = false, onFocused: () -> Unit = {}, advanced: Boolean = true,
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
    // 기간 안에서 이 요일들이 드는 횟수
    val count = if (from != null && to != null && from <= to && r.days.isNotEmpty()) ruleDates(r.days, from, to).count() else 0
    val chosenRooms = r.rooms.mapNotNull { id -> rooms.firstOrNull { it.id == id } }

    /** 요일·시간, 오른쪽 끝에 복제·빼기 단추(일정이 하나뿐이면 빼기 단추는 없음) */
    @Composable
    fun firstRow() {
        Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.md), verticalAlignment = Alignment.CenterVertically) {
            // 창이 좁으면 시간 입력란이 요일 아래로 내려간다.
            FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(MSSpace.xl), verticalArrangement = Arrangement.spacedBy(MSSpace.md), itemVerticalAlignment = Alignment.CenterVertically) {
                MSWeekdays(r.days, invalid = attempted && r.days.isEmpty(), modifier = Modifier.focusRequester(daysFocus)) { d -> onChange(r.copy(days = if (d in r.days) r.days - d else r.days + d)) }
                TimeRangeInputs(r.startDate, { onChange(r.copy(startDate = it)) }, r.endDate, { onChange(r.copy(endDate = it)) }, markUnparseable = attempted)
            }
            IconOnlyButton(Lucide.copy, "이 일정 복제", onDuplicate)
            if (onRemove != null) IconOnlyButton(Lucide.x, "이 일정 빼기", onRemove)
        }
    }

    /** 강의실: 고른 강의실마다 칩(여럿이면 배정 인원 칸도), 강의실 추가 메뉴, 오른쪽 끝에 횟수·정원 합계 */
    @Composable
    fun secondRow() {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(MSSpace.sm), verticalArrangement = Arrangement.spacedBy(MSSpace.sm), itemVerticalAlignment = Alignment.CenterVertically) {
            chosenRooms.forEach { room ->
                MSChip(room.name, false, {}, onRemove = { onChange(r.copy(rooms = r.rooms - room.id, people = r.people - room.id)) }, focusable = false)
                // 여러 강의실에 나눠 쓸 때 강의실마다 배정한 인원을 적는다. 비우면 사용 인원 전체와 정원을 비교한다.
                if (advanced && chosenRooms.size > 1 || r.people[room.id] != null) {
                    MSInput(
                        r.people[room.id].orEmpty(),
                        { text -> onChange(r.copy(people = text.filter(Char::isDigit).let { if (it.isEmpty()) r.people - room.id else r.people + (room.id to it) })) },
                        Modifier.width(88.dp), suffix = "명", placeholder = "배정", invalid = r.people[room.id]?.toIntOrNull() == 0,
                    )
                }
            }
            // 메뉴에는 아직 고르지 않은 강의실만 나온다.
            MenuButton("강의실", Lucide.plus, if (attempted && chosenRooms.isEmpty()) Btn.DangerWeak else Btn.Plain) { close ->
                rooms.filter { it.id !in r.rooms }.forEach { room ->
                    MSMenuItem(
                        room.name,
                        {
                            close()
                            onChange(r.copy(rooms = r.rooms + room.id))
                        },
                        trailing = if (room.id in recommended) "추천 · ${room.seatsLabel}" else room.seatsLabel,
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Txt("${count}회 × 강의실 ${chosenRooms.size}곳 · 정원 합계 ${chosenRooms.sumOf { it.usableSeats }}석", MSType.caption.tnum(), c.textSecondary)
        }
    }

    /** 기간: 따로 정하지 않았으면 ‘기간 따로 지정’ 단추, 정했으면 시작일·종료일과 ‘기본 기간으로’ 단추(새로 등록할 때만) */
    @Composable
    fun thirdRow() {
        if (period == null) {
            MSButton(
                "기간 따로 지정",
                {
                    toPeriod = true
                    onOwnPeriod()
                },
                kind = Btn.Plain,
                size = BtnSize.Sm,
            )
        } else FlowRow(horizontalArrangement = Arrangement.spacedBy(MSSpace.sm), verticalArrangement = Arrangement.spacedBy(MSSpace.sm), itemVerticalAlignment = Alignment.CenterVertically) {
            Txt(if (onBasePeriod != null) "이 일정만의 기간" else "기간", MSType.tableStrong)
            DateRangeInputs(period.first, { onChange(r.copy(sinceDate = it)) }, period.second, { onChange(r.copy(untilDate = it)) }, fromPlaceholder = "시작일", toPlaceholder = "종료일", fromInputModifier = Modifier.focusRequester(periodFocus), spacing = MSSpace.sm)
            if (onBasePeriod != null) MSButton("기본 기간으로", onBasePeriod, kind = Btn.Plain, size = BtnSize.Sm, focusable = false)
        }
    }

    MSPanel(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(MSSpace.lg), horizontalArrangement = Arrangement.spacedBy(MSSpace.lg)) {
            // 왼쪽: 줄 번호
            Column(Modifier.padding(top = MSSpace.sm), verticalArrangement = Arrangement.spacedBy(MSSpace.xs), horizontalAlignment = Alignment.CenterHorizontally) {
                Txt("${index + 1}", MSType.tableStrong, c.textSecondary)
                // 신청을 수정하면서 더한 줄. 저장하면 새 일정으로 들어간다.
                if (fresh) MSBadge("새 일정", Badge.Info)
            }
            // 오른쪽: 세 줄
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MSSpace.md)) {
                firstRow()
                secondRow()
                if (advanced || period != null) thirdRow()
            }
        }
    }
}

/** 한 달 달력(일요일 시작). 누르면 날짜를 추가하거나 이미 고른 날짜에 일정을 더 추가한다. */
@Composable
private fun MonthGrid(first: LocalDate, picked: Set<LocalDate>, onSelect: (LocalDate) -> Unit, holidays: Map<LocalDate, String> = emptyMap()) {
    val c = LocalPalette.current
    val todayDate = today()
    Column(verticalArrangement = Arrangement.spacedBy(MSSpace.xxs)) {
        Txt(monthTitle(first), MSType.tableStrong)
        WeekdayHeader(Modifier.height(32.dp), cellModifier = { Modifier.width(32.dp) })
        gridDays(first, trimTrailingWeeks = true).forEach { week ->
            Row {
                week.forEach { d ->
                    val inMonth = d.month == first.month
                    val on = d in picked
                    val holiday = holidays[d].takeIf { inMonth }
                    val cell: @Composable () -> Unit = {
                        Box(
                            Modifier.size(32.dp).padding(1.dp)
                                .thenIf(inMonth) { interactive({ onSelect(d) }, MSShape.sm, if (on) c.accent else Color.Transparent, if (on) c.accentHover else c.surfaceHover, focusable = false) }
                                .thenIf(d == todayDate && !on) { border(MSStroke.thin, c.accent, MSShape.sm) },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (inMonth) Txt("${d.day}", MSType.table.tnum(), dayTextColor(d, inMonth = true, selected = on, isHoliday = holiday != null))
                        }
                    }
                    if (holiday != null) WithTooltip("공휴일 · $holiday") { cell() } else cell()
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
private fun MenuButton(text: String, icon: ImageVector, kind: Btn, enabled: Boolean = true, items: @Composable (close: () -> Unit) -> Unit) =
    MenuTrigger(enabled = enabled, opensOnUp = false, trigger = { anchorMod, openMenu -> MSButton(text, openMenu, anchorMod, kind = kind, size = BtnSize.Sm, icon = icon, enabled = enabled) }, menu = items)