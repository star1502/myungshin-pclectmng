package com.example.pclectmng.occupy.ui.mcp

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.DTO.effectiveOccupancies
import com.example.pclectmng.occupy.ui.*
import com.example.pclectmng.occupy.ui.common.*

/** AI(MCP)로 등록한 사용을 일컫는 화면의 말. 메뉴·화면·결과 창에서 같은 설명을 쓴다. */
internal const val AI_REGISTRATION_HELP = "AI를 사용하여 자동화되어 등록됨"

/** AI로 새 사용이 등록됐을 때 저절로 뜨는 결과 창. 창이 떠 있는 사이에 더 등록되면 이 창에 이어서 나온다. */
@Composable
internal fun AiRegisteredDialog(appState: AppState, sheet: Sheet.AiRegistered, rooms: List<ClassroomDTO>) {
    val title = View.Mcp.title
    // 창이 뜨기 전에 다른 곳에서 지운 신청은 빼고 보여 준다.
    val usages = appState.dialogData(title, sheet.ids) { sheet.ids.mapNotNull { findUsage(it) } } ?: return
    val only = usages.singleOrNull()
    MSDialog(
        title, AI_REGISTRATION_HELP,
        footer = {
            MSButton("닫기", { appState.sheet = null })
            if (only != null) MSButton("시간표에서 보기", { appState.showInTimetable(only) }, kind = Btn.Primary)
            else MSButton("등록 내역 보기", { appState.sheet = null; appState.go(View.Mcp) }, kind = Btn.Primary)
        },
    ) {
        val c = LocalPalette.current
        if (usages.size > 1) Txt("새로 등록된 사용 ${usages.size}건", MSType.tableStrong)
        usages.forEach { u ->
            Column(verticalArrangement = Arrangement.spacedBy(MSSpace.xs)) {
                Txt(u.usageName, MSType.bodyStrong)
                Txt("${if (u.isPending) "대여 예약" else u.usageType.label} · ${u.userName} · 모두 ${u.effectiveOccupancies().count()}회", MSType.table, c.textSecondary)
                u.roomOccupancies.forEach { o -> Txt("${rooms.firstOrNull { it.id == o.classroomId }?.name.orEmpty()} · ${o.ruleLabel()}", MSType.table) }
            }
        }
        if (usages.isNotEmpty()) Txt(
            if (only != null) "잘못 등록된 경우 ‘시간표에서 보기’를 누르고 오른쪽 상세에서 수정하거나 취소하세요."
            else "잘못 등록된 사용이 있으면 ‘등록 내역 보기’에서 해당 줄을 누르고 오른쪽 상세에서 수정하거나 취소하세요.",
            MSType.caption, c.textSecondary,
        )
        if (usages.isEmpty()) Txt("등록된 사용이 다른 곳에서 삭제되었습니다.", MSType.body)
    }
}

/** 첫 사용일의 주간 시간표로 옮겨 그 일정을 고른다. */
private fun AppState.showInTimetable(usage: RoomUsageDTO) {
    val first = usage.roomOccupancies.minBy { it.firstOccurrence }
    sheet = null
    monthView = false
    termView = false
    day = first.firstOccurrence
    go(View.Week, first.classroomId)
    peekWhat = PeekTarget(usage.id, first.id, first.firstOccurrence)
}
