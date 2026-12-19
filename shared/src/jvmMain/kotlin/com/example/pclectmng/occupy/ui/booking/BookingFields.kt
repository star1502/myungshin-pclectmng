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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.example.pclectmng.occupy.format.today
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
    onChoosePrograms: () -> Unit,
) = with(form) {
    BasicFields(form, review.people)
    MSDivider()
    Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.lg), verticalAlignment = Alignment.CenterVertically) {
        SectionTitle("일정")
        MSSegmented(listOf("매주 반복", "날짜 지정"), mode, { mode = it })
        if (editing != null) Txt("확인 시 표시된 일정으로 저장", MSType.caption, LocalPalette.current.textSecondary)
    }
    if (mode == 0) WeeklyFields(form, rooms) else DateFields(form, rooms)
    MSDivider()
    Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
        SectionTitle("필요한 프로그램")
        Txt("(선택)", MSType.table, LocalPalette.current.textSecondary)
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(MSSpace.sm), verticalArrangement = Arrangement.spacedBy(MSSpace.sm), itemVerticalAlignment = Alignment.CenterVertically) {
        required.forEach { pid -> MSChip(programs.firstOrNull { it.id == pid }?.name ?: "삭제된 프로그램", true, {}, onRemove = { required = required - pid }) }
        MSButton("프로그램 선택", onChoosePrograms, size = BtnSize.Sm, enabled = programs.isNotEmpty())
    }
    if (required.isNotEmpty()) {
        val candidates = review.suitableRooms
        Txt("프로그램·정원 기준 추천 강의실  " + candidates.joinToString { it.name }.ifEmpty { "없음" }, MSType.table)
    }
}

@Composable
private fun BasicFields(form: BookingFormState, people: Int) = with(form) {
    val semester = form.semester
    SectionTitle("기본 정보")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(MSSpace.lg), verticalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
        val types = UsageType.entries.filter { it != UsageType.BLOCK || editing == null || editing.usageType == UsageType.BLOCK }
        MSSelect(type.label, types.map { it.label }, { type = types[it] }, Modifier.width(134.dp))
        MSSelect(semester?.name ?: "학기 선택", semesters.map { it.name }, { termId = semesters[it].id }, Modifier.width(152.dp), invalid = semester == null)
        if (type != UsageType.BLOCK) MSCheckbox(pending, { pending = !pending }, "확정 전 예약")
    }
    Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.xl)) {
        MSField("사용 이름", Modifier.weight(1f)) { MSInput(name, { name = it }, Modifier.fillMaxWidth(), invalid = name.isBlank(), placeholder = "예: 데이터베이스설계 (01분반)") }
        MSField("사용 인원", Modifier.width(120.dp), optional = true) { MSInput(headcount, form::typeHeadcount, Modifier.fillMaxWidth(), suffix = "명", invalid = headcount.isNotBlank() && people <= 0) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.xl)) {
        MSField("사용자", Modifier.weight(1f)) { MSInput(user, { user = it }, Modifier.fillMaxWidth(), invalid = user.isBlank(), placeholder = "담당 교수 등 실제 사용자") }
        MSField("사용 부서", Modifier.weight(1f), optional = true) { MSInput(dept, { dept = it }, Modifier.fillMaxWidth()) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.xl)) {
        MSField("신청서 작성자", Modifier.weight(1f), optional = true) { MSInput(applicant, { applicant = it }, Modifier.fillMaxWidth(), placeholder = "사용자와 다를 때") }
        MSField("연락처", Modifier.weight(1f), optional = true) { MSInput(contact, { contact = it }, Modifier.fillMaxWidth(), placeholder = "02-710-9312") }
    }
    MSField("메모", optional = true) { MSInput(memo, { memo = it }, Modifier.fillMaxWidth()) }
}

@Composable
private fun WeeklyFields(form: BookingFormState, rooms: List<ClassroomDTO>) = with(form) {
    val c = LocalPalette.current
    val semester = form.semester
    if (periodButtonsShown && semester != null) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
            MSButton("정규학기 적용", { applyPeriod(semester.regularStartDate, semester.regularEndDate) }, size = BtnSize.Sm)
            MSButton("계절학기 적용", { applyPeriod(semester.seasonalStartDate, semester.seasonalEndDate) }, size = BtnSize.Sm)
        }
    }
    if (editing == null) FlowRow(horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
        Txt("기본 기간", MSType.tableStrong)
        DateField(from, { from = it })
        Txt("–", MSType.table, c.textSecondary)
        DateField(to, { to = it })
    }
    rules.forEachIndexed { i, r ->
        val separate = r.from != null || r.to != null
        if (editing == null) MSCheckbox(separate, {
            updateRule(i, if (separate) r.copy(from = null, to = null) else r.copy(from = from, to = to))
        }, "일정 ${i + 1}의 기간 따로 지정")
        if (editing != null || separate) FlowRow(horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
            DateField(r.from ?: from, { updateRule(i, r.copy(from = it)) })
            DateField(r.to ?: to, { updateRule(i, r.copy(to = it)) })
        }
        RuleRow(i, r, rooms, parseDate(r.from ?: from), parseDate(r.to ?: to), onChange = { updateRule(i, it) },
            onRemove = if (rules.size > 1) ({ removeRule(i) }) else null)
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
        MSButton("일정 추가", { addRule() }, size = BtnSize.Sm, icon = Lucide.plus)
        MSButton("같은 강의실로 기간 추가", { addPeriod() }, size = BtnSize.Sm, icon = Lucide.plus)
    }
}

@Composable
private fun DateFields(form: BookingFormState, rooms: List<ClassroomDTO>) = with(form) {
    val c = LocalPalette.current
    val holidays = LocalHolidays.current
    FlowRow(Modifier.then(if (picked.isEmpty()) Modifier.border(MSStroke.thin, c.danger, MSShape.md) else Modifier).padding(MSSpace.xs),
        horizontalArrangement = Arrangement.spacedBy(MSSpace.lg)) {
        MonthGrid(month, picked, form::pick, holidays)
        MonthGrid(month.plus(1, DateTimeUnit.MONTH), picked, form::pick, holidays)
        MSButton("이전 달", { month = month.minus(1, DateTimeUnit.MONTH) }, size = BtnSize.Sm)
        MSButton("다음 달", { month = month.plus(1, DateTimeUnit.MONTH) }, size = BtnSize.Sm)
    }
    val labels = rooms.map { "${it.name} · ${it.campus.label}" }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
        Txt("템플릿 값", MSType.tableStrong)
        TimeInput(defaults.start, { defaults = defaults.copy(start = it) })
        TimeInput(defaults.end, { defaults = defaults.copy(end = it) })
        MSSelect(rooms.find { it.id == defaults.room }?.name ?: "강의실", labels, { defaults = defaults.copy(room = rooms[it].id) }, Modifier.width(160.dp))
    }
    picked.sorted().forEach { d ->
        val items = perDate.getValue(d)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
            MSButton("${d.label()} 일정 추가", { addLine(d) }, size = BtnSize.Sm, icon = Lucide.plus)
            holidays[d]?.let { MSBadge("공휴일 · $it", Badge.Danger) }
        }
        items.forEachIndexed { i, dd ->
            fun set(v: BookingDate) = updateLine(d, i, v)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
                TimeInput(dd.start, { set(dd.copy(start = it)) }, parseTime(dd.start)==null)
                TimeInput(dd.end, { set(dd.copy(end = it)) }, parseTime(dd.end).let { end -> end == null || parseTime(dd.start)?.let { it >= end } == true })
                MSSelect(rooms.find { it.id == dd.room }?.name ?: "강의실", labels, { set(dd.copy(room = rooms[it].id)) }, Modifier.width(170.dp), invalid = dd.room == null)
                MSInput(dd.people, { set(dd.copy(people = it.filter(Char::isDigit))) }, Modifier.width(96.dp), suffix = "명", placeholder = "배정 인원", invalid = dd.people.toIntOrNull() == 0)
                MSButton("빼기", { removeLine(d, i) }, size = BtnSize.Sm)
            }
        }
    }
}

@Composable
private fun RuleRow(index: Int, r: BookingRule, rooms: List<ClassroomDTO>, from: LocalDate?, to: LocalDate?, onChange: (BookingRule) -> Unit, onRemove: (() -> Unit)?) {
    val c = LocalPalette.current
    var picking by remember { mutableStateOf(false) }
    val count = if (from != null && to != null && from <= to && r.days.isNotEmpty()) {
        ruleDates(r.days, from, to).count()
    } else 0
    val chosen = r.rooms.mapNotNull { id -> rooms.firstOrNull { it.id == id } }
    MSPanel(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(MSSpace.lg), horizontalArrangement = Arrangement.spacedBy(MSSpace.lg)) {
            Txt("${index + 1}", MSType.tableStrong, c.textSecondary, Modifier.padding(top = MSSpace.sm))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MSSpace.md)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
                    MSWeekdays(r.days) { d -> onChange(r.copy(days = if (d in r.days) r.days - d else r.days + d)) }
                    Spacer(Modifier.width(MSSpace.md))
                    TimeInput(r.start, { onChange(r.copy(start = it)) }, invalid = parseTime(r.start) == null)
                    Txt("–", MSType.table, c.textSecondary)
                    TimeInput(r.end, { onChange(r.copy(end = it)) }, invalid = parseTime(r.end).let { et -> et == null || parseTime(r.start)?.let { it >= et } == true })
                    Spacer(Modifier.weight(1f))
                    if (onRemove != null) MSButton(null, onRemove, kind = Btn.Quiet, size = BtnSize.Sm, icon = Lucide.x, tooltip = "이 일정 빼기")
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(MSSpace.sm), verticalArrangement = Arrangement.spacedBy(MSSpace.sm), itemVerticalAlignment = Alignment.CenterVertically) {
                    chosen.forEach { room ->
                        MSChip(room.name, false, {}, onRemove = { onChange(r.copy(rooms = r.rooms - room.id, people = r.people - room.id)) })
                        // 여러 강의실에 나눠 쓸 때 강의실마다 배정한 인원을 적는다. 비우면 사용 인원 전체와 정원을 비교한다.
                        if (chosen.size > 1 || r.people[room.id] != null) {
                            MSInput(
                                r.people[room.id].orEmpty(),
                                { text -> onChange(r.copy(people = text.filter(Char::isDigit).let { if (it.isEmpty()) r.people - room.id else r.people + (room.id to it) })) },
                                Modifier.width(88.dp), suffix = "명", placeholder = "배정", invalid = r.people[room.id]?.toIntOrNull() == 0,
                            )
                        }
                    }
                    Box {
                        MSButton("강의실", { picking = true }, kind = if (chosen.isEmpty()) Btn.DangerWeak else Btn.Plain, size = BtnSize.Sm, icon = Lucide.plus)
                        MSMenu(picking, { picking = false }, Alignment.TopStart) {
                            rooms.filter { it.id !in r.rooms }.forEach { room ->
                                MSMenuItem(room.name, { picking = false; onChange(r.copy(rooms = r.rooms + room.id)) }, trailing = room.seatsLabel)
                            }
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Txt("${count}회 × 강의실 ${chosen.size}곳 · 정원 합계 ${chosen.sumOf { it.usableSeats }}석", MSType.caption.tnum(), c.textSecondary)
                }
            }
        }
    }
}

/** 한 달 달력. 누르면 날짜를 고르거나 뺀다. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MonthGrid(first: LocalDate, picked: Set<LocalDate>, onToggle: (LocalDate) -> Unit, holidays: Map<LocalDate, String> = emptyMap()) {
    val c = LocalPalette.current
    val start = first.minus(first.dayOfWeek.isoDayNumber - 1, DateTimeUnit.DAY)
    val todayDate = today()
    Column(verticalArrangement = Arrangement.spacedBy(MSSpace.xxs)) {
        Txt("${first.year}년 ${first.month.number}월", MSType.tableStrong)
        Row { DayOfWeek.entries.forEach { Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) { Txt(dayName(it), MSType.caption, c.textSecondary) } } }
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
                                .then(if (inMonth) Modifier.interactive({ onToggle(d) }, MSShape.sm, if (on) c.accent else Color.Transparent, if (on) c.accentHover else c.surfaceHover) else Modifier)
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
