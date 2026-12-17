package com.example.pclectmng.occupy.DTO

import com.example.pclectmng.occupy.db.entity.ClassroomId
import com.example.pclectmng.occupy.db.entity.ExceptionType
import com.example.pclectmng.occupy.db.entity.RoomOccupancyDeltaId
import com.example.pclectmng.occupy.db.entity.RoomOccupancyId
import com.example.pclectmng.occupy.db.entity.RoomUsageId
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 세부내역의 실제 사용 날짜 — 예외(취소·변경) 적용 */
class EffectiveOccurrencesTest {
    private fun d(s: String) = LocalDate.parse(s)
    private fun t(s: String) = LocalTime.parse(s)

    private val room1 = ClassroomId(1)
    private val room2 = ClassroomId(2)

    /** 월요일 09:00–10:30, 1번 강의실, 3/2 ~ 4/27 (9회) */
    private fun rule(vararg deltas: RoomOccupancyDeltaDTO) = RoomOccupancyDTO(
        RoomOccupancyId(1), RoomUsageId(1), setOf(DayOfWeek.MONDAY), d("2026-03-02"), d("2026-04-27"), room1, t("09:00"), t("10:30"), deltas.toList(),
    )

    private val cancel = RoomOccupancyDeltaDTO(RoomOccupancyDeltaId(1), ExceptionType.CANCEL, d("2026-03-09"), d("2026-03-16"))
    private val moveTime = RoomOccupancyDeltaDTO(
        RoomOccupancyDeltaId(2), ExceptionType.MODIFY, d("2026-03-23"), d("2026-03-23"), newStartTime = t("13:00"), newEndTime = t("14:30"), reason = "교수 출장",
    )
    private val moveRoom = RoomOccupancyDeltaDTO(RoomOccupancyDeltaId(3), ExceptionType.MODIFY, d("2026-04-06"), d("2026-04-06"), newClassroomId = room2)

    @Test
    fun withoutDeltasEveryRuleDateKeepsTheRuleValues() {
        val all = rule().effectiveOccurrences().toList()
        assertEquals(rule().occurrenceDates().toList(), all.map { it.date })
        assertEquals(9, all.size)
        assertEquals(Occurrence(d("2026-03-02"), t("09:00"), t("10:30"), room1, null), all.first())
        assertTrue(all.all { it.startTime == t("09:00") && it.endTime == t("10:30") && it.classroomId == room1 && it.delta == null })
    }

    @Test
    fun cancelRemovesTheDatesInItsPeriod() {
        val dates = rule(cancel).effectiveOccurrences().map { it.date }.toList()
        assertEquals(7, dates.size)
        assertEquals(emptyList(), dates.filter { it == d("2026-03-09") || it == d("2026-03-16") })
    }

    @Test
    fun modifyChangesTimeOrRoomAndCarriesTheDelta() {
        val byDate = rule(cancel, moveTime, moveRoom).effectiveOccurrences().associateBy { it.date }
        assertEquals(Occurrence(d("2026-03-23"), t("13:00"), t("14:30"), room1, moveTime), byDate[d("2026-03-23")])
        assertEquals("교수 출장", byDate.getValue(d("2026-03-23")).delta?.reason)
        assertEquals(Occurrence(d("2026-04-06"), t("09:00"), t("10:30"), room2, moveRoom), byDate[d("2026-04-06")])
        assertEquals(Occurrence(d("2026-03-30"), t("09:00"), t("10:30"), room1, null), byDate[d("2026-03-30")])
    }

    @Test
    fun monthLimitsToThatYearAndMonth() {
        val r = rule(cancel, moveTime, moveRoom)
        assertEquals(listOf(d("2026-03-02"), d("2026-03-23"), d("2026-03-30")), r.effectiveOccurrences(d("2026-03-01")).map { it.date }.toList())
        assertEquals(listOf(room2, room1, room1, room1), r.effectiveOccurrences(d("2026-04-15")).map { it.classroomId }.toList())
        assertEquals(0, r.effectiveOccurrences(d("2027-03-01")).count())
    }
}
