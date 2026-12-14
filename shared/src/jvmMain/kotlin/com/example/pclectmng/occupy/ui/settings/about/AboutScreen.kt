package com.example.pclectmng.occupy.ui.settings.about

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.pclectmng.occupy.db.SqliteConnector
import com.example.pclectmng.occupy.db.entity.ClassroomEntity
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.common.Btn
import com.example.pclectmng.occupy.ui.common.BtnSize
import com.example.pclectmng.occupy.ui.common.CrBannerText
import com.example.pclectmng.occupy.ui.common.CrButton
import com.example.pclectmng.occupy.ui.common.CrDivider
import com.example.pclectmng.occupy.ui.common.CrPanel
import com.example.pclectmng.occupy.ui.common.CrType
import com.example.pclectmng.occupy.ui.common.DlRow
import com.example.pclectmng.occupy.ui.common.Head
import com.example.pclectmng.occupy.ui.common.LocalPalette
import com.example.pclectmng.occupy.ui.common.Lucide
import com.example.pclectmng.occupy.ui.common.SectionTitle
import com.example.pclectmng.occupy.ui.common.Tone
import com.example.pclectmng.occupy.ui.common.Txt
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.nio.file.Files

const val AppVersion = "1.0.0"

/** 만든 사람 — 배포 전에 실제 이름과 연락처로 바꿔 주세요. */
private val Maker = listOf("이름" to "[만든 사람 이름]", "이메일" to "[이메일 주소]", "내선" to "[내선 번호]")

private val OpenSource = listOf(
    Triple("Compose Multiplatform", "화면", "Apache License 2.0"),
    Triple("SQLite", "데이터 저장", "Public Domain"),
    Triple("sqlite-jdbc", "SQLite 연결", "Apache License 2.0"),
    Triple("kotlinx-datetime", "날짜 계산", "Apache License 2.0"),
    Triple("Lucide", "아이콘", "ISC License"),
)

/** 프로그램 정보 — 만든 사람 · 버전 · 이 컴퓨터 · 오픈소스 */
@Composable
fun AboutScreen(s: AppState, rooms: List<ClassroomEntity>) {
    val c = LocalPalette.current
    val usageCount = remember(s.revision) { s.db.semesters().sumOf { s.db.usagesOf(it.id, includeCanceled = true).size } }
    val size = Files.size(s.file)
    val env = "${System.getProperty("os.name")} · Java ${System.getProperty("java.version")}"
    val version = "강의실 사용관리 $AppVersion · 파일 형식 v${SqliteConnector.SCHEMA_VERSION} · $env"
    Box(Modifier.fillMaxSize().background(c.surfaceWindow).verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.width(960.dp).padding(vertical = 32.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Txt("강의실 사용관리", CrType.title1)
                    Txt("버전 $AppVersion · 파일 형식 v${SqliteConnector.SCHEMA_VERSION}", CrType.table, c.textSecondary)
                }
                CrButton("버전 정보 복사", {
                    Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(version), null)
                    s.toast = "버전 정보가 복사됐어요"
                }, icon = Lucide.copy)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                CrPanel(Modifier.weight(1f)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionTitle("만든 사람")
                        Maker.forEach { (k, v) -> DlRow(k, v) }
                        CrBannerText(Tone.Info, "프로그램에 문제가 생기면 만든 사람에게 알려 주세요. ‘버전 정보 복사’를 누르면 버전과 실행 환경이 함께 복사돼요.")
                    }
                }
                CrPanel(Modifier.weight(1f)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionTitle("이 컴퓨터에서")
                        DlRow("열린 파일") {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Txt(s.file.toAbsolutePath().toString(), CrType.table, modifier = Modifier.weight(1f), maxLines = 2)
                                CrButton("폴더 열기", { Desktop.getDesktop().open(s.file.toAbsolutePath().parent.toFile()) }, kind = Btn.Plain, size = BtnSize.Sm)
                            }
                        }
                        DlRow("파일 크기", "${"%.1f".format(size / 1024.0 / 1024.0)}MB · 사용 ${usageCount}건 · 강의실 ${rooms.size}곳")
                        DlRow("실행 환경", env)
                    }
                }
            }
            CrPanel(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle("이 프로그램에 쓰인 오픈소스")
                    Row { Head("이름", Modifier.weight(1f)); Head("쓰인 곳", Modifier.weight(1f)); Head("라이선스", Modifier.weight(1f)) }
                    OpenSource.forEach { (name, use, license) ->
                        CrDivider()
                        Row {
                            Txt(name, CrType.tableStrong, modifier = Modifier.weight(1f))
                            Txt(use, CrType.table, modifier = Modifier.weight(1f))
                            Txt(license, CrType.table, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
            Row {
                Spacer(Modifier.weight(1f))
                Txt(version, CrType.caption, c.textSecondary)
            }
        }
    }
}
