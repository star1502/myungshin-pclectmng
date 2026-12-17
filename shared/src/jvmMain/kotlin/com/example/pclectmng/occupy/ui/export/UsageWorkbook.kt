package com.example.pclectmng.occupy.ui.export

import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.db.entity.ExceptionType
import com.example.pclectmng.occupy.db.entity.UsageType
import com.example.pclectmng.occupy.ui.common.hm
import kotlinx.datetime.LocalDate
import org.apache.poi.ss.usermodel.IndexedColors
import org.apache.poi.ss.usermodel.FillPatternType
import org.apache.poi.ss.util.CellRangeAddress
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.nio.file.Files
import java.nio.file.Path

internal fun writeUsageWorkbook(
    path: Path, usages: List<RoomUsageDTO>, rooms: List<ClassroomDTO>,
    semesters: List<SemesterDTO>, month: LocalDate?,
) {
    val names = rooms.associate { it.id to "${it.campus.label} ${it.name}" }
    val terms = semesters.associate { it.id to it.name }
    XSSFWorkbook().use { book ->
        val heading = book.createCellStyle().apply {
            fillForegroundColor = IndexedColors.DARK_BLUE.index
            fillPattern = FillPatternType.SOLID_FOREGROUND
            setFont(book.createFont().apply { bold = true; color = IndexedColors.WHITE.index })
        }
        fun table(name: String, labels: List<String>, widths: List<Int>) = book.createSheet(name).apply {
            createFreezePane(1, 1)
            val header = createRow(0)
            labels.forEachIndexed { i, label ->
                header.createCell(i).apply { setCellValue(label); cellStyle = heading }
                setColumnWidth(i, widths[i] * 256)
            }
        }
        val summary = table("신청 목록",
            listOf("신청 ID", "학기", "구분", "사용 이름", "상태", "시작일", "종료일", "사용자", "부서", "연락처", "인원", "프로그램", "메모", "신청일"),
            listOf(12, 24, 16, 34, 12, 15, 15, 16, 24, 20, 9, 36, 48, 15))
        val details = table("날짜별 일정",
            listOf("신청 ID", "사용 이름", "날짜", "시작", "종료", "강의실", "상태", "변경 사유"),
            listOf(12, 34, 15, 10, 10, 36, 20, 48))
        fun org.apache.poi.ss.usermodel.Sheet.append(vararg values: Any?) {
            val row = createRow(lastRowNum + 1)
            values.forEachIndexed { i, value ->
                val cell = row.createCell(i)
                if (value is Int) cell.setCellValue(value.toDouble())
                else cell.setCellValue(value?.toString().orEmpty())
            }
        }
        for (u in usages) {
            val status = when {
                u.isCanceled -> if (u.usageType == UsageType.REGULAR_CLASS) "폐강" else "취소"
                u.isPending -> "예약"
                else -> "확정"
            }
            summary.append(u.id.value, terms[u.semesterId], u.usageType.label, u.usageName, status,
                u.startDate, u.endDate, u.userName, u.department, u.userContact, u.headcount,
                u.usingPrograms.joinToString { it.name }, u.memo, u.appliedOn)
            for (rule in u.roomOccupancies) for (date in rule.occurrenceDates()) {
                if (month != null && (month.year != date.year || month.month != date.month)) continue
                val delta = rule.deltas.find { date in it.startDate..it.endDate }
                if (delta?.type == ExceptionType.CANCEL) continue
                details.append(u.id.value, u.usageName, date, (delta?.newStartTime ?: rule.startTime).hm(),
                    (delta?.newEndTime ?: rule.endTime).hm(), names[delta?.newClassroomId ?: rule.classroomId],
                    if (u.isCanceled || delta == null) status else "일시적으로 변경됨", delta?.reason)
            }
        }
        for (sheet in listOf(summary, details)) {
            sheet.setAutoFilter(CellRangeAddress(0, sheet.lastRowNum, 0, sheet.getRow(0).lastCellNum.toInt() - 1))
        }
        Files.newOutputStream(path).use { book.write(it) }
    }
}
