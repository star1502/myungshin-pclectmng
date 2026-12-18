package com.example.pclectmng.occupy.service

import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.api.ApiError
import com.example.pclectmng.occupy.api.ApiException
import com.example.pclectmng.occupy.model.Campus
import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.model.EditScope
import com.example.pclectmng.occupy.model.ProgramId
import com.example.pclectmng.occupy.model.RoomOccupancyId
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.model.SemesterId
import kotlinx.datetime.LocalDate
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** [LocalOccupyApi] 가 없는 대상에 대한 요청을 조용히 넘기지 않고 [ApiError.NOT_FOUND] 로 거절하는지. */
class LocalOccupyApiTest {
    private lateinit var service: OccupyService
    private lateinit var api: LocalOccupyApi

    private fun d(s: String) = LocalDate.parse(s)

    private val semester = SemesterDTO(
        name = "2026-2", regularStartDate = d("2026-09-01"), regularEndDate = d("2026-12-21"),
        seasonalStartDate = d("2026-12-22"), seasonalEndDate = d("2027-01-13"),
        vacationStartDate = d("2027-01-14"), vacationEndDate = d("2027-02-28"),
    )

    @BeforeTest
    fun setUp() {
        service = OccupyService.openInMemory()
        api = LocalOccupyApi(service)
    }

    @AfterTest
    fun tearDown() = service.close()

    private fun assertNotFound(block: () -> Unit) = assertEquals(ApiError.NOT_FOUND, assertFailsWith<ApiException> { block() }.error)

    @Test
    fun deletingWhatIsAlreadyGoneIsRejected() {
        // 다른 곳에서 먼저 지운 뒤에 온 요청과 같다
        val saved = api.saveSemester(semester)
        api.deleteSemester(saved.id)
        assertNotFound { api.deleteSemester(saved.id) }

        val room = api.saveClassroom(ClassroomDTO(campus = Campus.CAMPUS_1, name = "A", capacity = 40, programs = emptyList()), emptyList())
        api.deleteClassroom(room.id)
        assertNotFound { api.deleteClassroom(room.id) }

        val program = api.addProgram("SPSS")
        api.deleteProgram(program.id)
        assertNotFound { api.deleteProgram(program.id) }
    }

    @Test
    fun changingWhatDoesNotExistIsRejected() {
        assertNotFound { api.saveSemester(semester.copy(id = SemesterId(999))) }
        assertNotFound { api.saveClassroom(ClassroomDTO(id = ClassroomId(999), campus = Campus.CAMPUS_1, name = "A", capacity = 40, programs = emptyList()), emptyList()) }
        assertNotFound { api.renameProgram(ProgramId(999), "R") }
        assertNotFound { api.unignoreOverlap(RoomOccupancyId(1), RoomOccupancyId(2)) }
        assertNotFound { api.cancelUsages(listOf(RoomUsageId(999))) }
        assertNotFound { api.deleteUsages(listOf(RoomUsageId(999))) }
        assertNotFound { api.confirmUsages(listOf(RoomUsageId(999))) }
        assertNotFound { api.deleteOccupancy(RoomOccupancyId(999), EditScope.All) }
        // 거절된 요청은 아무것도 남기지 않는다
        assertEquals(emptyList(), api.semesters())
        assertEquals(emptyList(), api.classrooms())
    }
}
