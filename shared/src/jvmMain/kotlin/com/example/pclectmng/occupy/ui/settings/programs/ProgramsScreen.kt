package com.example.pclectmng.occupy.ui.settings.programs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.db.entity.InstallType
import com.example.pclectmng.occupy.DTO.ProgramDTO
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.common.Btn
import com.example.pclectmng.occupy.ui.common.MSButton
import com.example.pclectmng.occupy.ui.common.MSDialog
import com.example.pclectmng.occupy.ui.common.MSDivider
import com.example.pclectmng.occupy.ui.common.MSEmpty
import com.example.pclectmng.occupy.ui.common.MSInput
import com.example.pclectmng.occupy.ui.common.MSType
import com.example.pclectmng.occupy.ui.common.Head
import com.example.pclectmng.occupy.ui.common.HelpText
import com.example.pclectmng.occupy.ui.common.LocalPalette
import com.example.pclectmng.occupy.ui.common.Lucide
import com.example.pclectmng.occupy.ui.common.PeekWidth
import com.example.pclectmng.occupy.ui.common.Txt
import com.example.pclectmng.occupy.ui.common.input
import com.example.pclectmng.occupy.ui.common.quoted
import com.example.pclectmng.occupy.ui.common.tnum
import com.example.pclectmng.occupy.ui.common.withRo
import com.example.pclectmng.occupy.ui.onUnique
import com.example.pclectmng.occupy.ui.settings.Cell
import com.example.pclectmng.occupy.ui.settings.HeadRow
import com.example.pclectmng.occupy.ui.settings.ListRow
import com.example.pclectmng.occupy.ui.settings.SettingsHeader
import com.example.pclectmng.occupy.ui.settings.leftLine
import com.example.pclectmng.occupy.ui.common.MSSpace
import com.example.pclectmng.occupy.ui.common.SearchFieldWidth

@Composable
fun ProgramsScreen(appState: AppState, rooms: List<ClassroomDTO>) {
    val c = LocalPalette.current
    val programs = remember(appState.revision) { appState.db.programs() }
    val installs = remember(appState.revision) { appState.db.classroomPrograms() }
    /** 프로그램이 하나라도 필요한 사용 (취소된 것 포함) */
    val needing = remember(appState.revision) { appState.db.allUsages().filter { it.usingPrograms.isNotEmpty() } }
    var selected by remember { mutableStateOf(programs.firstOrNull()?.id) }
    var query by remember { mutableStateOf("") }
    var newName by remember { mutableStateOf<String?>(null) }
    val shown = programs.filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }

    Column(Modifier.fillMaxSize().background(c.surface)) {
        SettingsHeader("프로그램", "${programs.size}개") {
            MSInput(query, { query = it }, Modifier.width(SearchFieldWidth), placeholder = "프로그램 찾기", leading = Lucide.search)
            MSButton("프로그램 추가", { newName = "" }, icon = Lucide.plus)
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
                            Cell("${needing.count { u -> u.usingPrograms.any { it.id == p.id } }}", Modifier.width(80.dp), align = TextAlign.End)
                            Cell(ins.mapNotNull { it.installedOn }.maxOrNull()?.input() ?: "—", Modifier.width(100.dp))
                        }
                    }
                    if (programs.isEmpty()) MSEmpty("프로그램이 없어요", "‘프로그램 추가’로 강의실에 설치된 프로그램을 등록해 주세요.", Modifier.fillMaxWidth())
                }
            }
            val p = programs.firstOrNull { it.id == selected }
            if (p != null) {
                key(p.id, appState.revision) {
                    Column(Modifier.width(PeekWidth).fillMaxHeight().leftLine(c.line)) {
                        var rename by remember { mutableStateOf(p.name) }
                        val ins = installs.filter { it.programId == p.id }
                        val needed = needing.filter { u -> !u.isCanceled && u.usingPrograms.any { it.id == p.id } }
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(MSSpace.xl), verticalArrangement = Arrangement.spacedBy(MSSpace.xl)) {
                            Column {
                                Txt("프로그램", MSType.caption, c.textSecondary)
                                Txt(p.name, MSType.title2)
                            }
                            Txt("설치된 강의실 · ${ins.size}", MSType.tableStrong, c.textSecondary)
                            ins.forEach { cp ->
                                Row {
                                    Txt(rooms.firstOrNull { it.id == cp.classroomId }?.name.orEmpty(), MSType.table, modifier = Modifier.weight(1f))
                                    Txt("${if (cp.installType == InstallType.DEFAULT) "기본 제공" else "사용자 설치"} · ${cp.installedOn?.input() ?: "—"}", MSType.table.tnum(), c.textSecondary)
                                }
                            }
                            MSDivider()
                            Txt("필요한 사용 · ${needed.size}", MSType.tableStrong, c.textSecondary)
                            needed.forEach { u ->
                                val usedRooms = u.roomOccupancies.map { it.classroomId }.distinct()
                                val missing = usedRooms.filter { r -> ins.none { it.classroomId == r } }
                                Column {
                                    Txt("${u.usageName} · ${usedRooms.mapNotNull { r -> rooms.firstOrNull { it.id == r }?.name }.joinToString(", ")}", MSType.table)
                                    if (missing.isNotEmpty()) HelpText("${missing.mapNotNull { r -> rooms.firstOrNull { it.id == r }?.name }.joinToString(", ")}에 이 프로그램 없음", c.warningText, Lucide.triangleAlert)
                                }
                            }
                        }
                        MSDivider()
                        Column(Modifier.padding(MSSpace.xl), verticalArrangement = Arrangement.spacedBy(MSSpace.md)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
                                MSInput(rename, { rename = it }, Modifier.weight(1f))
                                MSButton("변경 확인", { appState.write("프로그램 이름이 ‘${rename.trim()}’${withRo(rename.trim()).removePrefix(rename.trim())} 변경됨", onError = onUnique("같은 이름의 프로그램이 이미 존재합니다.")) { renameProgram(p.id, rename.trim()) } }, enabled = rename.isNotBlank() && rename.trim() != p.name)
                                MSButton("삭제…", {
                                    appState.sheet = com.example.pclectmng.occupy.ui.Sheet.Confirm("프로그램 삭제", "‘${p.name}’ 프로그램을 삭제하시겠습니까?") {
                                        appState.write("프로그램 삭제 완료") { deleteProgram(p.id) }?.let { selected = null }
                                    }
                                }, kind = Btn.DangerWeak, enabled = ins.isEmpty() && needed.isEmpty())
                            }
                            if (ins.isNotEmpty() || needed.isNotEmpty()) {
                                Txt("이 프로그램을 설치한 강의실이나 필요로 하는 사용이 있어서 지우기가 막혀 있어요.", MSType.caption, c.textSecondary)
                            }
                        }
                    }
                }
            }
        }
    }
    newName?.let { value ->
        MSDialog("새 프로그램의 이름을 써 주세요", "같은 프로그램이 두 이름으로 나뉘지 않도록, 이미 있는 이름과 비슷한지 확인해 주세요.", footer = {
            Spacer(Modifier.weight(1f))
            MSButton("닫기", { newName = null })
            MSButton("추가 확인", {
                appState.write("${quoted(value.trim(), "이", "가")} 프로그램 목록에 추가됨", onError = onUnique("같은 이름의 프로그램이 이미 존재합니다.")) { insertProgram(ProgramDTO(name = value.trim())) }?.let {
                    selected = it.id
                    newName = null
                }
            }, kind = Btn.Primary, enabled = value.isNotBlank())
        }) {
            MSInput(value, { newName = it }, Modifier.fillMaxWidth(), placeholder = "예: Python 3.12")
            val similar = programs.filter { value.isNotBlank() && (it.name.contains(value.trim(), true) || value.trim().contains(it.name, true)) }
            if (similar.isNotEmpty()) HelpText("비슷한 이름 있음: ${similar.joinToString(", ") { it.name }}", c.warningText, Lucide.triangleAlert)
        }
    }
}
