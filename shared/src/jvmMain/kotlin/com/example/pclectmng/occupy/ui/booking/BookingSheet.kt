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
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.common.DateField
import com.example.pclectmng.occupy.db.entity.RoomOccupancyId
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
import com.example.pclectmng.occupy.ui.common.MSStroke
import com.example.pclectmng.occupy.ui.common.MSSpace
import com.example.pclectmng.occupy.ui.common.MSShape

private data class RuleDraft(
    val days: Set<DayOfWeek> = emptySet(),
    val start: String = "09:00",
    val end: String = "10:15",
    val rooms: List<ClassroomId> = emptyList(),
    val original: RoomOccupancyDTO? = null,
    val from: String? = null,
    val to: String? = null,
)

private data class DateDraft(val start: String, val end: String, val room: ClassroomId?, val id: RoomOccupancyId = RoomOccupancyId(0))

/** 사용 등록 — 매주 반복(강의실 여러 곳) 또는 날짜 지정(부정기). 오른쪽에 등록 결과와 중복을 미리 보여 준다. */
@Composable
fun BookingSheet(appState: AppState, rooms: List<ClassroomDTO>, editing: RoomUsageDTO? = null) {
    val c = LocalPalette.current
    val semesters = remember { appState.db.semesters() }
    val programs = remember { appState.db.programs() }
    val current = semesters.find { it.id == editing?.semesterId } ?: semesterOf(semesters, appState.day) ?: semesters.firstOrNull()
    var termId by remember { mutableStateOf(current?.id) }
    var type by remember { mutableStateOf(editing?.usageType ?: UsageType.REGULAR_CLASS) }
    var pending by remember { mutableStateOf(editing?.isPending ?: false) }
    var name by remember { mutableStateOf(editing?.usageName.orEmpty()) }
    var headcount by remember { mutableStateOf(editing?.headcount?.toString().orEmpty()) }
    var user by remember { mutableStateOf(editing?.userName.orEmpty()) }
    var dept by remember { mutableStateOf(editing?.department.orEmpty()) }
    var contact by remember { mutableStateOf(editing?.userContact.orEmpty()) }
    var memo by remember { mutableStateOf(editing?.memo.orEmpty()) }
    val originals = editing?.roomOccupancies.orEmpty()
    val byDate = originals.isNotEmpty() && originals.all { it.startDate == it.endDate }
    var mode by remember { mutableStateOf(if (byDate) 1 else 0) }
    var from by remember { mutableStateOf((editing?.startDate ?: current?.regularStartDate ?: today()).input()) }
    var to by remember { mutableStateOf((editing?.endDate ?: current?.regularEndDate ?: today()).input()) }
    var rules by remember {
        mutableStateOf(originals.map {
            RuleDraft(it.days, it.startTime.hm(), it.endTime.hm(), listOf(it.classroomId), it, it.startDate.input(), it.endDate.input())
        }.ifEmpty { listOf(RuleDraft(rooms = listOfNotNull(appState.roomId))) })
    }
    var defaults by remember { mutableStateOf(DateDraft("10:00", "12:00", appState.roomId)) }
    var perDate by remember {
        mutableStateOf(if (!byDate) emptyMap() else originals.groupBy({ it.startDate }, {
            DateDraft(it.startTime.hm(), it.endTime.hm(), it.classroomId, it.id)
        }))
    }
    val picked = perDate.keys
    var month by remember {
        val anchor = editing?.startDate ?: appState.day
        mutableStateOf(anchor.minus(anchor.day - 1, DateTimeUnit.DAY))
    }
    var required by remember { mutableStateOf(editing?.usingPrograms.orEmpty().map { it.id }.toSet()) }
    var choosingPrograms by remember { mutableStateOf(false) }
    // ---- 입력 → 일정 목록 + 고칠 곳 ----
    val problems = mutableListOf<String>()
    val occupancies = mutableListOf<RoomOccupancyDTO>()
    val occupancyLabels = mutableListOf<String>()
    fun add(days: Set<DayOfWeek>, a: LocalDate, b: LocalDate, room: ClassroomId, st: kotlinx.datetime.LocalTime, et: kotlinx.datetime.LocalTime, label: String, id: RoomOccupancyId = RoomOccupancyId(0)) {
        runCatching { RoomOccupancyDTO(id = id, usageId = RoomUsageId(0), days = days, startDate = a, endDate = b, classroomId = room, startTime = st, endTime = et, deltas = emptyList()) }
            .onSuccess { occupancies += it; occupancyLabels += label }.onFailure { problems += it.message.orEmpty() }
    }
    if (mode == 0) {
        val f = parseDate(from)
        val t = parseDate(to)
        if (editing == null) when {
            f == null || t == null -> problems += "시작일과 종료일을 입력하세요."
            f > t -> problems += "기간의 끝은 시작(${f.short()}) 이후여야 합니다."
        }
        rules.forEachIndexed { i, r ->
            val f = parseDate(r.from ?: from)
            val t = parseDate(r.to ?: to)
            val st = parseTime(r.start)
            val et = parseTime(r.end)
            when {
                f == null || t == null || f > t -> problems += "일정 ${i + 1}의 시작일과 종료일을 확인하세요."
                r.days.isEmpty() -> problems += "일정 ${i + 1}의 요일을 선택하세요."
                st == null || et == null -> problems += "일정 ${i + 1}의 시작·종료 시간을 입력하세요. 예시 09, 0930"
                st >= et -> problems += "일정 ${i + 1}의 종료 시간은 시작 시간(${st.hm()}) 이후여야 합니다."
                r.rooms.isEmpty() -> problems += "일정 ${i + 1}의 강의실을 선택하세요."
                else -> {
                    // 고른 요일은 강의실마다 한 세부내역(매주 화·목)으로 넣는다
                    val missing = r.days.sorted().filter { firstOnOrAfter(f, it) > t }
                    if (missing.size == r.days.size || editing == null && missing.isNotEmpty()) problems += "${period(f, t)}에 ${missing.joinToString("·") { dayName(it) }}요일 없음. 기간을 늘리거나 요일 변경 필요."
                    else r.rooms.forEachIndexed { n, room ->
                        val original = r.original
                        val keep = original != null && (room == original.classroomId || (original.classroomId !in r.rooms && n == 0))
                        add(r.days, f, t, room, st, et, "일정 ${i + 1}", if (keep) original.id else RoomOccupancyId(0))
                    }
                }
            }
        }
    } else {
        if (picked.isEmpty()) problems += "사용 날짜를 선택하세요."
        picked.sorted().forEach { d ->
            perDate.getValue(d).forEach { dd ->
                val st = parseTime(dd.start)
                val et = parseTime(dd.end)
                when {
                    st == null || et == null -> problems += "${d.label()}의 시작·종료 시간을 입력하세요. 예시 09, 0930"
                    st >= et -> problems += "${d.label()}의 종료 시간은 시작 시간(${st.hm()}) 이후여야 합니다."
                    dd.room == null -> problems += "${d.label()}의 강의실을 선택하세요."
                    else -> add(setOf(d.dayOfWeek), d, d, dd.room, st, et, d.label(), dd.id)
                }
            }
        }
    }
    val start = occupancies.minOfOrNull { it.startDate }
    val end = occupancies.maxOfOrNull { it.endDate }
    val semester = semesters.find { it.id == termId }
    var reason by remember(occupancies.toList(), termId, type) { mutableStateOf("") }
    if (semester == null) problems += "설정에서 학기를 먼저 추가하세요."
    if (name.isBlank()) problems += "사용 이름을 입력하세요."
    if ((headcount.toIntOrNull() ?: 0) <= 0) problems += "사용 인원은 1명 이상이어야 합니다."
    if (user.isBlank()) problems += "사용자를 입력하세요."

    val total = occupancies.sumOf { it.occurrenceDates().count() }
    val preview = remember(occupancies.toList(), semester?.id, type, pending, appState.revision) {
        runCatching {
            if (semester == null || start == null || end == null) emptyList()
            else {
                val draft = RoomUsageDTO(
                    id = editing?.id ?: RoomUsageId(0), usageType = type, isPending = pending && type != UsageType.BLOCK, semesterId = semester.id,
                    appliedOn = editing?.appliedOn ?: today(), headcount = 1, usageName = "미리보기", userName = "미리보기",
                    startDate = start, endDate = end, roomOccupancies = occupancies.toList(), usingPrograms = emptyList(),
                )
                if (editing == null) appState.db.previewUsageConflicts(draft) else appState.db.previewReplacement(draft)
            }
        }
    }
    preview.exceptionOrNull()?.let { problems += "중복 확인 실패 · ${it.message}" }
    var detected by remember(preview, occupancies.toList()) { mutableStateOf<List<ConflictDTO>?>(null) }
    val conflicts = detected ?: preview.getOrDefault(emptyList())
    val conflictOthers = remember(conflicts) {
        val names = conflicts.flatMap { listOf(it.usageId1,it.usageId2) }.distinct().filter { it != editing?.id }
            .associateWith { appState.db.findUsage(it) }
        conflicts.groupBy { cf -> names[cf.usageId1] ?: names[cf.usageId2] }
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
    var confirmMove by remember { mutableStateOf(false) }
    val movingClass = editing?.usageType == UsageType.REGULAR_CLASS && originals.any { old ->
        occupancies.none { it.id == old.id && it.classroomId == old.classroomId }
    }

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
            id = editing?.id ?: RoomUsageId(0), memo = memo.trim().ifEmpty { null },
            usageType = type, isPending = pending && type != UsageType.BLOCK, semesterId = semester.id, appliedOn = editing?.appliedOn ?: today(),
            headcount = people, usageName = name.trim(), userName = user.trim(),
            department = dept.trim().ifEmpty { null }, userContact = contact.trim().ifEmpty { null },
            startDate = start, endDate = end,
            roomOccupancies = occupancies.toList(), usingPrograms = programs.filter { it.id in required },
        )
        val result = appState.save("‘${usage.usageName}’ ${total}회 저장 완료", onError = onForeignKey("다른 인스턴스에서 이 학기/강의실/프로그램을 삭제하여 사용 등록할 수 없습니다.")) {
            val approval = reason.trim().takeIf { conflicts.isNotEmpty() && it.isNotEmpty() }
            if (editing == null) createUsage(usage, approval) else replaceUsage(usage, approval)
        }
        if (!result.isNullOrEmpty()) {
            detected = result
            warn = true
        }
        if (result != null && result.isEmpty()) {
            appState.peekWhat = null
            appState.sheet = null
            appState.day = start
            appState.semesterId = semester.id
            appState.roomId = occupancies.first().classroomId
        }
    }

    fun submit() {
        if (!canSave || choosingPrograms || warn || confirmMove) return
        if (movingClass) confirmMove = true
        else if (conflicts.isNotEmpty()) warn = true else register()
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
        Row(Modifier.fillMaxWidth().padding(horizontal = MSSpace.xxxl, vertical = MSSpace.xl), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.xl)) {
            Txt(if (editing == null) "사용 등록" else "사용 신청 수정", MSType.title2)
            Spacer(Modifier.weight(1f))
            Txt("Esc 닫기 · Ctrl+Enter 저장", MSType.caption, c.textSecondary)
        }
        MSDivider(color = c.line)
        Row(Modifier.weight(1f)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(MSSpace.xxxl), verticalArrangement = Arrangement.spacedBy(MSSpace.xxl)) {
                SectionTitle("기본 정보")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(MSSpace.lg), verticalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
                    MSSelect(type.label, UsageType.entries.map { it.label }, { type = UsageType.entries[it] }, Modifier.width(134.dp))
                    MSSelect(semester?.name ?: "학기 선택", semesters.map { it.name }, { termId = semesters[it].id }, Modifier.width(152.dp), invalid = semester == null)
                    if (type != UsageType.BLOCK) MSCheckbox(pending, { pending = !pending }, "확정 전 예약")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.xl)) {
                    MSField("사용 이름", Modifier.weight(1f)) { MSInput(name, { name = it }, Modifier.fillMaxWidth(), invalid = name.isBlank(), placeholder = "예: 데이터베이스설계 (01분반)") }
                    MSField("사용 인원", Modifier.width(120.dp)) { MSInput(headcount, { headcount = it.filter(Char::isDigit) }, Modifier.fillMaxWidth(), suffix = "명", invalid = people <= 0) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.xl)) {
                    MSField("사용자", Modifier.weight(1f)) { MSInput(user, { user = it }, Modifier.fillMaxWidth(), invalid = user.isBlank()) }
                    MSField("사용 부서", Modifier.weight(1f), optional = true) { MSInput(dept, { dept = it }, Modifier.fillMaxWidth()) }
                    MSField("연락처", Modifier.weight(1f), optional = true) { MSInput(contact, { contact = it }, Modifier.fillMaxWidth(), placeholder = "02-710-9312") }
                }
                MSField("메모", optional = true) { MSInput(memo, { memo = it }, Modifier.fillMaxWidth()) }
                MSDivider()
                Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.lg), verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle("일정")
                    MSSegmented(listOf("매주 반복", "날짜 지정"), mode, { mode = it })
                    if (editing != null) Txt("확인 시 표시된 일정으로 저장", MSType.caption, c.textSecondary)
                }
                if (mode == 0) {
                    if (type == UsageType.REGULAR_CLASS && semester != null) {
                        fun applyPeriod(a: LocalDate, b: LocalDate) {
                            from = a.input()
                            to = b.input()
                            if (editing != null) rules = rules.map { it.copy(from = from, to = to) }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
                            MSButton("정규학기 적용", { applyPeriod(semester.regularStartDate, semester.regularEndDate) }, size = BtnSize.Sm)
                            MSButton("계절학기 적용", { applyPeriod(semester.seasonalStartDate, semester.seasonalEndDate) }, size = BtnSize.Sm)
                        }
                    }
                    if (editing == null) FlowRow(horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
                        DateField(from, { from = it })
                        Txt("–", MSType.table, c.textSecondary)
                        DateField(to, { to = it })
                    }
                    rules.forEachIndexed { i, r ->
                        if (editing != null) FlowRow(horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
                            fun periodChange(v: RuleDraft) { rules = rules.toMutableList().also { it[i] = v } }
                            DateField(r.from ?: from, { periodChange(r.copy(from = it)) })
                            DateField(r.to ?: to, { periodChange(r.copy(to = it)) })
                        }
                        RuleRow(i, r, rooms, parseDate(r.from ?: from), parseDate(r.to ?: to), onChange = { nr -> rules = rules.toMutableList().also { it[i] = nr } }, onRemove = if (rules.size > 1) ({ rules = rules.filterIndexed { j, _ -> j != i } }) else null)
                    }
                    MSButton("일정 추가", { rules = rules + RuleDraft(rooms = rules.last().rooms) }, size = BtnSize.Sm, icon = Lucide.plus)
                } else {
                    fun pick(d: LocalDate) {
                        perDate = if (d in picked) perDate - d else perDate + (d to listOf(defaults))
                    }
                    FlowRow(Modifier.then(if (picked.isEmpty()) Modifier.border(MSStroke.thin, c.danger, MSShape.md) else Modifier).padding(MSSpace.xs),
                        horizontalArrangement = Arrangement.spacedBy(MSSpace.lg)) {
                        MonthGrid(month, picked, ::pick)
                        MonthGrid(month.plus(1, DateTimeUnit.MONTH), picked, ::pick)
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
                        MSButton("${d.label()} 일정 추가", { perDate = perDate + (d to (items + defaults)) }, size = BtnSize.Sm, icon = Lucide.plus)
                        items.forEachIndexed { i, dd ->
                            fun set(v: DateDraft) { perDate = perDate + (d to items.toMutableList().also { it[i] = v }) }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
                                TimeInput(dd.start, { set(dd.copy(start = it)) }, parseTime(dd.start)==null)
                                TimeInput(dd.end, { set(dd.copy(end = it)) }, parseTime(dd.end).let { end -> end == null || parseTime(dd.start)?.let { it >= end } == true })
                                MSSelect(rooms.find { it.id == dd.room }?.name ?: "강의실", labels, { set(dd.copy(room = rooms[it].id)) }, Modifier.width(170.dp), invalid = dd.room == null)
                                MSButton("빼기", { perDate = if (items.size == 1) perDate - d else perDate + (d to items.filterIndexed { n, _ -> n != i }) }, size = BtnSize.Sm)
                            }
                        }
                    }
                }
                MSDivider()
                Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
                    SectionTitle("필요한 프로그램")
                    Txt("(선택)", MSType.table, c.textSecondary)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(MSSpace.sm), verticalArrangement = Arrangement.spacedBy(MSSpace.sm), itemVerticalAlignment = Alignment.CenterVertically) {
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
                    .verticalScroll(rememberScrollState()).padding(MSSpace.xxl),
                verticalArrangement = Arrangement.spacedBy(MSSpace.xl),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(MSSpace.xxs)) {
                    Txt("저장 전 확인", MSType.caption, c.textSecondary)
                    Txt("${total}회 · 일정 ${occupancies.size}개", MSType.title2.tnum())
                    if (start != null && end != null) Txt("${period(start, end)} · 강의실 ${usedRooms.size}곳", MSType.table.tnum(), c.textSecondary)
                }
                if (problems.isNotEmpty()) {
                    Txt("입력 오류 · ${problems.size}", MSType.caption, c.textSecondary)
                    problems.distinct().forEach { MSBannerText(Tone.Danger, it) }
                }
                if (conflicts.isNotEmpty()) {
                    Txt("확인할 중복 · ${conflictOthers.size}", MSType.caption, c.textSecondary)
                    conflictOthers.forEach { (other, list) ->
                        val title = if (other == null) "새 일정끼리 ${list.size}회 겹침"
                        else "이 사용이 ${quoted(other.usageName, "과", "와")} ${list.map { it.date }.distinct().size}회 겹침"
                        ConflictCard(title) {
                            list.sortedBy { it.date }.forEach { cf -> Txt("${cf.date.label()} · ${timeRange(cf.startTime1, cf.endTime1)} / ${timeRange(cf.startTime2, cf.endTime2)}", MSType.table.tnum()) }
                            other?.let { Txt("${kindOf(it.usageType, it.isPending).tag} · ${listOfNotNull(it.userName, it.department).joinToString(" · ")}", MSType.table, c.textSecondary) }
                            MSButton("사유 입력 후 무시", { if (canSave) warn = true }, kind = Btn.Plain, size = BtnSize.Sm, enabled = canSave)
                        }
                    }
                } else if (occupancies.isEmpty() || preview.isFailure) {
                    Txt("일정 입력 후 중복 확인", MSType.table, c.textSecondary)
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.sm), verticalAlignment = Alignment.CenterVertically) {
                        Ic(Lucide.check, c.textLink)
                        Txt("중복 없음", MSType.tableStrong)
                    }
                }
                if (notes.isNotEmpty()) {
                    Txt("확인 사항 · ${notes.size}", MSType.caption, c.textSecondary)
                    notes.forEach { MSBannerText(Tone.Warning, it) }
                    Txt("확인 사항이 있어도 저장할 수 있습니다. 중복 일정은 사유 입력이 필요합니다.", MSType.caption, c.textSecondary)
                }
            }
        }
        MSDivider()
        Row(Modifier.fillMaxWidth().padding(horizontal = MSSpace.xxxl, vertical = MSSpace.xl), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
            when {
                problems.isNotEmpty() -> HelpText("입력 오류 ${problems.distinct().size}건", c.danger, Lucide.circleAlert)
                conflicts.isNotEmpty() -> HelpText("처리하지 않은 중복 ${conflictOthers.size}건", c.warningText, Lucide.triangleAlert)
            }
            Spacer(Modifier.weight(1f))
            MSButton("닫기", { appState.sheet = null }, size = BtnSize.Lg)
            MSButton(if (editing == null) "${total}회 등록 확인" else "수정 확인", { submit() }, kind = Btn.Primary, size = BtnSize.Lg, enabled = canSave)
        }
    }

    if (confirmMove) MSDialog("정규수업 강의실을 변경하시겠습니까?",
        usedRooms.joinToString { it.name }, footer = {
            MSButton("돌아가기", { confirmMove = false })
            MSButton("변경 확인", {
                confirmMove = false
                if (conflicts.isNotEmpty()) warn = true else register()
            }, kind = Btn.Primary)
        })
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
            val labels = list.flatMap { newSide(it, other) }.distinct().joinToString(", ").ifEmpty { "새 일정" }
            val title = if (other == null) "$labels · 새 일정끼리" else "$labels  ↔  ‘${other.usageName}’ ${kindOf(other.usageType, other.isPending).tag}"
            title to list.sortedBy { it.date }.joinToString("\n") { cf ->
                val roomName = rooms.find { it.id == cf.classroomId }?.name.orEmpty()
                "$roomName · ${cf.date.label()} · ${timeRange(cf.startTime1, cf.endTime1)} / ${timeRange(cf.startTime2, cf.endTime2)}"
            }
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
    MSDialog(
        title = "처리되지 않은 중복 ${pairs.size}건",
        subtitle = "이대로 저장하면 아래 ${if (pairs.size == 1) "두 사용이" else "사용들이"} 같은 강의실·같은 시간대에 중복됩니다.",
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
            MSButton("무시하고 ${total}회 저장", onRegister, kind = Btn.Primary, enabled = reason.isNotBlank())
        },
    ) {
        pairs.forEach { (title, sub) ->
            Column(
                Modifier.fillMaxWidth().background(c.warningTint, MSShape.lg)
                    .border(MSStroke.thin, c.warningStrong, MSShape.lg).padding(horizontal = MSSpace.lg, vertical = MSSpace.ml),
                verticalArrangement = Arrangement.spacedBy(MSSpace.xxs),
            ) {
                Txt(title, MSType.tableStrong)
                Txt(sub, MSType.table.tnum(), c.textSecondary)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(MSSpace.md)) {
            Txt("무시 사유", MSType.tableStrong)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(MSSpace.sm), verticalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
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
                    chosen.forEach { room -> MSChip(room.name, false, {}, onRemove = { onChange(r.copy(rooms = r.rooms - room.id)) }) }
                    Box {
                        MSButton("강의실", { picking = true }, kind = if (chosen.isEmpty()) Btn.DangerWeak else Btn.Plain, size = BtnSize.Sm, icon = Lucide.plus)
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
                    Box(
                        Modifier.size(32.dp).padding(1.dp)
                            .then(if (inMonth) Modifier.interactive({ onToggle(d) }, MSShape.sm, if (on) c.accent else Color.Transparent, if (on) c.accentHover else c.surfaceHover) else Modifier)
                            .then(if (d == todayDate && !on) Modifier.border(MSStroke.thin, c.accent, MSShape.sm) else Modifier),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (inMonth) Txt("${d.day}", MSType.table.tnum(), if (on) c.textOnAccent else if (d.dayOfWeek == DayOfWeek.SUNDAY) c.danger else c.text)
                    }
                }
            }
        }
    }
}
