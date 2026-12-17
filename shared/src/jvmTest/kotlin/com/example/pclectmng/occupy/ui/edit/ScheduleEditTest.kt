package com.example.pclectmng.occupy.ui.edit

import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.RoomOccupancyDTO
import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.db.EditScope
import com.example.pclectmng.occupy.db.ScheduleChange
import com.example.pclectmng.occupy.db.entity.Campus
import com.example.pclectmng.occupy.db.entity.ExceptionType
import com.example.pclectmng.occupy.db.entity.RoomUsageId
import com.example.pclectmng.occupy.db.entity.UsageType
import com.example.pclectmng.occupy.service.OccupyService
import com.example.pclectmng.occupy.service.SaveResult
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/**
 * 일정 수정 대화상자의 저장([saveScheduleEdit]) — 고친 날짜에 이미 날짜별 변경이 걸려 있을 때.
 * 대화상자는 그 날짜의 실제 값(변경된 값)을 보여 주고, 저장하면 고른 범위가 적힌 값이 되어야 한다.
 */
class ScheduleEditTest {
    private lateinit var service: OccupyService
    private lateinit var room301: ClassroomDTO
    private lateinit var room302: ClassroomDTO
    private var usageId = RoomUsageId(0)

    private fun d(s: String) = LocalDate.parse(s)
    private fun t(s: String) = LocalTime.parse(s)

    /** 월요일 09:00–10:30, 301호, 3/2 ~ 6/15 */
    @BeforeTest
    fun setUp() {
        service = OccupyService.openInMemory()
        val semester = service.insertSemester(
            SemesterDTO(
                name = "2026-1",
                regularStartDate = d("2026-03-02"), regularEndDate = d("2026-06-19"),
                seasonalStartDate = d("2026-06-25"), seasonalEndDate = d("2026-07-15"),
                vacationStartDate = d("2026-07-16"), vacationEndDate = d("2026-08-31"),
            ),
        )
        room301 = service.insertClassroom(ClassroomDTO(campus = Campus.CAMPUS_1, name = "301", capacity = 40, programs = emptyList()))
        room302 = service.insertClassroom(ClassroomDTO(campus = Campus.CAMPUS_1, name = "302", capacity = 40, programs = emptyList()))
        val created = service.createUsage(
            RoomUsageDTO(
                usageType = UsageType.REGULAR_CLASS, semesterId = semester.id, appliedOn = d("2026-02-10"), headcount = 30,
                usageName = "자료구조", userName = "김교수", startDate = semester.regularStartDate, endDate = semester.regularEndDate,
                roomOccupancies = listOf(
                    RoomOccupancyDTO(
                        usageId = RoomUsageId(0), days = setOf(DayOfWeek.MONDAY), startDate = semester.regularStartDate, endDate = semester.regularEndDate,
                        classroomId = room301.id, startTime = t("09:00"), endTime = t("10:30"), deltas = emptyList(),
                    ),
                ),
                usingPrograms = emptyList(),
            ),
        )
        usageId = assertIs<SaveResult.Saved<RoomUsageId>>(created).value
    }

    @AfterTest
    fun tearDown() = service.close()

    /** 대화상자가 여는 그대로: 예외를 함께 읽은 일정 */
    private fun rules() = service.findUsage(usageId)!!.roomOccupancies

    /** 그 날짜의 실제 사용: 강의실 이름과 시간 */
    private fun on(date: String) = service.effectiveOccupanciesBetween(d(date), d(date)).map {
        Triple(if (it.classroomId == room301.id) "301" else "302", it.startTime, it.endTime)
    }

    private fun save(occ: RoomOccupancyDTO, scope: EditScope, start: String, end: String, room: ClassroomDTO, alignModified: Boolean = false) =
        assertIs<SaveResult.Saved<Unit>>(service.transaction { saveScheduleEdit(occ, scope, t(start), t(end), room.id, alignModified) })

    @Test
    fun fromThisDateAlsoChangesTheDateThatWasAlreadyChanged() {
        // 4/6 하루만 13:00–14:30 으로 바꿔 둔 상태에서, 4/6 을 열어 14:00–15:30 으로 고치고 ‘이 날짜부터 이후 모두’
        service.editOccupancy(rules().single().id, EditScope.Only(d("2026-04-06")), ScheduleChange(startTime = t("13:00"), endTime = t("14:30")))
        save(rules().single(), EditScope.From(d("2026-04-06")), "14:00", "15:30", room301)

        assertEquals(listOf(Triple("301", t("09:00"), t("10:30"))), on("2026-03-30"))
        assertEquals(listOf(Triple("301", t("14:00"), t("15:30"))), on("2026-04-06"))
        assertEquals(listOf(Triple("301", t("14:00"), t("15:30"))), on("2026-04-13"))
        assertEquals(emptyList(), rules().flatMap { it.deltas })
    }

    @Test
    fun fromThisDateKeepsChangesOnLaterDates() {
        val occ = rules().single()
        service.editOccupancy(occ.id, EditScope.Only(d("2026-04-06")), ScheduleChange(classroomId = room302.id))
        service.editOccupancy(occ.id, EditScope.Only(d("2026-04-20")), ScheduleChange(classroomId = room302.id))
        save(rules().single(), EditScope.From(d("2026-04-06")), "14:00", "15:30", room301)

        assertEquals(listOf(Triple("301", t("14:00"), t("15:30"))), on("2026-04-06"))
        // 다른 날짜에 따로 바꿔 둔 강의실은 남고, 시간은 새 규칙을 따른다
        assertEquals(listOf(Triple("302", t("14:00"), t("15:30"))), on("2026-04-20"))
    }

    @Test
    fun onlyThisDateBackToTheRuleValuesRemovesTheChange() {
        // 302호로 옮겨 둔 4/6 을 열어 다시 301호로 — 적힌 값이 규칙과 같다
        val occ = rules().single()
        service.editOccupancy(occ.id, EditScope.Only(d("2026-04-06")), ScheduleChange(classroomId = room302.id))
        assertEquals(listOf(Triple("302", t("09:00"), t("10:30"))), on("2026-04-06"))

        save(rules().single(), EditScope.Only(d("2026-04-06")), "09:00", "10:30", room301)

        assertEquals(listOf(Triple("301", t("09:00"), t("10:30"))), on("2026-04-06"))
        assertEquals(emptyList(), rules().single().deltas)
    }

    @Test
    fun allDatesAlignsOrKeepsDateChanges() {
        val occ = rules().single()
        service.editOccupancy(occ.id, EditScope.Only(d("2026-04-06")), ScheduleChange(classroomId = room302.id))

        save(rules().single(), EditScope.All, "10:00", "11:30", room301)
        assertEquals(listOf(Triple("302", t("10:00"), t("11:30"))), on("2026-04-06"))
        assertEquals(listOf(ExceptionType.MODIFY), rules().single().deltas.map { it.type })

        save(rules().single(), EditScope.All, "11:00", "12:30", room301, alignModified = true)
        assertEquals(listOf(Triple("301", t("11:00"), t("12:30"))), on("2026-04-06"))
        assertEquals(emptyList(), rules().single().deltas)
    }
}
