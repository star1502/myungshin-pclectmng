package com.example.pclectmng.occupy.ui.list

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.pclectmng.occupy.DTO.UsageRowDTO
import com.example.pclectmng.occupy.DTO.UsageRowStatus
import com.example.pclectmng.occupy.format.period
import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.ui.View
import com.example.pclectmng.occupy.ui.common.Badge
import com.example.pclectmng.occupy.ui.common.Cell
import com.example.pclectmng.occupy.ui.common.LocalPalette
import com.example.pclectmng.occupy.ui.common.MSBadge
import com.example.pclectmng.occupy.ui.common.MSCheckbox
import com.example.pclectmng.occupy.ui.common.MSSpace
import com.example.pclectmng.occupy.ui.common.MSTag
import com.example.pclectmng.occupy.ui.common.MSType
import com.example.pclectmng.occupy.ui.common.TableRow
import com.example.pclectmng.occupy.ui.common.Txt

/**
 * 수업·사용 목록의 한 행.
 * [active]는 상세 패널이 열린 행인지, [focusBorder]는 키보드로 옮겨 온 현재 행이라 테두리를 그릴지다.
 * [onClick]은 행을, [onTick]은 체크 상자를 눌렀을 때 불린다. 선택 규칙은 [ListSelection]에 있다.
 * ‘주말·공휴일’ 칸은 [UsageRowDTO.usesRestDay]이면 ‘포함’ 배지를 단다(일자 지정 신청만 해당하며, 판정은 domain에서 한다).
 */
@Composable
fun ListScreenRowItem(
    index: Int,
    row: UsageRowDTO,
    isChecked: Boolean,
    active: Boolean,
    focusBorder: Boolean,
    viewType: View,
    roomName: Map<ClassroomId, String>,
    onClick: () -> Unit,
    onTick: () -> Unit,
) {
    (val text1 = text, val textSecondary) = LocalPalette.current
    (val headcount, val usageName, val userName, val department, val startDate, val endDate, val isCanceled) = row.usage
    val text = if (isCanceled) textSecondary else text1
    TableRow(index = index, selected = isChecked || active, onClick = onClick, focusable = false, focusBorder = focusBorder) {
        Box(Modifier.width(LSCheckboxWidth)) { MSCheckbox(isChecked, onTick, focusable = false) }
        Box(Modifier.width(LSTypeWidth)) { MSTag(row.kind) }
        Txt(usageName, MSType.table, text, Modifier.weight(LSUsageNameWidth), 1, if (isCanceled) TextDecoration.LineThrough else null)
        Cell(listOfNotNull(userName, department).joinToString(" · "), Modifier.weight(LSUserWidth), muted = isCanceled)
        val moved = row.changes
        val roomLabels = row.rules.map { roomName[it.classroomId].orEmpty() } + moved.mapNotNull { roomName[it.newClassroomId] }
        Cell(roomLabels.distinct().joinToString(", "), Modifier.weight(LSRoomWidth), muted = isCanceled)
        Cell((if (moved.isEmpty()) "" else "(일시적으로 변경됨) ") + scheduleLabel(row.rules), Modifier.weight(LSScheduleWidth), muted = isCanceled)
        Cell(period(startDate, endDate), Modifier.width(LSPeriodWidth), muted = isCanceled)

        Box(Modifier.width(LSRestDayWidth), contentAlignment = Alignment.Center) {
            if (row.usesRestDay) MSBadge("포함", Badge.Info)
        }
        Cell("${headcount ?: "—"}", Modifier.width(LSHeadcountWidth), align = TextAlign.End, muted = isCanceled)
        Box(Modifier.width(LSStatusWidth).padding(start = MSSpace.lg)) {
            row.statusBadge(viewType == View.Classes)?.let { MSBadge(it.text, it.style) }
        }
    }
}

internal data class StatusBadge(val text: String, val style: Badge)

internal fun UsageRowDTO.statusBadge(classes: Boolean): StatusBadge? = when (status) {
    UsageRowStatus.CANCELED -> StatusBadge(if (classes) "폐강" else "취소됨", Badge.Danger)
    UsageRowStatus.CONFLICT -> StatusBadge("중복 $conflictCount", Badge.Warning)
    UsageRowStatus.UNCONFIRMED -> StatusBadge("확정 안 됨", Badge.Neutral)
    null -> null
}
