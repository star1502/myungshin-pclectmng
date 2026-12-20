package com.example.pclectmng.occupy.ui.week

import com.example.pclectmng.occupy.DTO.EffectiveOccupancyDTO
import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.model.Kind
import com.example.pclectmng.occupy.model.RoomOccupancyId
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.model.UsageType
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WeekLayoutTest {
    @Test
    fun hidingTheOtherKindChangesWidthButKeepsDuplicateStatus() {
        val lecture = EffectiveOccupancyDTO(
            RoomOccupancyId(1), RoomUsageId(1), LocalDate(2026, 11, 3), ClassroomId(1),
            LocalTime(10, 0), LocalTime(12, 0), null, UsageType.REGULAR_CLASS, "수업", "교수", null, 25, false,
        )
        val rental = lecture.copy(
            occupancyId = RoomOccupancyId(2), usageId = RoomUsageId(2), usageType = UsageType.NON_REGULAR_CLASS,
            startTime = LocalTime(11, 0), endTime = LocalTime(13, 0),
        )
        val items = listOf(rental, lecture)
        assertEquals(listOf(2, 2), layoutDay(items, emptySet()).map { it.lanes })

        val visible = layoutDay(items, emptySet(), setOf(Kind.Regular)).single()
        assertEquals(rental, visible.o)
        assertEquals(1, visible.lanes)
        assertTrue(visible.conflict)
        assertFalse(visible.suppressed)

        val suppressed = layoutDay(items, setOf(lecture.occupancyId to rental.occupancyId), setOf(Kind.Regular)).single()
        assertFalse(suppressed.conflict)
        assertTrue(suppressed.suppressed)
    }

    @Test
    fun veryShortUsageTakesItsOwnLaneWhenTheNextOneStartsWithinItsMinimumHeight() {
        val short = EffectiveOccupancyDTO(
            RoomOccupancyId(1), RoomUsageId(1), LocalDate(2026, 11, 3), ClassroomId(1),
            LocalTime(10, 0), LocalTime(10, 1), null, UsageType.NON_REGULAR_CLASS, "1분 대여", "담당", null, 1, false,
        )
        val next = short.copy(occupancyId = RoomOccupancyId(2), usageId = RoomUsageId(2), startTime = LocalTime(10, 1), endTime = LocalTime(11, 0))
        val later = short.copy(occupancyId = RoomOccupancyId(3), usageId = RoomUsageId(3), startTime = LocalTime(10, 30), endTime = LocalTime(11, 0))

        // 시간으로는 겹치지 않지만, 최소 높이(24분)로 그리면 바로 다음 사용을 가리므로 칸을 나눈다. 중복 표시는 없다.
        val split = layoutDay(listOf(short, next), emptySet(), minMinutes = 24)
        assertEquals(listOf(2, 2), split.map { it.lanes })
        assertTrue(split.none { it.conflict })
        // 최소 높이가 끝난 뒤에 시작하는 사용과는 칸을 나누지 않는다.
        assertEquals(listOf(1, 1), layoutDay(listOf(short, later), emptySet(), minMinutes = 24).map { it.lanes })
        assertEquals(listOf(1, 1), layoutDay(listOf(short, next), emptySet()).map { it.lanes })
    }
}
