package com.example.pclectmng.occupy.service

import com.example.pclectmng.occupy.db.MissingTargetException

import com.example.pclectmng.occupy.model.RuleViolation

import com.example.pclectmng.occupy.model.TargetKind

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

/**
 * [LocalOccupyApi] 가 실패를 계약의 갈래로 바르게 알리는지:
 * 없는 대상은 무엇이 없는지와 함께 [ApiError.NOT_FOUND], 규칙 위반은 [ApiError.INVALID], 그 밖의 예외는 [ApiError.FAILED].
 */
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

    private fun assertNotFound(kind: TargetKind, block: () -> Unit) {
        val e = assertFailsWith<ApiException> { block() }
        assertEquals(ApiError.NOT_FOUND to kind, e.error to e.target)
    }

    @Test
    fun deletingWhatIsAlreadyGoneIsRejected() {
        // 다른 곳에서 먼저 지운 뒤에 온 요청과 같다
        val saved = api.saveSemester(semester)
        api.deleteSemester(saved.id)
        assertNotFound(TargetKind.SEMESTER) { api.deleteSemester(saved.id) }

        val room = api.saveClassroom(ClassroomDTO(campus = Campus.CAMPUS_1, name = "A", capacity = 40, programs = emptyList()), emptyList())
        api.deleteClassroom(room.id)
        assertNotFound(TargetKind.CLASSROOM) { api.deleteClassroom(room.id) }

        val program = api.addProgram("SPSS")
        api.deleteProgram(program.id)
        assertNotFound(TargetKind.PROGRAM) { api.deleteProgram(program.id) }
    }

    @Test
    fun changingWhatDoesNotExistIsRejected() {
        assertNotFound(TargetKind.SEMESTER) { api.saveSemester(semester.copy(id = SemesterId(999))) }
        assertNotFound(TargetKind.CLASSROOM) { api.saveClassroom(ClassroomDTO(id = ClassroomId(999), campus = Campus.CAMPUS_1, name = "A", capacity = 40, programs = emptyList()), emptyList()) }
        assertNotFound(TargetKind.PROGRAM) { api.renameProgram(ProgramId(999), "R") }
        assertNotFound(TargetKind.OVERLAP_IGNORE) { api.unignoreOverlap(RoomOccupancyId(1), RoomOccupancyId(2)) }
        assertNotFound(TargetKind.USAGE) { api.cancelUsages(listOf(RoomUsageId(999))) }
        assertNotFound(TargetKind.USAGE) { api.deleteUsages(listOf(RoomUsageId(999))) }
        assertNotFound(TargetKind.USAGE) { api.confirmUsages(listOf(RoomUsageId(999))) }
        assertNotFound(TargetKind.OCCUPANCY) { api.deleteOccupancy(RoomOccupancyId(999), EditScope.All) }
        // 거절된 요청은 아무것도 남기지 않는다
        assertEquals(emptyList(), api.semesters())
        assertEquals(emptyList(), api.classrooms())
    }

    @Test
    fun onlyDedicatedExceptionsBecomeRejections() {
        // 그렇게 알리려고 만든 예외만 거절로 나간다
        assertEquals(ApiError.NOT_FOUND to TargetKind.PROGRAM, MissingTargetException(TargetKind.PROGRAM).toApiException().let { it.error to it.target })
        assertEquals(ApiError.INVALID to "무시 사유를 입력하세요.", RuleViolation("무시 사유를 입력하세요.").toApiException().let { it.error to it.message })
        // 일반 예외는 코드의 실수일 수 있으므로 거절이 아니라 예상하지 못한 실패다
        listOf(
            NoSuchElementException("Collection contains no element matching the predicate."),
            IllegalArgumentException("이미 저장된 학기입니다"),
            IllegalStateException("x"),
            NullPointerException(),
        ).forEach { assertEquals(ApiError.FAILED, it.toApiException().error, "$it") }
    }

    @Test
    fun ruleViolationsReachTheCallerAsInvalidWithTheirSentence() {
        // 계절학기가 정규학기보다 먼저 시작하는 학기
        val e = assertFailsWith<ApiException> {
            api.saveSemester(semester.copy(seasonalStartDate = d("2026-12-01"), seasonalEndDate = d("2026-12-10")))
        }
        assertEquals(ApiError.INVALID to "계절학기는 정규학기 종료 후 시작해야 합니다.", e.error to e.message)
        assertEquals(emptyList(), api.semesters())
    }
}
