package com.example.pclectmng.occupy.ui.mcp

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.DTO.effectiveOccupancies
import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.model.kindOf
import com.example.pclectmng.occupy.ui.*
import com.example.pclectmng.occupy.ui.common.*
import kotlinx.datetime.LocalDate

/** AI(MCP)로 등록한 사용을 일컫는 화면의 말. 메뉴·화면·결과 창에서 같은 설명을 쓴다. */
internal const val AI_REGISTRATION_HELP = "AI를 사용하여 자동화되어 등록됨"

/** AI에서 요청한 사용을 등록한 뒤 뜨는 결과 창. 창이 떠 있는 사이에 더 등록되면 이 창에 이어서 나온다. */
@Composable
internal fun AiRegisteredDialog(appState: AppState, sheet: Sheet.AiRegistered, rooms: List<ClassroomDTO>) {
    // 창이 뜨기 전에 다른 곳에서 지운 신청은 빼고 보여 준다.
    val (usages, semesters, conflicted) = appState.dialogData(View.Mcp.title, sheet.ids) {
        val conflicted = conflicts().flatMap { listOf(it.usageId1, it.usageId2) }.toSet().intersect(sheet.ids.toSet())
        // 처리할 중복이 있는 사용을 맨 위에 둔다.
        Triple(sheet.ids.mapNotNull { findUsage(it) }.sortedByDescending { it.id in conflicted }, semesters(), conflicted)
    } ?: return
    val c = LocalPalette.current
    val facts = remember(usages) { usages.associate { it.id to it.facts(semesters.find { s -> s.id == it.semesterId }) } }
    val several = sheet.ids.size > 1
    val only = usages.singleOrNull()?.takeIf { !several }
    MSDialog(
        if (several) "${sheet.ids.size}건을 등록했습니다" else "사용을 등록했습니다", AI_REGISTRATION_HELP, width = if (several) 1120.dp else 600.dp, done = true,
        footer = {
            Txt("${appState.file.fileName}에 저장됨", MSType.table, c.textSecondary, Modifier.weight(1f), maxLines = 1)
            if (several) MSButton("등록 내역 보기", { appState.sheet = null; appState.go(View.Mcp) })
            MSButton("닫기", { appState.sheet = null }, kind = if (only == null) Btn.Primary else Btn.Secondary)
            if (only != null) MSButton("시간표에서 보기", { appState.showInTimetable(only) }, kind = Btn.Primary)
        },
    ) {
        if (several) Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
            CountTile("등록됨", sheet.ids.size, false, c.textLink, null)
            CountTile("등록됨 · 중복 있음", conflicted.size, false, c.danger, null)
            CountTile("등록 안 함", sheet.declined, false, c.text, null)
            if (sheet.blocked > 0) CountTile("등록할 수 없음", sheet.blocked, false, c.danger, null)
        }
        if (conflicted.isNotEmpty()) MSBannerText(Tone.Warning, "중복은 왼쪽 메뉴의 ‘중복’에서 처리하세요.")
        when {
            usages.isEmpty() -> Txt("등록된 사용이 다른 곳에서 삭제되었습니다.", MSType.body)
            only != null -> {
                Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.md), verticalAlignment = Alignment.CenterVertically) {
                    Txt(only.usageName, MSType.title2, modifier = Modifier.weight(1f, fill = false))
                    MSTag(kindOf(only.usageType, only.isPending))
                }
                UseDetail(facts.getValue(only.id), "등록된 날짜", rooms)
                Txt("잘못 등록된 경우 ‘시간표에서 보기’를 누르고 오른쪽 상세에서 수정하거나 취소하세요.", MSType.caption, c.textSecondary)
            }
            else -> {
                ListFrame(head = { Spacer(Modifier.width(CheckWidth)) }, last = "", first = "등록된 사용") {
                    LazyColumn(Modifier.heightIn(max = ListHeight)) {
                        itemsIndexed(usages, key = { _, u -> u.id.value }) { i, u ->
                            UseRow(i, u.usageName, kindOf(u.usageType, u.isPending), facts.getValue(u.id), rooms, false, null, mark = { Ic(Lucide.check, c.accent) }) {
                                MSButton("시간표에서 보기", { appState.showInTimetable(u) }, kind = Btn.Plain, size = BtnSize.Sm)
                                if (u.id in conflicted) MSBadge("중복", Badge.Danger)
                            }
                        }
                    }
                }
                Txt("잘못 등록된 사용은 ‘시간표에서 보기’를 누르고 오른쪽 상세에서 수정하거나 취소하세요.", MSType.caption, c.textSecondary)
            }
        }
    }
}

private fun RoomUsageDTO.facts(semester: SemesterDTO?) = UseFacts(
    effectiveOccupancies().map { AiUse(it.date, it.startTime, it.endTime, it.classroomId) }.sortedWith(compareBy({ it.date }, { it.start }, { it.room.value })).toList(),
    weekly = roomOccupancies.any { it.startDate != it.endDate }, semester, userName, department, headcount?.toString(),
)

/** [room]의 [date]가 있는 주간 시간표로 옮긴다. */
internal fun AppState.showDay(date: LocalDate, room: ClassroomId) {
    sheet = null
    monthView = false
    termView = false
    day = date
    go(View.Week, room)
}

/** 첫 사용일의 주간 시간표로 옮겨 그 일정을 고른다. */
private fun AppState.showInTimetable(usage: RoomUsageDTO) {
    val first = usage.roomOccupancies.minBy { it.firstOccurrence }
    showDay(first.firstOccurrence, first.classroomId)
    peekWhat = PeekTarget(usage.id, first.id, first.firstOccurrence)
}
