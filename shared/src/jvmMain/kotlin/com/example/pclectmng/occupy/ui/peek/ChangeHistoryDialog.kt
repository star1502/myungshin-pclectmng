package com.example.pclectmng.occupy.ui.peek

import androidx.compose.foundation.lazy.rememberLazyListState
import com.example.pclectmng.occupy.ui.common.scrollFade
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.RoomOccupancyDTO
import com.example.pclectmng.occupy.DTO.RoomOccupancyDeltaDTO
import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.format.period
import com.example.pclectmng.occupy.model.ExceptionType
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.Sheet
import com.example.pclectmng.occupy.ui.common.LocalPalette
import com.example.pclectmng.occupy.ui.common.DialogButtons
import com.example.pclectmng.occupy.ui.common.MSButton
import com.example.pclectmng.occupy.ui.common.ProvideDialogButtons
import com.example.pclectmng.occupy.ui.common.dialogKeys
import com.example.pclectmng.occupy.ui.common.MSDivider
import com.example.pclectmng.occupy.ui.common.MSModal
import com.example.pclectmng.occupy.ui.common.MSSpace
import com.example.pclectmng.occupy.ui.common.MSType
import com.example.pclectmng.occupy.ui.common.Txt
import com.example.pclectmng.occupy.ui.common.dialogData
import com.example.pclectmng.occupy.ui.common.timeRange
import kotlinx.datetime.LocalDate

internal class TemporaryChange(val name: String, val rule: RoomOccupancyDTO, val change: RoomOccupancyDeltaDTO)

internal fun temporaryChanges(usages: List<RoomUsageDTO>, month: LocalDate?): List<TemporaryChange> =
    usages.flatMap { usage ->
        usage.roomOccupancies.flatMap { rule ->
            rule.deltas.filter { change ->
                change.type == ExceptionType.MODIFY && (month == null || rule.occurrenceDates().any {
                    it.year == month.year && it.month == month.month && it in change.startDate..change.endDate
                })
            }.map { TemporaryChange(usage.usageName, rule, it) }
        }
    }.sortedBy { it.change.startDate }

@Composable
internal fun ChangeHistoryDialog(state: AppState, rooms: List<ClassroomDTO>, sheet: Sheet.Changes) {
    val usages = state.dialogData("일시 변경 내역", sheet.ids) { selectedUsages(sheet.ids) } ?: return
    val changes = remember(usages, sheet.month) { temporaryChanges(usages, sheet.month) }
    val roomNames = remember(rooms) { rooms.associate { it.id to it.name } }
    val c = LocalPalette.current
    // 다른 팝업과 같이 열리면 닫기 단추가 골라져 있어 Enter로 닫힌다.
    val buttons = remember { DialogButtons() }
    MSModal(680.dp, Modifier.dialogKeys(buttons)) {
        Row(Modifier.fillMaxWidth().padding(MSSpace.xl)) {
            Txt("일시 변경 내역 · ${changes.size}건", MSType.title2)
            Spacer(Modifier.weight(1f))
            ProvideDialogButtons(buttons) { MSButton("닫기", { state.sheet = null }) }
        }
        MSDivider()
        if (changes.isEmpty()) Txt("일시 변경 내역이 없습니다.", MSType.body, modifier = Modifier.padding(MSSpace.xl))
        val listState = rememberLazyListState()
        LazyColumn(Modifier.weight(1f, fill = false).fillMaxWidth().scrollFade(listState), listState) {
            items(changes) { item ->
                val rule = item.rule
                val delta = item.change
                Column(Modifier.padding(MSSpace.xl), verticalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
                    Txt("${period(delta.startDate, delta.endDate)} · ${item.name}", MSType.tableStrong)
                    Txt("변경 전  ${roomNames[rule.classroomId]} · ${timeRange(rule.startTime, rule.endTime)}", MSType.table, c.textSecondary)
                    Txt("변경 후  ${roomNames[delta.newClassroomId ?: rule.classroomId]} · ${timeRange(delta.newStartTime ?: rule.startTime, delta.newEndTime ?: rule.endTime)}", MSType.table, c.textLink)
                    delta.reason?.let { Txt("사유  $it", MSType.table) }
                }
                MSDivider()
            }
        }
    }
}
