package com.example.pclectmng.occupy.ui.mcp

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.pclectmng.occupy.DTO.AiConnectionDTO
import com.example.pclectmng.occupy.DTO.AiConnectionState
import com.example.pclectmng.occupy.api.AiConnections
import com.example.pclectmng.occupy.api.ApiException
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.common.*

/** 처음 쓰는 순서를 알려 주고, AI 앱마다 연결 상태와 연결·해제 단추를 한 줄씩 보여 준다. */
@Composable
internal fun AiConnectionList(appState: AppState, connections: AiConnections) {
    var all by remember { mutableStateOf(connections.all()) }
    fun change(work: () -> Unit) {
        try {
            work()
        } catch (e: ApiException) {
            appState.error = e.message
        }
        all = connections.all()
    }
    val c = LocalPalette.current
    Column(Modifier.fillMaxWidth().padding(horizontal = MSSpace.xxxl, vertical = MSSpace.lg), verticalArrangement = Arrangement.spacedBy(MSSpace.md)) {
        Txt("처음 쓰는 방법", MSType.tableStrong)
        FIRST_STEPS.forEachIndexed { i, step ->
            Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
                Txt("${i + 1}.", MSType.tableStrong)
                Txt(step, MSType.table, modifier = Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(MSSpace.xs))
        all.forEach { ai ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.lg)) {
                Txt(ai.app.label, MSType.tableStrong, modifier = Modifier.width(88.dp))
                Box(Modifier.width(88.dp)) {
                    when (ai.state) {
                        AiConnectionState.CONNECTED -> MSBadge("연결됨", Badge.Info)
                        AiConnectionState.OUTDATED -> MSBadge("다시 연결 필요", Badge.Warning)
                        AiConnectionState.DISCONNECTED, AiConnectionState.NOT_INSTALLED -> Txt("연결 안 됨", MSType.table, c.textSecondary)
                    }
                }
                Txt(ai.help(), MSType.table, c.textSecondary, Modifier.weight(1f))
                if (ai.state == AiConnectionState.CONNECTED) MSButton("연결 해제", { change { connections.disconnect(ai.app) } })
                else MSButton(
                    if (ai.state == AiConnectionState.OUTDATED) "${ai.app.label}와 다시 연결" else "${ai.app.label}와 연결",
                    { change { connections.connect(ai.app) } }, kind = Btn.Primary, enabled = ai.state != AiConnectionState.NOT_INSTALLED,
                )
            }
        }
        Txt("AI로 조회한 사용 이름·사용자·부서는 해당 AI 회사로 전송됩니다. 저장된 연락처와 메모는 전송되지 않습니다.", MSType.caption, c.textSecondary)
    }
    MSDivider(color = c.line)
}

/** AI 앱은 창을 닫아도 계속 실행되므로, 새 설정이 읽히려면 완전히 종료해야 한다. 종료하는 방법은 운영체제마다 다르다. */
private val QUIT = if (System.getProperty("os.name").startsWith("Mac")) "창을 닫아도 앱은 종료되지 않습니다. AI 앱의 창을 누르고 키보드의 ⌘(command)와 Q를 함께 누르세요."
else "창을 닫아도 앱이 종료되지 않을 수 있습니다. 화면 오른쪽 아래의 시계 옆에서 AI 앱 아이콘을 마우스 오른쪽 버튼으로 누르고 종료를 선택하세요."

private val FIRST_STEPS = listOf(
    "사용하는 AI 앱의 연결 버튼을 누르세요. 컴퓨터에 설치한 앱만 연결할 수 있으며, 웹사이트와 휴대폰 앱은 연결할 수 없습니다.",
    "연결한 AI 앱을 완전히 종료한 뒤 다시 실행하세요. $QUIT",
    "이 프로그램에서 파일을 연 상태로 AI 앱의 대화창에 요청할 내용을 입력하세요. 예: 다음 주 화요일 10시부터 12시까지 40명이 사용할 빈 강의실을 찾아 줘",
    "AI 앱에서 등록을 요청하면 이 프로그램에 확인하는 창이 뜹니다. 날짜·시간·강의실을 확인하고 사용자와 연락처를 입력한 뒤 ‘등록’을 누르면 시간표에 저장됩니다.",
)

private fun AiConnectionDTO.help(): String = when (state) {
    AiConnectionState.NOT_INSTALLED -> "이 컴퓨터에서 ${app.label} 앱을 찾지 못했습니다. 앱을 설치하고 한 번 실행한 뒤 이 화면을 다시 여세요."
    AiConnectionState.DISCONNECTED -> "연결하면 ${app.label}에서 빈 강의실을 찾고 사용 등록을 요청할 수 있습니다."
    AiConnectionState.CONNECTED -> "${app.label}를 완전히 종료한 뒤 다시 실행하면 사용할 수 있습니다."
    AiConnectionState.OUTDATED -> "프로그램 폴더의 위치가 바뀌었거나 연결이 꺼져 있습니다. 다시 연결한 뒤 ${app.label}를 종료하고 다시 실행하세요."
}
