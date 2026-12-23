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
    if (bulk) BulkHolidayDialog(appState, holidays) { bulk = false }
}

/** 일괄 등록에 붙여 넣은 한 줄을 읽은 결과 */
private sealed interface HolidayLine {
    data class Ok(val date: kotlinx.datetime.LocalDate, val name: String) : HolidayLine
    data class Taken(val date: kotlinx.datetime.LocalDate, val name: String, val existing: String) : HolidayLine
    data class Bad(val number: Int, val text: String) : HolidayLine
}

/**
 * 붙여 넣은 글을 줄마다 읽는다. 한 줄은 ‘날짜,이름’이다(쉼표 대신 탭도 된다). 빈 줄은 건너뛴다.
 * 이미 등록된 날짜와 붙여 넣은 글 안에서 앞줄과 같은 날짜는 [HolidayLine.Taken]이다.
 */
private fun readHolidayLines(text: String, holidays: List<HolidayDTO>): List<HolidayLine> {
    val seen = holidays.associate { it.date to it.name }.toMutableMap()
    return text.lines().mapIndexedNotNull { i, raw ->
        val line = raw.trim()
        if (line.isEmpty()) return@mapIndexedNotNull null
        val cut = line.indexOfFirst { it == ',' || it == '\t' }
        val date = if (cut < 0) null else parseDate(line.substring(0, cut).trim())
        val name = if (cut < 0) "" else line.substring(cut + 1).trim()
        when {
            date == null || name.isEmpty() -> HolidayLine.Bad(i + 1, line)
            date in seen -> HolidayLine.Taken(date, name, seen.getValue(date))
            else -> HolidayLine.Ok(date, name).also { seen[date] = name }
        }
    }
}

/**
 * 공휴일 일괄 등록. 위에서부터 붙여 넣는 칸, 읽은 결과(등록할 날 수, 이미 있는 날짜, 읽지 못한 줄)다.
 * 읽지 못한 줄이 있으면 등록하지 않는다. 이미 있는 날짜는 건너뛴다.
 */
@Composable
private fun BulkHolidayDialog(appState: AppState, holidays: List<HolidayDTO>, onClose: () -> Unit) {
    val c = LocalPalette.current
    var text by remember { mutableStateOf("") }
    val lines = readHolidayLines(text, holidays)
    val ok = lines.filterIsInstance<HolidayLine.Ok>()
    val taken = lines.filterIsInstance<HolidayLine.Taken>()
    val bad = lines.filterIsInstance<HolidayLine.Bad>()
    MSConfirmDialog(
        "공휴일 일괄 등록", "한 줄에 ‘날짜,이름’ 하나씩 붙여 넣으세요. 대체공휴일과 임시공휴일도 한 줄씩 적습니다.",
        confirmLabel = if (ok.isEmpty()) "등록" else "${ok.size}일 등록", cancelLabel = "닫기", confirmEnabled = ok.isNotEmpty() && bad.isEmpty(),
        spacerBeforeButtons = true, width = 560.dp,
        onDismiss = { appState.guardDiscard(text.isNotBlank()) { onClose() } },
        onConfirm = {
            appState.write("공휴일 ${ok.size}일 등록 완료", then = { onClose() }) { ok.forEach { addHoliday(it.date, it.name) } }
        },
    ) {
        // 형식 예시는 입력을 시작해도 남도록 칸 위에 고정한다.
        HelpText("예: 2026-01-01,신정 · 쉼표 대신 탭도 됩니다(엑셀에서 두 열을 복사해 붙여 넣기).", c.textSecondary, Lucide.info)
        MSTextArea(text, { text = it }, Modifier.fillMaxWidth(), placeholder = "2026-10-03,개천절\n2027-01-01,신정", lines = 8, invalid = bad.isNotEmpty())
        if (ok.isNotEmpty()) HelpText("등록할 날 ${ok.size}일 · ${ok.take(3).joinToString(", ") { "${it.date.input()} ${it.name}" }}${if (ok.size > 3) " 외" else ""}", c.textSecondary, Lucide.check)
        if (taken.isNotEmpty()) HelpText("이미 있는 날짜 ${taken.size}일은 건너뜀 · ${taken.take(3).joinToString(", ") { "${it.date.input()} ${it.existing}" }}${if (taken.size > 3) " 외" else ""}", c.warningText, Lucide.triangleAlert)
        if (bad.isNotEmpty()) HelpText("읽지 못한 줄 ${bad.size}개 · ${bad.take(3).joinToString(", ") { "${it.number}번째 줄" }}${if (bad.size > 3) " 외" else ""}. 2026-01-01,신정처럼 적으세요.", c.danger, Lucide.circleAlert)
    }
}

@Composable
private fun AddHolidayDialog(appState: AppState, holidays: List<HolidayDTO>, onClose: () -> Unit) {
    val c = LocalPalette.current
    var dateText by remember { mutableStateOf(today().input()) }
    var name by remember { mutableStateOf("") }
    val date = parseDate(dateText)
    val taken = holidays.firstOrNull { it.date == date }
    MSConfirmDialog(
        "공휴일의 날짜와 이름을 적으세요", "대체공휴일과 임시공휴일도 날짜마다 하나씩 추가하세요. 여러 날은 ‘일괄 등록’으로 한꺼번에 등록할 수 있습니다.",
        confirmLabel = "추가 확인", cancelLabel = "닫기", confirmEnabled = date != null && taken == null && name.isNotBlank(), spacerBeforeButtons = true,
        onDismiss = { appState.guardDiscard(name.isNotBlank()) { onClose() } },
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
