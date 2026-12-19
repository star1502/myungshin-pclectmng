package com.example.pclectmng.occupy.ui.settings.rooms

import com.example.pclectmng.occupy.ui.common.fadingVerticalScroll
import com.example.pclectmng.occupy.ui.settings.leftLine


import com.example.pclectmng.occupy.ui.common.screenData
import com.example.pclectmng.occupy.ui.common.input

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.pclectmng.occupy.model.Campus
import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.DTO.ClassroomProgramDTO
import com.example.pclectmng.occupy.model.InstallType
import com.example.pclectmng.occupy.DTO.ProgramDTO
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.common.Badge
import com.example.pclectmng.occupy.ui.common.Btn
import com.example.pclectmng.occupy.ui.common.BtnSize
import com.example.pclectmng.occupy.ui.common.MSBadge
import com.example.pclectmng.occupy.ui.common.MSBannerText
import com.example.pclectmng.occupy.ui.common.MSButton
import com.example.pclectmng.occupy.ui.common.MSDialog
import com.example.pclectmng.occupy.ui.common.MSDivider
import com.example.pclectmng.occupy.ui.common.MSEmpty
import com.example.pclectmng.occupy.ui.common.MSField
import com.example.pclectmng.occupy.ui.common.MSInput
import com.example.pclectmng.occupy.ui.common.MSPanel
import com.example.pclectmng.occupy.ui.common.MSSegmented
import com.example.pclectmng.occupy.ui.common.MSSelect
import com.example.pclectmng.occupy.ui.common.MSType
import com.example.pclectmng.occupy.ui.common.Head
import com.example.pclectmng.occupy.ui.common.HelpText
import com.example.pclectmng.occupy.ui.common.LocalPalette
import com.example.pclectmng.occupy.ui.common.Lucide
import com.example.pclectmng.occupy.ui.common.SectionTitle
import com.example.pclectmng.occupy.ui.common.Tone
import com.example.pclectmng.occupy.ui.common.Txt
import com.example.pclectmng.occupy.format.parseDate
import com.example.pclectmng.occupy.ui.common.quoted
import com.example.pclectmng.occupy.format.today
import com.example.pclectmng.occupy.ui.settings.Cell
import com.example.pclectmng.occupy.ui.settings.DetailFooter
import com.example.pclectmng.occupy.ui.settings.HeadRow
import com.example.pclectmng.occupy.ui.settings.ListRow
import com.example.pclectmng.occupy.ui.settings.SettingsHeader
import com.example.pclectmng.occupy.ui.common.DateField
import androidx.compose.foundation.layout.FlowRow
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.plus
import com.example.pclectmng.occupy.ui.common.MSSpace
import com.example.pclectmng.occupy.ui.common.SearchFieldWidth

@Composable
fun RoomsScreen(appState: AppState) {
    val c = LocalPalette.current
    val rooms = appState.screenData { classrooms() } ?: return
    val programs = appState.screenData { programs() } ?: return
    val installs = appState.screenData { classroomPrograms() } ?: return
    val upcoming = appState.screenData(today()) { upcomingOccupancies() } ?: return
    var selected by remember { mutableStateOf(rooms.firstOrNull()?.id) }
    var query by remember { mutableStateOf("") }
    val shown = rooms.filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }

    Column(Modifier.fillMaxSize().background(c.surface)) {
        SettingsHeader("강의실", "${rooms.size}곳") {
            MSInput(query, { query = it }, Modifier.width(SearchFieldWidth), placeholder = "강의실 찾기", leading = Lucide.search)
            MSButton("강의실 추가", { selected = null }, icon = Lucide.plus)
        }
        Row(Modifier.weight(1f)) {
            Column(Modifier.weight(1f).fillMaxHeight()) {
                HeadRow {
                    Head("캠퍼스", Modifier.width(64.dp)); Head("강의실", Modifier.weight(1f)); Head("정원", Modifier.width(72.dp), TextAlign.End)
                    Head("프로그램", Modifier.width(64.dp), TextAlign.End); Head("미완료 사용", Modifier.width(88.dp), TextAlign.End)
                }
                Column(Modifier.weight(1f).fadingVerticalScroll()) {
                    shown.forEachIndexed { i, r ->
                        ListRow(i, r.id == selected, { selected = r.id }) {
                            Cell(r.campus.label.take(2), Modifier.width(64.dp))
                            Cell(r.name, Modifier.weight(1f), strong = true)
                            Cell(if (r.brokenSeats > 0) "${r.capacity}(-${r.brokenSeats})" else "${r.capacity}", Modifier.width(72.dp), align = TextAlign.End)
                            Cell("${installs.count { it.classroomId == r.id }}", Modifier.width(64.dp), align = TextAlign.End)
                            Cell("${upcoming.filter { it.classroomId == r.id }.map { it.usageId }.distinct().size}", Modifier.width(88.dp), align = TextAlign.End)
                        }
                    }
                    if (rooms.isEmpty()) MSEmpty(
                        "강의실이 없어요",
                        "오른쪽에서 첫 강의실을 추가해 주세요.",
                        Modifier.fillMaxWidth(),
                        icon = Lucide.building,
                        actionLabel = "강의실 추가",
                        onAction = { selected = null },
                    )
                }
            }
            Box(Modifier.width(600.dp).fillMaxHeight().leftLine(c.line)) {
                val room = rooms.firstOrNull { it.id == selected }
                key(selected, appState.revision) {
                    RoomDetail(appState, room, programs, installs.filter { it.classroomId == room?.id }, upcoming.filter { it.classroomId == room?.id }) { selected = it }
                }
            }
        }
    }
}

@Composable
private fun RoomDetail(
    appState: AppState,
    room: ClassroomDTO?,
    programs: List<ProgramDTO>,
    original: List<ClassroomProgramDTO>,
    upcoming: List<com.example.pclectmng.occupy.DTO.EffectiveOccupancyDTO>,
    onSelect: (ClassroomId?) -> Unit,
) {
    val c = LocalPalette.current
    var name by remember { mutableStateOf(room?.name ?: "") }
    var campus by remember { mutableStateOf(room?.campus ?: Campus.CAMPUS_1) }
    var capacity by remember { mutableStateOf(room?.capacity?.toString() ?: "") }
    var broken by remember { mutableStateOf(room?.brokenSeats?.takeIf { it > 0 }?.toString() ?: "") }
    var note by remember { mutableStateOf(room?.note.orEmpty()) }
    var confirmDelete by remember { mutableStateOf(false) }
    var installs by remember { mutableStateOf(original) }
    var addProgram by remember { mutableStateOf<ProgramDTO?>(null) }
    var addType by remember { mutableStateOf(InstallType.DEFAULT) }
    var addDate by remember { mutableStateOf(today().input()) }
    var addBy by remember { mutableStateOf("") }

    val cap = capacity.toIntOrNull()
    val brokenCount = broken.toIntOrNull() ?: 0
    val usable = cap?.let { it - brokenCount }
    val dirty = (if (room == null) 0 else listOf(name != room.name, campus != room.campus, capacity != room.capacity.toString(), brokenCount != room.brokenSeats, note.trim() != room.note.orEmpty()).count { it }) +
        (installs - original.toSet()).size + (original - installs.toSet()).size
    val valid = name.isNotBlank() && cap != null && cap >= 0 && brokenCount <= cap
    val usageCount = upcoming.map { it.usageId }.distinct().size
    val over = if (usable != null) upcoming.filter { o -> o.headcount?.let { it > usable } == true }.map { it.usageId }.distinct().size else 0

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).fadingVerticalScroll().padding(MSSpace.xxxl), verticalArrangement = Arrangement.spacedBy(MSSpace.xxl)) {
            Column {
                Txt(room?.name ?: "새 강의실", MSType.title2)
                if (room != null) Txt("${room.campus.label} · 완료되지 않은 사용 내역 ${usageCount}건", MSType.table, c.textSecondary)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.lg)) {
                MSField("이름", Modifier.weight(1f)) { MSInput(name, { name = it }, Modifier.fillMaxWidth(), invalid = name.isBlank(), placeholder = "예: 명신관 301 PC실") }
                MSField("캠퍼스") { MSSegmented(listOf("1캠퍼스", "2캠퍼스"), Campus.entries.indexOf(campus), { campus = Campus.entries[it] }) }
                MSField("정원", Modifier.width(100.dp)) { MSInput(capacity, { capacity = it.filter(Char::isDigit) }, Modifier.fillMaxWidth(), suffix = "석", invalid = cap == null) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.lg)) {
                MSField("운영 메모", Modifier.weight(1f), optional = true, help = "이 강의실을 배정할 때 표시됩니다.") {
                    MSInput(note, { note = it }, Modifier.fillMaxWidth(), placeholder = "예: 최후순위 배정 · 순헌칼리지 통보 필수")
                }
                MSField("고장 PC", Modifier.width(100.dp), optional = true, error = "정원 이하로 입력하세요.".takeIf { cap != null && brokenCount > cap }) {
                    MSInput(broken, { broken = it.filter(Char::isDigit) }, Modifier.fillMaxWidth(), suffix = "대", invalid = cap != null && brokenCount > cap)
                }
            }
            if (brokenCount > 0 && usable != null && usable >= 0) HelpText("인원은 고장 PC를 뺀 ${usable}석과 비교합니다.", c.textSecondary)
            if (room != null && usable != null && usable < room.usableSeats && over > 0) {
                MSBannerText(Tone.Warning, "이렇게 강의실 정원이나 고장 PC 수를 수정하면 사용 인원이 초과되는 대여가 ${over}건 발생합니다. 이대로 저장하면 해당 대여에는 ‘정원 초과’ 경고가 표시됩니다.")
            }
            Column(verticalArrangement = Arrangement.spacedBy(MSSpace.ml)) {
                MSDivider()
                SectionTitle("설치된 프로그램", "${installs.size}개 · 기본 제공 ${installs.count { it.installType == InstallType.DEFAULT }} · 사용자 설치 ${installs.count { it.installType == InstallType.USER_INSTALLED }}")
                FlowRow(itemVerticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.md), verticalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
                    val candidates = programs.filter { p -> installs.none { it.programId == p.id } }
                    MSSelect(addProgram?.name ?: "프로그램 고르기", candidates.map { it.name }, { addProgram = candidates[it] }, Modifier.width(164.dp), enabled = candidates.isNotEmpty())
                    MSSegmented(listOf("기본 제공", "사용자 설치"), InstallType.entries.indexOf(addType), { addType = InstallType.entries[it] })
                    DateField(addDate, { addDate = it }, Modifier.width(148.dp))
                    if (addType == InstallType.USER_INSTALLED) MSInput(addBy, { addBy = it }, Modifier.width(100.dp), placeholder = "설치한 사람")
                    MSButton("추가", {
                        val p = addProgram ?: return@MSButton
                        installs = installs + ClassroomProgramDTO(room?.id ?: ClassroomId(0), p.id, addType, parseDate(addDate),
                            addBy.trim().takeIf { addType == InstallType.USER_INSTALLED })
                        addProgram = null
                        addBy = ""
                    }, enabled = addProgram != null && parseDate(addDate) != null && (addType == InstallType.DEFAULT || addBy.isNotBlank()))
                }
                if (programs.isEmpty()) HelpText("등록된 프로그램이 없어요. 설정의 ‘프로그램’에서 먼저 추가해 주세요.", c.textSecondary)
                MSPanel(Modifier.fillMaxWidth()) {
                    HeadRow { Head("프로그램", Modifier.weight(1f)); Head("구분", Modifier.width(84.dp)); Head("설치일", Modifier.width(96.dp)); Head("설치한 사람", Modifier.width(84.dp)); Spacer(Modifier.width(28.dp)) }
                    installs.sortedBy { cp -> programs.firstOrNull { it.id == cp.programId }?.name }.forEachIndexed { i, cp ->
                        val p = programs.firstOrNull { it.id == cp.programId } ?: return@forEachIndexed
                        ListRow(i, false, {}) {
                            Cell(p.name, Modifier.weight(1f), strong = true)
                            Box(Modifier.width(84.dp)) { MSBadge(if (cp.installType == InstallType.DEFAULT) "기본 제공" else "사용자 설치", if (cp.installType == InstallType.DEFAULT) Badge.Muted else Badge.Neutral) }
                            Cell(cp.installedOn?.input() ?: "—", Modifier.width(96.dp))
                            Cell(cp.installerName ?: "—", Modifier.width(84.dp))
                            MSButton(null, { installs = installs - cp }, kind = Btn.Quiet, size = BtnSize.Sm, icon = Lucide.x, tooltip = "목록에서 빼기")
                        }
                    }
                }
                Txt("목록에서 빼도 그 프로그램을 필요로 하는 사용은 지워지지 않고, ‘프로그램 없음’ 안내만 생겨요.", MSType.caption, c.textSecondary)
            }
        }
        DetailFooter(
            dirty = dirty,
            onRevert = { installs = original; addProgram = null; name = room?.name ?: ""; campus = room?.campus ?: Campus.CAMPUS_1; capacity = room?.capacity?.toString() ?: ""; broken = room?.brokenSeats?.takeIf { it > 0 }?.toString() ?: ""; note = room?.note.orEmpty() },
            onSave = {
                appState.write("강의실 저장 완료", then = {
                    if (appState.roomId == null) appState.roomId = it.id
                    onSelect(it.id)
                }) {
                    saveClassroom(
                        room?.copy(name = name.trim(), campus = campus, capacity = cap!!, note = note.trim().ifEmpty { null }, brokenSeats = brokenCount)
                            ?: ClassroomDTO(campus = campus, name = name.trim(), capacity = cap!!, programs = emptyList(), note = note.trim().ifEmpty { null }, brokenSeats = brokenCount),
                        installs,
                    )
                }
            },
            saveLabel = "저장 확인",
            canSave = valid && (room == null || dirty > 0),
        ) {
            if (room != null) MSButton("강의실 지우기…", { confirmDelete = true }, kind = Btn.DangerWeak, size = BtnSize.Sm)
        }
    }
    if (confirmDelete && room != null) {
        MSDialog(
            if (usageCount > 0) "${room.name}에 미완료 사용 ${usageCount}건 있음" else "‘${room.name}’ 강의실을 삭제하시겠습니까?",
            "지난 사용과 취소된 신청을 포함해 사용 기록이나 설치된 프로그램이 남아 있으면 삭제할 수 없습니다.",
            footer = {
                Spacer(Modifier.weight(1f))
                MSButton("닫기", { confirmDelete = false })
                if (usageCount == 0) MSButton("삭제 확인", {
                    confirmDelete = false
                    appState.write("강의실 ${quoted(room.name, "이", "가")} 삭제됨", then = {
                        if (appState.roomId == room.id) appState.roomId = null
                        onSelect(null)
                    }) { deleteClassroom(room.id) }
                }, kind = Btn.Danger)
            },
        )
    }
}
