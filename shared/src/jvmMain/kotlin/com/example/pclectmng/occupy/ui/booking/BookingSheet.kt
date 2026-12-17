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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
import com.example.pclectmng.occupy.ui.common.DateField
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.common.Btn
import com.example.pclectmng.occupy.ui.common.BtnSize
import com.example.pclectmng.occupy.ui.common.ConflictCard
import com.example.pclectmng.occupy.ui.common.MSBannerText
import com.example.pclectmng.occupy.ui.common.MSButton
import com.example.pclectmng.occupy.ui.common.MSCheckbox
import com.example.pclectmng.occupy.ui.common.MSDialog
import com.example.pclectmng.occupy.ui.common.MSChip
import com.example.pclectmng.occupy.ui.common.MSDivider
import com.example.pclectmng.occupy.ui.common.MSField
import com.example.pclectmng.occupy.ui.common.MSInput
import com.example.pclectmng.occupy.ui.common.MSMenu
import com.example.pclectmng.occupy.ui.common.MSMenuItem
import com.example.pclectmng.occupy.ui.common.MSModal
import com.example.pclectmng.occupy.ui.common.MSPanel
import com.example.pclectmng.occupy.ui.common.MSSegmented
import com.example.pclectmng.occupy.ui.common.MSSelect
import com.example.pclectmng.occupy.ui.common.MSType
import com.example.pclectmng.occupy.ui.common.MSWeekdays
import com.example.pclectmng.occupy.ui.common.HelpText
import com.example.pclectmng.occupy.ui.common.Ic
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
import com.example.pclectmng.occupy.ui.common.timeRange
import com.example.pclectmng.occupy.ui.common.tnum
import com.example.pclectmng.occupy.ui.common.today
import com.example.pclectmng.occupy.ui.common.withJosa
import com.example.pclectmng.occupy.ui.onForeignKey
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
fun BookingSheet(appState: AppState, rooms: List<ClassroomDTO>) {
    val c = LocalPalette.current
    val semesters = remember { appState.db.semesters() }
    val programs = remember { appState.db.programs() }
    val current = semesterOf(semesters, appState.day) ?: semesters.firstOrNull()

    var termId by remember { mutableStateOf(current?.id) }
    var type by remember { mutableStateOf(UsageType.REGULAR_CLASS) }
    var pending by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var headcount by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var dept by remember { mutableStateOf("") }
    var contact by remember { mutableStateOf("") }
    var memo by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf(0) }
    var from by remember { mutableStateOf((current?.regularStartDate ?: today()).input()) }
    var to by remember { mutableStateOf((current?.regularEndDate ?: today()).input()) }
    var rules by remember { mutableStateOf(listOf(RuleDraft(rooms = listOfNotNull(appState.roomId)))) }
    var picked by remember { mutableStateOf(setOf<LocalDate>()) }
    var defaults by remember { mutableStateOf(DateDraft("10:00", "12:00", appState.roomId)) }
    var perDate by remember { mutableStateOf(mapOf<LocalDate, DateDraft>()) }
    var month by remember { mutableStateOf(appState.day.minus(appState.day.day - 1, DateTimeUnit.DAY)) }
    var required by remember { mutableStateOf(setOf<ProgramId>()) }
    var choosingPrograms by remember { mutableStateOf(false) }
    var reason by remember { mutableStateOf("") }

    // ---- 입력 → 일정 목록 + 고칠 곳 ----
    val problems = mutableListOf<String>()
    val occupancies = mutableListOf<RoomOccupancyDTO>()
    val occupancyLabels = mutableListOf<String>()
    fun add(days: Set<DayOfWeek>, a: LocalDate, b: LocalDate, room: ClassroomId, st: kotlinx.datetime.LocalTime, et: kotlinx.datetime.LocalTime, label: String) {
        runCatching { RoomOccupancyDTO(usageId = RoomUsageId(0), days = days, startDate = a, endDate = b, classroomId = room, startTime = st, endTime = et, deltas = emptyList()) }
            .onSuccess { occupancies += it; occupancyLabels += label }.onFailure { problems += it.message.orEmpty() }
    }
    if (mode == 0) {
        val f = parseDate(from)
        val t = parseDate(to)
        when {
            f == null || t == null -> problems += "기간은 2026. 9. 1. 꼴로 입력 필요."
            f > t -> problems += "기간의 끝은 시작(${f.short()}) 이후여야 함."
        }
        rules.forEachIndexed { i, r ->
            val st = parseTime(r.start)
            val et = parseTime(r.end)
            when {
                r.days.isEmpty() -> problems += "일정 ${i + 1}의 요일을 하나 이상 선택 필요."
                st == null || et == null -> problems += "일정 ${i + 1}의 시작·종료 시간을 입력하세요. 예시 09, 0930"
                st >= et -> problems += "일정 ${i + 1}의 종료 시간은 시작 시간(${st.hm()}) 이후여야 함."
                r.rooms.isEmpty() -> problems += "일정 ${i + 1}의 강의실 선택 필요."
                f != null && t != null && f <= t -> {
                    // 고른 요일은 강의실마다 한 세부내역(매주 화·목)으로 넣는다
                    val missing = r.days.sorted().filter { firstOnOrAfter(f, it) > t }
                    if (missing.isNotEmpty()) problems += "${period(f, t)}에 ${missing.joinToString("·") { dayName(it) }}요일 없음. 기간을 늘리거나 요일 변경 필요."
                    else r.rooms.forEach { room -> add(r.days, f, t, room, st, et, "일정 ${i + 1}") }
                }
            }
        }
    } else {
        if (picked.isEmpty()) problems += "달력에서 날짜 선택 필요."
        picked.sorted().forEach { d ->
            val dd = perDate[d] ?: defaults
            val st = parseTime(dd.start)
            val et = parseTime(dd.end)
            when {
                st == null || et == null -> problems += "${d.label()}의 시작·종료 시간을 입력하세요. 예시 09, 0930"
                st >= et -> problems += "${d.label()}의 종료 시간은 시작 시간(${st.hm()}) 이후여야 함."
                dd.room == null -> problems += "${d.label()}의 강의실 선택 필요."
                else -> add(setOf(d.dayOfWeek), d, d, dd.room, st, et, d.label())
            }
        }
    }
    val start = occupancies.minOfOrNull { it.startDate }
    val end = occupancies.maxOfOrNull { it.endDate }
    val semester = semesters.find { it.id == termId }
    if (semester == null) problems += "학기 없음. 설정의 ‘학기’에서 학기 추가 필요."
    if (name.isBlank()) problems += "사용 이름 입력 필요."
    if ((headcount.toIntOrNull() ?: 0) <= 0) problems += "사용 인원은 숫자로 입력 필요."
    if (user.isBlank()) problems += "사용자 입력 필요."

    val total = occupancies.sumOf { it.occurrenceDates().count() }
    val conflicts: List<ConflictDTO> = remember(occupancies.toList(), semester?.id, type, pending, appState.revision) {
        if (semester == null || start == null || end == null) emptyList()
        else appState.db.previewUsageConflicts(
            RoomUsageDTO(
                usageType = type, isPending = pending && type != UsageType.BLOCK, semesterId = semester.id, appliedOn = today(), headcount = 1, usageName = "미리보기", userName = "미리보기",
                startDate = start, endDate = end, roomOccupancies = occupancies.toList(), usingPrograms = emptyList(),
            ),
        )
    }
    val conflictOthers = remember(conflicts) {
        conflicts.groupBy { cf -> appState.db.findUsage(cf.usageId1) ?: appState.db.findUsage(cf.usageId2) }
    }
    val people = headcount.toIntOrNull() ?: 0
    val usedRooms = occupancies.map { it.classroomId }.distinct().mapNotNull { id -> rooms.firstOrNull { it.id == id } }
    val notes = buildList {
        usedRooms.filter { people > it.capacity }.forEach { add("사용 인원이 ${it.name} 정원 (${it.capacity})명을 초과합니다.") }
        usedRooms.forEach { r ->
            required.filter { pid -> r.programs.none { it.id == pid } }.forEach { pid ->
                add("${r.name}에는 ${withJosa(programs.first { it.id == pid }.name, "이", "가")} 설치되지 않았습니다.")
            }
        }
        if (type == UsageType.REGULAR_CLASS && semester != null && start != null && end != null &&
            (start < semester.regularStartDate || end > semester.regularEndDate) && (start < semester.seasonalStartDate || end > semester.seasonalEndDate)
        ) add("정규수업이 지정한 학기 기간을 벗어납니다.")
    }
    // 입력 오류는 등록 버튼을 끄고, 중복은 등록을 누를 때 '처리하지 않은 중복' 경고 창으로 사유를 받는다.
    val canSave = problems.isEmpty()
    var warn by remember { mutableStateOf(false) }

    /** 미리 본 중복에서 새 일정 쪽의 이름표 ('일정 2', '12월 28일 (월)') */
    fun newSide(cf: ConflictDTO, other: RoomUsageDTO?): List<String> = listOfNotNull(
        (cf.startTime1 to cf.endTime1).takeIf { other == null || cf.usageId1 != other.id },
        (cf.startTime2 to cf.endTime2).takeIf { other == null || cf.usageId2 != other.id },
    ).mapNotNull { (st, et) ->
        occupancies.indexOfFirst { it.classroomId == cf.classroomId && it.occursOn(cf.date) && it.startTime == st && it.endTime == et }
            .takeIf { it >= 0 }?.let { occupancyLabels[it] }
    }.distinct()

    fun register() {
        if (!canSave || semester == null || start == null || end == null) return
        if (conflicts.isNotEmpty() && reason.isBlank()) return
        val usage = RoomUsageDTO(
            memo = memo.trim().ifEmpty { null },
            usageType = type, isPending = pending && type != UsageType.BLOCK, semesterId = semester.id, appliedOn = today(),
            headcount = people, usageName = name.trim(), userName = user.trim(),
            department = dept.trim().ifEmpty { null }, userContact = contact.trim().ifEmpty { null },
            startDate = start, endDate = end,
            roomOccupancies = occupancies.toList(), usingPrograms = programs.filter { it.id in required },
        )
        val result = appState.save("‘${usage.usageName}’ 사용 ${total}회가 등록됨", onError = onForeignKey("다른 인스턴스에서 이 학기/강의실/프로그램을 삭제하여 사용 등록할 수 없습니다.")) {
            createUsage(usage, reason.trim().ifEmpty { null })
        }
        if (result != null && result.isEmpty()) {
            appState.sheet = null
            appState.day = start
        }
    }

    fun submit() {
        if (!canSave || choosingPrograms || warn) return
        if (conflicts.isNotEmpty()) warn = true else register()
    }

    MSModal(
        1120.dp,
        Modifier.onPreviewKeyEvent { e ->
            if (e.type == KeyEventType.KeyDown && e.key == Key.Enter && (e.isCtrlPressed || e.isMetaPressed)) {
                submit()
                true
            } else false
        },
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Txt("사용 등록", MSType.title2)
            Spacer(Modifier.weight(1f))
            Txt("Esc 닫기 · Ctrl+Enter 등록", MSType.caption, c.textSecondary)
        }
        MSDivider(color = c.line)
        Row(Modifier.weight(1f)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                SectionTitle("기본 정보")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MSSelect(type.label, UsageType.entries.map { it.label }, { type = UsageType.entries[it] }, Modifier.width(134.dp))
                    MSSelect(semester?.name ?: "학기 선택", semesters.map { it.name }, { termId = semesters[it].id }, Modifier.width(152.dp), invalid = semester == null)
                    if (type != UsageType.BLOCK) MSCheckbox(pending, { pending = !pending }, "확정 전 예약")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    MSField("사용 이름", Modifier.weight(1f)) { MSInput(name, { name = it }, Modifier.fillMaxWidth(), placeholder = "예: 데이터베이스설계 (01분반)") }
                    MSField("사용 인원", Modifier.width(120.dp)) { MSInput(headcount, { headcount = it.filter(Char::isDigit) }, Modifier.fillMaxWidth(), suffix = "명") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    MSField("사용자", Modifier.weight(1f)) { MSInput(user, { user = it }, Modifier.fillMaxWidth()) }
                    MSField("사용 부서", Modifier.weight(1f), optional = true) { MSInput(dept, { dept = it }, Modifier.fillMaxWidth()) }
                    MSField("연락처", Modifier.weight(1f), optional = true) { MSInput(contact, { contact = it }, Modifier.fillMaxWidth(), placeholder = "02-710-9312") }
                }
                MSField("메모", optional = true) { MSInput(memo, { memo = it }, Modifier.fillMaxWidth()) }
                MSDivider()
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle("일정")
                    MSSegmented(listOf("매주 반복", "날짜 지정"), mode, { mode = it })
                }
                if (mode == 0) {
                    if (type == UsageType.REGULAR_CLASS && semester != null) {
                        fun applyPeriod(a: LocalDate, b: LocalDate) {
                            from = a.input()
                            to = b.input()
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MSButton("정규학기 적용", { applyPeriod(semester.regularStartDate, semester.regularEndDate) }, size = BtnSize.Sm)
                            MSButton("계절학기 적용", { applyPeriod(semester.seasonalStartDate, semester.seasonalEndDate) }, size = BtnSize.Sm)
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DateField(from, { from = it })
                        Txt("–", MSType.table, c.textSecondary)
                        DateField(to, { to = it })
                    }
                    rules.forEachIndexed { i, r ->
                        RuleRow(i, r, rooms, parseDate(from), parseDate(to), onChange = { nr -> rules = rules.toMutableList().also { it[i] = nr } }, onRemove = if (rules.size > 1) ({ rules = rules.filterIndexed { j, _ -> j != i } }) else null)
                    }
                    MSButton("일정 추가", { rules = rules + RuleDraft(rooms = rules.last().rooms) }, size = BtnSize.Sm, icon = Lucide.plus)
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        MonthGrid(month, picked) { d -> picked = if (d in picked) picked - d else picked + d }
                        MonthGrid(month.plus(1, DateTimeUnit.MONTH), picked) { d -> picked = if (d in picked) picked - d else picked + d }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            MSButton(null, { month = month.minus(1, DateTimeUnit.MONTH) }, size = BtnSize.Sm, icon = Lucide.chevronLeft, tooltip = "이전 달")
                            MSButton(null, { month = month.plus(1, DateTimeUnit.MONTH) }, size = BtnSize.Sm, icon = Lucide.chevronRight, tooltip = "다음 달")
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Txt("템플릿 값", MSType.tableStrong)
                        TimeInput(defaults.start, { defaults = defaults.copy(start = it) })
                        Txt("–", MSType.table, c.textSecondary)
                        TimeInput(defaults.end, { defaults = defaults.copy(end = it) })
                        MSSelect(rooms.firstOrNull { it.id == defaults.room }?.name ?: "강의실", rooms.map { it.name }, { defaults = defaults.copy(room = rooms[it].id) }, Modifier.width(200.dp))
                        Txt("새로 고른 날짜에는 이 값이 들어가요", MSType.caption, c.textSecondary)
                    }
                    picked.sorted().forEach { d ->
                        val dd = perDate[d] ?: defaults
                        fun set(v: DateDraft) { perDate = perDate + (d to v) }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Txt(d.label(), MSType.tableStrong.tnum(), modifier = Modifier.width(130.dp))
                            TimeInput(dd.start, { set(dd.copy(start = it)) })
                            Txt("–", MSType.table, c.textSecondary)
                            TimeInput(dd.end, { set(dd.copy(end = it)) }, invalid = parseTime(dd.start)?.let { st -> parseTime(dd.end)?.let { it <= st } } ?: false)
                            MSSelect(rooms.firstOrNull { it.id == dd.room }?.name ?: "강의실", rooms.map { it.name }, { set(dd.copy(room = rooms[it].id)) }, Modifier.width(200.dp))
                            MSButton(null, { picked = picked - d; perDate = perDate - d }, kind = Btn.Quiet, size = BtnSize.Sm, icon = Lucide.x, tooltip = "이 날짜 빼기")
                        }
                    }
                }
                MSDivider()
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SectionTitle("필요한 프로그램")
                    Txt("(선택)", MSType.table, c.textSecondary)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                    required.forEach { pid -> MSChip(programs.first { it.id == pid }.name, true, {}, onRemove = { required = required - pid }) }
                    MSButton("프로그램 선택", { choosingPrograms = true }, size = BtnSize.Sm, enabled = programs.isNotEmpty())
                }
                if (required.isNotEmpty()) {
                    val candidates = rooms.filter { room -> room.capacity >= people && required.all { pid -> room.programs.any { it.id == pid } } }
                    Txt("프로그램·정원 기준 추천 강의실  " + candidates.joinToString { it.name }.ifEmpty { "없음" }, MSType.table)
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
                    Txt("등록 결과", MSType.caption, c.textSecondary)
                    Txt("${total}회 · 일정 ${occupancies.size}개", MSType.title2.tnum())
                    if (start != null && end != null) Txt("${period(start, end)} · 강의실 ${usedRooms.size}곳", MSType.table.tnum(), c.textSecondary)
                }
                if (problems.isNotEmpty()) {
                    Txt("고칠 곳 · ${problems.size}", MSType.caption, c.textSecondary)
                    problems.distinct().forEach { MSBannerText(Tone.Danger, it) }
                }
                if (conflicts.isNotEmpty()) {
                    Txt("확인할 중복 · ${conflictOthers.size}", MSType.caption, c.textSecondary)
                    conflictOthers.forEach { (other, list) ->
                        val title = if (other == null) "새 일정끼리 ${list.size}회 겹침"
                        else "이 사용이 ${quoted(other.usageName, "과", "와")} ${list.map { it.date }.distinct().size}회 겹침"
                        ConflictCard(title) {
                            Txt(list.map { it.date }.distinct().sorted().take(4).joinToString(", ") { it.short() }, MSType.table.tnum())
                            other?.let { Txt("${kindOf(it.usageType, it.isPending).tag} · ${listOfNotNull(it.userName, it.department).joinToString(" · ")}", MSType.table, c.textSecondary) }
                            MSButton("사유 입력 후 무시", { if (canSave) warn = true }, kind = Btn.Plain, size = BtnSize.Sm, enabled = canSave)
                        }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Ic(Lucide.check, c.textLink)
                        Txt("중복 없음", MSType.tableStrong)
                    }
                }
                if (notes.isNotEmpty()) {
                    Txt("알아 두세요 · ${notes.size}", MSType.caption, c.textSecondary)
                    notes.forEach { MSBannerText(Tone.Warning, it) }
                    Txt("‘알아 두세요’ 항목은 등록을 막지 않아요. 처리하지 않은 중복이 남아 있으면 등록을 누를 때 경고 창이 한 번 더 떠요.", MSType.caption, c.textSecondary)
                }
            }
        }
        MSDivider()
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when {
                problems.isNotEmpty() -> HelpText("고칠 곳 ${problems.distinct().size}곳 수정 필요", c.danger, Lucide.circleAlert)
                conflicts.isNotEmpty() -> HelpText("처리하지 않은 중복 ${conflictOthers.size}건", c.warningText, Lucide.triangleAlert)
            }
            Spacer(Modifier.weight(1f))
            MSButton("닫기", { appState.sheet = null }, size = BtnSize.Lg)
            MSButton("${total}회 등록", { submit() }, kind = Btn.Primary, size = BtnSize.Lg, enabled = canSave)
        }
    }

    if (choosingPrograms) {
        var batch by remember { mutableStateOf(required) }
        MSDialog("프로그램 선택", footer = {
            MSButton("닫기", { choosingPrograms = false })
            MSButton("선택 확인", { required = batch; choosingPrograms = false }, kind = Btn.Primary)
        }) {
            programs.forEach { p ->
                MSCheckbox(p.id in batch, { batch = if (p.id in batch) batch - p.id else batch + p.id }, p.name)
            }
        }
    }
    // 처리하지 않은 중복 경고 — 시트 위에 뜨는 유일한 대화상자
    if (warn && conflicts.isNotEmpty()) {
        val pairs = conflictOthers.entries.map { (other, list) ->
            val first = list.minBy { it.date }
            val labels = list.flatMap { newSide(it, other) }.distinct().joinToString(", ").ifEmpty { "새 일정" }
            val (os, oe) = when {
                other == null || first.usageId1 == other.id -> first.startTime1 to first.endTime1
                else -> first.startTime2 to first.endTime2
            }
            val roomName = rooms.firstOrNull { it.id == first.classroomId }?.name.orEmpty()
            val title = if (other == null) "$labels · 새 일정끼리" else "$labels  ↔  ‘${other.usageName}’ ${kindOf(other.usageType, other.isPending).tag}"
            title to "$roomName · ${first.date.label()} ${timeRange(os, oe)} · ${list.map { it.date }.distinct().size}회"
        }
        UnresolvedConflictsDialog(pairs, total, reason, { reason = it }, onBack = { warn = false }, onRegister = { register() })
    }
}

/**
 * 처리하지 않은 중복 경고 (디자인 ‘NewBookingWarn’). 중복이 남은 채 등록을 누르면 시트 위에 뜬다.
 * [pairs] 는 중복 쌍마다 (제목 줄, 강의실·날짜·시간 줄). 사유를 입력해야 등록할 수 있고, 그 사유는 남은 중복 모두에 기록된다.
 */
@Composable
internal fun UnresolvedConflictsDialog(
    pairs: List<Pair<String, String>>,
    total: Int,
    reason: String,
    onReason: (String) -> Unit,
    onBack: () -> Unit,
    onRegister: () -> Unit,
) {
    val c = LocalPalette.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val shown = pairs.take(3)
    MSDialog(
        title = "처리되지 않은 중복 ${pairs.size}건",
        subtitle = "이대로 등록하면 아래 ${if (pairs.size == 1) "두 사용이" else "사용들이"} 같은 강의실·같은 시간대에 중복됩니다.",
        warning = true,
        modifier = Modifier.onPreviewKeyEvent { e ->
            when {
                e.type != KeyEventType.KeyDown -> false
                e.key == Key.Escape -> { onBack(); true }
                e.key == Key.Enter -> { if (reason.isNotBlank()) onRegister(); true }
                else -> false
            }
        },
        footer = {
            MSButton("돌아가기", onBack)
            MSButton("무시하고 ${total}회 등록", onRegister, kind = Btn.Primary, enabled = reason.isNotBlank())
        },
    ) {
        shown.forEach { (title, sub) ->
            Column(
                Modifier.fillMaxWidth().background(c.warningTint, RoundedCornerShape(8.dp))
                    .border(1.dp, c.warningStrong, RoundedCornerShape(8.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Txt(title, MSType.tableStrong)
                Txt(sub, MSType.table.tnum(), c.textSecondary)
            }
        }
        if (pairs.size > shown.size) Txt("외 ${pairs.size - shown.size}건", MSType.table, c.textSecondary)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Txt("무시 사유", MSType.tableStrong)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("해당일 휴강", "조기 종강", "합반 수업", "공동 시험").forEach { preset ->
                    MSChip(preset, reason == preset, { onReason(if (reason == preset) "" else preset) })
                }
            }
            MSInput(reason, onReason, Modifier.fillMaxWidth().focusRequester(focus), placeholder = "예: 담당 교수 협의 완료 — 1월 8일 수업 휴강")
            HelpText("중복 처리 시 사유를 반드시 입력해야 합니다.", c.textSecondary)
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
    MSPanel(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Txt("${index + 1}", MSType.tableStrong, c.textSecondary, Modifier.padding(top = 6.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MSWeekdays(r.days) { d -> onChange(r.copy(days = if (d in r.days) r.days - d else r.days + d)) }
                    Spacer(Modifier.width(8.dp))
                    TimeInput(r.start, { onChange(r.copy(start = it)) }, invalid = parseTime(r.start) == null)
                    Txt("–", MSType.table, c.textSecondary)
                    TimeInput(r.end, { onChange(r.copy(end = it)) }, invalid = parseTime(r.end).let { et -> et == null || parseTime(r.start)?.let { it >= et } == true })
                    Spacer(Modifier.weight(1f))
                    if (onRemove != null) MSButton(null, onRemove, kind = Btn.Quiet, size = BtnSize.Sm, icon = Lucide.x, tooltip = "이 일정 빼기")
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                    chosen.forEach { room -> MSChip(room.name, false, {}, onRemove = { onChange(r.copy(rooms = r.rooms - room.id)) }) }
                    Box {
                        MSButton("강의실", { picking = true }, kind = Btn.Plain, size = BtnSize.Sm, icon = Lucide.plus)
                        MSMenu(picking, { picking = false }, Alignment.TopStart) {
                            rooms.filter { it.id !in r.rooms }.forEach { room ->
                                MSMenuItem(room.name, { picking = false; onChange(r.copy(rooms = r.rooms + room.id)) }, trailing = "${room.capacity}석")
                            }
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Txt("${count}회 × 강의실 ${chosen.size}곳 · 정원 합계 ${chosen.sumOf { it.capacity }}석", MSType.caption.tnum(), c.textSecondary)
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
                    Box(
                        Modifier.size(32.dp).padding(1.dp)
                            .then(if (inMonth) Modifier.interactive({ onToggle(d) }, RoundedCornerShape(4.dp), if (on) c.accent else Color.Transparent, if (on) c.accentHover else c.surfaceHover) else Modifier)
                            .then(if (d == todayDate && !on) Modifier.border(1.dp, c.accent, RoundedCornerShape(4.dp)) else Modifier),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (inMonth) Txt("${d.day}", MSType.table.tnum(), if (on) c.textOnAccent else if (d.dayOfWeek == DayOfWeek.SUNDAY) c.danger else c.text)
                    }
                }
            }
        }
    }
}
