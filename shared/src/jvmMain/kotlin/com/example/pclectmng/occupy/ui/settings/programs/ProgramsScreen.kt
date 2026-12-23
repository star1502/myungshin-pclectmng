package com.example.pclectmng.occupy.ui.settings.programs

import com.example.pclectmng.occupy.ui.settings.SettingsHeader
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.ClassroomProgramDTO
import com.example.pclectmng.occupy.DTO.ProgramDTO
import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.model.InstallType
import com.example.pclectmng.occupy.ui.*
import com.example.pclectmng.occupy.ui.common.*

/**
 * 설정 → 프로그램. 위에서부터:
 *  1. 머리: 제목과 프로그램 수, 프로그램 찾기, 프로그램 추가
 *  2. 왼쪽은 프로그램 표, 오른쪽은 고른 프로그램의 상세([ProgramUses], [ProgramActions])
 * ‘프로그램 추가’를 누르면 새 이름을 적는 창이 열린다.
 */
@Composable
fun ProgramsScreen(appState: AppState, rooms: List<ClassroomDTO>) {
    val c = LocalPalette.current
    val programs = appState.screenData { programs() } ?: return
    val installs = appState.screenData { classroomPrograms() } ?: return
    /** 프로그램이 하나라도 필요한 사용(취소된 것 포함) */
    val needing = appState.screenData { allUsages().filter { it.usingPrograms.isNotEmpty() } } ?: return
    var selected by remember { mutableStateOf(programs.firstOrNull()?.id) }
    var query by remember { mutableStateOf("") }
    // 새 프로그램 창에 적고 있는 이름. null이면 창이 닫혀 있다.
    var newName by remember { mutableStateOf<String?>(null) }
    val shown = programs.filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }
    val current = programs.firstOrNull { it.id == selected }

    /**
     * 새 프로그램 창. 위에서부터 이름 칸, 이미 있는 비슷한 이름의 경고.
     * 추가가 끝나면 새 프로그램이 목록에서 선택되고 창이 닫힌다.
     */
    @Composable
    fun addDialog() {
        newName?.let { value ->
            MSConfirmDialog(
                "새 프로그램의 이름을 적으세요", "같은 프로그램이 두 이름으로 나뉘지 않도록, 이미 있는 이름과 비슷한지 확인하세요.",
                confirmLabel = "추가 확인", cancelLabel = "닫기", confirmEnabled = value.isNotBlank(), spacerBeforeButtons = true,
                onDismiss = { appState.guardDiscard(value.isNotBlank()) { newName = null } },
                onConfirm = {
                    appState.write(
                        "${quoted(value.trim(), "이", "가")} 프로그램 목록에 추가됨",
                        then = {
                            selected = it.id
                            newName = null
                        },
                    ) { addProgram(value) }
                },
            ) {
                MSInput(value, { newName = it }, Modifier.fillMaxWidth(), placeholder = "예: Python 3.12")
                // 비슷한 이름: 한쪽 이름이 다른 쪽 이름에 들어 있는 것(대소문자 무시)
                val similar = programs.filter { value.isNotBlank() && (it.name.contains(value.trim(), true) || value.trim().contains(it.name, true)) }
                if (similar.isNotEmpty()) HelpText("비슷한 이름 있음: ${similar.joinToString(", ") { it.name }}", c.warningText, Lucide.triangleAlert)
            }
        }
    }

    Column(Modifier.fillMaxSize().background(c.surface)) {
        SettingsHeader(appState, "${programs.size}개") {
            MSInput(query, { query = it }, Modifier.width(SearchFieldWidth), placeholder = "프로그램 찾기", leading = Lucide.search)
            MSButton("프로그램 추가", { newName = "" }, size = BtnSize.Sm, icon = Lucide.plus)
        }
        MasterDetailSplit(
            Modifier.weight(1f), detailWidth = PeekWidth, showDetail = current != null,
            // 프로그램 표: 프로그램 | 강의실 | 구분 | 필요한 사용 | 마지막 설치
            list = {
                HeadRow {
                    Head("프로그램", Modifier.weight(1f))
                    Head("강의실", Modifier.width(PSRoomCountWidth), TextAlign.End)
                    Head("구분", Modifier.width(PSInstallTypeWidth))
                    Head("필요한 사용", Modifier.width(PSNeedingWidth), TextAlign.End)
                    Head("마지막 설치", Modifier.width(PSLastInstallWidth))
                }
                Column(Modifier.weight(1f).fadingVerticalScroll()) {
                    shown.forEachIndexed { i, p ->
                        val ins = installs.filter { it.programId == p.id }
                        val user = ins.count { it.installType == InstallType.USER_INSTALLED }
                        // 구분: 설치된 강의실 가운데 사용자 설치가 몇 곳인지
                        val installType = when {
                            ins.isEmpty() -> "—"
                            user == 0 -> "기본 제공"
                            user == ins.size -> "사용자 설치 $user"
                            else -> "기본 제공 · 사용자 설치 $user"
                        }
                        val neededCount = needing.count { u -> u.usingPrograms.any { it.id == p.id } }
                        TableRow(i, p.id == selected, { appState.leaveForm { selected = p.id } }) {
                            Cell(p.name, Modifier.weight(1f), strong = true)
                            Cell("${ins.size}", Modifier.width(PSRoomCountWidth), align = TextAlign.End)
                            Cell(installType, Modifier.width(PSInstallTypeWidth))
                            Cell("$neededCount", Modifier.width(PSNeedingWidth), align = TextAlign.End)
                            Cell(ins.mapNotNull { it.installedOn }.maxOrNull()?.input() ?: "—", Modifier.width(PSLastInstallWidth))
                        }
                    }
                    if (programs.isEmpty()) MSEmpty(
                        "프로그램이 없어요", "‘프로그램 추가’로 강의실에 설치된 프로그램을 등록해 주세요.",
                        Modifier.fillMaxWidth(), icon = Lucide.monitor, actionLabel = "프로그램 추가", onAction = { newName = "" },
                    )
                }
            },
            // 상세: 위는 설치된 강의실과 필요한 사용(스크롤됨), 아래에 이름 바꾸기와 삭제(고정)
            detail = {
                val p = current ?: return@MasterDetailSplit
                key(p.id, appState.revision) {
                    Column(Modifier.fillMaxSize()) {
                        var rename by remember { mutableStateOf(p.name) }
                        // 고쳐 적은 이름이 있으면 다른 곳으로 옮길 때 버릴지 묻는다.
                        ReportUnsaved(appState, rename.trim() != p.name && rename.isNotBlank(), form = true)
                        val ins = installs.filter { it.programId == p.id }
                        val needed = needing.filter { u -> !u.isCanceled && u.usingPrograms.any { it.id == p.id } }
                        ProgramUses(p, rooms, ins, needed, Modifier.weight(1f))
                        MSDivider()
                        ProgramActions(appState, p, rename, { rename = it }, inUse = ins.isNotEmpty() || needed.isNotEmpty()) { selected = null }
                    }
                }
            },
        )
    }
    addDialog()
}

/**
 * 프로그램 상세의 위쪽. 위에서부터:
 *  1. 머리: ‘프로그램’과 프로그램 이름
 *  2. 설치된 강의실: 강의실마다 구분과 설치일
 *  3. 필요한 사용: 사용마다 이름과 쓰는 강의실. 그 강의실에 이 프로그램이 없으면 경고가 붙는다.
 * [installs]는 이 프로그램의 설치 목록이고, [needed]는 이 프로그램이 필요한 사용 가운데 취소되지 않은 것이다.
 */
@Composable
private fun ProgramUses(program: ProgramDTO, rooms: List<ClassroomDTO>, installs: List<ClassroomProgramDTO>, needed: List<RoomUsageDTO>, modifier: Modifier) {
    val c = LocalPalette.current
    fun roomName(id: ClassroomId) = rooms.firstOrNull { it.id == id }?.name
    fun roomNames(ids: List<ClassroomId>) = ids.mapNotNull { roomName(it) }.joinToString(", ")
    Column(modifier.fadingVerticalScroll().padding(MSSpace.xl), verticalArrangement = Arrangement.spacedBy(MSSpace.xl)) {
        // 1. 머리
        Column {
            Txt("프로그램", MSType.caption, c.textSecondary)
            Txt(program.name, MSType.title2)
        }
        // 2. 설치된 강의실: 강의실 이름 … 기본 제공|사용자 설치 · 설치일
        Txt("설치된 강의실 · ${installs.size}", MSType.tableStrong, c.textSecondary)
        installs.forEach { cp ->
            Row {
                Txt(roomName(cp.classroomId).orEmpty(), MSType.table, modifier = Modifier.weight(1f))
                Txt("${if (cp.installType == InstallType.DEFAULT) "기본 제공" else "사용자 설치"} · ${cp.installedOn?.input() ?: "—"}", MSType.table.tnum(), c.textSecondary)
            }
        }
        MSDivider()
        // 3. 필요한 사용: 사용 이름 · 쓰는 강의실
        Txt("필요한 사용 · ${needed.size}", MSType.tableStrong, c.textSecondary)
        needed.forEach { u ->
            val usedRooms = u.roomOccupancies.map { it.classroomId }.distinct()
            // 쓰는 강의실 가운데 이 프로그램이 설치되지 않은 곳
            val missing = usedRooms.filter { r -> installs.none { it.classroomId == r } }
            Column {
                Txt("${u.usageName} · ${roomNames(usedRooms)}", MSType.table)
                if (missing.isNotEmpty()) HelpText("${roomNames(missing)}에 이 프로그램 없음", c.warningText, Lucide.triangleAlert)
            }
        }
    }
}

/**
 * 프로그램 상세 아래에 고정된 칸. 위에서부터:
 *  1. 새 이름 칸, 변경 확인, 삭제…
 *  2. 설치한 강의실이나 필요로 하는 사용이 있을 때([inUse]): 삭제가 막힌 까닭
 * [rename]은 새 이름 칸의 글자이고, 고친 글자는 [onRename]으로 전달된다. 삭제가 끝나면 [onDeleted]가 실행된다.
 */
@Composable
private fun ProgramActions(appState: AppState, program: ProgramDTO, rename: String, onRename: (String) -> Unit, inUse: Boolean, onDeleted: () -> Unit) {
    val c = LocalPalette.current
    Column(Modifier.padding(MSSpace.xl), verticalArrangement = Arrangement.spacedBy(MSSpace.md)) {
        // 1. 이름 바꾸기와 삭제. 삭제는 한 번 더 물은 뒤 실행된다.
        Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
            MSInput(rename, onRename, Modifier.weight(1f))
            MSButton("변경 확인", { appState.write("프로그램 이름이 ‘${rename.trim()}’${withRo(rename.trim()).removePrefix(rename.trim())} 변경됨") { renameProgram(program.id, rename) } }, enabled = rename.isNotBlank() && rename.trim() != program.name)
            MSButton("삭제…", {
                appState.sheet = Sheet.Confirm("프로그램 삭제", "‘${program.name}’ 프로그램을 삭제하시겠습니까?") { appState.write("프로그램 삭제 완료", then = { onDeleted() }) { deleteProgram(program.id) } }
            }, kind = Btn.DangerWeak, enabled = !inUse)
        }
        // 2. 삭제가 막혔을 때의 안내
        if (inUse) Txt("이 프로그램을 설치한 강의실이나 필요로 하는 사용이 있어서 지우기가 막혀 있어요.", MSType.caption, c.textSecondary)
    }
}
