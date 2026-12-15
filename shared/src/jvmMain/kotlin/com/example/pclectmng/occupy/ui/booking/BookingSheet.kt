package com.example.pclectmng.occupy.ui.booking

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.db.entity.ClassroomId
import com.example.pclectmng.occupy.DTO.ConflictDTO
import com.example.pclectmng.occupy.db.entity.ProgramId
import com.example.pclectmng.occupy.DTO.RoomOccupancyDTO
import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.db.entity.RoomUsageId
import com.example.pclectmng.occupy.db.entity.UsageType
import com.example.pclectmng.occupy.db.entity.firstOnOrAfter
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.common.Btn
import com.example.pclectmng.occupy.ui.common.BtnSize
import com.example.pclectmng.occupy.ui.common.ConflictCard
import com.example.pclectmng.occupy.ui.common.CrBannerText
import com.example.pclectmng.occupy.ui.common.CrButton
import com.example.pclectmng.occupy.ui.common.CrCheckbox
import com.example.pclectmng.occupy.ui.common.CrChip
import com.example.pclectmng.occupy.ui.common.CrDivider
import com.example.pclectmng.occupy.ui.common.CrField
import com.example.pclectmng.occupy.ui.common.CrInput
import com.example.pclectmng.occupy.ui.common.CrMenu
import com.example.pclectmng.occupy.ui.common.CrMenuItem
import com.example.pclectmng.occupy.ui.common.CrModal
import com.example.pclectmng.occupy.ui.common.CrPanel
import com.example.pclectmng.occupy.ui.common.CrSegmented
import com.example.pclectmng.occupy.ui.common.CrSelect
import com.example.pclectmng.occupy.ui.common.CrType
import com.example.pclectmng.occupy.ui.common.CrWeekdays
import com.example.pclectmng.occupy.ui.common.HelpText
import com.example.pclectmng.occupy.ui.common.LocalPalette
import com.example.pclectmng.occupy.ui.common.Lucide
import com.example.pclectmng.occupy.ui.common.SectionTitle
import com.example.pclectmng.occupy.ui.common.TimeInput
import com.example.pclectmng.occupy.ui.common.Tone
import com.example.pclectmng.occupy.ui.common.Txt
import com.example.pclectmng.occupy.ui.common.dayName
import com.example.pclectmng.occupy.ui.common.hm
import com.example.pclectmng.occupy.ui.common.input
import com.example.pclectmng.occupy.ui.common.interactive
import com.example.pclectmng.occupy.ui.common.kindOf
import com.example.pclectmng.occupy.ui.common.label
import com.example.pclectmng.occupy.ui.common.parseDate
import com.example.pclectmng.occupy.ui.common.parseTime
import com.example.pclectmng.occupy.ui.common.period
import com.example.pclectmng.occupy.ui.common.quoted
import com.example.pclectmng.occupy.ui.common.semesterOf
import com.example.pclectmng.occupy.ui.common.short
import com.example.pclectmng.occupy.ui.common.termLabel
import com.example.pclectmng.occupy.ui.common.tnum
import com.example.pclectmng.occupy.ui.common.today
import com.example.pclectmng.occupy.ui.common.withJosa
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.number
import kotlinx.datetime.plus

private data class RuleDraft(
    val days: Set<DayOfWeek> = emptySet(),
    val start: String = "09:00",
    val end: String = "10:15",
    val rooms: List<ClassroomId> = emptyList(),
)

private data class DateDraft(val start: String, val end: String, val room: ClassroomId?)

/** 사용 등록 — 매주 반복(강의실 여러 곳) 또는 날짜 지정(부정기). 오른쪽에 등록 결과와 중복을 미리 보여 준다. */
@Composable
fun BookingSheet(s: AppState, rooms: List<ClassroomDTO>) {
    val c = LocalPalette.current
    val semesters = remember { s.db.semesters() }
    val programs = remember { s.db.programs() }
    val current = semesterOf(semesters, s.day) ?: semesters.firstOrNull()

    var type by remember { mutableStateOf(UsageType.REGULAR_CLASS) }
    var pending by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var headcount by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var dept by remember { mutableStateOf("") }
    var contact by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf(0) }
    var from by remember { mutableStateOf((current?.regularStartDate ?: today()).input()) }
    var to by remember { mutableStateOf((current?.regularEndDate ?: today()).input()) }
    var rules by remember { mutableStateOf(listOf(RuleDraft(rooms = listOfNotNull(s.roomId)))) }
    var picked by remember { mutableStateOf(setOf<LocalDate>()) }
    var defaults by remember { mutableStateOf(DateDraft("10:00", "12:00", s.roomId)) }
    var perDate by remember { mutableStateOf(mapOf<LocalDate, DateDraft>()) }
    var month by remember { mutableStateOf(s.day.minus(s.day.day - 1, DateTimeUnit.DAY)) }
    var required by remember { mutableStateOf(setOf<ProgramId>()) }
    var reason by remember { mutableStateOf("") }

    // ---- 입력 → 일정 목록 + 고칠 곳 ----
    val problems = mutableListOf<String>()
    val occupancies = mutableListOf<RoomOccupancyDTO>()
    fun add(day: DayOfWeek, a: LocalDate, b: LocalDate, room: ClassroomId, st: kotlinx.datetime.LocalTime, et: kotlinx.datetime.LocalTime) {
        runCatching { RoomOccupancyDTO(usageId = RoomUsageId(0), dayOfWeek = day, startDate = a, endDate = b, classroomId = room, startTime = st, endTime = et, deltas = emptyList()) }
            .onSuccess { occupancies += it }.onFailure { problems += it.message.orEmpty() }
    }
    if (mode == 0) {
        val f = parseDate(from)
        val t = parseDate(to)
        when {
            f == null || t == null -> problems += "기간을 2026. 9. 1. 꼴로 써 주세요."
            f > t -> problems += "기간의 끝을 시작(${f.short()}) 뒤로 정해 주세요."
        }
        rules.forEachIndexed { i, r ->
            val st = parseTime(r.start)
            val et = parseTime(r.end)
            when {
                r.days.isEmpty() -> problems += "일정 ${i + 1}의 요일을 골라 주세요."
                st == null || et == null -> problems += "일정 ${i + 1}의 시간을 10:30 꼴로 써 주세요."
                st >= et -> problems += "일정 ${i + 1}의 종료 시간을 시작 시간(${st.hm()}) 뒤로 정해 주세요."
                r.rooms.isEmpty() -> problems += "일정 ${i + 1}의 강의실을 골라 주세요."
                f != null && t != null && f <= t -> r.days.sorted().forEach { d ->
                    if (firstOnOrAfter(f, d) > t) problems += "${period(f, t)}에는 ${dayName(d)}요일이 없어요. 기간을 늘리거나 요일을 바꿔 주세요."
                    else r.rooms.forEach { room -> add(d, f, t, room, st, et) }
                }
            }
        }
    } else {
        if (picked.isEmpty()) problems += "달력에서 날짜를 골라 주세요."
        picked.sorted().forEach { d ->
            val dd = perDate[d] ?: defaults
            val st = parseTime(dd.start)
            val et = parseTime(dd.end)
            when {
                st == null || et == null -> problems += "${d.label()}의 시간을 10:30 꼴로 써 주세요."
                st >= et -> problems += "${d.label()}의 종료 시간을 시작 시간(${st.hm()}) 뒤로 정해 주세요."
                dd.room == null -> problems += "${d.label()}의 강의실을 골라 주세요."
                else -> add(d.dayOfWeek, d, d, dd.room, st, et)
            }
        }
    }
    val start = occupancies.minOfOrNull { it.startDate }
    val end = occupancies.maxOfOrNull { it.endDate }
    val semester = start?.let { semesterOf(semesters, it) } ?: current
    if (semester == null) problems += "학기가 없어요. 설정의 ‘학기’에서 학기를 먼저 만들어 주세요."
    if (name.isBlank()) problems += "사용 이름을 써 주세요."
    if ((headcount.toIntOrNull() ?: 0) <= 0) problems += "사용 인원을 숫자로 써 주세요."
    if (user.isBlank()) problems += "사용자를 써 주세요."

    val total = occupancies.sumOf { it.occurrenceDates().count() }
    val conflicts: List<ConflictDTO> = remember(occupancies.toList(), semester?.id, type, pending, s.revision) {
        if (semester == null || start == null || end == null) emptyList()
        else s.db.previewUsageConflicts(
            RoomUsageDTO(
                usageType = type, isPending = pending, semesterId = semester.id, appliedOn = today(), headcount = 1, usageName = "미리보기", userName = "미리보기",
                startDate = start, endDate = end, roomOccupancies = occupancies.toList(), usingPrograms = emptyList(),
            ),
        )
    }
    val conflictOthers = remember(conflicts) {
        conflicts.groupBy { cf -> s.db.findUsage(cf.usageId1) ?: s.db.findUsage(cf.usageId2) }
    }
    val people = headcount.toIntOrNull() ?: 0
    val usedRooms = occupancies.map { it.classroomId }.distinct().mapNotNull { id -> rooms.firstOrNull { it.id == id } }
    val notes = buildList {
        usedRooms.filter { people > it.capacity }.forEach { add("사용 인원이 ${it.name} 정원 ${it.capacity}석보다 ${people - it.capacity}명 많아요.") }
        usedRooms.forEach { r ->
            required.filter { pid -> r.programs.none { it.id == pid } }.forEach { pid ->
                add("${r.name}에 ${withJosa(programs.first { it.id == pid }.name, "이", "가")} 없어요.")
            }
        }
        if (type == UsageType.REGULAR_CLASS && semester != null && start != null && end != null &&
            (start < semester.regularStartDate || end > semester.regularEndDate)
        ) add("정규수업이 정규학기(${period(semester.regularStartDate, semester.regularEndDate)}) 밖으로 나가요.")
    }
    val canSave = problems.isEmpty() && (conflicts.isEmpty() || reason.isNotBlank())

    fun register() {
        if (!canSave || semester == null || start == null || end == null) return
        val usage = RoomUsageDTO(
            usageType = type, isPending = pending, semesterId = semester.id, appliedOn = today(),
            headcount = people, usageName = name.trim(), userName = user.trim(),
            department = dept.trim().ifEmpty { null }, userContact = contact.trim().ifEmpty { null },
            startDate = start, endDate = end,
            roomOccupancies = occupancies.toList(), usingPrograms = programs.filter { it.id in required },
        )
        val result = s.save("‘${usage.usageName}’ 사용 ${total}회가 등록됐어요") {
            createUsage(usage, reason.trim().ifEmpty { null })
        }
        if (result != null && result.isEmpty()) {
            s.sheet = null
            s.day = start
        }
    }

    CrModal(
        1120.dp,
        Modifier.onPreviewKeyEvent { e ->
            if (e.type == KeyEventType.KeyDown && e.key == Key.Enter && (e.isCtrlPressed || e.isMetaPressed)) {
                register()
                true
            } else false
        },
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Txt("사용 등록", CrType.title2)
            CrSegmented(UsageType.entries.map { it.label }, UsageType.entries.indexOf(type), { type = UsageType.entries[it] })
            CrCheckbox(pending, { pending = !pending }, "확정 전 예약으로 두기")
            Spacer(Modifier.weight(1f))
            Txt("Esc 닫기 · Ctrl+Enter 등록", CrType.caption, c.textSecondary)
        }
        CrDivider(color = c.line)
        Row(Modifier.weight(1f)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                SectionTitle("기본 정보")
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    CrField("사용 이름", Modifier.weight(1f)) { CrInput(name, { name = it }, Modifier.fillMaxWidth(), placeholder = "예: 데이터베이스설계 (01분반)") }
                    CrField("사용 인원", Modifier.width(120.dp)) { CrInput(headcount, { headcount = it.filter(Char::isDigit) }, Modifier.fillMaxWidth(), suffix = "명") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    CrField("사용자", Modifier.weight(1f)) { CrInput(user, { user = it }, Modifier.fillMaxWidth()) }
                    CrField("사용 부서", Modifier.weight(1f), optional = true) { CrInput(dept, { dept = it }, Modifier.fillMaxWidth()) }
                    CrField("연락처", Modifier.weight(1f), optional = true) { CrInput(contact, { contact = it }, Modifier.fillMaxWidth(), placeholder = "02-710-9312") }
                }
                CrDivider()
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle("일정")
                    CrSegmented(listOf("매주 반복", "날짜 지정"), mode, { mode = it })
                    if (mode == 1) Txt("반복되지 않는 날짜를 하나씩 골라 주세요", CrType.caption, c.textSecondary)
                }
                if (mode == 0) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Txt("기간", CrType.tableStrong, modifier = Modifier.width(36.dp))
                        CrInput(from, { from = it }, Modifier.width(150.dp), invalid = parseDate(from) == null)
                        Txt("–", CrType.table, c.textSecondary)
                        CrInput(to, { to = it }, Modifier.width(150.dp), invalid = parseDate(to) == null)
                        parseDate(from)?.let { Txt(termLabel(semesterOf(semesters, it), it), CrType.caption, c.textSecondary) }
                    }
                    rules.forEachIndexed { i, r ->
                        RuleRow(i, r, rooms, parseDate(from), parseDate(to), onChange = { nr -> rules = rules.toMutableList().also { it[i] = nr } }, onRemove = if (rules.size > 1) ({ rules = rules.filterIndexed { j, _ -> j != i } }) else null)
                    }
                    CrButton("일정 추가", { rules = rules + RuleDraft(rooms = rules.last().rooms) }, size = BtnSize.Sm, icon = Lucide.plus)
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        MonthGrid(month, picked) { d -> picked = if (d in picked) picked - d else picked + d }
                        MonthGrid(month.plus(1, DateTimeUnit.MONTH), picked) { d -> picked = if (d in picked) picked - d else picked + d }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            CrButton(null, { month = month.minus(1, DateTimeUnit.MONTH) }, size = BtnSize.Sm, icon = Lucide.chevronLeft, tooltip = "이전 달")
                            CrButton(null, { month = month.plus(1, DateTimeUnit.MONTH) }, size = BtnSize.Sm, icon = Lucide.chevronRight, tooltip = "다음 달")
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Txt("기본값", CrType.tableStrong)
                        TimeInput(defaults.start, { defaults = defaults.copy(start = it) })
                        Txt("–", CrType.table, c.textSecondary)
                        TimeInput(defaults.end, { defaults = defaults.copy(end = it) })
                        CrSelect(rooms.firstOrNull { it.id == defaults.room }?.name ?: "강의실", rooms.map { it.name }, { defaults = defaults.copy(room = rooms[it].id) }, Modifier.width(200.dp))
                        Txt("새로 고른 날짜에는 이 값이 들어가요", CrType.caption, c.textSecondary)
                    }
                    picked.sorted().forEach { d ->
                        val dd = perDate[d] ?: defaults
                        fun set(v: DateDraft) { perDate = perDate + (d to v) }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Txt(d.label(), CrType.tableStrong.tnum(), modifier = Modifier.width(130.dp))
                            TimeInput(dd.start, { set(dd.copy(start = it)) })
                            Txt("–", CrType.table, c.textSecondary)
                            TimeInput(dd.end, { set(dd.copy(end = it)) }, invalid = parseTime(dd.start)?.let { st -> parseTime(dd.end)?.let { it <= st } } ?: false)
                            CrSelect(rooms.firstOrNull { it.id == dd.room }?.name ?: "강의실", rooms.map { it.name }, { set(dd.copy(room = rooms[it].id)) }, Modifier.width(200.dp))
                            CrButton(null, { picked = picked - d; perDate = perDate - d }, kind = Btn.Quiet, size = BtnSize.Sm, icon = Lucide.x, tooltip = "이 날짜 빼기")
                        }
                    }
                }
                CrDivider()
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SectionTitle("필요한 프로그램")
                    Txt("(선택)", CrType.table, c.textSecondary)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                    required.forEach { pid -> CrChip(programs.first { it.id == pid }.name, true, {}, onRemove = { required = required - pid }) }
                    val rest = programs.filter { it.id !in required }
                    if (rest.isNotEmpty()) CrSelect("프로그램 더하기", rest.map { it.name }, { required = required + rest[it].id }, Modifier.width(200.dp))
                    else if (programs.isEmpty()) Txt("등록된 프로그램이 없어요. 설정의 ‘프로그램’에서 추가할 수 있어요.", CrType.caption, c.textSecondary)
                }
            }
            // 오른쪽: 등록 결과
            Column(
                Modifier.width(380.dp).fillMaxHeight().background(c.surfaceWindow)
                    .drawBehind { drawLine(c.line, Offset(0f, 0f), Offset(0f, size.height), 1f) }
                    .verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Txt("등록 결과", CrType.caption, c.textSecondary)
                    Txt("${total}회 · 일정 ${occupancies.size}개", CrType.title2.tnum())
                    if (start != null && end != null) Txt("${period(start, end)} · 강의실 ${usedRooms.size}곳", CrType.table.tnum(), c.textSecondary)
                }
                if (problems.isNotEmpty()) {
                    Txt("고칠 곳 · ${problems.size}", CrType.caption, c.textSecondary)
                    problems.distinct().forEach { CrBannerText(Tone.Danger, it) }
                }
                if (conflicts.isNotEmpty()) {
                    Txt("확인할 중복 · ${conflictOthers.size}", CrType.caption, c.textSecondary)
                    conflictOthers.forEach { (other, list) ->
                        val title = if (other == null) "새 일정끼리 ${list.size}회 겹쳐요"
                        else "이 사용이 ${quoted(other.usageName, "과", "와")} ${list.map { it.date }.distinct().size}회 겹쳐요"
                        ConflictCard(title) {
                            Txt(list.map { it.date }.distinct().sorted().take(4).joinToString(", ") { it.short() }, CrType.table.tnum())
                            other?.let { Txt("${kindOf(it.usageType, it.isPending).tag} · ${listOfNotNull(it.userName, it.department).joinToString(" · ")}", CrType.table, c.textSecondary) }
                        }
                    }
                    CrField("사유를 쓰고 그대로 두기", help = "사유를 쓰면 등록 버튼이 켜지고, 사유는 중복 기록으로 남아요.") {
                        CrInput(reason, { reason = it }, Modifier.fillMaxWidth(), placeholder = "예: 담당 교수 협의 완료")
                    }
                } else if (problems.isEmpty()) {
                    CrBannerText(Tone.Info, "겹치는 사용이 없어요.")
                }
                if (notes.isNotEmpty()) {
                    Txt("알아 두세요 · ${notes.size}", CrType.caption, c.textSecondary)
                    notes.forEach { CrBannerText(Tone.Warning, it) }
                    Txt("‘알아 두세요’ 항목이 있어도 등록할 수 있어요.", CrType.caption, c.textSecondary)
                }
            }
        }
        CrDivider()
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when {
                problems.isNotEmpty() -> HelpText("고칠 곳 ${problems.distinct().size}군데를 고치면 등록 버튼이 켜져요", c.danger, Lucide.circleAlert)
                conflicts.isNotEmpty() && reason.isBlank() -> HelpText("중복에 사유를 쓰면 등록 버튼이 켜져요", c.warningText, Lucide.triangleAlert)
            }
            Spacer(Modifier.weight(1f))
            CrButton("닫기", { s.sheet = null }, size = BtnSize.Lg)
            CrButton("${total}회 등록", { register() }, kind = Btn.Primary, size = BtnSize.Lg, enabled = canSave)
        }
    }
}

@Composable
private fun RuleRow(index: Int, r: RuleDraft, rooms: List<ClassroomDTO>, from: LocalDate?, to: LocalDate?, onChange: (RuleDraft) -> Unit, onRemove: (() -> Unit)?) {
    val c = LocalPalette.current
    var picking by remember { mutableStateOf(false) }
    val count = if (from != null && to != null && from <= to) r.days.sumOf { d ->
        generateSequence(firstOnOrAfter(from, d)) { it.plus(7, DateTimeUnit.DAY) }.takeWhile { it <= to }.count()
    } else 0
    val chosen = r.rooms.mapNotNull { id -> rooms.firstOrNull { it.id == id } }
    CrPanel(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Txt("${index + 1}", CrType.tableStrong, c.textSecondary, Modifier.padding(top = 6.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CrWeekdays(r.days) { d -> onChange(r.copy(days = if (d in r.days) r.days - d else r.days + d)) }
                    Spacer(Modifier.width(8.dp))
                    TimeInput(r.start, { onChange(r.copy(start = it)) }, invalid = parseTime(r.start) == null)
                    Txt("–", CrType.table, c.textSecondary)
                    TimeInput(r.end, { onChange(r.copy(end = it)) }, invalid = parseTime(r.end).let { et -> et == null || parseTime(r.start)?.let { it >= et } == true })
                    Spacer(Modifier.weight(1f))
                    if (onRemove != null) CrButton(null, onRemove, kind = Btn.Quiet, size = BtnSize.Sm, icon = Lucide.x, tooltip = "이 일정 빼기")
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                    chosen.forEach { room -> CrChip(room.name, false, {}, onRemove = { onChange(r.copy(rooms = r.rooms - room.id)) }) }
                    Box {
                        CrButton("강의실", { picking = true }, kind = Btn.Plain, size = BtnSize.Sm, icon = Lucide.plus)
                        CrMenu(picking, { picking = false }, Alignment.TopStart) {
                            rooms.filter { it.id !in r.rooms }.forEach { room ->
                                CrMenuItem(room.name, { picking = false; onChange(r.copy(rooms = r.rooms + room.id)) }, trailing = "${room.capacity}석")
                            }
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Txt("${count}회 × 강의실 ${chosen.size}곳 · 정원 합계 ${chosen.sumOf { it.capacity }}석", CrType.caption.tnum(), c.textSecondary)
                }
            }
        }
    }
}

/** 한 달 달력. 누르면 날짜를 고르거나 뺀다. */
@Composable
private fun MonthGrid(first: LocalDate, picked: Set<LocalDate>, onToggle: (LocalDate) -> Unit) {
    val c = LocalPalette.current
    val start = first.minus(first.dayOfWeek.isoDayNumber - 1, DateTimeUnit.DAY)
    val todayDate = today()
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Txt("${first.year}년 ${first.month.number}월", CrType.tableStrong)
        Row { DayOfWeek.entries.forEach { Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) { Txt(dayName(it), CrType.caption, c.textSecondary) } } }
        for (week in 0 until 6) {
            val weekStart = start.plus(week * 7, DateTimeUnit.DAY)
            if (week > 0 && weekStart.month != first.month) break
            Row {
                for (i in 0 until 7) {
                    val d = weekStart.plus(i, DateTimeUnit.DAY)
                    val inMonth = d.month == first.month
                    val on = d in picked
                    Box(
                        Modifier.size(32.dp).padding(1.dp)
                            .then(if (inMonth) Modifier.interactive({ onToggle(d) }, RoundedCornerShape(4.dp), if (on) c.accent else Color.Transparent, if (on) c.accentHover else c.surfaceHover) else Modifier)
                            .then(if (d == todayDate && !on) Modifier.border(1.dp, c.accent, RoundedCornerShape(4.dp)) else Modifier),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (inMonth) Txt("${d.day}", CrType.table.tnum(), if (on) c.textOnAccent else if (d.dayOfWeek == DayOfWeek.SUNDAY) c.danger else c.text)
                    }
                }
            }
        }
    }
}
