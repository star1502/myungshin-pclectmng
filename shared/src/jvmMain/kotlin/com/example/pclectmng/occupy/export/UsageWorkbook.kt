package com.example.pclectmng.occupy.export

import com.example.pclectmng.occupy.DTO.effectiveOccupancies

import com.example.pclectmng.occupy.format.hm

import com.example.pclectmng.occupy.domain.usesRestDay

import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.RoomOccupancyDTO
import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.format.dayName
import com.example.pclectmng.occupy.format.today
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number
import kotlinx.datetime.toJavaLocalDate
import org.apache.poi.ss.usermodel.BorderStyle
import org.apache.poi.ss.usermodel.FillPatternType
import org.apache.poi.ss.usermodel.HorizontalAlignment
import org.apache.poi.ss.usermodel.PrintSetup
import org.apache.poi.ss.usermodel.VerticalAlignment
import org.apache.poi.ss.util.CellRangeAddress
import org.apache.poi.ss.util.WorkbookUtil
import org.apache.poi.xssf.usermodel.DefaultIndexedColorMap
import org.apache.poi.xssf.usermodel.XSSFCellStyle
import org.apache.poi.xssf.usermodel.XSSFColor
import org.apache.poi.xssf.usermodel.XSSFFont
import org.apache.poi.xssf.usermodel.XSSFRow
import org.apache.poi.xssf.usermodel.XSSFSheet
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.nio.file.Files
import java.nio.file.Path
import kotlin.math.ceil

/*
 * 사용 목록 Excel: 실습실 사용신청서 목록(testdata/2026_2학기_실습실_사용신청서_프로그램테스트.xlsx) 양식.
 *
 *  1. 신청서 목록: 2행 제목, 3~4행 머리글(위아래 병합), 5행부터 신청 1건에 1행. A열은 머리글 없는 번호.
 *     신청서 받은 날짜순으로 번호를 매기고, 주말·공휴일에 쓰는 일자 지정 신청은 사용 기간·배정 실습실 칸을 노랗게 칠한다.
 *     주말·공휴일은 실제 사용일(하루 취소 뺀 날)로 본다. 정규수업은 공휴일에 수업하지 않으므로 토·일만 보고, 매주 반복 신청은 X다.
 *  2. 날짜별 일정: 실제로 쓰는 날마다 1행(하루 취소는 빠지고 일시 변경은 바뀐 강의실·시각). 번호로 1번 시트와 맞춰 본다.
 *     월별 목록에서 내보내면 그 달 날짜만 나온다.
 */

private const val FONT = "맑은 고딕"
private const val LINE_HEIGHT = 16.5f
private const val GRAY = "E8E8E8"      // 참고 양식의 제목·머리글 배경(테마 ‘배경 2’)
private const val WEEKEND = "FFFF00"   // 주말·공휴일 사용

/** 진행상황 칸의 배경·글자색: 엑셀 기본 스타일 ‘좋음’·‘보통’·‘나쁨’과 같다. 예약은 칠하지 않는다. */
private val PROGRESS_COLORS = mapOf(
    "완료" to ("C6EFCE" to "006100"),
    "진행중" to ("FFEB9C" to "9C5700"),
    "취소" to ("FFC7CE" to "9C0006"),
    "폐강" to ("FFC7CE" to "9C0006"),
)

/** 신청서 목록의 열(B열부터): 머리글과 너비(글자 수). 참고 양식에 있는 열은 너비도 같다. */
private val FORM_COLUMNS = listOf(
    "신청서\n받은 날짜" to 13.5, "수업 구분" to 11.625, "사용 기간" to 28.375, "배정 실습실" to 14.0,
    "교과목명/행사명" to 27.0, "학과/부서" to 21.375, "사용인원수" to 10.625, "작성자" to 13.375,
    "연락처" to 16.5, "담당 교수" to 12.125, "비고" to 27.5, "주말·공휴일\n사용 포함" to 12.125, "진행상황" to 10.875,
)
private const val FIRST_COL = 1                          // B
private val LAST_COL = FIRST_COL + FORM_COLUMNS.lastIndex // N
private const val PERIOD_COL = FIRST_COL + 2              // 사용 기간
private const val ROOM_COL = FIRST_COL + 3                // 배정 실습실
private val BOLD_COLS = setOf(FIRST_COL + 4, FIRST_COL + 10) // 교과목명·비고는 참고 양식처럼 굵게

private val SCHEDULE_COLUMNS = listOf(
    "번호" to 6.0, "교과목명/행사명" to 32.0, "날짜" to 12.0, "요일" to 6.0, "시작" to 8.0, "종료" to 8.0,
    "강의실" to 16.0, "상태" to 16.0, "변경 사유" to 40.0,
)

internal fun writeUsageWorkbook(
    path: Path, usages: List<RoomUsageDTO>, rooms: List<ClassroomDTO>,
    semesters: List<SemesterDTO>, month: LocalDate?, holidays: Set<LocalDate>, asOf: LocalDate = today(),
) {
    Files.write(path, usageWorkbookBytes(usages, rooms, semesters, month, holidays, asOf))
}

/**
 * 실습실 사용신청서 목록 Excel(xlsx)의 내용. 파일로 남기는 것은 받는 쪽에서 한다.
 * [holidays]는 저장소에 등록된 공휴일 날짜로, ‘주말·공휴일 사용 포함’ 칸을 채우는 데 쓰인다.
 */
internal fun usageWorkbookBytes(
    usages: List<RoomUsageDTO>, rooms: List<ClassroomDTO>,
    semesters: List<SemesterDTO>, month: LocalDate?, holidays: Set<LocalDate>, asOf: LocalDate = today(),
): ByteArray {
    val sorted = usages.sortedWith(compareBy({ it.appliedOn }, { it.id.value }))
    val roomName = roomNames(rooms)
    return XSSFWorkbook().use { book ->
        book.getFontAt(0).apply { fontName = FONT; fontHeightInPoints = 11 }
        val styles = Styles(book)
        writeFormSheet(book, styles, sorted, roomName, semesters, month, holidays, asOf)
        writeScheduleSheet(book, styles, sorted, roomName, month)
        java.io.ByteArrayOutputStream().also { book.write(it) }.toByteArray()
    }
}

private fun writeFormSheet(
    book: XSSFWorkbook, styles: Styles, usages: List<RoomUsageDTO>, roomName: (ClassroomId) -> String,
    semesters: List<SemesterDTO>, month: LocalDate?, holidays: Set<LocalDate>, asOf: LocalDate,
) {
    val terms = usages.map { it.semesterId }.distinct()
        .mapNotNull { id -> semesters.find { it.id == id } }.sortedBy { it.regularStartDate }
    val termText = terms.joinToString(" · ") { termLabel(it.name) }
    val termYear = semesters.associate { it.id to it.regularStartDate.year }
    val sheet = book.createSheet(WorkbookUtil.createSafeSheetName(if (terms.size == 1) "$termText 신청서 목록" else "신청서 목록"))
    sheet.defaultRowHeightInPoints = LINE_HEIGHT
    sheet.setZoom(70)
    FORM_COLUMNS.forEachIndexed { i, (_, width) -> sheet.setColumnWidth(FIRST_COL + i, (width * 256).toInt()) }

    writeFormTitle(sheet, styles, termText, month)
    writeFormHeader(sheet, styles)

    // 5행부터 신청 1건에 1행
    usages.forEachIndexed { i, u ->
        val rules = u.roomOccupancies.sortedWith(compareBy({ it.firstOccurrence }, { it.startTime }))
        val days = rules.flatMap { rule -> u.effectiveOccupancies(rule).map { it.date } }
        val restDay = u.usesRestDay(days, holidays)
        val progress = progressOf(u, days.maxOrNull() ?: u.endDate, asOf)
        val values: List<Any?> = listOf(
            u.appliedOn, u.usageType.formLabel, scheduleText(rules, termYear[u.semesterId]),
            rules.map { roomName(it.classroomId) }.distinct().joinToString("\n"),
            u.usageName, u.department, u.headcount, u.applicantName, u.userContact, u.userName, u.memo,
            if (restDay) "O" else "X", progress,
        )
        writeFormRow(sheet.createRow(4 + i), styles, i + 1, values, restDay, progress, last = i == usages.lastIndex)
    }

    setUpFormPrinting(sheet)
}

/** 신청서 목록 칸의 왼쪽·오른쪽 테두리. 표의 왼쪽·오른쪽 끝과, 사용 기간~배정 실습실 묶음의 양옆은 굵은 선이다. */
private fun formLeftBorder(col: Int) = if (col == FIRST_COL || col == PERIOD_COL) BorderStyle.MEDIUM else BorderStyle.THIN
private fun formRightBorder(col: Int) = if (col == ROOM_COL || col == LAST_COL) BorderStyle.MEDIUM else BorderStyle.THIN

/** 2행 제목: `< 2026-2학기 실습실 사용신청서 목록 >`. 월별 목록에서 내보내면 뒤에 그 달이 붙는다. B~N열을 병합한다. */
private fun writeFormTitle(sheet: XSSFSheet, styles: Styles, termText: String, month: LocalDate?) {
    val title = "< " + listOf(termText, "실습실 사용신청서 목록").filter { it.isNotEmpty() }.joinToString(" ") + " >" +
        (month?.let { " ${it.year}년 ${it.month.number}월" } ?: "")
    sheet.createRow(1).apply {
        heightInPoints = 38.25f
        for (col in FIRST_COL..LAST_COL) createCell(col).cellStyle = styles[Look(
            size = 16, bold = true, wrap = true, fill = GRAY, top = BorderStyle.MEDIUM, bottom = BorderStyle.NONE,
            left = if (col == FIRST_COL) BorderStyle.MEDIUM else BorderStyle.NONE,
            right = if (col == LAST_COL) BorderStyle.MEDIUM else BorderStyle.NONE,
        )]
        getCell(FIRST_COL).setCellValue(title)
    }
    sheet.addMergedRegion(CellRangeAddress(1, 1, FIRST_COL, LAST_COL))
}

/** 3~4행 머리글: 열마다 두 행을 병합한다. 머리글까지 틀을 고정한다. */
private fun writeFormHeader(sheet: XSSFSheet, styles: Styles) {
    val headTop = sheet.createRow(2).apply { heightInPoints = LINE_HEIGHT }
    val headBottom = sheet.createRow(3).apply { heightInPoints = 19.5f }
    FORM_COLUMNS.forEachIndexed { i, (label, _) ->
        val col = FIRST_COL + i
        val look = Look(bold = true, wrap = true, fill = GRAY, left = formLeftBorder(col), right = formRightBorder(col))
        headTop.createCell(col).apply { cellStyle = styles[look.copy(top = BorderStyle.MEDIUM)]; setCellValue(label) }
        headBottom.createCell(col).cellStyle = styles[look]
        sheet.addMergedRegion(CellRangeAddress(2, 3, col, col))
    }
    sheet.createFreezePane(0, 4)
}

/**
 * 신청 1건의 행: A열에 번호([number]), B열부터 [values]. 행 높이는 가장 많은 줄이 든 칸에 맞춘다.
 * 주말·공휴일 사용([restDay])이면 사용 기간·배정 실습실 칸을 노랗게, 진행상황 칸은 [progress]에 맞는 색으로 칠한다.
 * 마지막 행([last])은 아래 테두리가 굵다.
 */
private fun writeFormRow(row: XSSFRow, styles: Styles, number: Int, values: List<Any?>, restDay: Boolean, progress: String, last: Boolean) {
    row.createCell(0).setCellValue(number.toDouble())
    var lines = 1
    values.forEachIndexed { j, value ->
        val col = FIRST_COL + j
        val (fill, fontColor) = when (col) {
            PERIOD_COL, ROOM_COL -> Pair(if (restDay) WEEKEND else null, null)
            LAST_COL -> PROGRESS_COLORS[progress] ?: Pair(null, null)
            else -> Pair(null, null)
        }
        val look = Look(
            bold = col in BOLD_COLS, wrap = true, date = value is LocalDate, fill = fill, fontColor = fontColor,
            left = formLeftBorder(col), right = formRightBorder(col), bottom = if (last) BorderStyle.MEDIUM else BorderStyle.THIN,
        )
        val cell = row.createCell(col).apply { cellStyle = styles[look] }
        when (value) {
            null -> Unit
            is LocalDate -> cell.setCellValue(value.toJavaLocalDate())
            is Int -> cell.setCellValue(value.toDouble())
            else -> {
                cell.setCellValue(value.toString())
                lines = maxOf(lines, lineCount(value.toString(), FORM_COLUMNS[j].second, look.bold))
            }
        }
    }
    row.heightInPoints = lines * LINE_HEIGHT
}

/** 인쇄: A4 가로, 열은 한 쪽 너비에 맞추고 머리글은 쪽마다 반복 */
private fun setUpFormPrinting(sheet: XSSFSheet) {
    sheet.printSetup.apply { landscape = true; paperSize = PrintSetup.A4_PAPERSIZE; fitWidth = 1; fitHeight = 0 }
    sheet.fitToPage = true
    sheet.horizontallyCenter = true
    sheet.repeatingRows = CellRangeAddress.valueOf("3:4")
}

private fun writeScheduleSheet(
    book: XSSFWorkbook, styles: Styles, usages: List<RoomUsageDTO>, roomName: (ClassroomId) -> String, month: LocalDate?,
) {
    val sheet = book.createSheet("날짜별 일정")
    sheet.defaultRowHeightInPoints = LINE_HEIGHT
    val header = sheet.createRow(0)
    SCHEDULE_COLUMNS.forEachIndexed { i, (label, width) ->
        sheet.setColumnWidth(i, (width * 256).toInt())
        header.createCell(i).apply { cellStyle = styles[Look(bold = true, fill = GRAY)]; setCellValue(label) }
    }
    sheet.createFreezePane(0, 1)
    usages.forEachIndexed { i, u ->
        val status = when {
            u.isCanceled -> if (u.usageType == UsageType.REGULAR_CLASS) "폐강" else "취소"
            u.isPending -> "예약"
            else -> "확정"
        }
        val changes = u.roomOccupancies.flatMap { it.deltas }.associateBy { it.id }
        u.effectiveOccupancies(month).toList()
            .sortedWith(compareBy({ it.date }, { it.startTime }))
            .forEach { o ->
                val row = sheet.createRow(sheet.lastRowNum + 1)
                listOf<Any?>(
                    i + 1, u.usageName, o.date, dayName(o.date.dayOfWeek), o.startTime.hm(), o.endTime.hm(), roomName(o.classroomId),
                    if (u.isCanceled || !o.isModified) status else "일시적으로 변경됨", changes[o.exceptionId]?.reason,
                ).forEachIndexed { j, value ->
                    val look = Look(date = value is LocalDate, align = if (j == 1 || j == 8) HorizontalAlignment.LEFT else HorizontalAlignment.CENTER)
                    val cell = row.createCell(j).apply { cellStyle = styles[look] }
                    when (value) {
                        null -> Unit
                        is LocalDate -> cell.setCellValue(value.toJavaLocalDate())
                        is Int -> cell.setCellValue(value.toDouble())
                        else -> cell.setCellValue(value.toString())
                    }
                }
            }
    }
    sheet.setAutoFilter(CellRangeAddress(0, sheet.lastRowNum, 0, SCHEDULE_COLUMNS.lastIndex))
}

/**
 * 참고 양식의 ‘사용 기간’. 같은 시각에 쓰는 세부내역을 묶어 날짜를 적고 시각을 붙인다.
 *   매주 반복 `9/2~12/30(수)↵13:00~18:00`, 같은 요일 여러 날 `10/17, 24, 31, 11/7(토)↵8:30~16:00`, 하루 `12/4(금) 15:00~18:00`
 * 시각이 여러 가지면 시각마다 `날짜 시각`을 한 줄씩 적는다. 첫 사용일이 학기가 시작한 해([termYear])가 아니면 앞에 ‘2027년 ’을 붙인다.
 * 하루 취소·일시 변경은 넣지 않는다. 날짜별 일정 시트에 나온다.
 */
internal fun scheduleText(rules: List<RoomOccupancyDTO>, termYear: Int?): String {
    /** 세부내역 하나: 등록한 기간 [from]~[to]와 실제 첫·마지막 사용일, 실제로 쓰는 요일 */
    class Span(val from: LocalDate, val to: LocalDate, val first: LocalDate, val last: LocalDate, val days: Set<DayOfWeek>)

    val byTime = rules.mapNotNull { r ->
        val dates = r.occurrenceDates().toList()
        if (dates.isEmpty()) null
        else (r.startTime to r.endTime) to Span(r.startDate, r.endDate, dates.first(), dates.last(), dates.map { it.dayOfWeek }.toSet())
    }.groupBy({ it.first }, { it.second }).toList()
        .sortedWith(compareBy({ (_, spans) -> spans.minOf { it.first } }, { (time, _) -> time.first }))
    if (byTime.isEmpty()) return ""

    val groups = byTime.map { (time, spans) ->
        // 같은 기간으로 등록한 매주 반복은 요일을 합친다(요일마다 강의실이 다른 세부내역 등).
        val ranges = spans.filter { it.first != it.last }.groupBy { it.from to it.to }.values.map { same ->
            val first = same.minOf { it.first }
            first to "${md(first)}~${md(same.maxOf { it.last })}(${dayList(same.flatMap { it.days })})"
        }
        val singles = spans.filter { it.first == it.last }.map { it.first }.distinct().sorted()
        val dates = (ranges + singleDates(singles)).sortedBy { it.first }.joinToString(", ") { it.second }
        Triple(dates, "${clock(time.first)}~${clock(time.second)}", ranges.isEmpty() && singles.size == 1)
    }
    val text = groups.singleOrNull()?.let { (dates, time, oneDay) -> dates + (if (oneDay) " " else "\n") + time }
        ?: groups.joinToString("\n") { (dates, time) -> "$dates $time" }
    val firstYear = byTime.first().second.minOf { it.first }.year
    return if (termYear != null && firstYear != termYear) "${firstYear}년 $text" else text
}

/** 하루씩 지정한 날짜들. 요일이 모두 같으면 `10/17, 24, 31, 11/7(토)`처럼 같은 달은 일만, 요일은 끝에 한 번만 적는다. */
private fun singleDates(dates: List<LocalDate>): List<Pair<LocalDate, String>> {
    val first = dates.firstOrNull() ?: return emptyList()
    if (dates.size > 1 && dates.all { it.dayOfWeek == first.dayOfWeek }) {
        val text = dates.mapIndexed { i, d ->
            val prev = dates.getOrNull(i - 1)
            if (prev != null && prev.year == d.year && prev.month == d.month) "${d.day}" else md(d)
        }.joinToString(", ")
        return listOf(first to "$text(${dayName(first.dayOfWeek)})")
    }
    return dates.map { it to "${md(it)}(${dayName(it.dayOfWeek)})" }
}

private fun md(d: LocalDate) = "${d.month.number}/${d.day}"

/** 요일 목록. 나흘 이상 이어지면 `월~금`처럼 줄인다(사흘까지는 `화, 수, 목`). */
private fun dayList(days: Collection<DayOfWeek>): String {
    val sorted = days.distinct().sortedBy { it.isoDayNumber }
    val run = sorted.size >= 4 && sorted.zipWithNext().all { (a, b) -> b.isoDayNumber == a.isoDayNumber + 1 }
    return if (run) "${dayName(sorted.first())}~${dayName(sorted.last())}" else sorted.joinToString(", ") { dayName(it) }
}

/** 예: 9:00, 13:30. 참고 양식처럼 시는 앞에 0을 붙이지 않는다. */
private fun clock(t: LocalTime) = "${t.hour}:" + "%02d".format(t.minute)

/** 수업 구분: 참고 양식의 ‘정규수업’·‘정규수업 외’에 ‘시험’을 더한다. 외부 대여·대여불가는 앱의 이름 그대로. */
private val UsageType.formLabel: String
    get() = when (this) {
        UsageType.REGULAR_CLASS -> "정규수업"
        UsageType.NON_REGULAR_CLASS -> "정규수업 외"
        UsageType.EXAM_RENTAL -> "시험"
        UsageType.EXTERNAL_RENTAL, UsageType.BLOCK -> label
    }

/** 진행상황: 취소·폐강, 확정 전이면 예약, 마지막 사용일([lastDay])이 [asOf] 전이면 완료, 아니면 진행중. */
private fun progressOf(u: RoomUsageDTO, lastDay: LocalDate, asOf: LocalDate) = when {
    u.isCanceled -> if (u.usageType == UsageType.REGULAR_CLASS) "폐강" else "취소"
    u.isPending -> "예약"
    lastDay < asOf -> "완료"
    else -> "진행중"
}

/** "2026-2" → "2026-2학기". 이미 ‘학기’로 끝나면 그대로. */
private fun termLabel(name: String) = if (name.endsWith("학기")) name else "${name}학기"

/** 강의실 이름. 다른 캠퍼스에 같은 이름이 있을 때만 캠퍼스를 붙인다. */
private fun roomNames(rooms: List<ClassroomDTO>): (ClassroomId) -> String {
    val shared = rooms.groupingBy { it.name }.eachCount().filterValues { it > 1 }.keys
    val names = rooms.associate { it.id to if (it.name in shared) "${it.campus.label} ${it.name}" else it.name }
    return { id -> names[id] ?: "?" }
}

/**
 * 칸 너비(글자 수)에 들어갈 줄 수를 어림한다. 행 높이를 정하는 데 쓴다.
 * 맑은 고딕에서 한글은 숫자 약 1.8개 너비, 띄어쓰기·문장부호는 반 개로 본다. 넘쳐 잘리기보다 남는 편이 낫게 넉넉히 잡는다.
 */
private fun lineCount(text: String, width: Double, bold: Boolean): Int {
    val usable = width - 1.5
    return text.split('\n').sumOf { line ->
        val w = line.sumOf { ch ->
            when {
                ch.code >= 0x1100 -> 1.8
                ch == ' ' || ch in ",.:;()/~-·'" -> 0.5
                else -> 1.0
            }
        } * (if (bold) 1.08 else 1.0)
        maxOf(1, ceil(w / usable).toInt())
    }
}

private data class Look(
    val size: Short = 11,
    val bold: Boolean = false,
    val wrap: Boolean = false,
    val date: Boolean = false,
    val align: HorizontalAlignment = HorizontalAlignment.CENTER,
    val fill: String? = null,
    val fontColor: String? = null,
    val top: BorderStyle = BorderStyle.THIN,
    val bottom: BorderStyle = BorderStyle.THIN,
    val left: BorderStyle = BorderStyle.THIN,
    val right: BorderStyle = BorderStyle.THIN,
)

/** 같은 모양의 셀 스타일·글꼴은 한 번만 만든다(Excel 파일의 스타일 수에는 한도가 있다). */
private class Styles(private val book: XSSFWorkbook) {
    private val fonts = HashMap<Triple<Short, Boolean, String?>, XSSFFont>()
    private val styles = HashMap<Look, XSSFCellStyle>()
    private val dateFormat = book.createDataFormat().getFormat("yyyy-mm-dd")

    operator fun get(look: Look): XSSFCellStyle = styles.getOrPut(look) {
        book.createCellStyle().apply {
            setFont(fonts.getOrPut(Triple(look.size, look.bold, look.fontColor)) {
                book.createFont().apply {
                    fontName = FONT
                    fontHeightInPoints = look.size
                    bold = look.bold
                    look.fontColor?.let { setColor(color(it)) }
                }
            })
            alignment = look.align
            verticalAlignment = VerticalAlignment.CENTER
            wrapText = look.wrap
            if (look.date) dataFormat = dateFormat
            look.fill?.let {
                setFillForegroundColor(color(it))
                fillPattern = FillPatternType.SOLID_FOREGROUND
            }
            borderTop = look.top
            borderBottom = look.bottom
            borderLeft = look.left
            borderRight = look.right
        }
    }

    private fun color(hex: String) = XSSFColor(hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray(), DefaultIndexedColorMap())
}
