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
import kotlin.test.assertTrue

/**
 * [LocalOccupyApi]에서 실패가 계약의 갈래로 바르게 전달되는지:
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
        // 갈래와 대상은 값으로, 안내는 문장으로 함께 온다.
        assertEquals(ApiError.NOT_FOUND to kind, e.error to e.target)
        assertTrue(e.message.startsWith(kind.label) && e.message.endsWith("없습니다. 다른 곳에서 먼저 지웠을 수 있습니다."), e.message)
    }

    @Test
    fun deletingWhatIsAlreadyGoneIsRejected() {
        // 다른 곳에서 먼저 지운 뒤에 온 요청과 같다.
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
    fun holidaysAreKeptInTheFileOnePerDate() {
        assertEquals(emptyList(), api.holidays(), "새 파일에는 공휴일이 없다")
        api.addHoliday(d("2027-05-05"), " 어린이날 ")
        api.addHoliday(d("2027-05-03"), "대체공휴일(노동절)")
        api.addHoliday(d("2027-05-01"), "노동절") // 토요일과 겹치는 날도 넣을 수 있다.
        assertEquals(
            listOf("2027-05-01" to "노동절", "2027-05-03" to "대체공휴일(노동절)", "2027-05-05" to "어린이날"),
            api.holidays().map { "${it.date}" to it.name },
            "날짜순이고 이름의 앞뒤 공백은 뺀다",
        )

        val duplicate = assertFailsWith<ApiException> { api.addHoliday(d("2027-05-05"), "임시공휴일") }
        assertEquals(ApiError.DUPLICATE to "같은 날짜의 공휴일이 이미 존재합니다.", duplicate.error to duplicate.message)
        val blank = assertFailsWith<ApiException> { api.addHoliday(d("2027-06-06"), "  ") }
        assertEquals(ApiError.INVALID to "공휴일 이름을 입력하세요.", blank.error to blank.message)
        assertEquals(3, api.holidays().size)

        api.deleteHoliday(d("2027-05-03"))
        assertEquals(listOf("노동절", "어린이날"), api.holidays().map { it.name })
        assertNotFound(TargetKind.HOLIDAY) { api.deleteHoliday(d("2027-05-03")) }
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
        // 요청이 거절되면 아무것도 남지 않는다.
        assertEquals(emptyList(), api.semesters())
        assertEquals(emptyList(), api.classrooms())
    }

    @Test
    fun onlyDedicatedExceptionsBecomeRejections() {
        // 그렇게 알리려고 만든 예외만 거절로 나간다.
        val missing = MissingTargetException(TargetKind.PROGRAM).toApiException()
        assertEquals(Triple(ApiError.NOT_FOUND, TargetKind.PROGRAM, "프로그램이 없습니다. 다른 곳에서 먼저 지웠을 수 있습니다."), Triple(missing.error, missing.target, missing.message))
        assertEquals(ApiError.INVALID to "무시 사유를 입력하세요.", RuleViolation("무시 사유를 입력하세요.").toApiException().let { it.error to it.message })
        // 일반 예외는 코드의 실수일 수 있으므로 거절이 아니라 예상하지 못한 실패다.
        listOf(
            NoSuchElementException("Collection contains no element matching the predicate."),
            IllegalArgumentException("이미 저장된 학기입니다"),
            IllegalStateException("x"),
            NullPointerException(),
        ).forEach {
            val failure = it.toApiException()
            assertEquals(ApiError.FAILED, failure.error, "$it")
            assertTrue(failure.message.startsWith("변경 내용 저장 안 됨."), failure.message)
        }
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

    @Test
    fun eachActionSaysWhyItWasRejected() {
        // 같은 갈래라도 동작에 맞는 문장을 구현 쪽에서 정한다.
        fun rejected(block: () -> Unit) = assertFailsWith<ApiException> { block() }.let { it.error to it.message }
        api.saveSemester(semester)
        assertEquals(ApiError.DUPLICATE to "이미 존재하는 학기입니다.", rejected { api.saveSemester(semester) })
        val room = ClassroomDTO(campus = Campus.CAMPUS_1, name = "A", capacity = 40, programs = emptyList())
        api.saveClassroom(room, emptyList())
        assertEquals(ApiError.DUPLICATE to "같은 이름의 강의실이 이미 존재합니다.", rejected { api.saveClassroom(room, emptyList()) })
        api.addProgram("SPSS")
        val r = api.addProgram("R")
        assertEquals(ApiError.DUPLICATE to "같은 이름의 프로그램이 이미 존재합니다.", rejected { api.addProgram("SPSS") })
        assertEquals(ApiError.DUPLICATE to "같은 이름의 프로그램이 이미 존재합니다.", rejected { api.renameProgram(r.id, "SPSS") })
    }
}
