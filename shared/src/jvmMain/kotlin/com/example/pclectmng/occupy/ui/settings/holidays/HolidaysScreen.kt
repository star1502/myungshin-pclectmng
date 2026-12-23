package com.example.pclectmng.occupy.ui.settings.holidays

import com.example.pclectmng.occupy.ui.settings.SettingsHeader
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.unit.dp
import com.example.pclectmng.occupy.DTO.HolidayDTO
import com.example.pclectmng.occupy.format.*
import com.example.pclectmng.occupy.ui.*
import com.example.pclectmng.occupy.ui.common.*

/**
 * 설정 → 공휴일. 이 파일에 저장된 공휴일을 해마다 묶어 날짜순으로 보여 주고, 하루씩 추가하거나 지운다.
 * 목록은 사용 목록 Excel의 ‘주말·공휴일 사용 포함’ 칸에 쓰인다.
 */
@Composable
fun HolidaysScreen(appState: AppState) {
    val c = LocalPalette.current
    val holidays = appState.screenData { holidays() } ?: return
    var adding by remember { mutableStateOf(false) }
    var bulk by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(c.surface)) {
        SettingsHeader(appState, "${holidays.size}일") {
            MSButton("일괄 등록", { bulk = true }, size = BtnSize.Sm, tooltip = "날짜와 이름을 한 줄에 하나씩 붙여 넣어 여러 날을 한꺼번에 등록")
            MSButton("공휴일 추가", { adding = true }, size = BtnSize.Sm, icon = Lucide.plus)
        }
        HeadRow {
            Head("날짜", Modifier.width(HSDateWidth))
            Head("요일", Modifier.width(HSWeekdayWidth))
            Head("이름", Modifier.weight(1f))
        }
        Column(Modifier.weight(1f).fadingVerticalScroll()) {
            holidays.groupBy { it.date.year }.forEach { (year, inYear) ->
                GroupBand("${year}년 · ${inYear.size}일")
                inYear.forEachIndexed { i, h ->
                    TableRow(i, selected = false, onClick = null) {
                        Cell(h.date.input(), Modifier.width(HSDateWidth))
                        Cell(dayName(h.date.dayOfWeek), Modifier.width(HSWeekdayWidth), muted = true)
                        Cell(h.name, Modifier.weight(1f), strong = true)
                        MSButton("삭제…", {
                            appState.sheet = Sheet.Confirm("공휴일 삭제", "‘${h.date.input()} ${h.name}’ 공휴일을 삭제하시겠습니까?") { appState.write("공휴일 삭제 완료") { deleteHoliday(h.date) } }
                        }, kind = Btn.DangerWeak, size = BtnSize.Sm)
                    }
                }
            }
            if (holidays.isEmpty()) MSEmpty(
                "등록된 공휴일이 없음", "‘일괄 등록’이나 ‘공휴일 추가’로 대체공휴일을 포함한 그해의 공휴일을 등록하세요.",
                Modifier.fillMaxWidth(), icon = Lucide.calendarX, actionLabel = "공휴일 추가", onAction = { adding = true },
            )
        }
    }
    if (adding) AddHolidayDialog(appState, holidays) { adding = false }
}

@Composable
private fun AddHolidayDialog(appState: AppState, holidays: List<HolidayDTO>, onClose: () -> Unit) {
    val c = LocalPalette.current
    var dateText by remember { mutableStateOf(today().input()) }
    var name by remember { mutableStateOf("") }
    val date = parseDate(dateText)
    val taken = holidays.firstOrNull { it.date == date }
    MSConfirmDialog(
        "공휴일의 날짜와 이름을 써 주세요", "대체공휴일과 임시공휴일도 날짜마다 하나씩 추가해 주세요.",
        confirmLabel = "추가 확인", cancelLabel = "닫기", confirmEnabled = date != null && taken == null && name.isNotBlank(), spacerBeforeButtons = true,
        onDismiss = onClose,
        onConfirm = { if (date != null) appState.write("${quoted(name.trim(), "이", "가")} 공휴일 목록에 추가됨", then = { onClose() }) { addHoliday(date, name) } },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
            DateField(dateText, { dateText = it })
            date?.let { Txt("(${dayName(it.dayOfWeek)})", MSType.table, c.textSecondary) }
        }
        MSInput(name, { name = it }, Modifier.fillMaxWidth(), placeholder = "예: 어린이날")
        if (taken != null) HelpText("이 날짜에 이미 ‘${taken.name}’ 있음", c.warningText, Lucide.triangleAlert)
    }
}
