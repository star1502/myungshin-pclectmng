package com.example.pclectmng.occupy.ui.start

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.dp
import com.example.pclectmng.occupy.ui.Recent
import com.example.pclectmng.occupy.ui.common.*
import java.nio.file.*
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** 시작: 파일 열기. 기록은 .sqlite 파일 하나에 저장된다. */
@Composable
fun StartScreen(onOpen: (Path) -> Unit, onCreate: (Path) -> Unit, error: String?) {
    val c = LocalPalette.current
    var recent by remember { mutableStateOf(Recent.list()) }
    Box(Modifier.fillMaxSize().background(c.surfaceWindow).fadingVerticalScroll(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.width(560.dp).padding(top = 88.dp, bottom = 48.dp), verticalArrangement = Arrangement.spacedBy(MSSpace.xxxl)) {
            Column(verticalArrangement = Arrangement.spacedBy(MSSpace.lg)) {
                Box(Modifier.size(48.dp).clip(MSShape.xl).background(c.surfaceSelectedMuted).border(MSStroke.thin, c.accent.copy(alpha = 0.25f), MSShape.xl), contentAlignment = Alignment.Center) {
                    Ic(Lucide.calendarRange, c.accent, size = 24.dp)
                }
                Column(verticalArrangement = Arrangement.spacedBy(MSSpace.xs)) {
                    Txt("강의실 사용관리", MSType.title1)
                    Txt("강의실 사용 기록은 데이터베이스 파일 하나(.sqlite)에 안전하게 저장돼요.", MSType.body, c.textSecondary)
                }
            }
            if (error != null) MSBannerText(Tone.Danger, error)
            if (recent.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
                    Txt("최근 열어 본 파일", MSType.caption, c.textSecondary, Modifier.padding(start = MSSpace.xs))
                    MSPanel(Modifier.fillMaxWidth()) {
                        recent.forEachIndexed { i, path ->
                            if (i > 0) MSDivider()
                            RecentRow(
                                path,
                                primary = i == 0,
                                onOpen = { onOpen(path) },
                                onForget = {
                                    Recent.remove(path)
                                    recent = Recent.list()
                                },
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.lg)) {
                    FilePickButton("다른 파일 열기…", false, onOpen)
                    FilePickButton("새 데이터베이스 만들기", true, onCreate)
                }
            } else {
                MSPanel(Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(MSSpace.xxxl), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(MSSpace.lg)) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(MSSpace.xs)) {
                            Txt("시작할 파일을 선택하세요", MSType.title3)
                            Txt("새 파일을 만들거나 기존 .sqlite 파일을 열어 바로 시작할 수 있어요.", MSType.table, c.textSecondary)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
                            FilePickButton("새 데이터베이스 만들기", true, onCreate, Btn.Primary)
                            FilePickButton("기존 파일 열기…", false, onOpen)
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.sm), verticalAlignment = Alignment.CenterVertically) {
                Ic(Lucide.lock, c.textSecondary, size = 14.dp)
                Txt("공유 폴더의 파일이라면, 같은 데이터베이스를 동시에 여러 사람이 열지 않도록 주의하세요.", MSType.caption, c.textSecondary)
            }
        }
    }
}

@Composable
private fun RowScope.FilePickButton(label: String, save: Boolean, onPick: (Path) -> Unit, kind: Btn = Btn.Secondary) =
    MSButton(label, { chooseFile(save = save)?.let(onPick) }, Modifier.weight(1f), kind = kind, size = BtnSize.Lg, icon = if (save) Lucide.plus else Lucide.folderOpen)

@Composable
private fun RecentRow(path: Path, primary: Boolean, onOpen: () -> Unit, onForget: () -> Unit) {
    val c = LocalPalette.current
    // 확인한 직후 공유 폴더의 연결이 끊길 수 있다. 수정 시각을 읽지 못한 파일은 원래 위치에 없는 것으로 보여 준다.
    val modified = runCatching { Files.getLastModifiedTime(path).toInstant().atZone(ZoneId.systemDefault()) }.getOrNull()
    val exists = modified != null
    Row(
        Modifier.fillMaxWidth().thenIf(exists) { interactive(onOpen, shape = RectangleShape) }.padding(horizontal = MSSpace.xl, vertical = MSSpace.lg),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.lg),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MSSpace.xxs)) {
            Txt(path.fileName.toString(), MSType.bodyStrong, if (exists) c.text else c.textSecondary, maxLines = 1)
            if (modified != null) {
                Txt("경로: ${path.parent}", MSType.caption, c.textSecondary, maxLines = 1)
                Txt("마지막 저장: ${modified.format(DateTimeFormatter.ofPattern("M월 d일 HH:mm"))}", MSType.caption, c.textSecondary, maxLines = 1)
            } else HelpText("이 파일이 원래 위치에 없음. 파일이 옮겨졌거나 이름이 바뀌었을 가능성 있음.", c.warningText, Lucide.triangleAlert)
        }
        if (exists) MSButton("열기", onOpen, kind = if (primary) Btn.Primary else Btn.Secondary, size = BtnSize.Sm)
        else MSButton("목록에서 빼기", onForget, kind = Btn.Quiet, size = BtnSize.Sm)
    }
}
