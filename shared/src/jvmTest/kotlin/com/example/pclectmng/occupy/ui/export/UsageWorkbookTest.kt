package com.example.pclectmng.occupy.ui.export

import com.example.pclectmng.occupy.DTO.RoomOccupancyDTO
import com.example.pclectmng.occupy.db.entity.ClassroomId
import com.example.pclectmng.occupy.db.entity.RoomUsageId
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.DayOfWeek.FRIDAY
import kotlinx.datetime.DayOfWeek.MONDAY
import kotlinx.datetime.DayOfWeek.THURSDAY
import kotlinx.datetime.DayOfWeek.TUESDAY
import kotlinx.datetime.DayOfWeek.WEDNESDAY
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import org.apache.poi.ss.usermodel.Cell
import org.apache.poi.ss.usermodel.CellType
import org.apache.poi.ss.usermodel.DateUtil
import kotlin.test.Test
import kotlin.test.assertEquals

/** Excel 셀을 화면에 보이는 글자로: 날짜는 2026-08-12, 정수는 소수점 없이, 빈 칸은 "". */
internal fun cellText(cell: Cell?): String = when {
    cell == null -> ""
    cell.cellType == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell) -> cell.localDateTimeCellValue.toLocalDate().toString()
    cell.cellType == CellType.NUMERIC -> cell.numericCellValue.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() }
    cell.cellType == CellType.STRING -> cell.stringCellValue
    else -> ""
}

/** 신청서 목록의 ‘사용 기간’ 표기 — 참고 양식(2026_2학기_실습실_사용신청서)에 적힌 꼴과 맞춘다. */
class UsageWorkbookTest {

    private fun rule(days: Set<DayOfWeek>, from: String, to: String, time: String, room: Long = 1) = RoomOccupancyDTO(
        usageId = RoomUsageId(0), days = days, startDate = LocalDate.parse(from), endDate = LocalDate.parse(to),
        classroomId = ClassroomId(room), startTime = LocalTime.parse(time.substringBefore('-')),
        endTime = LocalTime.parse(time.substringAfter('-')), deltas = emptyList(),
    )

    private fun day(date: String, time: String) = LocalDate.parse(date).let { rule(setOf(it.dayOfWeek), date, date, time) }

    @Test
    fun weeklyRuleShowsFirstAndLastDayThenTimeOnNextLine() {
        // 9/1(화)부터 등록해도 첫 수요일인 9/2 부터 적는다
        assertEquals("9/2~12/30(수)\n13:00~18:00", scheduleText(listOf(rule(setOf(WEDNESDAY), "2026-09-01", "2026-12-30", "13:00-18:00")), 2026))
    }

    @Test
    fun oneDayFitsOnOneLine() {
        assertEquals("12/4(금) 15:00~18:00", scheduleText(listOf(day("2026-12-04", "15:00-18:00")), 2026))
    }

    @Test
    fun daysOnTheSameWeekdayShareTheWeekdayAndOmitRepeatedMonth() {
        val saturdays = listOf("2026-10-17", "2026-10-24", "2026-10-31", "2026-11-07", "2026-11-14").map { day(it, "08:30-16:00") }
        assertEquals("10/17, 24, 31, 11/7, 14(토)\n8:30~16:00", scheduleText(saturdays, 2026))
    }

    @Test
    fun daysOnDifferentWeekdaysEachShowTheirWeekday() {
        assertEquals(
            "9/14(월), 9/18(금)\n17:00~21:00",
            scheduleText(listOf(day("2026-09-18", "17:00-21:00"), day("2026-09-14", "17:00-21:00")), 2026),
        )
    }

    @Test
    fun differentTimesGetOneLineEach() {
        assertEquals(
            "8/31(월) 10:00~12:00\n9/2(수) 11:00~12:00",
            scheduleText(listOf(day("2026-09-02", "11:00-12:00"), day("2026-08-31", "10:00-12:00")), 2026),
        )
    }

    @Test
    fun weeklyRulesRegisteredForTheSamePeriodAreMerged() {
        // #29 청년취업사관학교: 수요일은 창학 B112, 화·목은 창학 B113-A
        val rules = listOf(
            rule(setOf(WEDNESDAY), "2026-11-01", "2027-02-25", "09:00-18:00", room = 1),
            rule(setOf(TUESDAY, THURSDAY), "2026-11-01", "2027-02-25", "09:00-18:00", room = 2),
        )
        assertEquals("11/3~2/25(화, 수, 목)\n9:00~18:00", scheduleText(rules, 2026))
    }

    @Test
    fun anotherYearIsPrefixedAndConsecutiveWeekdaysAreShortened() {
        val rules = listOf(rule(setOf(MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY), "2027-01-04", "2027-01-15", "13:00-17:00"))
        assertEquals("2027년 1/4~1/15(월~금)\n13:00~17:00", scheduleText(rules, 2026))
        assertEquals("1/4~1/15(월~금)\n13:00~17:00", scheduleText(rules, 2027))
    }
}
