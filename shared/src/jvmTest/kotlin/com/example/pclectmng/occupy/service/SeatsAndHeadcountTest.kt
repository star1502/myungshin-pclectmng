package com.example.pclectmng.occupy.service

import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.api.ApiError
import com.example.pclectmng.occupy.api.ApiException
import com.example.pclectmng.occupy.api.BookingByEachDate
import com.example.pclectmng.occupy.api.BookingRequest
import com.example.pclectmng.occupy.api.BookingByWeeklyPeriodicalRule
import com.example.pclectmng.occupy.api.RoomSearchQuery
import com.example.pclectmng.occupy.api.SaveResult
import com.example.pclectmng.occupy.model.Campus
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.ui.booking.BookingFormState
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 인원을 적지 않은 신청, 강의실별로 배정한 인원, 강의실의 운영 메모와 고장 PC 수.
 * 정원 비교는 강의실마다 그 강의실에 배정한 인원(없으면 사용 인원)과 쓸 수 있는 자리(정원에서 고장 PC 수를 뺀 값)로 한다.
 */
class SeatsAndHeadcountTest {
    private lateinit var service: OccupyService
    private lateinit var api: LocalOccupyApi
    private lateinit var semester: SemesterDTO
    private lateinit var a: ClassroomDTO
    private lateinit var b: ClassroomDTO

    private fun d(s: String) = LocalDate.parse(s)

    @BeforeTest
    fun setUp() {
        service = OccupyService.openInMemory()
        api = LocalOccupyApi(service)
        semester = api.saveSemester(
            SemesterDTO(
                name = "2026-2", regularStartDate = d("2026-09-01"), regularEndDate = d("2026-12-21"),
                seasonalStartDate = d("2026-12-22"), seasonalEndDate = d("2027-01-13"),
                vacationStartDate = d("2027-01-14"), vacationEndDate = d("2027-02-28"),
            ),
        )
        a = api.saveClassroom(ClassroomDTO(campus = Campus.CAMPUS_1, name = "명신 104", capacity = 41, programs = emptyList()), emptyList())
        b = api.saveClassroom(ClassroomDTO(campus = Campus.CAMPUS_1, name = "명신 105", capacity = 42, programs = emptyList()), emptyList())
    }

    @AfterTest
    fun tearDown() = service.close()

    private fun exam(headcount: String, people: Map<ClassroomDTO, String> = emptyMap(), rooms: List<ClassroomDTO> = listOf(a, b)) = BookingRequest(
        type = UsageType.EXAM_RENTAL, semesterId = semester.id, name = "분산 시험", headcount = headcount, user = "담당자",
        weekly = true, from = "2026-10-20", to = "2026-10-20",
        rules = listOf(
            BookingByWeeklyPeriodicalRule(
                days = setOf(DayOfWeek.TUESDAY), startDate = "09:00", endDate = "11:00", rooms = rooms.map { it.id },
                people = people.mapKeys { it.key.id },
            ),
        ),
    )

    private fun saved(request: BookingRequest): RoomUsageId = assertIs<SaveResult.Saved<RoomUsageId>>(api.saveBooking(request)).value

    private fun capacityNotes(request: BookingRequest) = api.reviewBooking(request).notes.filter { "초과" in it }

    @Test
    fun aBookingWithoutHeadcountIsSavedAsUnstatedAndSkipsTheCapacityCheck() {
        val request = exam("")
        val review = api.reviewBooking(request)
        assertEquals(emptyList(), review.problems)
        assertEquals(emptyList(), review.notes)
        val usage = api.findUsage(saved(request))!!
        assertNull(usage.headcount)
        assertEquals(listOf(null, null), api.effectiveOccupanciesBetween(d("2026-10-20"), d("2026-10-20")).map { it.headcount })

        // 0은 여전히 입력 오류다.
        assertEquals(listOf("사용 인원은 1명 이상이어야 합니다."), api.reviewBooking(exam("0")).problems)
        // 적었던 인원을 지워 미기재로 되돌릴 수 있다.
        val counted = saved(exam("30").copy(from = "2026-10-27", to = "2026-10-27"))
        val form = BookingFormState(listOf(semester), d("2026-10-27"), null, api.findUsage(counted))
        form.typeHeadcount("")
        saved(form.request())
        assertNull(api.findUsage(counted)!!.headcount)
    }

    @Test
    fun peopleAssignedToEachRoomAreComparedWithThatRoomsCapacity() {
        // 50명을 41석·42석 두 강의실에 나눠 쓴다. 배정 인원이 없으면 두 강의실 모두 50명으로 비교된다.
        assertEquals(
            listOf("사용 인원이 명신 104 정원 (41)명을 초과합니다.", "사용 인원이 명신 105 정원 (42)명을 초과합니다."),
            capacityNotes(exam("50")),
        )
        val split = exam("50", mapOf(a to "25", b to "25"))
        assertEquals(emptyList(), capacityNotes(split))
        // 한 강의실만 배정 인원을 적으면 나머지 강의실은 사용 인원 전체와 비교한다.
        assertEquals(listOf("사용 인원이 명신 105 정원 (42)명을 초과합니다."), capacityNotes(exam("50", mapOf(a to "25"))))
        // 배정한 인원이 그 강의실 정원을 넘으면 알린다.
        assertEquals(listOf("명신 104에 배정한 인원이 정원 (41)명을 초과합니다."), capacityNotes(exam("50", mapOf(a to "45", b to "5"))))
        assertEquals(listOf("일정 1의 강의실별 인원은 1명 이상이어야 합니다."), api.reviewBooking(exam("50", mapOf(a to "0"))).problems)

        val id = saved(split)
        val usage = api.findUsage(id)!!
        assertEquals(50, usage.headcount)
        assertEquals(listOf(25, 25), usage.roomOccupancies.map { it.headcount })
        // 시간표와 정원 비교에는 강의실에 배정한 인원이 쓰인다.
        assertEquals(listOf(25, 25), api.effectiveOccupanciesBetween(d("2026-10-20"), d("2026-10-20")).map { it.headcount })

        // 수정 양식을 열면 배정 인원이 그대로 들어 있고, 그대로 저장해도 남는다.
        val form = BookingFormState(listOf(semester), d("2026-10-20"), null, usage)
        assertEquals(listOf(mapOf(a.id to "25"), mapOf(b.id to "25")), form.rules.map { it.people })
        saved(form.request())
        assertEquals(listOf(25, 25), api.findUsage(id)!!.roomOccupancies.map { it.headcount })

        // 날짜 지정 일정에도 배정 인원을 적는다.
        val dated = BookingRequest(
            type = UsageType.EXAM_RENTAL, semesterId = semester.id, name = "날짜 지정 시험", headcount = "50", user = "담당자", weekly = false,
            dates = mapOf(d("2026-11-03") to listOf(BookingByEachDate("09:00", "11:00", a.id, people = "25"), BookingByEachDate("09:00", "11:00", b.id, people = "25"))),
        )
        assertEquals(emptyList(), capacityNotes(dated))
        assertEquals(listOf(25, 25), api.findUsage(saved(dated))!!.roomOccupancies.map { it.headcount })
    }

    @Test
    fun brokenSeatsReduceTheUsableSeatsAndTheRoomNoteIsShownWhenTheRoomIsAssigned() {
        val noted = api.saveClassroom(a.copy(note = "최후순위 배정 · 순헌칼리지 통보 필수", brokenSeats = 3), emptyList())
        assertEquals(38, noted.usableSeats)
        assertEquals("최후순위 배정 · 순헌칼리지 통보 필수" to 3, api.classrooms().first { it.id == a.id }.let { it.note to it.brokenSeats })

        // 40명은 정원 41석에는 들어가지만 고장 PC 3대를 뺀 38석에는 들어가지 않는다.
        val review = api.reviewBooking(exam("40", rooms = listOf(a)))
        assertEquals(
            listOf(
                "사용 인원이 명신 104에서 쓸 수 있는 38석(정원 41석, 고장 PC 3대)을 초과합니다.",
                "명신 104 운영 메모: 최후순위 배정 · 순헌칼리지 통보 필수",
            ),
            review.notes,
        )
        assertEquals(listOf(b.id), review.suitableRooms.map { it.id })
        assertEquals(listOf("명신 104 운영 메모: 최후순위 배정 · 순헌칼리지 통보 필수"), api.reviewBooking(exam("38", rooms = listOf(a))).notes)

        // 빈 강의실 찾기도 쓸 수 있는 자리로 본다.
        val fits = api.findRooms(RoomSearchQuery(listOf(d("2026-10-20")), LocalTime(9, 0), LocalTime(11, 0), minCapacity = 40))
        assertEquals(mapOf(a.id to true, b.id to false), fits.associate { it.room.id to it.tooSmall })

        // 고장 PC 수는 정원을 넘을 수 없다.
        val error = assertFailsWith<ApiException> { api.saveClassroom(noted.copy(brokenSeats = 42), emptyList()) }
        assertEquals(ApiError.INVALID to "고장 PC 수는 정원 이하로 입력하세요.", error.error to error.message)
        assertTrue(api.classrooms().first { it.id == a.id }.brokenSeats == 3)
    }
}
