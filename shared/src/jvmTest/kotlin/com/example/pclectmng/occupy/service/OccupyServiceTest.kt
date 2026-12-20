package com.example.pclectmng.occupy.service

import com.example.pclectmng.occupy.api.RoomSearchQuery
import com.example.pclectmng.occupy.api.SaveResult

import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.ClassroomProgramDTO
import com.example.pclectmng.occupy.DTO.ProgramDTO
import com.example.pclectmng.occupy.DTO.RoomOccupancyDTO
import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.model.Campus
import com.example.pclectmng.occupy.model.ExceptionType
import com.example.pclectmng.occupy.model.InstallType
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.model.UsageType
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs

class OccupyServiceTest {

    private lateinit var service: OccupyService
    private lateinit var semester: SemesterDTO
    private lateinit var room: ClassroomDTO
    private lateinit var python: ProgramDTO
    private lateinit var office: ProgramDTO

    private fun d(s: String) = LocalDate.parse(s)
    private fun t(s: String) = LocalTime.parse(s)

    @BeforeTest
    fun setUp() {
        service = OccupyService.openInMemory()
        semester = service.insertSemester(
            SemesterDTO(
                name = "2026-1",
                regularStartDate = d("2026-03-02"), regularEndDate = d("2026-06-19"),
                seasonalStartDate = d("2026-06-25"), seasonalEndDate = d("2026-07-15"),
                vacationStartDate = d("2026-07-16"), vacationEndDate = d("2026-08-31"),
            ),
        )
        room = service.insertClassroom(ClassroomDTO(campus = Campus.CAMPUS_1, name = "301", capacity = 40, programs = emptyList()))
        python = service.insertProgram(ProgramDTO(name = "Python"))
        office = service.insertProgram(ProgramDTO(name = "Office"))
        service.installProgram(ClassroomProgramDTO(room.id, python.id, InstallType.DEFAULT))
    }

    @AfterTest
    fun tearDown() = service.close()

    private fun rule(day: DayOfWeek) = RoomOccupancyDTO(
        usageId = RoomUsageId(0), days = setOf(day), startDate = semester.regularStartDate, endDate = semester.regularEndDate,
        classroomId = room.id, startTime = t("09:00"), endTime = t("10:30"), deltas = emptyList(),
    )

    private fun usage(name: String, vararg days: DayOfWeek) = RoomUsageDTO(
        usageType = UsageType.REGULAR_CLASS, semesterId = semester.id, appliedOn = d("2026-02-10"), headcount = 30,
        usageName = name, userName = "김교수", startDate = semester.regularStartDate, endDate = semester.regularEndDate,
        roomOccupancies = days.map { rule(it) }, usingPrograms = listOf(python),
    )

    private fun create(u: RoomUsageDTO): RoomUsageId = assertIs<SaveResult.Saved<RoomUsageId>>(service.createUsage(u)).value

    @Test
    fun classroomsCarryInstalledPrograms() {
        assertEquals(listOf(python), service.classrooms().single().programs)
        assertFailsWith<IllegalArgumentException> {
            service.insertClassroom(ClassroomDTO(campus = Campus.CAMPUS_1, name = "302", capacity = 30, programs = listOf(python)))
        }
    }

    @Test
    fun createdUsageIsReadBackWithRulesExceptionsAndPrograms() {
        val id = create(usage("자료구조", DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY))
        val mon = service.findUsage(id)!!.roomOccupancies.first { DayOfWeek.MONDAY in it.days }
        service.cancelOccurrence(mon.id, d("2026-03-09"))

        val found = service.findUsage(id)!!
        assertEquals(listOf(setOf(DayOfWeek.MONDAY), setOf(DayOfWeek.WEDNESDAY)), found.roomOccupancies.map { it.days })
        assertEquals(listOf(ExceptionType.CANCEL), found.roomOccupancies.first { it.id == mon.id }.deltas.map { it.type })
        assertEquals(emptyList(), found.roomOccupancies.first { it.id != mon.id }.deltas)
        assertEquals(listOf(python), found.usingPrograms)
        // 목록 조회는 한꺼번에 읽어 붙이지만 결과는 한 건씩 읽은 것과 같아야 한다.
        assertEquals(found, service.usagesOf(semester.id).single())
        assertEquals(found, service.allUsages().single())
    }

    @Test
    fun roomSearchKeepsOnlyRequestedDatesInOrderAndUpcomingSkipsFinishedSessions() {
        val id = create(usage("자료구조", DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY))
        val first = d("2026-03-02")
        val next = d("2026-03-09")
        val later = d("2026-04-01")
        val api = LocalOccupyApi(service, { first }, { t("10:30") })
        val query = RoomSearchQuery(listOf(later, first, next, first), t("09:00"), t("10:00"))
        val busy = api.findRooms(query).single().busy
        assertEquals(listOf(first, next, later), busy.map { it.date })
        assertEquals(emptyList(), api.findRooms(query.copy(dates = emptyList())).single().busy)
        assertEquals(d("2026-03-04"), api.upcomingOccupancies().first().date)
        assertEquals(service.findUsage(id), service.usageOfOccupancy(busy.first().occupancyId))
    }

    @Test
    fun conflictsComeBackAsDtos() {
        create(usage("자료구조", DayOfWeek.MONDAY))
        val second = usage("운영체제", DayOfWeek.MONDAY)
        assertEquals(16, service.previewUsageConflicts(second).size)
        assertIs<SaveResult.Conflicted>(service.createUsage(second))
        val saved = assertIs<SaveResult.Saved<RoomUsageId>>(service.createUsage(second, suppressReason = "같은 교수"))
        assertEquals(16, saved.suppressedConflicts.size)
        assertEquals(1, service.suppressDuplicateOccupancies().size)
    }

    @Test
    fun updateUsageInfoReplacesPrograms() {
        val id = create(usage("자료구조", DayOfWeek.MONDAY))
        val before = service.findUsage(id)!!
        service.updateUsageInfo(before.copy(headcount = 25, usingPrograms = listOf(office)))
        val after = service.findUsage(id)!!
        assertEquals(25, after.headcount)
        assertEquals(listOf(office), after.usingPrograms)
        assertEquals(before.roomOccupancies, after.roomOccupancies)
    }
}
