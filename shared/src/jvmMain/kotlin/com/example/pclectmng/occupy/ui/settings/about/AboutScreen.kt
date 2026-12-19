package com.example.pclectmng.occupy.ui.settings.about

import com.example.pclectmng.occupy.ui.common.fadingVerticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.common.screenData
import com.example.pclectmng.occupy.ui.common.Btn
import com.example.pclectmng.occupy.ui.common.BtnSize
import com.example.pclectmng.occupy.ui.common.MSBannerText
import com.example.pclectmng.occupy.ui.common.MSButton
import com.example.pclectmng.occupy.ui.common.MSDivider
import com.example.pclectmng.occupy.ui.common.MSPanel
import com.example.pclectmng.occupy.ui.common.MSType
import com.example.pclectmng.occupy.ui.common.DlRow
import com.example.pclectmng.occupy.ui.common.Head
import com.example.pclectmng.occupy.ui.common.LocalPalette
import com.example.pclectmng.occupy.ui.common.Lucide
import com.example.pclectmng.occupy.ui.common.SectionTitle
import com.example.pclectmng.occupy.ui.common.TableHeadHeight
import com.example.pclectmng.occupy.ui.common.TableRowHeight
import com.example.pclectmng.occupy.ui.common.Tone
import com.example.pclectmng.occupy.ui.common.Txt
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.nio.file.Files
import com.example.pclectmng.occupy.ui.common.MSSpace

const val AppVersion = "1.0.0"

/** 만든 사람(디자인 ‘프로그램 정보’ 보드) */
private const val MakerName = "신윤아"
private const val MakerAffiliation = "교육대학원 컴퓨터교육전공 26 · 2026학년도 2학기 조교"
private val MakerContacts = listOf("이메일" to "yunashin@sookmyung.ac.kr", "Github" to "https://www.github.com/star1502")

private val OpenSource = listOf(
    Triple("Compose Multiplatform", "화면", "Apache License 2.0"),
    Triple("SQLite", "데이터 저장", "Public Domain"),
    Triple("sqlite-jdbc", "SQLite 연결", "Apache License 2.0"),
    Triple("kotlinx-datetime", "날짜 계산", "Apache License 2.0"),
    Triple("Lucide", "아이콘", "ISC License"),
    Triple("Pretendard", "글꼴", "SIL Open Font License 1.1"),
)

/** 프로그램 정보: 만든 사람·버전·이 컴퓨터·오픈소스 */
@Composable
fun AboutScreen(appState: AppState, rooms: List<ClassroomDTO>) {
    val c = LocalPalette.current
    val about = appState.screenData { about() } ?: return
    val usageCount = about.usageCount
    val size = Files.size(appState.file)
    val env = "${System.getProperty("os.name")} · Java ${System.getProperty("java.version")}"
    val version = "강의실 사용관리 $AppVersion · 파일 형식 v${about.schemaVersion} · $env"
    Box(Modifier.fillMaxSize().background(c.surfaceWindow).fadingVerticalScroll(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.width(960.dp).padding(vertical = 32.dp), verticalArrangement = Arrangement.spacedBy(MSSpace.xl)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Txt("강의실 사용관리", MSType.title1)
                    Txt("버전 $AppVersion · 파일 형식 v${about.schemaVersion}", MSType.table, c.textSecondary)
                }
                MSButton("버전 정보 복사", {
                    Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(version), null)
                    appState.toast = "버전 정보가 복사됨"
                }, icon = Lucide.copy)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.xl)) {
                MSPanel(Modifier.weight(1f)) {
                    Column(Modifier.padding(MSSpace.xl), verticalArrangement = Arrangement.spacedBy(MSSpace.md)) {
                        SectionTitle("만든 사람")
                        Column(verticalArrangement = Arrangement.spacedBy(MSSpace.xxs)) {
                            Txt(MakerName, MSType.title2.copy(fontSize = 17.sp, lineHeight = 24.sp))
                            Txt(MakerAffiliation, MSType.table, c.textSecondary)
                        }
                        MakerContacts.forEach { (k, v) ->
                            DlRow(k) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
                                    Txt(v, MSType.table)
                                    MSButton(null, {
                                        Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(v), null)
                                        appState.toast = "${if (k == "이메일") "이메일 주소" else k}가 복사됨"
                                    }, kind = Btn.Quiet, size = BtnSize.Sm, icon = Lucide.copy, tooltip = "$k 복사")
                                }
                            }
                        }
                        MSBannerText(Tone.Info, "프로그램에 문제가 생기면 ${MakerName}님께 알려 주세요. ‘버전 정보 복사’를 누르면 버전과 실행 환경이 함께 복사돼요.")
                    }
                }
                MSPanel(Modifier.weight(1f)) {
                    Column(Modifier.padding(MSSpace.xl), verticalArrangement = Arrangement.spacedBy(MSSpace.md)) {
                        SectionTitle("이 컴퓨터에서")
                        DlRow("열린 파일") {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Txt(appState.file.toAbsolutePath().toString(), MSType.table, modifier = Modifier.weight(1f), maxLines = 2)
                                MSButton("폴더 열기", { Desktop.getDesktop().open(appState.file.toAbsolutePath().parent.toFile()) }, kind = Btn.Plain, size = BtnSize.Sm)
                            }
                        }
                        DlRow("파일 크기", "${"%.1f".format(size / 1024.0 / 1024.0)}MB · 사용 ${usageCount}건 · 강의실 ${rooms.size}곳")
                        DlRow("실행 환경", env)
                    }
                }
            }
            MSPanel(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(MSSpace.xl)) {
                    SectionTitle("이 프로그램에 쓰인 오픈소스")
                    Spacer(Modifier.height(MSSpace.sm))
                    Row(Modifier.fillMaxWidth().height(TableHeadHeight), verticalAlignment = Alignment.CenterVertically) {
                        Head("이름", Modifier.weight(1f)); Head("쓰인 곳", Modifier.weight(1f)); Head("라이선스", Modifier.weight(1f))
                    }
                    OpenSource.forEach { (name, use, license) ->
                        MSDivider()
                        Row(Modifier.fillMaxWidth().height(TableRowHeight), verticalAlignment = Alignment.CenterVertically) {
                            Txt(name, MSType.tableStrong, modifier = Modifier.weight(1f))
                            Txt(use, MSType.table, modifier = Modifier.weight(1f))
                            Txt(license, MSType.table, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
            Row {
                Spacer(Modifier.weight(1f))
                Txt(version, MSType.caption, c.textSecondary)
            }
        }
    }
}
