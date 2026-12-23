package com.example.pclectmng.occupy.ui.settings.rooms

import com.example.pclectmng.occupy.ui.settings.SettingsHeader
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.text.style.TextAlign
import com.example.pclectmng.occupy.DTO.*
import com.example.pclectmng.occupy.format.*
import com.example.pclectmng.occupy.model.*
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.common.*

/**
 * 설정 → 강의실. 위에서부터:
 *  1. 머리: 제목과 강의실 수, 강의실 찾기, 강의실 추가
 *  2. 왼쪽은 강의실 표, 오른쪽은 고른 강의실의 상세([RoomForm])
 * ‘강의실 추가’를 누르면 새 강의실 창([RoomForm])이 열린다.
 */
@Composable
fun RoomsScreen(appState: AppState) {
    val c = LocalPalette.current
    val rooms = appState.screenData { classrooms() } ?: return
    val programs = appState.screenData { programs() } ?: return
    val installs = appState.screenData { classroomPrograms() } ?: return
    val upcoming = appState.screenData(today()) { upcomingOccupancies() } ?: return
    var selected by remember { mutableStateOf(rooms.firstOrNull()?.id) }
    var query by remember { mutableStateOf("") }
    // 새 강의실 창이 열려 있는지
    var adding by remember { mutableStateOf(false) }
    val current = rooms.firstOrNull { it.id == selected }
    val shown = rooms.filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }

    Column(Modifier.fillMaxSize().background(c.surface)) {
        SettingsHeader(appState, "${rooms.size}곳") {
            MSInput(query, { query = it }, Modifier.width(SearchFieldWidth), placeholder = "강의실 찾기", leading = Lucide.search)
            MSButton("강의실 추가", { adding = true }, size = BtnSize.Sm, icon = Lucide.plus)
        }
        MasterDetailSplit(
            Modifier.weight(1f), detailWidth = RSDetailWidth, showDetail = current != null,
            // 강의실 표: 캠퍼스 | 강의실 | 정원 | 프로그램 | 미완료 사용
            list = {
                HeadRow {
                    Head("캠퍼스", Modifier.width(RSCampusWidth))
                    Head("강의실", Modifier.weight(1f))
                    Head("정원", Modifier.width(RSCapacityWidth), TextAlign.End)
                    Head("프로그램", Modifier.width(RSProgramCountWidth), TextAlign.End)
                    Head("미완료 사용", Modifier.width(RSUpcomingWidth), TextAlign.End)
                }
                Column(Modifier.weight(1f).fadingVerticalScroll()) {
                    shown.forEachIndexed { i, r ->
                        // 정원: 고장 PC가 있으면 ‘45(-2)’처럼 뒤에 붙는다.
                        val seats = if (r.brokenSeats > 0) "${r.capacity}(-${r.brokenSeats})" else "${r.capacity}"
                        val programCount = installs.count { it.classroomId == r.id }
                        val upcomingCount = upcoming.filter { it.classroomId == r.id }.map { it.usageId }.distinct().size
                        TableRow(i, r.id == selected, { appState.leaveForm { selected = r.id } }) {
                            Cell(r.campus.label.take(2), Modifier.width(RSCampusWidth))
                            Cell(r.name, Modifier.weight(1f), strong = true)
                            Cell(seats, Modifier.width(RSCapacityWidth), align = TextAlign.End)
                            Cell("$programCount", Modifier.width(RSProgramCountWidth), align = TextAlign.End)
                            Cell("$upcomingCount", Modifier.width(RSUpcomingWidth), align = TextAlign.End)
                        }
                    }
                    if (rooms.isEmpty()) MSEmpty(
                        "강의실이 없어요", "‘강의실 추가’로 첫 강의실을 만들어 주세요.",
                        Modifier.fillMaxWidth(), icon = Lucide.building, actionLabel = "강의실 추가", onAction = { adding = true },
                    )
                }
            },
            detail = {
                val room = current ?: return@MasterDetailSplit
                key(room.id, appState.revision) {
                    RoomForm(appState, room, programs, installs.filter { it.classroomId == room.id }, upcoming.filter { it.classroomId == room.id }) { selected = it }
                }
            },
        )
    }
    if (adding) RoomForm(appState, null, programs, emptyList(), emptyList(), onClose = { adding = false }) {
        selected = it
        adding = false
    }
}

/**
 * 강의실을 적는 칸. [room]이 있으면 그 강의실의 상세이고, null이면 2~4번만 담은 새 강의실 창이다. 위에서부터:
 *  1. 머리: 강의실 이름, 캠퍼스와 완료되지 않은 사용 건수
 *  2. 이름·캠퍼스·정원
 *  3. 운영 메모·고장 PC, 그 아래 좌석 안내와 정원 초과 경고
 *  4. 설치된 프로그램: 추가 줄과 설치 목록
 *  5. 아래 고정: 강의실 지우기, 되돌리기, 저장 확인
 * [original]은 저장된 설치 목록이다. 설치 목록을 고친 것도 저장 확인을 누를 때 강의실과 함께 저장된다.
 * 새 강의실 창을 그만두면 [onClose]가 실행되고, 저장이 끝나면 [onSelect]에 저장된 강의실이 전달된다.
 */
@Composable
private fun RoomForm(
    appState: AppState, room: ClassroomDTO?, programs: List<ProgramDTO>,
    original: List<ClassroomProgramDTO>, upcoming: List<EffectiveOccupancyDTO>, onClose: () -> Unit = {}, onSelect: (ClassroomId?) -> Unit,
) {
    val c = LocalPalette.current
    var name by remember { mutableStateOf(room?.name ?: "") }
    var campus by remember { mutableStateOf(room?.campus ?: Campus.CAMPUS_1) }
    var capacity by remember { mutableStateOf(room?.capacity?.toString() ?: "") }
    var broken by remember { mutableStateOf(room?.brokenSeats?.takeIf { it > 0 }?.toString() ?: "") }
    var note by remember { mutableStateOf(room?.note.orEmpty()) }
    var confirmDelete by remember { mutableStateOf(false) }
    var installs by remember { mutableStateOf(original) }
    // 설치 목록의 추가 줄에 적고 있는 값
    var addProgram by remember { mutableStateOf<ProgramDTO?>(null) }
    var addType by remember { mutableStateOf(InstallType.DEFAULT) }
    var addDate by remember { mutableStateOf(today().input()) }
    var addBy by remember { mutableStateOf("") }

    val cap = capacity.toIntOrNull()
    val brokenCount = broken.toIntOrNull() ?: 0
    // 인원과 비교하는 좌석 수: 정원에서 고장 PC를 뺀 값
    val usable = cap?.let { it - brokenCount }
    val tooManyBroken = cap != null && brokenCount > cap
    val dirty = (if (room == null) 0 else listOf(name != room.name, campus != room.campus, capacity != room.capacity.toString(), brokenCount != room.brokenSeats, note.trim() != room.note.orEmpty()).count { it }) +
        (installs - original.toSet()).size + (original - installs.toSet()).size
    // 저장하지 않은 변경이 있으면 다른 강의실·탭·화면으로 옮길 때 버릴지 묻는다.
    ReportUnsaved(appState, dirty > 0 || (room == null && listOf(name, capacity, broken, note).any { it.isNotBlank() }), form = true)
    val valid = name.isNotBlank() && cap != null && cap >= 0 && brokenCount <= cap
    val usageCount = upcoming.map { it.usageId }.distinct().size
    // 지금 적은 좌석 수로는 인원이 넘치는 사용의 수
    val overCount = if (usable != null) upcoming.filter { o -> o.headcount?.let { it > usable } == true }.map { it.usageId }.distinct().size else 0
    fun programOf(install: ClassroomProgramDTO) = programs.firstOrNull { it.id == install.programId }

    /** 강의실과 설치 목록을 함께 저장하고, 저장된 강의실을 목록에서 고른 상태로 둔다. */
    fun save() {
        if (!valid) return
        appState.write(
            if (room == null) "${quoted(name.trim(), "이", "가")} 강의실 목록에 추가됨" else "강의실 저장 완료",
            then = {
                if (appState.roomId == null) appState.roomId = it.id
                onSelect(it.id)
            },
        ) {
            val trimmedNote = note.trim().ifEmpty { null }
            saveClassroom(room?.copy(name = name.trim(), campus = campus, capacity = cap, note = trimmedNote, brokenSeats = brokenCount) ?: ClassroomDTO(campus = campus, name = name.trim(), capacity = cap, programs = emptyList(), note = trimmedNote, brokenSeats = brokenCount), installs)
        }
    }

    /** 1. 머리: 강의실 이름, 그 아래 캠퍼스와 완료되지 않은 사용 건수 */
    @Composable
    fun firstRow() {
        Column {
            Txt(room?.name.orEmpty(), MSType.title2)
            if (room != null) Txt("${room.campus.label} · 완료되지 않은 사용 내역 ${usageCount}건", MSType.table, c.textSecondary)
        }
    }

    /** 2. 이름, 캠퍼스, 정원 */
    @Composable
    fun secondRow() {
        Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.lg)) {
            MSField("이름", Modifier.weight(1f)) { MSInput(name, { name = it }, Modifier.fillMaxWidth(), invalid = room != null && name.isBlank(), placeholder = "예: 명신관 301 PC실") }
            MSField("캠퍼스") { MSSegmented(listOf("1캠퍼스", "2캠퍼스"), Campus.entries.indexOf(campus), { campus = Campus.entries[it] }) }
            MSField("정원", Modifier.width(RSCapacityFieldWidth)) { MSInput(capacity, { capacity = it.filter(Char::isDigit) }, Modifier.fillMaxWidth(), suffix = "석", invalid = room != null && cap == null) }
        }
    }

    /** 3. 운영 메모, 고장 PC. 그 아래에 고장 PC를 뺀 좌석 안내와 정원 초과 경고가 붙는다. */
    @Composable
    fun thirdRow() {
        Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.lg)) {
            MSField("운영 메모", Modifier.weight(1f), optional = true, help = "이 강의실을 배정할 때 표시됩니다.") { MSInput(note, { note = it }, Modifier.fillMaxWidth(), placeholder = "예: 최후순위 배정 · 순헌칼리지 통보 필수") }
            MSField("고장 PC", Modifier.width(RSBrokenFieldWidth), optional = true, error = "정원 이하로 입력하세요.".takeIf { tooManyBroken }) { MSInput(broken, { broken = it.filter(Char::isDigit) }, Modifier.fillMaxWidth(), suffix = "대", invalid = tooManyBroken) }
        }
        // 고장 PC가 있을 때: 인원과 비교하는 좌석 수
        if (brokenCount > 0 && usable != null && usable >= 0) HelpText("인원은 고장 PC를 뺀 ${usable}석과 비교합니다.", c.textSecondary)
        // 저장된 강의실의 좌석을 줄여 인원이 넘치는 사용이 생길 때: 정원 초과 경고
        if (room != null && usable != null && usable < room.usableSeats && overCount > 0) {
            MSBannerText(Tone.Warning, "이렇게 강의실 정원이나 고장 PC 수를 수정하면 사용 인원이 정원을 넘는 사용이 ${overCount}건 생깁니다. 이대로 저장하면 해당 사용에는 ‘정원 초과’ 경고가 표시됩니다.")
        }
    }

    /**
     * 4. 설치된 프로그램. 위에서부터:
     *  1. 제목: 설치된 프로그램 수와 기본 제공·사용자 설치 수
     *  2. 추가 줄: 프로그램 고르기, 기본 제공|사용자 설치, 설치일, 설치한 사람(사용자 설치일 때만), 추가
     *  3. 등록된 프로그램이 하나도 없을 때의 안내
     *  4. 설치 목록 표: 프로그램 | 구분 | 설치일 | 설치한 사람 | 빼기
     *  5. 목록에서 빼도 사용은 남는다는 안내
     */
    @Composable
    fun programSection() {
        Column(verticalArrangement = Arrangement.spacedBy(MSSpace.ml)) {
            MSDivider()
            // 1. 제목
            SectionTitle("설치된 프로그램", "${installs.size}개 · 기본 제공 ${installs.count { it.installType == InstallType.DEFAULT }} · 사용자 설치 ${installs.count { it.installType == InstallType.USER_INSTALLED }}")
            // 2. 추가 줄: 자리가 모자라면 다음 줄로 넘어간다.
            FlowRow(itemVerticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.md), verticalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
                // 아직 설치 목록에 없는 프로그램만 고를 수 있다.
                val candidates = programs.filter { p -> installs.none { it.programId == p.id } }
                MSSelect(addProgram?.name ?: "프로그램 고르기", candidates.map { it.name }, { addProgram = candidates[it] }, Modifier.width(RSProgramSelectWidth), enabled = candidates.isNotEmpty())
                MSSegmented(listOf("기본 제공", "사용자 설치"), InstallType.entries.indexOf(addType), { addType = InstallType.entries[it] })
                DateField(addDate, { addDate = it }, Modifier.width(RSInstallDateFieldWidth))
                if (addType == InstallType.USER_INSTALLED) MSInput(addBy, { addBy = it }, Modifier.width(RSInstallerFieldWidth), placeholder = "설치한 사람")
                MSButton("추가", {
                    val p = addProgram ?: return@MSButton
                    installs = installs + ClassroomProgramDTO(room?.id ?: ClassroomId(0), p.id, addType, parseDate(addDate), addBy.trim().takeIf { addType == InstallType.USER_INSTALLED })
                    addProgram = null
                    addBy = ""
                }, enabled = addProgram != null && parseDate(addDate) != null && (addType == InstallType.DEFAULT || addBy.isNotBlank()))
            }
            // 3. 고를 프로그램이 아예 없을 때
            if (programs.isEmpty()) HelpText("등록된 프로그램이 없어요. 설정의 ‘프로그램’에서 먼저 추가해 주세요.", c.textSecondary)
            // 4. 설치 목록 표(프로그램 이름순)
            MSPanel(Modifier.fillMaxWidth()) {
                HeadRow {
                    Head("프로그램", Modifier.weight(1f))
                    Head("구분", Modifier.width(RSInstallTypeWidth))
                    Head("설치일", Modifier.width(RSInstalledOnWidth))
                    Head("설치한 사람", Modifier.width(RSInstallerWidth))
                    Spacer(Modifier.width(RSInstallRemoveWidth))
                }
                installs.sortedBy { programOf(it)?.name }.forEachIndexed { i, cp ->
                    val p = programOf(cp) ?: return@forEachIndexed
                    val isDefault = cp.installType == InstallType.DEFAULT
                    TableRow(i, false, {}) {
                        Cell(p.name, Modifier.weight(1f), strong = true)
                        Box(Modifier.width(RSInstallTypeWidth)) { MSBadge(if (isDefault) "기본 제공" else "사용자 설치", if (isDefault) Badge.Muted else Badge.Neutral) }
                        Cell(cp.installedOn?.input() ?: "—", Modifier.width(RSInstalledOnWidth))
                        Cell(cp.installerName ?: "—", Modifier.width(RSInstallerWidth))
                        MSButton(null, { installs = installs - cp }, kind = Btn.Quiet, size = BtnSize.Sm, icon = Lucide.x, tooltip = "목록에서 빼기")
                    }
                }
            }
            // 5. 빼기 안내
            Txt("목록에서 빼도 그 프로그램을 필요로 하는 사용은 지워지지 않고, ‘프로그램 없음’ 안내만 생겨요.", MSType.caption, c.textSecondary)
        }
    }

    /** 5. 아래 고정: 왼쪽에 강의실 지우기(저장된 강의실일 때만), 오른쪽에 저장하지 않은 변경 수·되돌리기·저장 확인 */
    @Composable
    fun footer() {
        DetailFooter(
            dirty = dirty,
            // 되돌리기: 모든 칸을 저장된 값으로 되돌리고, 추가 줄에서 고른 프로그램도 비운다.
            onRevert = {
                installs = original
                addProgram = null
                name = room?.name ?: ""
                campus = room?.campus ?: Campus.CAMPUS_1
                capacity = room?.capacity?.toString() ?: ""
                broken = room?.brokenSeats?.takeIf { it > 0 }?.toString() ?: ""
                note = room?.note.orEmpty()
            },
            onSave = { save() },
            saveLabel = "저장 확인", canSave = valid && dirty > 0,
        ) { if (room != null) MSButton("강의실 지우기…", { confirmDelete = true }, kind = Btn.DangerWeak, size = BtnSize.Sm) }
    }

    /** 강의실 지우기 확인 창. 완료되지 않은 사용이 있으면 제목에 그 건수가 나오고 삭제 확인 단추가 없다. */
    @Composable
    fun deleteDialog() {
        if (confirmDelete && room != null) MSConfirmDialog(
            if (usageCount > 0) "${room.name}에 미완료 사용 ${usageCount}건 있음" else "‘${room.name}’ 강의실을 삭제하시겠습니까?",
            "지난 사용과 취소된 신청을 포함해 사용 기록이나 설치된 프로그램이 남아 있으면 삭제할 수 없습니다.",
            confirmLabel = "삭제 확인", cancelLabel = "닫기", confirmKind = Btn.Danger, spacerBeforeButtons = true, onDismiss = { confirmDelete = false },
            onConfirm = if (usageCount == 0) ({
                confirmDelete = false
                appState.write(
                    "강의실 ${quoted(room.name, "이", "가")} 삭제됨",
                    then = {
                        if (appState.roomId == room.id) appState.roomId = null
                        onSelect(null)
                    },
                ) { deleteClassroom(room.id) }
            }) else null,
        )
    }

    /** 새 강의실 창. Ctrl+Enter(맥에서는 ⌘+Enter)는 어느 칸에 있든 추가 확인과 같다. 입력한 칸이 있으면 닫을 때 버릴지 묻는다. */
    @Composable
    fun addDialog() {
        val typed = listOf(name, capacity, broken, note).any { it.isNotBlank() } || installs.isNotEmpty()
        MSDialog(
            "새 강의실의 정보를 입력하세요", "Ctrl+Enter 추가 · Esc 닫기", width = RSAddDialogWidth,
            modifier = Modifier.onPreviewKeyEvent { e ->
                when {
                    e.type != KeyEventType.KeyDown -> false
                    (e.key == Key.Enter || e.key == Key.NumPadEnter) && (e.isCtrlPressed || e.isMetaPressed) -> {
                        save()
                        true
                    }
                    e.key == Key.Escape -> {
                        appState.guardDiscard(typed) { onClose() }
                        true
                    }
                    else -> false
                }
            },
            footer = {
                MSButton("닫기", { appState.guardDiscard(typed) { onClose() } })
                MSButton("추가 확인", { save() }, kind = Btn.Primary, enabled = valid)
            },
        ) {
            secondRow()
            thirdRow()
            // 설치 프로그램을 적다가 누른 Enter로 강의실이 추가되지 않게 한다.
            CompositionLocalProvider(LocalInputDialog provides null) { programSection() }
        }
    }

    if (room == null) {
        addDialog()
        return
    }
    Column(Modifier.fillMaxSize()) {
        // 1~4번은 스크롤되고, 5번은 아래에 고정된다.
        Column(Modifier.weight(1f).fadingVerticalScroll().padding(MSSpace.xxxl), verticalArrangement = Arrangement.spacedBy(MSSpace.xxl)) {
            firstRow()
            secondRow()
            thirdRow()
            programSection()
        }
        footer()
    }
    deleteDialog()
}
