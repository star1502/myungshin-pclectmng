package com.example.pclectmng.occupy.service

import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.api.ApiError
import com.example.pclectmng.occupy.api.ApiException
import com.example.pclectmng.occupy.api.BookingByEachDate
import com.example.pclectmng.occupy.api.BookingRequest
import com.example.pclectmng.occupy.api.SaveResult
import com.example.pclectmng.occupy.format.short
import com.example.pclectmng.occupy.model.Campus
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.model.UsageType
import kotlinx.datetime.LocalDate
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs

/**
 * 신청일: 지난 신청서를 옮겨 적을 때 받은 날짜를 그대로 넣는다(#4는 2026-03-18에 받았다).
 * 비우면 새 신청은 오늘, 수정하는 신청은 원래 날짜다. 오늘 뒤의 날짜와 읽을 수 없는 글자는 막는다.
 */
class AppliedOnTest {
    private lateinit var service: OccupyService
    private lateinit var api: LocalOccupyApi
    private lateinit var request: BookingRequest
    private val today = LocalDate(2026, 12, 4)

    private fun d(s: String) = LocalDate.parse(s)

    @BeforeTest
    fun setUp() {
        service = OccupyService.openInMemory()
        api = LocalOccupyApi(service, today = { today })
        val sem = api.saveSemester(
            SemesterDTO(
                name = "2026-2", regularStartDate = d("2026-09-01"), regularEndDate = d("2026-12-21"),
                seasonalStartDate = d("2026-12-22"), seasonalEndDate = d("2027-01-13"),
                vacationStartDate = d("2027-01-14"), vacationEndDate = d("2027-02-28"),
            ),
        )
        val room = api.saveClassroom(ClassroomDTO(campus = Campus.CAMPUS_1, name = "명신관 103", capacity = 40, programs = emptyList()), emptyList())
        request = BookingRequest(
            type = UsageType.EXAM_RENTAL, semesterId = sem.id, name = "중간고사", headcount = "30", user = "담당자", weekly = false,
            dates = mapOf(d("2026-10-22") to listOf(BookingByEachDate("09:00", "10:15", room.id))),
        )
    }

    @AfterTest
    fun tearDown() = service.close()

    private fun saved(r: BookingRequest): RoomUsageDTO = api.findUsage(assertIs<SaveResult.Saved<RoomUsageId>>(api.saveBooking(r)).value)!!

    private fun edit(u: RoomUsageDTO, applied: String) = request.copy(
        editingId = u.id, editingSeen = u, appliedOn = applied,
        dates = mapOf(d("2026-10-22") to listOf(request.dates.values.single().single().copy(originalId = u.roomOccupancies.single().id))),
    )

    @Test
    fun aPastDateIsKeptAndABlankOneMeansToday() {
        assertEquals(d("2026-03-18"), saved(request.copy(appliedOn = "2026. 3. 18.")).appliedOn)
        val nextDay = request.dates.values.single().let { mapOf(d("2026-10-23") to it) }
        assertEquals(today, saved(request.copy(appliedOn = " ", dates = nextDay)).appliedOn)
    }

    @Test
    fun editingCanCorrectTheDateOrLeaveIt() {
        val u = saved(request.copy(appliedOn = "2026-09-08"))
        assertEquals(d("2026-09-08"), saved(edit(u, "")).appliedOn, "비우면 원래 날짜")
        val again = api.findUsage(u.id)!!
        assertEquals(d("2026-09-01"), saved(edit(again, "2026-09-01")).appliedOn)
    }

    @Test
    fun futureOrUnreadableDatesAreRejected() {
        val future = request.copy(appliedOn = "2026-12-05")
        assertEquals(listOf("신청일은 오늘(${today.short()}) 뒤일 수 없습니다."), api.reviewBooking(future).problems)
        val e = assertFailsWith<ApiException> { api.saveBooking(future) }
        assertEquals(ApiError.INVALID to "신청일은 오늘(${today.short()}) 뒤일 수 없습니다.", e.error to e.message)
        assertEquals(listOf("신청일을 확인하세요. 예: 2026. 3. 18."), api.reviewBooking(request.copy(appliedOn = "3월 쯤")).problems)
    }
}
