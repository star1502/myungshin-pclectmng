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

/** AI 앱마다 연결 상태와 연결·해제 단추를 한 줄씩 보여 준다. */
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
        Txt("AI로 조회한 사용 이름·사용자·부서는 그 AI 회사로 전송돼요. 저장된 연락처와 메모는 전송되지 않아요.", MSType.caption, c.textSecondary)
    }
    MSDivider(color = c.line)
}

private fun AiConnectionDTO.help(): String = when (state) {
    AiConnectionState.NOT_INSTALLED -> "이 컴퓨터에서 ${app.label} 앱을 찾지 못했어요. 설치하고 한 번 실행한 뒤 다시 열어 주세요."
    AiConnectionState.DISCONNECTED -> "연결하면 ${app.label}에 말로 부탁해 빈 강의실을 찾고 사용을 등록할 수 있어요."
    AiConnectionState.CONNECTED -> "${app.label}를 완전히 종료했다가 다시 켜면 쓸 수 있어요. 쓰는 동안에는 이 프로그램을 켜 두세요."
    AiConnectionState.OUTDATED -> "연결해 둔 프로그램의 위치가 바뀌었거나 연결이 꺼져 있어요."
}
