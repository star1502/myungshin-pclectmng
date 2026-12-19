package com.example.pclectmng.occupy.ui.settings.holidays

import com.example.pclectmng.occupy.ui.common.fadingVerticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.pclectmng.occupy.DTO.HolidayDTO
import com.example.pclectmng.occupy.format.dayName
import com.example.pclectmng.occupy.format.parseDate
import com.example.pclectmng.occupy.format.today
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.Sheet
import com.example.pclectmng.occupy.ui.common.screenData
import com.example.pclectmng.occupy.ui.common.Btn
import com.example.pclectmng.occupy.ui.common.BtnSize
import com.example.pclectmng.occupy.ui.common.DateField
import com.example.pclectmng.occupy.ui.common.Head
import com.example.pclectmng.occupy.ui.common.HelpText
import com.example.pclectmng.occupy.ui.common.LocalPalette
import com.example.pclectmng.occupy.ui.common.Lucide
import com.example.pclectmng.occupy.ui.common.MSButton
import com.example.pclectmng.occupy.ui.common.MSDialog
import com.example.pclectmng.occupy.ui.common.MSEmpty
import com.example.pclectmng.occupy.ui.common.MSInput
import com.example.pclectmng.occupy.ui.common.MSSpace
import com.example.pclectmng.occupy.ui.common.MSType
import com.example.pclectmng.occupy.ui.common.Txt
import com.example.pclectmng.occupy.ui.common.input
import com.example.pclectmng.occupy.ui.common.quoted
import com.example.pclectmng.occupy.ui.settings.Cell
import com.example.pclectmng.occupy.ui.settings.HeadRow
import com.example.pclectmng.occupy.ui.settings.ListRow
import com.example.pclectmng.occupy.ui.settings.SettingsHeader

/**
 * 설정 → 공휴일. 이 파일에 저장된 공휴일을 해마다 묶어 날짜순으로 보여 주고, 하루씩 추가하거나 지운다.
 * 목록은 사용 목록 Excel의 ‘주말·공휴일 사용 포함’ 칸에 쓰인다.
 */
@Composable
fun HolidaysScreen(appState: AppState) {
    val c = LocalPalette.current
    val holidays = appState.screenData { holidays() } ?: return
    var adding by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(c.surface)) {
        SettingsHeader("공휴일", "${holidays.size}일") {
            MSButton("공휴일 추가", { adding = true }, icon = Lucide.plus)
        }
        HeadRow {
            Head("날짜", Modifier.width(DATE_WIDTH)); Head("요일", Modifier.width(DAY_WIDTH)); Head("이름", Modifier.weight(1f))
        }
        Column(Modifier.weight(1f).fadingVerticalScroll()) {
            holidays.groupBy { it.date.year }.forEach { (year, inYear) ->
                Txt(
                    "${year}년 · ${inYear.size}일", MSType.tableStrong, c.textSecondary,
                    Modifier.fillMaxWidth().background(c.surfaceWindow).padding(horizontal = MSSpace.xl, vertical = MSSpace.sm),
                )
                inYear.forEachIndexed { i, h ->
                    ListRow(i, selected = false, onClick = null) {
                        Cell(h.date.input(), Modifier.width(DATE_WIDTH))
                        Cell(dayName(h.date.dayOfWeek), Modifier.width(DAY_WIDTH), muted = true)
                        Cell(h.name, Modifier.weight(1f), strong = true)
                        MSButton("삭제…", {
                            appState.sheet = Sheet.Confirm("공휴일 삭제", "‘${h.date.input()} ${h.name}’ 공휴일을 삭제하시겠습니까?") {
                                appState.write("공휴일 삭제 완료") { deleteHoliday(h.date) }
                            }
                        }, kind = Btn.DangerWeak, size = BtnSize.Sm)
                    }
                }
            }
            if (holidays.isEmpty()) {
                MSEmpty(
                    "등록된 공휴일이 없음",
                    "‘공휴일 추가’로 대체공휴일을 포함한 그해의 공휴일을 등록해 주세요.",
                    Modifier.fillMaxWidth(),
                    icon = Lucide.calendarX,
                    actionLabel = "공휴일 추가",
                    onAction = { adding = true },
                )
            }
        }
    }
    if (adding) AddHolidayDialog(appState, holidays) { adding = false }
}

private val DATE_WIDTH = 120.dp
private val DAY_WIDTH = 48.dp

@Composable
private fun AddHolidayDialog(appState: AppState, holidays: List<HolidayDTO>, onClose: () -> Unit) {
    val c = LocalPalette.current
    var dateText by remember { mutableStateOf(today().input()) }
    var name by remember { mutableStateOf("") }
    val date = parseDate(dateText)
    val taken = holidays.firstOrNull { it.date == date }
    MSDialog("공휴일의 날짜와 이름을 써 주세요", "대체공휴일과 임시공휴일도 날짜마다 하나씩 추가해 주세요.", footer = {
        Spacer(Modifier.weight(1f))
        MSButton("닫기", onClose)
        MSButton("추가 확인", {
            if (date != null) appState.write("${quoted(name.trim(), "이", "가")} 공휴일 목록에 추가됨", then = { onClose() }) { addHoliday(date, name) }
        }, kind = Btn.Primary, enabled = date != null && taken == null && name.isNotBlank())
    }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
            DateField(dateText, { dateText = it })
            date?.let { Txt("(${dayName(it.dayOfWeek)})", MSType.table, c.textSecondary) }
        }
        MSInput(name, { name = it }, Modifier.fillMaxWidth(), placeholder = "예: 어린이날")
        if (taken != null) HelpText("이 날짜에 이미 ‘${taken.name}’ 있음", c.warningText, Lucide.triangleAlert)
    }
}
