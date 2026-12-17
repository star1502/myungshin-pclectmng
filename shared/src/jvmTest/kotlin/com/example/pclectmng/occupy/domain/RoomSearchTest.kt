package com.example.pclectmng.occupy.domain

import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.EffectiveOccupancyDTO
import com.example.pclectmng.occupy.DTO.ProgramDTO
import com.example.pclectmng.occupy.db.entity.Campus
import com.example.pclectmng.occupy.db.entity.ClassroomId
import com.example.pclectmng.occupy.db.entity.ProgramId
import com.example.pclectmng.occupy.db.entity.RoomOccupancyId
import com.example.pclectmng.occupy.db.entity.RoomUsageId
import com.example.pclectmng.occupy.db.entity.UsageType
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 빈 강의실 찾기·강의실 추천의 공통 판단 */
class RoomSearchTest {
    private fun d(s: String) = LocalDate.parse(s)
    private fun t(s: String) = LocalTime.parse(s)

    private val python = ProgramDTO(ProgramId(1), "Python")
    private val office = ProgramDTO(ProgramId(2), "Office")
    private val room301 = ClassroomDTO(ClassroomId(1), Campus.CAMPUS_1, "301", 40, listOf(python, office))
    private val room302 = ClassroomDTO(ClassroomId(2), Campus.CAMPUS_1, "302", 20, listOf(office))
    private val room303 = ClassroomDTO(ClassroomId(3), Campus.CAMPUS_2, "303", 60, emptyList())
    private val rooms = listOf(room301, room302, room303)

    private fun use(room: ClassroomDTO, date: String, from: String, to: String) = EffectiveOccupancyDTO(
        RoomOccupancyId(0), RoomUsageId(0), d(date), room.id, t(from), t(to), null,
        UsageType.REGULAR_CLASS, "수업", "김교수", null, 30, false,
    )

    @Test
    fun capacityAndProgramsOnlyWhenNoTimeIsGiven() {
        // 사용 등록의 추천: 사용은 보지 않는다
        val fits = fitRooms(rooms, 30, setOf(python.id, office.id), listOf(use(room301, "2026-03-02", "09:00", "12:00")))
        assertEquals(rooms, fits.map { it.room })
        assertTrue(fits.all { it.isFree })
        assertEquals(listOf(false, true, false), fits.map { it.tooSmall })
        assertEquals(listOf(emptyList(), listOf(python.id), listOf(python.id, office.id)), fits.map { it.missingPrograms })
        assertEquals(listOf(room301), fits.filter { it.isSuitable }.map { it.room })
        // 조건이 없으면 모두 맞는다
        assertTrue(fitRooms(rooms).all { it.isFree && it.isSuitable })
    }

    @Test
    fun busyIsAnOverlapExcludingTheEndTime() {
        val uses = listOf(
            use(room301, "2026-03-03", "13:00", "14:00"),
            use(room301, "2026-03-02", "09:00", "10:30"),
            use(room302, "2026-03-02", "10:30", "12:00"), // 10:30 에 시작 — 겹치지 않는다
            use(room303, "2026-03-02", "08:00", "09:00"), // 09:00 에 끝 — 겹치지 않는다
            use(room303, "2026-03-04", "09:30", "10:00"),
        )
        val fits = fitRooms(rooms, occupancies = uses, time = t("09:00")..<t("10:30"))
        assertEquals(listOf(listOf(uses[1]), emptyList(), listOf(uses[4])), fits.map { it.busy })
        assertEquals(listOf(room302), fits.filter { it.isFree }.map { it.room })

        // 여러 날짜에 걸친 사용은 받은 순서대로 담는다 (전체 현황은 첫 번째 날짜를 보여 준다)
        val afternoon = fitRooms(rooms, occupancies = uses, time = t("09:00")..<t("14:30"))
        assertEquals(listOf(uses[0], uses[1]), afternoon.first().busy)
    }
}
