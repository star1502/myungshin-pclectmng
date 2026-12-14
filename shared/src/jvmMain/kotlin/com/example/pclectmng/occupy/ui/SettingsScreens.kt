package com.example.pclectmng.occupy.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.pclectmng.occupy.db.entity.Campus
import com.example.pclectmng.occupy.db.entity.Classroom
import com.example.pclectmng.occupy.db.entity.ClassroomId
import com.example.pclectmng.occupy.db.entity.ClassroomProgram
import com.example.pclectmng.occupy.db.entity.InstallType
import com.example.pclectmng.occupy.db.entity.Program
import com.example.pclectmng.occupy.db.entity.Semester
import com.example.pclectmng.occupy.ui.common.Badge
import com.example.pclectmng.occupy.ui.common.Btn
import com.example.pclectmng.occupy.ui.common.BtnSize
import com.example.pclectmng.occupy.ui.common.CrBadge
import com.example.pclectmng.occupy.ui.common.CrBannerText
import com.example.pclectmng.occupy.ui.common.CrButton
import com.example.pclectmng.occupy.ui.common.CrDialog
import com.example.pclectmng.occupy.ui.common.CrDivider
import com.example.pclectmng.occupy.ui.common.CrEmpty
import com.example.pclectmng.occupy.ui.common.CrField
import com.example.pclectmng.occupy.ui.common.CrInput
import com.example.pclectmng.occupy.ui.common.CrPanel
import com.example.pclectmng.occupy.ui.common.CrSegmented
import com.example.pclectmng.occupy.ui.common.CrSelect
import com.example.pclectmng.occupy.ui.common.CrType
import com.example.pclectmng.occupy.ui.common.Head
import com.example.pclectmng.occupy.ui.common.HelpText
import com.example.pclectmng.occupy.ui.common.Ic
import com.example.pclectmng.occupy.ui.common.LocalPalette
import com.example.pclectmng.occupy.ui.common.Lucide
import com.example.pclectmng.occupy.ui.common.PeekWidth
import com.example.pclectmng.occupy.ui.common.SectionTitle
import com.example.pclectmng.occupy.ui.common.Tone
import com.example.pclectmng.occupy.ui.common.Txt
import com.example.pclectmng.occupy.ui.common.dayName
import com.example.pclectmng.occupy.ui.common.input
import com.example.pclectmng.occupy.ui.common.interactive
import com.example.pclectmng.occupy.ui.common.parseDate
import com.example.pclectmng.occupy.ui.common.quoted
import com.example.pclectmng.occupy.ui.common.semesterOf
import com.example.pclectmng.occupy.ui.common.short
import com.example.pclectmng.occupy.ui.common.termLabel
import com.example.pclectmng.occupy.ui.common.tnum
import com.example.pclectmng.occupy.ui.common.today
import com.example.pclectmng.occupy.ui.common.withJosa
import com.example.pclectmng.occupy.ui.common.withRo
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.number
import kotlinx.datetime.plus

// ---------------------------------------------------------------------------
//  공통 틀: 머리 + 목록 | 상세
// ---------------------------------------------------------------------------

@Composable
private fun SettingsHeader(title: String, sub: String, actions: @Composable RowScope.() -> Unit) {
    val c = LocalPalette.current
    Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Txt(title, CrType.title1)
        Txt(sub, CrType.table, c.textSecondary, Modifier.weight(1f).padding(start = 4.dp))
        actions()
    }
    CrDivider(color = c.line)
}

@Composable
private fun DetailFooter(dirty: Int, onRevert: () -> Unit, onSave: () -> Unit, saveLabel: String = "저장", canSave: Boolean = dirty > 0, lead: @Composable RowScope.() -> Unit) {
    val c = LocalPalette.current
    CrDivider()
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        lead()
        Spacer(Modifier.weight(1f))
        if (dirty > 0) {
            HelpText("저장하지 않은 변경 ${dirty}개", c.warningText, Lucide.circleAlert)
            CrButton("되돌리기", onRevert)
        }
        CrButton(saveLabel, onSave, kind = Btn.Primary, enabled = canSave)
    }
}

@Composable
private fun Cell(text: String, modifier: Modifier, strong: Boolean = false, align: TextAlign = TextAlign.Start, muted: Boolean = false) {
    Txt(text, (if (strong) CrType.tableStrong else CrType.table).tnum(), if (muted) LocalPalette.current.textSecondary else LocalPalette.current.text, modifier, 1, align = align)
}

@Composable
private fun ListRow(index: Int, selected: Boolean, onClick: () -> Unit, content: @Composable RowScope.() -> Unit) {
    val c = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().height(36.dp)
            .interactive(onClick, RectangleShape, if (selected) c.surfaceSelectedMuted else if (index % 2 == 1) c.surfaceRowAlt else c.surface)
            .drawBehind { drawLine(c.lineSubtle, Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1f) }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

@Composable
private fun HeadRow(content: @Composable RowScope.() -> Unit) {
    val c = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().height(32.dp).drawBehind { drawLine(c.line, Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1f) }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

private fun Modifier.leftLine(color: androidx.compose.ui.graphics.Color) = drawBehind { drawLine(color, Offset(0f, 0f), Offset(0f, size.height), 1f) }

// ---------------------------------------------------------------------------
//  강의실
// ---------------------------------------------------------------------------

@Composable
fun RoomsScreen(s: AppState) {
    val c = LocalPalette.current
    val rooms = remember(s.revision) { s.db.classrooms() }
    val programs = remember(s.revision) { s.db.programs() }
    val installs = remember(s.revision) { s.db.classroomPrograms() }
    val upcoming = remember(s.revision) { s.db.occurrencesBetween(today(), today().plus(2, DateTimeUnit.YEAR)) }
    var selected by remember { mutableStateOf(rooms.firstOrNull()?.id) }
    var query by remember { mutableStateOf("") }
    val shown = rooms.filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }

    Column(Modifier.fillMaxSize().background(c.surface)) {
        SettingsHeader("강의실", "${rooms.size}곳") {
            CrInput(query, { query = it }, Modifier.width(220.dp), placeholder = "강의실 찾기", leading = Lucide.search)
            CrButton("강의실 추가", { selected = null }, icon = Lucide.plus)
        }
        Row(Modifier.weight(1f)) {
            Column(Modifier.weight(1f).fillMaxHeight()) {
                HeadRow {
                    Head("캠퍼스", Modifier.width(64.dp)); Head("강의실", Modifier.weight(1f)); Head("정원", Modifier.width(56.dp), TextAlign.End)
                    Head("프로그램", Modifier.width(64.dp), TextAlign.End); Head("남은 사용", Modifier.width(72.dp), TextAlign.End)
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    shown.forEachIndexed { i, r ->
                        ListRow(i, r.id == selected, { selected = r.id }) {
                            Cell(r.campus.label.take(2), Modifier.width(64.dp))
                            Cell(r.name, Modifier.weight(1f), strong = true)
                            Cell("${r.capacity}", Modifier.width(56.dp), align = TextAlign.End)
                            Cell("${installs.count { it.classroomId == r.id }}", Modifier.width(64.dp), align = TextAlign.End)
                            Cell("${upcoming.filter { it.classroomId == r.id }.map { it.usageId }.distinct().size}", Modifier.width(72.dp), align = TextAlign.End)
                        }
                    }
                    if (rooms.isEmpty()) CrEmpty("강의실이 없어요", "오른쪽에서 첫 강의실을 추가해 주세요.", Modifier.fillMaxWidth())
                }
            }
            Box(Modifier.width(600.dp).fillMaxHeight().leftLine(c.line)) {
                val room = rooms.firstOrNull { it.id == selected }
                key(selected, s.revision) {
                    RoomDetail(s, room, programs, installs.filter { it.classroomId == room?.id }, upcoming.filter { it.classroomId == room?.id }) { selected = it }
                }
            }
        }
    }
}

@Composable
private fun RoomDetail(
    s: AppState,
    room: Classroom?,
    programs: List<Program>,
    installs: List<ClassroomProgram>,
    upcoming: List<com.example.pclectmng.occupy.db.entity.Occurrence>,
    onSelect: (ClassroomId?) -> Unit,
) {
    val c = LocalPalette.current
    var name by remember { mutableStateOf(room?.name ?: "") }
    var campus by remember { mutableStateOf(room?.campus ?: Campus.CAMPUS_1) }
    var capacity by remember { mutableStateOf(room?.capacity?.toString() ?: "") }
    var confirmDelete by remember { mutableStateOf(false) }
    var addProgram by remember { mutableStateOf<Program?>(null) }
    var addType by remember { mutableStateOf(InstallType.DEFAULT) }
    var addDate by remember { mutableStateOf(today().input()) }
    var addBy by remember { mutableStateOf("") }

    val cap = capacity.toIntOrNull()
    val dirty = if (room == null) 0 else listOf(name != room.name, campus != room.campus, capacity != room.capacity.toString()).count { it }
    val valid = name.isNotBlank() && cap != null && cap >= 0
    val usageCount = upcoming.map { it.usageId }.distinct().size
    val over = if (cap != null) upcoming.filter { it.headcount > cap }.map { it.usageId }.distinct().size else 0

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Column {
                Txt(room?.name ?: "새 강의실", CrType.title2)
                if (room != null) Txt("${room.campus.label} · 앞으로 남은 사용 ${usageCount}건", CrType.table, c.textSecondary)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CrField("이름", Modifier.weight(1f)) { CrInput(name, { name = it }, Modifier.fillMaxWidth(), invalid = name.isBlank(), placeholder = "예: 명신관 301 PC실") }
                CrField("캠퍼스") { CrSegmented(listOf("1캠퍼스", "2캠퍼스"), Campus.entries.indexOf(campus), { campus = Campus.entries[it] }) }
                CrField("정원", Modifier.width(100.dp)) { CrInput(capacity, { capacity = it.filter(Char::isDigit) }, Modifier.fillMaxWidth(), suffix = "석", invalid = cap == null) }
            }
            if (room != null && cap != null && cap < room.capacity && over > 0) {
                CrBannerText(Tone.Warning, "정원을 ${room.capacity}석에서 ${cap}석으로 줄이면, 사용 인원이 정원보다 많은 사용이 ${over}건 생겨요. 저장할 수는 있고, 그 사용에는 ‘정원 초과’ 안내가 떠요.")
            }
            if (room != null) {
                CrDivider()
                SectionTitle("설치된 프로그램", "${installs.size}개 · 기본 제공 ${installs.count { it.installType == InstallType.DEFAULT }} · 사용자 설치 ${installs.count { it.installType == InstallType.USER_INSTALLED }}")
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val candidates = programs.filter { p -> installs.none { it.programId == p.id } }
                    CrSelect(addProgram?.name ?: "프로그램 고르기", candidates.map { it.name }, { addProgram = candidates[it] }, Modifier.weight(1f), enabled = candidates.isNotEmpty())
                    CrSegmented(listOf("기본 제공", "사용자 설치"), InstallType.entries.indexOf(addType), { addType = InstallType.entries[it] })
                    CrInput(addDate, { addDate = it }, Modifier.width(120.dp), invalid = parseDate(addDate) == null)
                    if (addType == InstallType.USER_INSTALLED) CrInput(addBy, { addBy = it }, Modifier.width(100.dp), placeholder = "설치한 사람")
                    CrButton("추가", {
                        val p = addProgram ?: return@CrButton
                        s.write("${room.name}에 ${withJosa(p.name, "이", "가")} 추가됐어요") {
                            installProgram(ClassroomProgram(room.id, p.id, addType, parseDate(addDate), addBy.trim().ifEmpty { null }))
                        }
                    }, enabled = addProgram != null && parseDate(addDate) != null && (addType == InstallType.DEFAULT || addBy.isNotBlank()))
                }
                if (programs.isEmpty()) HelpText("등록된 프로그램이 없어요. 설정의 ‘프로그램’에서 먼저 추가해 주세요.", c.textSecondary)
                CrPanel(Modifier.fillMaxWidth()) {
                    HeadRow { Head("프로그램", Modifier.weight(1f)); Head("구분", Modifier.width(84.dp)); Head("설치일", Modifier.width(96.dp)); Head("설치한 사람", Modifier.width(84.dp)); Spacer(Modifier.width(28.dp)) }
                    installs.sortedBy { cp -> programs.firstOrNull { it.id == cp.programId }?.name }.forEachIndexed { i, cp ->
                        val p = programs.firstOrNull { it.id == cp.programId } ?: return@forEachIndexed
                        ListRow(i, false, {}) {
                            Cell(p.name, Modifier.weight(1f), strong = true)
                            Box(Modifier.width(84.dp)) { CrBadge(if (cp.installType == InstallType.DEFAULT) "기본 제공" else "사용자 설치", if (cp.installType == InstallType.DEFAULT) Badge.Muted else Badge.Neutral) }
                            Cell(cp.installedOn?.input() ?: "—", Modifier.width(96.dp))
                            Cell(cp.installerName ?: "—", Modifier.width(84.dp))
                            CrButton(null, { s.write("${room.name}에서 ${withJosa(p.name, "이", "가")} 빠졌어요") { uninstallProgram(room.id, p.id) } }, kind = Btn.Quiet, size = BtnSize.Sm, icon = Lucide.x, tooltip = "목록에서 빼기")
                        }
                    }
                }
                Txt("목록에서 빼도 그 프로그램을 필요로 하는 사용은 지워지지 않고, ‘프로그램 없음’ 안내만 생겨요.", CrType.caption, c.textSecondary)
            }
        }
        DetailFooter(
            dirty = dirty,
            onRevert = { name = room?.name ?: ""; campus = room?.campus ?: Campus.CAMPUS_1; capacity = room?.capacity?.toString() ?: "" },
            onSave = {
                if (room == null) {
                    s.write("강의실 ${quoted(name.trim(), "이", "가")} 추가됐어요") { insertClassroom(Classroom(campus = campus, name = name.trim(), capacity = cap!!)) }
                        ?.let { onSelect(it.id) }
                } else {
                    s.write("강의실 ${quoted(name.trim(), "이", "가")} 저장됐어요") { updateClassroom(room.copy(name = name.trim(), campus = campus, capacity = cap!!)) }
                }
            },
            saveLabel = if (room == null) "추가" else "저장",
            canSave = valid && (room == null || dirty > 0),
        ) {
            if (room != null) CrButton("강의실 지우기…", { confirmDelete = true }, kind = Btn.DangerWeak, size = BtnSize.Sm)
        }
    }
    if (confirmDelete && room != null) {
        CrDialog(
            if (usageCount > 0) "${room.name}에 남은 사용이 ${usageCount}건 있어요" else "‘${room.name}’ 강의실이 지워져요",
            if (usageCount > 0) "사용이 남은 강의실은 지워지지 않아요. 사용을 다른 강의실로 옮기거나 취소한 뒤에 지워 주세요."
            else "설치된 프로그램 목록도 함께 지워져요. 지난 사용 기록이 있으면 지워지지 않아요.",
            footer = {
                Spacer(Modifier.weight(1f))
                CrButton("닫기", { confirmDelete = false })
                if (usageCount == 0) CrButton("강의실 지우기", {
                    confirmDelete = false
                    s.write("강의실 ${quoted(room.name, "이", "가")} 지워졌어요") { deleteClassroom(room.id) }?.let {
                        if (s.roomId == room.id) s.roomId = null
                        onSelect(null)
                    }
                }, kind = Btn.Danger)
            },
        )
    }
}

// ---------------------------------------------------------------------------
//  프로그램
// ---------------------------------------------------------------------------

@Composable
fun ProgramsScreen(s: AppState, rooms: List<Classroom>) {
    val c = LocalPalette.current
    val programs = remember(s.revision) { s.db.programs() }
    val installs = remember(s.revision) { s.db.classroomPrograms() }
    val needs = remember(s.revision) { s.db.usagePrograms() }
    val usages = remember(s.revision) { needs.map { it.usageId }.distinct().mapNotNull { s.db.findUsage(it) }.associateBy { it.id } }
    val rules = remember(s.revision) { s.db.allOccupancies().groupBy { it.usageId } }
    var selected by remember { mutableStateOf(programs.firstOrNull()?.id) }
    var query by remember { mutableStateOf("") }
    var newName by remember { mutableStateOf<String?>(null) }
    val shown = programs.filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }

    Column(Modifier.fillMaxSize().background(c.surface)) {
        SettingsHeader("프로그램", "${programs.size}개") {
            CrInput(query, { query = it }, Modifier.width(220.dp), placeholder = "프로그램 찾기", leading = Lucide.search)
            CrButton("프로그램 추가", { newName = "" }, icon = Lucide.plus)
        }
        Row(Modifier.weight(1f)) {
            Column(Modifier.weight(1f).fillMaxHeight()) {
                HeadRow {
                    Head("프로그램", Modifier.weight(1f)); Head("강의실", Modifier.width(56.dp), TextAlign.End); Head("구분", Modifier.width(120.dp))
                    Head("필요한 사용", Modifier.width(80.dp), TextAlign.End); Head("마지막 설치", Modifier.width(100.dp))
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    shown.forEachIndexed { i, p ->
                        val ins = installs.filter { it.programId == p.id }
                        val user = ins.count { it.installType == InstallType.USER_INSTALLED }
                        ListRow(i, p.id == selected, { selected = p.id }) {
                            Cell(p.name, Modifier.weight(1f), strong = true)
                            Cell("${ins.size}", Modifier.width(56.dp), align = TextAlign.End)
                            Cell(
                                when {
                                    ins.isEmpty() -> "—"
                                    user == 0 -> "기본 제공"
                                    user == ins.size -> "사용자 설치 $user"
                                    else -> "기본 제공 · 사용자 설치 $user"
                                },
                                Modifier.width(120.dp),
                            )
                            Cell("${needs.count { it.programId == p.id }}", Modifier.width(80.dp), align = TextAlign.End)
                            Cell(ins.mapNotNull { it.installedOn }.maxOrNull()?.input() ?: "—", Modifier.width(100.dp))
                        }
                    }
                    if (programs.isEmpty()) CrEmpty("프로그램이 없어요", "‘프로그램 추가’로 강의실에 설치된 프로그램을 등록해 주세요.", Modifier.fillMaxWidth())
                }
            }
            val p = programs.firstOrNull { it.id == selected }
            if (p != null) {
                key(p.id, s.revision) {
                    Column(Modifier.width(PeekWidth).fillMaxHeight().leftLine(c.line)) {
                        var rename by remember { mutableStateOf(p.name) }
                        val ins = installs.filter { it.programId == p.id }
                        val needed = needs.filter { it.programId == p.id }.mapNotNull { usages[it.usageId] }.filter { !it.isCanceled }
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            Column {
                                Txt("프로그램", CrType.caption, c.textSecondary)
                                Txt(p.name, CrType.title2)
                            }
                            Txt("설치된 강의실 · ${ins.size}", CrType.tableStrong, c.textSecondary)
                            ins.forEach { cp ->
                                Row {
                                    Txt(rooms.firstOrNull { it.id == cp.classroomId }?.name.orEmpty(), CrType.table, modifier = Modifier.weight(1f))
                                    Txt("${if (cp.installType == InstallType.DEFAULT) "기본 제공" else "사용자 설치"} · ${cp.installedOn?.input() ?: "—"}", CrType.table.tnum(), c.textSecondary)
                                }
                            }
                            CrDivider()
                            Txt("필요한 사용 · ${needed.size}", CrType.tableStrong, c.textSecondary)
                            needed.forEach { u ->
                                val usedRooms = rules[u.id].orEmpty().map { it.classroomId }.distinct()
                                val missing = usedRooms.filter { r -> ins.none { it.classroomId == r } }
                                Column {
                                    Txt("${u.usageName} · ${usedRooms.mapNotNull { r -> rooms.firstOrNull { it.id == r }?.name }.joinToString(", ")}", CrType.table)
                                    if (missing.isNotEmpty()) HelpText("${missing.mapNotNull { r -> rooms.firstOrNull { it.id == r }?.name }.joinToString(", ")}에 이 프로그램이 없어요", c.warningText, Lucide.triangleAlert)
                                }
                            }
                        }
                        CrDivider()
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CrInput(rename, { rename = it }, Modifier.weight(1f))
                                CrButton("이름 바꾸기", { s.write("프로그램 이름이 ‘${rename.trim()}’${withRo(rename.trim()).removePrefix(rename.trim())} 바뀌었어요") { renameProgram(p.id, rename.trim()) } }, enabled = rename.isNotBlank() && rename.trim() != p.name)
                                CrButton("지우기", { s.write("프로그램 ${quoted(p.name, "이", "가")} 지워졌어요") { deleteProgram(p.id) }?.let { selected = null } }, kind = Btn.DangerWeak, enabled = ins.isEmpty() && needed.isEmpty())
                            }
                            if (ins.isNotEmpty() || needed.isNotEmpty()) {
                                Txt("이 프로그램을 설치한 강의실이나 필요로 하는 사용이 있어서 지우기가 막혀 있어요.", CrType.caption, c.textSecondary)
                            }
                        }
                    }
                }
            }
        }
    }
    newName?.let { value ->
        CrDialog("새 프로그램의 이름을 써 주세요", "같은 프로그램이 두 이름으로 나뉘지 않도록, 이미 있는 이름과 비슷한지 확인해 주세요.", footer = {
            Spacer(Modifier.weight(1f))
            CrButton("닫기", { newName = null })
            CrButton("추가", {
                s.write("프로그램 ${quoted(value.trim(), "이", "가")} 추가됐어요") { insertProgram(Program(name = value.trim())) }?.let {
                    selected = it.id
                    newName = null
                }
            }, kind = Btn.Primary, enabled = value.isNotBlank())
        }) {
            CrInput(value, { newName = it }, Modifier.fillMaxWidth(), placeholder = "예: Python 3.12")
            val similar = programs.filter { value.isNotBlank() && (it.name.contains(value.trim(), true) || value.trim().contains(it.name, true)) }
            if (similar.isNotEmpty()) HelpText("비슷한 이름이 있어요: ${similar.joinToString(", ") { it.name }}", c.warningText, Lucide.triangleAlert)
        }
    }
}

// ---------------------------------------------------------------------------
//  학기
// ---------------------------------------------------------------------------

@Composable
fun SemestersScreen(s: AppState) {
    val c = LocalPalette.current
    val semesters = remember(s.revision) { s.db.semesters() }
    var selected by remember { mutableStateOf(semesterOf(semesters, today())?.id ?: semesters.firstOrNull()?.id) }
    Column(Modifier.fillMaxSize().background(c.surface)) {
        SettingsHeader("학기", "${semesters.size}개 학기") {
            CrButton("학기 추가", {
                // 마지막 학기의 방학 다음 날부터: 정규학기 16주, 이어서 방학 10주, 방학 안에 계절학기 약 3주
                val regularStart = semesters.firstOrNull()?.vacationEndDate?.plus(1, DateTimeUnit.DAY) ?: today()
                val regularEnd = regularStart.plus(15 * 7 + 4, DateTimeUnit.DAY)
                val vacationStart = regularEnd.plus(1, DateTimeUnit.DAY)
                var n = 1
                while (semesters.any { it.name == "새 학기 $n" }) n++
                s.write("학기 ‘새 학기 $n’이 추가됐어요") {
                    insertSemester(
                        Semester(
                            name = "새 학기 $n",
                            regularStartDate = regularStart,
                            regularEndDate = regularEnd,
                            seasonalStartDate = vacationStart.plus(5, DateTimeUnit.DAY),
                            seasonalEndDate = vacationStart.plus(5 + 3 * 7 - 1, DateTimeUnit.DAY),
                            vacationStartDate = vacationStart,
                            vacationEndDate = vacationStart.plus(10 * 7 - 1, DateTimeUnit.DAY),
                        ),
                    )
                }?.let { selected = it.id }
            }, icon = Lucide.plus)
        }
        Row(Modifier.weight(1f)) {
            Column(Modifier.width(280.dp).fillMaxHeight().background(c.surfaceWindow).verticalScroll(rememberScrollState()).padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                semesters.forEach { sem ->
                    val on = sem.id == selected
                    val status = when {
                        today() < sem.regularStartDate -> "예정 · ${sem.regularStartDate.short()} 시작"
                        today() > sem.vacationEndDate -> "끝남"
                        else -> "지금 · ${termLabel(sem, today()).substringAfter(" · ")}"
                    }
                    Column(
                        Modifier.fillMaxWidth().interactive({ selected = sem.id }, RoundedCornerShape(6.dp), if (on) c.surfaceSelected else androidx.compose.ui.graphics.Color.Transparent, if (on) c.surfaceSelected else c.surfaceHover)
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                    ) {
                        Txt(sem.name, CrType.bodyStrong, if (on) c.textOnAccent else c.text, maxLines = 1)
                        Txt(status, CrType.caption, if (on) c.textOnAccent else c.textSecondary, maxLines = 1)
                    }
                }
                if (semesters.isEmpty()) CrEmpty("학기가 없어요", "‘학기 추가’로 첫 학기를 만들어 주세요.")
            }
            Box(Modifier.weight(1f).fillMaxHeight().leftLine(c.line)) {
                semesters.firstOrNull { it.id == selected }?.let { sem -> key(sem.id, s.revision) { SemesterDetail(s, sem) { selected = null } } }
            }
        }
    }
}

@Composable
private fun SemesterDetail(s: AppState, sem: Semester, onDeleted: () -> Unit) {
    val c = LocalPalette.current
    val usageCount = remember(sem.id, s.revision) { s.db.usagesOf(sem.id, includeCanceled = true).size }
    var name by remember { mutableStateOf(sem.name) }
    val fields = remember {
        mutableStateOf(
            listOf(sem.regularStartDate, sem.regularEndDate, sem.vacationStartDate, sem.vacationEndDate, sem.seasonalStartDate, sem.seasonalEndDate)
                .map { it.input() },
        )
    }
    var f by fields
    fun set(i: Int, v: String) { f = f.toMutableList().also { it[i] = v } }
    // 입력 순서: 정규학기 시작·끝, 방학 시작·끝, 계절학기 시작·끝 — 모두 필수
    val d = f.map { parseDate(it) }
    val invalid = f.indices.filter { d[it] == null }
    val candidate = runCatching {
        Semester(
            id = sem.id,
            name = name.trim(),
            regularStartDate = d[0]!!,
            regularEndDate = d[1]!!,
            seasonalStartDate = d[4]!!,
            seasonalEndDate = d[5]!!,
            vacationStartDate = d[2]!!,
            vacationEndDate = d[3]!!,
        )
    }
    val original = listOf(sem.regularStartDate, sem.regularEndDate, sem.vacationStartDate, sem.vacationEndDate, sem.seasonalStartDate, sem.seasonalEndDate).map { it.input() }
    val dirty = f.indices.count { f[it] != original[it] } + if (name != sem.name) 1 else 0

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CrInput(name, { name = it }, Modifier.width(260.dp), invalid = name.isBlank())
                Txt("이 학기의 사용 ${usageCount}건", CrType.table, c.textSecondary)
            }
            listOf("정규학기" to 0, "방학" to 2, "계절학기" to 4).forEach { (label, i) ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Txt(label, CrType.tableStrong, modifier = Modifier.width(72.dp))
                    CrInput(f[i], { set(i, it) }, Modifier.width(150.dp), invalid = i in invalid)
                    d[i]?.let { Txt("(${dayName(it.dayOfWeek)})", CrType.table, c.textSecondary) }
                    Txt("–", CrType.table, c.textSecondary)
                    CrInput(f[i + 1], { set(i + 1, it) }, Modifier.width(150.dp), invalid = i + 1 in invalid)
                    d[i + 1]?.let { Txt("(${dayName(it.dayOfWeek)})", CrType.table, c.textSecondary) }
                    if (i == 4) Txt("계절학기는 방학 안에 있어야 해요", CrType.caption, c.textSecondary)
                }
            }
            candidate.getOrNull()?.let { SemesterTimeline(it) }
            candidate.exceptionOrNull()?.let { if (invalid.isEmpty()) CrBannerText(Tone.Danger, it.message.orEmpty()) }
            candidate.getOrNull()?.let { sm -> SemesterChecks(sm) }
        }
        DetailFooter(
            dirty = dirty,
            onRevert = { name = sem.name; f = original },
            onSave = { candidate.getOrNull()?.let { sm -> s.write("학기 ${quoted(sm.name, "이", "가")} 저장됐어요") { updateSemester(sm) } } },
            canSave = dirty > 0 && candidate.isSuccess && invalid.isEmpty(),
        ) {
            CrButton("학기 지우기", { s.write("학기 ${quoted(sem.name, "이", "가")} 지워졌어요") { deleteSemester(sem.id) }?.let { onDeleted() } }, kind = Btn.DangerWeak, size = BtnSize.Sm, enabled = usageCount == 0)
            if (usageCount > 0) Txt("이 학기에는 사용이 ${usageCount}건 있어서 학기 지우기가 막혀 있어요", CrType.caption, c.textSecondary)
        }
    }
}

/** 정규학기·방학·계절학기를 달 축 위에 막대로 */
@Composable
private fun SemesterTimeline(sm: Semester) {
    val c = LocalPalette.current
    val start = LocalDate(sm.regularStartDate.year, sm.regularStartDate.month.number, 1)
    val lastDay = listOf(sm.regularEndDate, sm.vacationEndDate, sm.seasonalEndDate).max()
    val end = LocalDate(lastDay.year, lastDay.month.number, 1).plus(1, DateTimeUnit.MONTH)
    val total = start.daysUntil(end).toFloat()
    CrPanel(Modifier.fillMaxWidth()) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(150.dp).padding(16.dp)) {
            fun x(d: LocalDate): Dp = maxWidth * (start.daysUntil(d) / total)
            var m = start
            while (m < end) {
                Box(Modifier.offset(x = x(m)).width(1.dp).fillMaxHeight().background(c.lineSubtle))
                Txt("${m.month.number}월", CrType.caption, c.textSecondary, Modifier.offset(x = x(m) + 4.dp))
                m = m.plus(1, DateTimeUnit.MONTH)
            }
            @Composable
            fun bar(a: LocalDate, b: LocalDate, row: Int, label: String, filled: Boolean) {
                Box(
                    Modifier.offset(x = x(a), y = 24.dp + 30.dp * row).width(x(b.plus(1, DateTimeUnit.DAY)) - x(a)).height(22.dp)
                        .background(if (filled) c.accent else c.surfaceSelectedMuted, RoundedCornerShape(4.dp))
                        .border(1.dp, if (filled) c.accent else c.lineStrong, RoundedCornerShape(4.dp)).padding(horizontal = 6.dp),
                    contentAlignment = Alignment.CenterStart,
                ) { Txt(label, CrType.caption, if (filled) c.textOnAccent else c.text, maxLines = 1) }
            }
            bar(sm.regularStartDate, sm.regularEndDate, 0, "정규학기", true)
            bar(sm.vacationStartDate, sm.vacationEndDate, 1, "방학", false)
            bar(sm.seasonalStartDate, sm.seasonalEndDate, 2, "계절학기", false)
            val t = today()
            if (t in start..end) {
                Box(Modifier.offset(x = x(t)).width(2.dp).fillMaxHeight().background(c.danger))
                Txt("오늘", CrType.caption, c.danger, Modifier.offset(x = x(t) + 4.dp, y = 104.dp))
            }
        }
    }
}

@Composable
private fun SemesterChecks(sm: Semester) {
    val c = LocalPalette.current
    val vs = sm.vacationStartDate
    val ve = sm.vacationEndDate
    val ss = sm.seasonalStartDate
    val se = sm.seasonalEndDate
    val inside = ss >= vs && se <= ve
    val gap = sm.regularEndDate.daysUntil(vs) - 1
    val checks = buildList {
        add((vs > sm.regularEndDate) to if (vs > sm.regularEndDate) "정규학기와 방학이 겹치지 않아요" else "정규학기와 방학이 겹쳐요. 방학 시작일을 정규학기 종료일 뒤로 정해 주세요.")
        add(inside to if (inside) "계절학기가 방학 안에 있어요" else "계절학기가 방학 밖으로 나가요. 계절학기 기간을 방학 안으로 정해 주세요.")
        if (gap > 0) add(false to "정규학기 끝(${sm.regularEndDate.short()})과 방학 시작(${vs.short()}) 사이에 어느 기간에도 속하지 않는 날이 ${gap}일 있어요")
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        checks.forEach { (ok, text) ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Ic(if (ok) Lucide.check else Lucide.triangleAlert, if (ok) c.text else c.warningStrong, Modifier.padding(top = 2.dp), 14.dp)
                Txt(text, CrType.table, if (ok) c.text else c.warningText)
            }
        }
    }
}
