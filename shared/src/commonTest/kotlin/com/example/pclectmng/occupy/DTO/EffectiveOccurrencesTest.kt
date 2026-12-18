package com.example.pclectmng.occupy.DTO

import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.model.ExceptionType
import com.example.pclectmng.occupy.model.RoomOccupancyDeltaId
import com.example.pclectmng.occupy.model.RoomOccupancyId
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.model.SemesterId
import com.example.pclectmng.occupy.model.UsageType
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 신청 하나에서 계산하는 실제 사용 ([effectiveOccupancies]) — 예외(취소·변경) 적용 */
class EffectiveOccurrencesTest {
    private fun d(s: String) = LocalDate.parse(s)
    private fun t(s: String) = LocalTime.parse(s)

    private val room1 = ClassroomId(1)
    private val room2 = ClassroomId(2)

    /** 월요일 09:00–10:30, 1번 강의실, 3/2 ~ 4/27 (9회) */
    private fun rule(vararg deltas: RoomOccupancyDeltaDTO) = RoomOccupancyDTO(
        RoomOccupancyId(1), RoomUsageId(1), setOf(DayOfWeek.MONDAY), d("2026-03-02"), d("2026-04-27"), room1, t("09:00"), t("10:30"), deltas.toList(),
    )

    /** 그 일정 하나를 가진 신청 */
    private fun usage(rule: RoomOccupancyDTO, canceled: Boolean = false) = RoomUsageDTO(
        id = RoomUsageId(1), usageType = UsageType.REGULAR_CLASS, semesterId = SemesterId(1), appliedOn = d("2026-02-10"), headcount = 30,
        usageName = "자료구조", userName = "김교수", department = "컴퓨터과학전공", startDate = rule.startDate, endDate = rule.endDate,
        isCanceled = canceled, roomOccupancies = listOf(rule), usingPrograms = emptyList(),
    )

    private fun uses(rule: RoomOccupancyDTO, month: LocalDate? = null) = usage(rule).effectiveOccupancies(rule, month).toList()

    /** 날짜·시간·강의실·적용된 변경만 본 한 줄 */
    private fun EffectiveOccupancyDTO.core() = listOf(date, startTime, endTime, classroomId, exceptionId)

    private val cancel = RoomOccupancyDeltaDTO(RoomOccupancyDeltaId(1), ExceptionType.CANCEL, d("2026-03-09"), d("2026-03-16"))
    private val moveTime = RoomOccupancyDeltaDTO(
        RoomOccupancyDeltaId(2), ExceptionType.MODIFY, d("2026-03-23"), d("2026-03-23"), newStartTime = t("13:00"), newEndTime = t("14:30"), reason = "교수 출장",
    )
    private val moveRoom = RoomOccupancyDeltaDTO(RoomOccupancyDeltaId(3), ExceptionType.MODIFY, d("2026-04-06"), d("2026-04-06"), newClassroomId = room2)

    @Test
    fun withoutDeltasEveryRuleDateKeepsTheRuleValues() {
        val all = uses(rule())
        assertEquals(rule().occurrenceDates().toList(), all.map { it.date })
        assertEquals(9, all.size)
        assertEquals(listOf(d("2026-03-02"), t("09:00"), t("10:30"), room1, null), all.first().core())
        assertTrue(all.all { it.startTime == t("09:00") && it.endTime == t("10:30") && it.classroomId == room1 && !it.isModified })
    }

    @Test
    fun eachUseCarriesTheUsageItBelongsTo() {
        val first = uses(rule()).first()
        assertEquals(RoomOccupancyId(1) to RoomUsageId(1), first.occupancyId to first.usageId)
        assertEquals(listOf("자료구조", "김교수", "컴퓨터과학전공", 30, UsageType.REGULAR_CLASS, false),
            listOf(first.usageName, first.userName, first.department, first.headcount, first.usageType, first.isPending))
    }

    @Test
    fun cancelRemovesTheDatesInItsPeriod() {
        val dates = uses(rule(cancel)).map { it.date }
        assertEquals(7, dates.size)
        assertEquals(emptyList(), dates.filter { it == d("2026-03-09") || it == d("2026-03-16") })
    }

    @Test
    fun modifyChangesTimeOrRoomAndPointsAtTheChange() {
        val byDate = uses(rule(cancel, moveTime, moveRoom)).associateBy { it.date }
        assertEquals(listOf(d("2026-03-23"), t("13:00"), t("14:30"), room1, moveTime.id), byDate.getValue(d("2026-03-23")).core())
        assertEquals(listOf(d("2026-04-06"), t("09:00"), t("10:30"), room2, moveRoom.id), byDate.getValue(d("2026-04-06")).core())
        assertEquals(listOf(d("2026-03-30"), t("09:00"), t("10:30"), room1, null), byDate.getValue(d("2026-03-30")).core())
    }

    @Test
    fun monthLimitsToThatYearAndMonth() {
        val r = rule(cancel, moveTime, moveRoom)
        assertEquals(listOf(d("2026-03-02"), d("2026-03-23"), d("2026-03-30")), uses(r, d("2026-03-01")).map { it.date })
        assertEquals(listOf(room2, room1, room1, room1), uses(r, d("2026-04-15")).map { it.classroomId })
        assertEquals(0, uses(r, d("2027-03-01")).size)
    }

    @Test
    fun canceledUsageStillListsItsDates() {
        // 신청 하나에서 계산할 때는 취소 여부를 보지 않는다 — ‘취소된 사용 포함’ 목록의 횟수가 이것이다
        val r = rule()
        assertEquals(9, usage(r, canceled = true).effectiveOccupancies().count())
    }
}
