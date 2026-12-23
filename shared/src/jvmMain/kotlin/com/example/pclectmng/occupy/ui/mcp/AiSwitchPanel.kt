package com.example.pclectmng.occupy.ui.mcp

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.example.pclectmng.occupy.DTO.AiSwitchState
import com.example.pclectmng.occupy.api.AiLimits
import com.example.pclectmng.occupy.format.hm
import com.example.pclectmng.occupy.format.label
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.common.*

/** AI 요청 차단 스위치와 설명, 자동으로 꺼지는 경우([AiLimits.policies])를 보여 준다. 자동으로 꺼졌으면 까닭과 시각을 함께 보여 준다. */
@Composable
internal fun AiSwitchPanel(appState: AppState, state: AiSwitchState) {
    val c = LocalPalette.current
    Column(Modifier.fillMaxWidth().padding(horizontal = MSSpace.xxxl, vertical = MSSpace.lg), verticalArrangement = Arrangement.spacedBy(MSSpace.md)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.lg)) {
            Txt(AI_SWITCH_TITLE, MSType.tableStrong)
            MSSegmented(listOf("켜짐", "꺼짐"), if (state.on) 0 else 1, { appState.inbox.switchAi(on = it == 0) })
            when {
                state.on -> Txt("AI의 조회와 등록 요청을 받는 중", MSType.table, c.textSecondary)
                state.reason != null -> MSBadge("자동으로 꺼짐", Badge.Warning)
                else -> Txt("AI의 조회와 등록 요청이 모두 거절됨", MSType.table, c.textSecondary)
            }
        }
        state.reason?.let { reason ->
            val at = state.at?.let { " (${it.date.label()} ${it.time.hm()})" }.orEmpty()
            Txt("꺼진 까닭: $reason$at. 아래 내역에서 어떤 요청이었는지 확인한 뒤 스위치를 켜세요.", MSType.table)
        }
        Txt(AI_SWITCH_HELP, MSType.table, c.textSecondary)
        AiLimits.policies.forEachIndexed { i, policy ->
            Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
                Txt("${i + 1}.", MSType.table, c.textSecondary)
                Txt(policy, MSType.table, c.textSecondary, Modifier.weight(1f))
            }
        }
        Txt("스위치가 꺼져 있는 동안에는 AI의 조회와 등록 요청이 모두 거절되며, 기다리던 등록 요청은 삭제됩니다. 자동으로 켜지지 않습니다.", MSType.caption, c.textSecondary)
    }
    MSDivider(color = c.line)
}

internal const val AI_SWITCH_TITLE = "AI 요청 차단 스위치"

internal const val AI_SWITCH_HELP =
    "이 스위치는 프로그램이 비정상적인 AI 요청을 받을 때, 그러한 요청을 차단하기 위한 스위치입니다(누전 차단기와 같은 존재). 다음 경우에 해당하면 이 스위치는 자동으로 꺼집니다."
