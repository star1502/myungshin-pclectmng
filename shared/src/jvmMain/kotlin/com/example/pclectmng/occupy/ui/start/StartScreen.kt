package com.example.pclectmng.occupy.ui.start

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.pclectmng.occupy.ui.Recent
import com.example.pclectmng.occupy.ui.chooseFile
import com.example.pclectmng.occupy.ui.common.Btn
import com.example.pclectmng.occupy.ui.common.BtnSize
import com.example.pclectmng.occupy.ui.common.CrBannerText
import com.example.pclectmng.occupy.ui.common.CrButton
import com.example.pclectmng.occupy.ui.common.CrDivider
import com.example.pclectmng.occupy.ui.common.CrPanel
import com.example.pclectmng.occupy.ui.common.CrType
import com.example.pclectmng.occupy.ui.common.HelpText
import com.example.pclectmng.occupy.ui.common.Ic
import com.example.pclectmng.occupy.ui.common.LocalPalette
import com.example.pclectmng.occupy.ui.common.Lucide
import com.example.pclectmng.occupy.ui.common.Tone
import com.example.pclectmng.occupy.ui.common.Txt
import java.nio.file.Files
import java.nio.file.Path
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** 시작 — 파일 열기. 기록은 .sqlite 파일 하나에 저장된다. */
@Composable
fun StartScreen(onOpen: (Path) -> Unit, error: String?) {
    val c = LocalPalette.current
    var recent by remember { mutableStateOf(Recent.list()) }
    Box(Modifier.fillMaxSize().background(c.surfaceWindow).verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.width(600.dp).padding(top = 96.dp, bottom = 48.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Txt("시작할 파일을 골라 주세요", CrType.title1)
                Txt("강의실 사용 기록은 파일 하나(.sqlite)에 저장돼요. 지난번에 쓴 파일을 열면 그동안의 기록이 그대로 이어져요.", CrType.body, c.textSecondary)
            }
            if (error != null) CrBannerText(Tone.Danger, error)
            if (recent.isNotEmpty()) {
                CrPanel(Modifier.fillMaxWidth()) {
                    recent.forEachIndexed { i, path ->
                        if (i > 0) CrDivider()
                        RecentRow(path, primary = i == 0, onOpen = { onOpen(path) }, onForget = {
                            Recent.remove(path)
                            recent = Recent.list()
                        })
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CrButton("다른 파일 열기…", { chooseFile(save = false)?.let(onOpen) }, Modifier.weight(1f), icon = Lucide.folderOpen)
                CrButton("새 파일 만들기…", { chooseFile(save = true)?.let(onOpen) }, Modifier.weight(1f), icon = Lucide.plus)
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Ic(Lucide.lock, c.textSecondary, Modifier.padding(top = 2.dp), 14.dp)
                    Txt("공유 폴더의 파일은 한 번에 한 사람만 고치는 것을 권해요. 다른 사람이 같은 파일을 고치고 있으면 변경이 서로 덮어쓰일 수 있어요.", CrType.table, c.textSecondary)
                }
            }
        }
    }
}

@Composable
private fun RecentRow(path: Path, primary: Boolean, onOpen: () -> Unit, onForget: () -> Unit) {
    val c = LocalPalette.current
    val exists = Files.exists(path)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Txt(path.fileName.toString(), CrType.bodyStrong, if (exists) c.text else c.textSecondary, maxLines = 1)
            if (exists) {
                val modified = Files.getLastModifiedTime(path).toInstant().atZone(ZoneId.systemDefault())
                Txt("${path.parent} · ${modified.format(DateTimeFormatter.ofPattern("M월 d일 HH:mm"))}에 저장됨", CrType.caption, c.textSecondary, maxLines = 1)
            } else {
                HelpText("이 파일이 원래 위치에 없음. 파일이 옮겨졌거나 이름이 바뀌었을 가능성 있음.", c.warningText, Lucide.triangleAlert)
            }
        }
        if (exists) CrButton("열기", onOpen, kind = if (primary) Btn.Primary else Btn.Secondary, size = BtnSize.Sm)
        else CrButton("목록에서 빼기", onForget, kind = Btn.Quiet, size = BtnSize.Sm)
    }
}
