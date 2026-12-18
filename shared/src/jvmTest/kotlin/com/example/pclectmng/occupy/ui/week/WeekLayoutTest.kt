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
    fun hidingTheOtherKindChangesWidthButKeepsOverlapStatus() {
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
        assertFalse(visible.ignored)

        val ignored = layoutDay(items, setOf(lecture.occupancyId to rental.occupancyId), setOf(Kind.Regular)).single()
        assertFalse(ignored.conflict)
        assertTrue(ignored.ignored)
    }
}
