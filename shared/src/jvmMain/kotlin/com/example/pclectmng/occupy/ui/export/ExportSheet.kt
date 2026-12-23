package com.example.pclectmng.occupy.ui.export

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.*
import com.example.pclectmng.occupy.DTO.*
import com.example.pclectmng.occupy.format.*
import com.example.pclectmng.occupy.model.*
import com.example.pclectmng.occupy.ui.*
import com.example.pclectmng.occupy.ui.common.*
import com.example.pclectmng.occupy.ui.week.*
import kotlinx.datetime.*
import java.nio.file.Files
import java.nio.file.Path

// A4 가로(96dpi 기준 1123 × 794)
internal const val PageW = 1123
internal const val PageH = 794

/** 시작일부터 7일 단위로 나누되 선택한 기간 밖의 날짜는 인쇄하지 않는다. */
internal fun printPeriods(start: LocalDate, end: LocalDate): List<ClosedRange<LocalDate>> {
    require(start <= end)
    return (0..start.daysUntil(end) step 7).map { offset -> start.plus(offset, DateTimeUnit.DAY).let { it..minOf(end, it.plus(6, DateTimeUnit.DAY)) } }
}

internal data class PrintPage(val room: ClassroomDTO, val range: ClosedRange<LocalDate>)

internal fun filterExportBookings(bookings: List<EffectiveOccupancyDTO>, excludePending: Boolean) =
    if (excludePending) bookings.filterNot { it.isPending } else bookings

internal fun emptyExportRooms(
    kind: TimetableMode, valid: Boolean, hasSemester: Boolean, selected: List<ClassroomDTO>, pages: List<PrintPage>,
    bookings: Map<ClassroomId, List<EffectiveOccupancyDTO>>, months: Map<PrintPage, MonthData>, terms: Map<PrintPage, TermData>, excludePending: Boolean,
): List<ClassroomDTO> {
    fun emptyFor(room: ClassroomDTO, itemsOf: (PrintPage) -> List<EffectiveOccupancyDTO>?) =
        pages.filter { it.room.id == room.id }.all { p -> itemsOf(p)?.let { filterExportBookings(it, excludePending) }.isNullOrEmpty() }
    return when {
        kind == TimetableMode.WEEK && valid -> selected.filter { bookings[it.id].isNullOrEmpty() }
        kind == TimetableMode.MONTH && valid -> selected.filter { r -> emptyFor(r) { months[it]?.items } }
        kind == TimetableMode.SEMESTER && hasSemester -> selected.filter { r -> emptyFor(r) { terms[it]?.occurrences } }
        else -> emptyList()
    }
}

@Composable
fun ExportSheet(appState: AppState, rooms: List<ClassroomDTO>) {
    val c = LocalPalette.current
    var chosen by remember { mutableStateOf(setOfNotNull(appState.roomId)) }
    val monday = appState.day.mondayOfWeek()
    var from by remember { mutableStateOf(monday.input()) }
    var to by remember { mutableStateOf(monday.plus(6, DateTimeUnit.DAY).input()) }
    var portrait by remember { mutableStateOf(false) }
    var mono by remember { mutableStateOf(true) }
    var excludePending by remember { mutableStateOf(false) }
    // 보고 있던 시간표와 같은 종류로 내보내기를 시작한다.
    var kind by remember { mutableStateOf(appState.timetableMode) }
    var part by remember { mutableStateOf(appState.termPart) }
    val layout = if (portrait) "A4 세로" else "A4 가로"
    val start = parseDate(from)
    val end = parseDate(to)
    val valid = start != null && end != null && start <= end
    val (suppressed, holidays, semesters) = appState.dialogData("시간표 내보내기") {
        Triple(suppressDuplicateOccupancies().map { it.occupancyId1 to it.occupancyId2 }.toSet(), holidays().associate { it.date to it.name }, semesters())
    } ?: return
    val semester = semesters.firstOrNull { it.id == appState.semesterId }
    val rawBookings = appState.dialogData("시간표 내보내기", kind == TimetableMode.WEEK, start, end) { if (kind == TimetableMode.WEEK && valid) effectiveOccupanciesBetween(start, end) else emptyList() } ?: return
    val bookings = remember(rawBookings, excludePending) { filterExportBookings(rawBookings, excludePending).groupBy { it.classroomId } }
    val selected = rooms.filter { it.id in chosen }
    val pages = remember(start, end, chosen, rooms, kind, part, semester) {
        when {
            // 학기별: 사이드바에서 고른 학기의 고른 기간을 강의실마다 한 장씩
            kind == TimetableMode.SEMESTER -> semester?.let { s -> selected.map { PrintPage(it, part.of(s)) } }.orEmpty()
            !valid -> emptyList()
            // 월간: 기간에 걸친 달마다 강의실별로 한 장씩
            kind == TimetableMode.MONTH -> generateSequence(LocalDate(start.year, start.month, 1)) { it.plus(1, DateTimeUnit.MONTH) }.takeWhile { it <= end }
                .map { it..it.plus(1, DateTimeUnit.MONTH).plus(-1, DateTimeUnit.DAY) }.toList().let { ms -> selected.flatMap { r -> ms.map { PrintPage(r, it) } } }
            else -> printPeriods(start, end).let { ps -> selected.flatMap { r -> ps.map { PrintPage(r, it) } } }
        }
    }
    var page by remember(start, end, chosen, kind, part) { mutableStateOf(0) }
    // 월간·학기별은 장마다 그 기간의 자료를 따로 읽는다.
    val months = appState.dialogData("시간표 내보내기", pages, kind == TimetableMode.MONTH) { if (kind == TimetableMode.MONTH) pages.associateWith { loadMonth(this, it.room, it.range.start) } else emptyMap() } ?: return
    val terms = appState.dialogData("시간표 내보내기", pages, kind == TimetableMode.SEMESTER) { if (kind == TimetableMode.SEMESTER) pages.associateWith { loadTerm(this, it.room, it.range) } else emptyMap() } ?: return
    val empty = remember(kind, valid, semester, selected, pages, bookings, months, terms, excludePending) { emptyExportRooms(kind, valid, semester != null, selected, pages, bookings, months, terms, excludePending) }
    val palette = if (mono) PrintPalette else ScreenPalette

    @Composable
    fun sheet(item: PrintPage) {
        val month = months[item]
        val term = terms[item]
        when {
            kind == TimetableMode.MONTH && month != null -> PrintMonthSheet(appState, item.room, MonthData(month.first, month.rows, filterExportBookings(month.items, excludePending), month.conflicts, month.semesters, month.holidays), palette, portrait)
            kind == TimetableMode.SEMESTER && term != null -> PrintTermSheet(appState, item.room, TermData(filterExportBookings(term.occurrences, excludePending), term.conflicts, term.suppressed), item.range, "${semester?.name.orEmpty()} · ${part.label}", palette, portrait, holidays)
            kind == TimetableMode.WEEK -> PrintSheet(item.room, item.range.start, bookings[item.room.id].orEmpty().filter { it.date in item.range }, suppressed, "", "", palette, last = item.range.endInclusive, portrait = portrait, holidays = holidays, excludePending = excludePending)
        }
    }

    /** 아래 줄: 장 수와 용지 방향(저장하는 동안에는 진행 문구), 닫기, PDF 저장, PNG 저장 */
    @Composable
    fun footerBar() {
        MSSheetFooter {
            // 그림을 그리고 파일을 쓰는 동안에는 창을 닫거나 다시 저장할 수 없다.
            val idle = appState.busy == null
            val prefix = when (kind) {
                TimetableMode.WEEK -> "시간표"
                TimetableMode.MONTH -> "월간시간표"
                TimetableMode.SEMESTER -> "학기시간표"
            }
            @Composable
            fun ExportBtn(label: String, ext: String, busy: String, done: String, fail: String, btnKind: Btn = Btn.Secondary, work: (Path) -> Unit) =
                MSButton(label, { exportFileWithToast(appState, "${prefix}_${pages.first().range.start}", ext, busy, done, fail, closeSheetOnSuccess = true, work = work) }, kind = btnKind, enabled = pages.isNotEmpty() && idle)
            Txt(appState.busy ?: "${pages.size}장 · $layout", MSType.table, c.textSecondary)
            Spacer(Modifier.weight(1f))
            MSButton("닫기", { appState.sheet = null }, enabled = idle)
            ExportBtn("PDF 저장…", "pdf", "PDF ${pages.size}장 저장 중…", "PDF ${pages.size}장 저장 완료", "PDF 저장 실패") { target ->
                saveFile(target) { path -> savePdf(path, pages.size, portrait) { i -> renderPng(portrait) { sheet(pages[i]) } } }
            }
            ExportBtn("PNG 저장…", "png", "시간표 ${pages.size}장 저장 중…", "시간표 ${pages.size}장 저장 완료", "시간표 저장 실패", Btn.Primary) { target ->
                val paths = pages.mapIndexed { i, item -> if (i == 0) target else target.resolveSibling(target.fileName.toString().dropLast(4) + "_${i + 1}_${item.range.start}.png") }
                require(paths.drop(1).none { Files.exists(it) }) { "같은 이름의 PNG가 있습니다. 다른 파일 이름을 선택하세요." }
                saveFiles(paths) { i, path -> Files.write(path, renderPng(portrait) { sheet(pages[i]) }) }
            }
        }
    }

    /**
     * 왼쪽 설정. 위에서부터:
     *  1. 강의실: 고른 수와 모두 선택, 강의실 칩, 사용이 없어 빈 표가 나올 강의실 안내
     *  2. 시간표 종류: 주간·월간·학기별
     *  3. 기간: 학기별이면 학기 안의 기간, 아니면 시작일~종료일과 선택 주
     *  4. 용지 방향: 가로·세로, 흑백 프린터용 색, 확정 전 예약 제외
     */
    @Composable
    fun settings(modifier: Modifier) {
        @Composable
        fun Section(title: String? = null, body: @Composable ColumnScope.() -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(MSSpace.md)) {
            if (title != null) SectionTitle(title)
            body()
        }
        Column(modifier.fadingVerticalScroll().padding(MSSpace.xxxl), verticalArrangement = Arrangement.spacedBy(MSSpace.xxl)) {
            // 1. 강의실
            Section {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle("강의실", "${chosen.size}곳 선택됨")
                    Spacer(Modifier.weight(1f))
                    MSButton("모두 선택", { chosen = rooms.map { it.id }.toSet() }, kind = Btn.Plain, size = BtnSize.Sm)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(MSSpace.sm), verticalArrangement = Arrangement.spacedBy(MSSpace.sm)) {
                    rooms.forEach { r -> MSChip(r.name, r.id in chosen, { chosen = if (r.id in chosen) chosen - r.id else chosen + r.id }) }
                }
                if (empty.isNotEmpty()) MSBannerText(Tone.Info, "선택한 기간에는 ${empty.joinToString(", ") { it.name }} 강의실 사용이 없으므로 빈 표가 출력됨")
            }
            // 2. 시간표 종류
            Section("시간표 종류") { MSSegmented(listOf("주간", "월간", "학기별"), kind.ordinal, { kind = TimetableMode.entries[it] }) }
            // 3. 기간
            Section("기간") {
                if (kind == TimetableMode.SEMESTER) {
                    MSSegmented(TermPart.entries.map { it.label }, part.ordinal, { part = TermPart.entries[it] })
                    if (semester == null) Txt("사이드바에서 학기를 먼저 골라 주세요.", MSType.table, c.danger)
                    else part.of(semester).let { Txt("${semester.name} · ${period(it.start, it.endInclusive)}의 사용을 요일별로 모아 강의실마다 한 장씩 출력합니다.", MSType.caption, c.textSecondary) }
                } else {
                    FlowRow(itemVerticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
                        DateRangeInputs(from, { from = it }, to, { to = it }, dashColor = c.text)
                        MSButton("선택 주", {
                            from = monday.input()
                            to = monday.plus(6, DateTimeUnit.DAY).input()
                        }, size = BtnSize.Sm)
                    }
                    if (!valid) Txt("시작일과 종료일을 확인하세요.", MSType.table, c.danger)
                    else Txt(if (kind == TimetableMode.MONTH) "기간에 걸친 달마다 강의실별로 한 장씩 출력합니다. 월간 시간표에는 정규수업을 뺀 사용만 나옵니다." else "시작일부터 7일씩 나누어 강의실별로 출력합니다.", MSType.caption, c.textSecondary)
                }
            }
            // 4. 용지 방향
            Section("용지 방향") {
                MSSegmented(listOf("A4 가로", "A4 세로"), if (portrait) 1 else 0, { portrait = it == 1 })
                MSCheckbox(mono, { mono = !mono }, "흑백 프린터용 색으로 변경")
                MSCheckbox(excludePending, { excludePending = !excludePending }, "확정 전 예약 제외")
            }
        }
    }

    /**
     * 오른쪽 미리보기. 위에서부터:
     *  1. 몇 번째 장인지와 용지 방향
     *  2. 고른 장의 그림
     *  3. 이전·다음 장 단추
     *  4. 긴 이름이 잘린다는 안내
     */
    @Composable
    fun previewPane() {
        // 우측 시간표 이미지로 내보내기 미리보기 영역
        Column(Modifier.width(460.dp).fillMaxHeight().fadingVerticalScroll().background(c.surfaceWindow).leftLine(c.line).padding(MSSpace.xxl), verticalArrangement = Arrangement.spacedBy(MSSpace.lg), horizontalAlignment = Alignment.CenterHorizontally) {
            val pageCounter = "${if (pages.isEmpty()) 0 else page + 1} / ${pages.size}"
            Row(Modifier.fillMaxWidth()) {
                Txt("미리보기 · $pageCounter", MSType.caption, c.textSecondary, Modifier.weight(1f))
                Txt(layout, MSType.caption, c.textSecondary)
            }
            // 저장할 그림과 같은 방법으로 그려서 보여 준다.
            val preview = remember(pages.getOrNull(page), mono, portrait, excludePending, bookings, suppressed, kind, months, terms) {
                pages.getOrNull(page)?.let { r -> renderSheet(1f, portrait) { sheet(r) }.use { it.toComposeImageBitmap() } }
            }
            Box(Modifier.size(if (portrait) 294.dp else 420.dp, if (portrait) 416.dp else 297.dp).background(Color.White).border(MSStroke.thin, c.line)) {
                if (preview != null) Image(preview, "시간표 미리보기", Modifier.fillMaxSize())
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MSSpace.md)) {
                MSButton(null, { page = maxOf(0, page - 1) }, size = BtnSize.Sm, icon = Lucide.chevronLeft, enabled = page > 0, tooltip = "이전 장")
                Txt(pageCounter, MSType.table.tnum())
                MSButton(null, { page = minOf(pages.size - 1, page + 1) }, size = BtnSize.Sm, icon = Lucide.chevronRight, enabled = page < pages.size - 1, tooltip = "다음 장")
            }
            Txt("블록에 다 들어가지 않는 긴 이름은 2줄에서 잘립니다.", MSType.caption, c.textSecondary)
        }
    }

    MSSheet(width = 1040.dp, title = "내보내기", footer = { footerBar() }) {
        Row(Modifier.weight(1f)) {
            settings(Modifier.weight(1f))
            previewPane()
        }
    }
}

@Composable
private fun PrintPageScaffold(
    palette: MSPalette, holidays: Map<LocalDate, String>, portrait: Boolean,
    title: String, subtitle: String, rightHeader: String,
    staticSheet: Boolean = true, legendKinds: List<Kind> = LegendKinds, legendNote: String? = null,
    bodyHeight: Dp? = null, footnote: String = "", content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalPalette provides palette, LocalHolidays provides holidays, LocalStaticSheet provides staticSheet) {
        Column(Modifier.size(if (portrait) PageH.dp else PageW.dp, if (portrait) PageW.dp else PageH.dp).background(Color.White).padding(38.dp), verticalArrangement = Arrangement.spacedBy(MSSpace.md)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Txt(title, MSType.printTitle, palette.text)
                    Txt(subtitle, MSType.printMeta, palette.textSecondary)
                }
                Txt(rightHeader, MSType.printTitle.tnum(), palette.text)
            }
            if (legendNote != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(MSSpace.md), verticalAlignment = Alignment.CenterVertically) {
                    Legend(kinds = legendKinds, print = true)
                    Txt(legendNote, MSType.printMeta, palette.textSecondary)
                }
            } else Legend(kinds = legendKinds, print = true)
            Box(Modifier.fillMaxWidth().then(if (bodyHeight != null) Modifier.height(bodyHeight) else Modifier.weight(1f)).border(MSStroke.thin, palette.lineStrong)) { content() }
            if (bodyHeight != null) Spacer(Modifier.weight(1f))
            Row {
                if (staticSheet && footnote.isEmpty()) Spacer(Modifier.weight(1f)) else Txt(footnote, MSType.printMeta, palette.text, Modifier.weight(1f), maxLines = 2)
                Txt("출력 ${today().input()} ${nowTime().hm()}", MSType.printMeta.tnum(), palette.textSecondary)
            }
        }
    }
}

/** 인쇄용 시간표 한 장(A4, 여백 10mm). [palette]가 PrintPalette면 흑백. */
@Composable
fun PrintSheet(room: ClassroomDTO, monday: LocalDate, list: List<EffectiveOccupancyDTO>, suppressed: Set<Pair<RoomOccupancyId, RoomOccupancyId>>, term: String, footnote: String, palette: MSPalette, last: LocalDate = monday.plus(6, DateTimeUnit.DAY), portrait: Boolean = false, holidays: Map<LocalDate, String> = LocalHolidays.current, excludePending: Boolean = false) {
    val visible = filterExportBookings(list, excludePending)
    val days = (0..monday.daysUntil(last)).map { monday.plus(it, DateTimeUnit.DAY) }
    val hours = hourRange(visible)
    val hourHeight = ((if (portrait) 880f else 560f) / (hours.last - hours.first)).dp
    PrintPageScaffold(
        palette, holidays, portrait, "${room.name} · 사용현황",
        "${if (term.isEmpty()) "" else "$term · "}정원 ${room.capacity}석 · ${room.campus.label}", "${monday.input()} – ${last.input()}",
        staticSheet = false, legendKinds = if (excludePending) LegendKinds - Kind.Reserved else LegendKinds,
        legendNote = "[중복] 사유 없는 중복 · [사유 있음] 사유 있는 중복", bodyHeight = hourHeight * (hours.last - hours.first) + 64.dp, footnote = footnote,
    ) { WeekGrid(days, visible, suppressed, selected = null, onSelect = null, hourHeight = hourHeight, print = true) }
}

/** 인쇄용 월간 시간표 한 장: 한 강의실의 한 달 대여 일정(정규수업 제외). */
@Composable
fun PrintMonthSheet(appState: AppState, room: ClassroomDTO, data: MonthData, palette: MSPalette, portrait: Boolean = false) =
    PrintPageScaffold(
        palette, data.holidays, portrait, "${room.name} · 월간 사용현황",
        "정원 ${room.capacity}석 · ${room.campus.label} · 사용 ${data.countInMonth}회 · 정규수업 제외", "${data.first.year}년 ${data.first.month.number}월",
        legendKinds = listOf(Kind.Exam, Kind.NonRegular, Kind.Reserved),
    ) { MonthGrid(appState, data) }

/** 인쇄용 학기별 시간표 한 장: 한 강의실의 한 기간 사용을 요일 열에 모은 표. */
@Composable
fun PrintTermSheet(appState: AppState, room: ClassroomDTO, data: TermData, range: ClosedRange<LocalDate>, label: String, palette: MSPalette, portrait: Boolean = false, holidays: Map<LocalDate, String> = LocalHolidays.current) {
    // 격자에 그리는 일정의 시간대에 맞춰 한 시간의 높이를 정해 한 장에 담는다.
    val timed = data.occurrences.filter { it.usageType != UsageType.BLOCK }
    val hours = if (timed.isEmpty()) 1 else {
        val from = timed.minOf { it.startTime.hour }
        maxOf(1, timed.maxOf { if (it.endTime.minute == 0 && it.endTime.second == 0) it.endTime.hour else it.endTime.hour + 1 } - from)
    }
    val hourHeight = ((if (portrait) 800f else 480f) / hours).dp
    PrintPageScaffold(
        palette, holidays, portrait, "${room.name} · 학기 사용현황",
        "$label · 정원 ${room.capacity}석 · ${room.campus.label}", "${range.start.input()} – ${range.endInclusive.input()}",
        legendNote = "날짜가 없는 블록은 기간 내내 매주 있는 일정",
    ) { TermBody(appState, data, range, label, emptySet(), print = true, hourHeight = hourHeight) }
}
