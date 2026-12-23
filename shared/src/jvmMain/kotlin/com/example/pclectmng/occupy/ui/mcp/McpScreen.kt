package com.example.pclectmng.occupy.ui.mcp

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.pclectmng.occupy.DTO.McpOutcome
import com.example.pclectmng.occupy.format.hm
import com.example.pclectmng.occupy.format.label
import com.example.pclectmng.occupy.ui.*
import com.example.pclectmng.occupy.ui.common.*

/** 화면에 싣는 가장 최근 기록의 수 */
private const val SHOWN = 300

private val TimeWidth = 72.dp
private val ToolWidth = 140.dp
private val OutcomeWidth = 80.dp

/** AI 사용 등록: AI가 MCP로 조회·등록한 동작을 날짜별로 최근 것부터 보여 준다. 등록한 줄을 누르면 그 신청의 상세가 열린다. */
@Composable
fun McpScreen(appState: AppState) {
    val all = appState.inbox.mcpActivities
    Column(Modifier.fillMaxSize().background(LocalPalette.current.surface)) {
        ScreenHeader(View.Mcp.title, subtitle = AI_REGISTRATION_HELP, trailing = { ScreenActions(appState) })
        appState.aiConnections?.let { AiConnectionList(appState, it) }
        appState.inbox.aiSwitchState?.let { AiSwitchPanel(appState, it) }
        Txt(
            "조회: 내용만 확인함 · 등록: 시간표에 추가됨 · 등록 안 함, 처리 실패: 시간표가 변경되지 않음",
            MSType.caption, LocalPalette.current.textSecondary, Modifier.padding(horizontal = MSSpace.xxxl, vertical = MSSpace.md),
        )
        HeadRow {
            Head("시각", Modifier.width(TimeWidth))
            Head("동작", Modifier.width(ToolWidth))
            Head("결과", Modifier.width(OutcomeWidth))
            Head("내용", Modifier.weight(1f))
        }
        Column(Modifier.weight(1f).fadingVerticalScroll()) {
            all.takeLast(SHOWN).asReversed().groupBy { it.at.date }.forEach { (date, inDay) ->
                GroupBand("${date.label()} · ${inDay.size}건")
                inDay.forEachIndexed { i, a ->
                    val target = a.usageId?.let { PeekTarget(it) }
                    TableRow(i, selected = target != null && appState.peekWhat == target, onClick = target?.let { { appState.peekWhat = it } }) {
                        Cell(a.at.time.hm(), Modifier.width(TimeWidth), muted = true)
                        Cell(a.tool, Modifier.width(ToolWidth))
                        Box(Modifier.width(OutcomeWidth)) {
                            when (a.outcome) {
                                McpOutcome.READ -> Txt(a.outcome.label, MSType.table, LocalPalette.current.textSecondary)
                                McpOutcome.REGISTERED -> MSBadge(a.outcome.label, Badge.Info)
                                McpOutcome.DECLINED -> MSBadge(a.outcome.label, Badge.Muted)
                                McpOutcome.REJECTED -> MSBadge(a.outcome.label, Badge.Warning)
                            }
                        }
                        Cell(a.summary, Modifier.weight(1f), strong = a.outcome == McpOutcome.REGISTERED)
                    }
                }
            }
            if (all.isEmpty()) MSEmpty("AI 사용 내역이 없음", "AI로 조회하거나 등록한 내역이 표시됩니다.", Modifier.fillMaxWidth(), icon = Lucide.terminal)
        }
    }
}
