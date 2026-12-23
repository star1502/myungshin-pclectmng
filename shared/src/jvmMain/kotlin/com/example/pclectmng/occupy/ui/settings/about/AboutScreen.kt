package com.example.pclectmng.occupy.ui.settings.about

import com.example.pclectmng.occupy.ui.tour.tourTarget
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.*
import androidx.compose.ui.unit.*
import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.ScreenActions
import com.example.pclectmng.occupy.ui.View
import com.example.pclectmng.occupy.ui.common.*
import java.awt.Desktop
import java.nio.file.Files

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

/**
 * 프로그램 정보. 위에서부터:
 *  1. 제목과 버전, 버전 정보 복사
 *  2. 만든 사람([MakerPanel]) | 이 컴퓨터에서([ComputerPanel])
 *  3. 이 프로그램에 쓰인 오픈소스([OpenSourcePanel])
 *  4. 오른쪽 아래의 버전·실행 환경 한 줄
 */
@Composable
fun AboutScreen(appState: AppState, rooms: List<ClassroomDTO>) {
    val c = LocalPalette.current
    val about = appState.screenData { about() } ?: return
    val size = Files.size(appState.file)
    val env = "${System.getProperty("os.name")} · Java ${System.getProperty("java.version")}"
    // 버전 정보 복사로 복사되는 글자. 4번에도 그대로 표시된다.
    val version = "강의실 사용관리 $AppVersion · 파일 형식 v${about.schemaVersion} · $env"
    // 머리 줄: 제목과 사용 등록. 그 아래 본문만 스크롤된다.
    Column(Modifier.fillMaxSize().background(c.surface)) {
        ScreenHeader(View.About.title, trailing = { ScreenActions(appState) })
        Box(Modifier.fillMaxWidth().weight(1f).background(c.surfaceWindow).fadingVerticalScroll(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.width(960.dp).padding(vertical = 32.dp), verticalArrangement = Arrangement.spacedBy(MSSpace.xl)) {
                // 1. 제목과 버전, 오른쪽에 버전 정보 복사
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Txt("강의실 사용관리", MSType.title1)
                        Txt("버전 $AppVersion · 파일 형식 v${about.schemaVersion}", MSType.table, c.textSecondary)
                    }
                    // 첫 실행 때 보여 준 화면 안내를 다시 본다.
                    MSButton("사용 안내 다시 보기", { appState.tours.start() }, icon = Lucide.info)
                    Spacer(Modifier.width(MSSpace.sm))
                    MSButton("버전 정보 복사", { copyWithToast(appState, version, "버전 정보가 복사됨") }, icon = Lucide.copy)
                }
                // 2. 같은 폭의 두 칸: 만든 사람 | 이 컴퓨터에서
                Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.xl)) {
                    MakerPanel(appState, Modifier.weight(1f))
                    ComputerPanel(appState, size, about.usageCount, rooms.size, env, Modifier.weight(1f))
                }
                // 3. 오픈소스
                OpenSourcePanel()
                // 4. 오른쪽 아래의 버전 한 줄
                Row {
                    Spacer(Modifier.weight(1f))
                    Txt(version, MSType.caption, c.textSecondary)
                }
            }
        }
    }
}

/**
 * 만든 사람. 위에서부터:
 *  1. 이름과 소속
 *  2. 연락처: 이메일, Github. 줄마다 복사 단추가 붙는다.
 *  3. 문제가 생기면 만든 사람에게 알려 달라는 안내
 */
@Composable
private fun MakerPanel(appState: AppState, modifier: Modifier) {
    val c = LocalPalette.current
    MSPanel(modifier) {
        Column(Modifier.padding(MSSpace.xl), verticalArrangement = Arrangement.spacedBy(MSSpace.md)) {
            SectionTitle("만든 사람")
            // 1. 이름과 소속
            Column(verticalArrangement = Arrangement.spacedBy(MSSpace.xxs)) {
                Txt(MakerName, MSType.title2.copy(fontSize = 17.sp, lineHeight = 24.sp))
                Txt(MakerAffiliation, MSType.table, c.textSecondary)
            }
            // 2. 연락처와 복사 단추
            MakerContacts.forEach { (label, value) ->
                DlRow(label) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
                        Txt(value, MSType.table)
                        MSButton(null, { copyWithToast(appState, value, "${if (label == "이메일") "이메일 주소" else label}가 복사됨") }, kind = Btn.Quiet, size = BtnSize.Sm, icon = Lucide.copy, tooltip = "$label 복사")
                    }
                }
            }
            // 3. 문의 안내
            MSBannerText(Tone.Info, "프로그램에 문제가 생기면 ${MakerName}님께 알려 주세요. ‘버전 정보 복사’를 누르면 버전과 실행 환경이 함께 복사됩니다.")
        }
    }
}

/**
 * 이 컴퓨터에서. 위에서부터:
 *  1. 열린 파일: 파일 경로와 폴더 열기
 *  2. 파일 크기: 크기(MB, [size]는 바이트), 사용 건수, 강의실 수
 *  3. 실행 환경: 운영체제와 Java 버전([env])
 */
@Composable
private fun ComputerPanel(appState: AppState, size: Long, usageCount: Int, roomCount: Int, env: String, modifier: Modifier) {
    MSPanel(modifier) {
        Column(Modifier.padding(MSSpace.xl), verticalArrangement = Arrangement.spacedBy(MSSpace.md)) {
            SectionTitle("이 컴퓨터에서")
            DlRow("열린 파일") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Txt(appState.file.toAbsolutePath().toString(), MSType.table, modifier = Modifier.weight(1f), maxLines = 2)
                    MSButton("폴더 열기", { Desktop.getDesktop().open(appState.file.toAbsolutePath().parent.toFile()) }, kind = Btn.Plain, size = BtnSize.Sm)
                }
            }
            DlRow("파일 크기", "${"%.1f".format(size / 1024.0 / 1024.0)}MB · 사용 ${usageCount}건 · 강의실 ${roomCount}곳")
            DlRow("실행 환경", env)
        }
    }
}

/** 이 프로그램에 쓰인 오픈소스 표([OpenSource]): 이름 | 쓰인 곳 | 라이선스 */
@Composable
private fun OpenSourcePanel() {
    MSPanel(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(MSSpace.xl)) {
            SectionTitle("이 프로그램에 쓰인 오픈소스")
            Spacer(Modifier.height(MSSpace.sm))
            Row(Modifier.fillMaxWidth().height(TableHeadHeight), verticalAlignment = Alignment.CenterVertically) {
                Head("이름", Modifier.weight(1f))
                Head("쓰인 곳", Modifier.weight(1f))
                Head("라이선스", Modifier.weight(1f))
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
}
