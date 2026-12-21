package com.example.pclectmng.occupy.ui.booking

import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.DTO.effectiveOccupancies
import com.example.pclectmng.occupy.api.BookingRequest
import com.example.pclectmng.occupy.api.BookingByWeeklyPeriodicalRule
import com.example.pclectmng.occupy.api.EditRange
import com.example.pclectmng.occupy.api.SaveResult
import com.example.pclectmng.occupy.api.ScheduleEditRequest
import com.example.pclectmng.occupy.model.Campus
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.service.LocalOccupyApi
import com.example.pclectmng.occupy.service.OccupyService
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.DayOfWeek.FRIDAY
import kotlinx.datetime.DayOfWeek.MONDAY
import kotlinx.datetime.DayOfWeek.THURSDAY
import kotlinx.datetime.DayOfWeek.TUESDAY
import kotlinx.datetime.DayOfWeek.WEDNESDAY
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

/**
 * 신청 수정의 ‘이날부터 바꾸기’를 저장까지 해 본다. #28 청년취업 대학특성화처럼 백주년 504 수·목·금이던 신청이
 * 12/22부터 명신관 104 월~금으로 바뀌는 경우다. 줄을 나누고 새 줄의 요일·강의실만 고쳐 한 번에 저장한다.
 */
class SplitEditTest {
    private fun d(s: String) = LocalDate.parse(s)

    @Test
    fun aChangeOfDaysRoomAndPeriodIsSavedInOneEdit() {
        OccupyService.openInMemory().use { db ->
            val api = LocalOccupyApi(db, today = { d("2026-12-01") })
            val sem = api.saveSemester(
                SemesterDTO(
                    name = "2026-2", regularStartDate = d("2026-09-01"), regularEndDate = d("2026-12-21"),
                    seasonalStartDate = d("2026-12-22"), seasonalEndDate = d("2027-01-13"),
                    vacationStartDate = d("2027-01-14"), vacationEndDate = d("2027-02-28"),
                ),
            )
            fun room(name: String) = api.saveClassroom(ClassroomDTO(campus = Campus.CAMPUS_1, name = name, capacity = 40, programs = emptyList()), emptyList())
            val p504 = room("백주년 504")
            val m104 = room("명신관 104")
            val request = BookingRequest(
                type = UsageType.NON_REGULAR_CLASS, semesterId = sem.id, name = "청년취업사관학교 대학특성화분야 과정", headcount = "25", user = "담당자",
                weekly = true, from = "2026-11-01", to = "2027-02-25",
                rules = listOf(BookingByWeeklyPeriodicalRule(days = setOf(WEDNESDAY, THURSDAY, FRIDAY), startDate = "09:00", endDate = "18:00", rooms = listOf(p504.id))),
            )
            val id = assertIs<SaveResult.Saved<RoomUsageId>>(api.saveBooking(request)).value
            // 12/24 목요일은 미리 휴강해 두었다.
            api.cancelOccurrences(api.findUsage(id)!!.roomOccupancies.single().id, listOf(d("2026-12-24")))

            val form = BookingFormState(listOf(sem), d("2026-12-01"), null, api.findUsage(id))
            assertEquals(listOf(1), form.splitFrom(d("2026-12-22")))
            form.updateRule(1, form.rules[1].copy(days = setOf(MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY), rooms = listOf(m104.id)))

            val review = api.reviewBooking(form.request())
            assertEquals(emptyList(), review.problems)
            assertEquals(emptyList(), review.notes)
            assertIs<SaveResult.Saved<RoomUsageId>>(api.saveBooking(form.request()))

            val usage = api.findUsage(id)!!
            assertEquals(listOf(d("2026-12-24")), usage.roomOccupancies.flatMap { it.deltas }.map { it.startDate })
            assertEquals(false, usage.effectiveOccupancies().any { it.date == d("2026-12-24") })
            assertEquals(
                listOf(Triple(setOf(WEDNESDAY, THURSDAY, FRIDAY), p504.id, d("2026-11-01") to d("2026-12-21")), Triple(DayOfWeek.entries.take(5).toSet(), m104.id, d("2026-12-22") to d("2027-02-25"))),
                usage.roomOccupancies.sortedBy { it.startDate }.map { Triple(it.days, it.classroomId, it.startDate to it.endDate) },
            )
            val week = usage.effectiveOccupancies().filter { it.date in d("2026-12-16")..d("2026-12-23") }.map { it.date to it.classroomId }.toList()
            assertEquals(
                listOf(d("2026-12-16") to p504.id, d("2026-12-17") to p504.id, d("2026-12-18") to p504.id, d("2026-12-22") to m104.id, d("2026-12-23") to m104.id),
                week.sortedBy { it.first },
            )
        }
    }

    @Test
    fun splittingAndMovingToSameRoomClearsRedundantRoomOverrides() {
        OccupyService.openInMemory().use { db ->
            val api = LocalOccupyApi(db, today = { d("2026-09-01") })
            val sem = api.saveSemester(
                SemesterDTO(
                    name = "2026-2", regularStartDate = d("2026-09-01"), regularEndDate = d("2026-12-21"),
                    seasonalStartDate = d("2026-12-22"), seasonalEndDate = d("2027-01-13"),
                    vacationStartDate = d("2027-01-14"), vacationEndDate = d("2027-02-28"),
                ),
            )
            fun room(name: String) = api.saveClassroom(ClassroomDTO(campus = Campus.CAMPUS_1, name = name, capacity = 40, programs = emptyList()), emptyList())
            val roomA = room("A실")
            val roomB = room("B실")
            val id = assertIs<SaveResult.Saved<RoomUsageId>>(
                api.saveBooking(
                    BookingRequest(
                        type = UsageType.NON_REGULAR_CLASS, semesterId = sem.id, name = "실습", headcount = "20", user = "담당자",
                        weekly = true, from = "2026-09-01", to = "2026-09-29",
                        rules = listOf(BookingByWeeklyPeriodicalRule(days = setOf(TUESDAY), startDate = "09:00", endDate = "11:00", rooms = listOf(roomA.id))),
                    ),
                ),
            ).value

            // 9/15는 강의실만 B실로, 9/22는 강의실 B실 + 시간 10:00-12:00으로 일시 변경.
            val orig1 = api.findUsage(id)!!.roomOccupancies.single()
            assertIs<SaveResult.Saved<Unit>>(
                api.saveScheduleEdit(ScheduleEditRequest(orig1.id, d("2026-09-15"), EditRange.ONLY, LocalTime(9, 0), LocalTime(11, 0), roomB.id, reason = "방만 이동", seen = orig1)),
            )
            val orig2 = api.findUsage(id)!!.roomOccupancies.single()
            assertIs<SaveResult.Saved<Unit>>(
                api.saveScheduleEdit(ScheduleEditRequest(orig2.id, d("2026-09-22"), EditRange.ONLY, LocalTime(10, 0), LocalTime(12, 0), roomB.id, reason = "방과 시간 이동", seen = orig2)),
            )

            // 9/15부터 전체를 B실로 변경하면, 9/15의 B→B 예외는 사라지고 9/22는 시간 변경만 남는다.
            val form = BookingFormState(listOf(sem), d("2026-09-01"), null, api.findUsage(id))
            assertEquals(listOf(1), form.splitFrom(d("2026-09-15")))
            form.updateRule(1, form.rules[1].copy(rooms = listOf(roomB.id)))
            assertIs<SaveResult.Saved<RoomUsageId>>(api.saveBooking(form.request()))

            val splitRule = api.findUsage(id)!!.roomOccupancies.single { it.startDate == d("2026-09-15") }
            assertEquals(listOf(d("2026-09-22")), splitRule.deltas.map { it.startDate })
            val kept = splitRule.deltas.single()
            assertNull(kept.newClassroomId)
            assertEquals(LocalTime(10, 0), kept.newStartTime)
            assertEquals(LocalTime(12, 0), kept.newEndTime)
        }
    }
}
