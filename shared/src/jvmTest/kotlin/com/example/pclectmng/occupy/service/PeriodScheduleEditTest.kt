package com.example.pclectmng.occupy.service

import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.RoomOccupancyDTO
import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.api.ApiError
import com.example.pclectmng.occupy.api.ApiException
import com.example.pclectmng.occupy.api.EditRange
import com.example.pclectmng.occupy.api.SaveResult
import com.example.pclectmng.occupy.api.ScheduleEditRequest
import com.example.pclectmng.occupy.model.Campus
import com.example.pclectmng.occupy.model.EditScope
import com.example.pclectmng.occupy.model.ExceptionType
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.ui.PeekTarget
import com.example.pclectmng.occupy.ui.edit.CancelAction
import com.example.pclectmng.occupy.ui.edit.CancelOption
import com.example.pclectmng.occupy.ui.edit.prepareCancel
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PeriodScheduleEditTest {
    private lateinit var service: OccupyService
    private lateinit var api: LocalOccupyApi
    private lateinit var semester: SemesterDTO
    private lateinit var room301: ClassroomDTO
    private lateinit var room302: ClassroomDTO
    private var usageId = RoomUsageId(0)

    private fun d(s: String) = LocalDate.parse(s)
    private fun t(s: String) = LocalTime.parse(s)

    @BeforeTest
    fun setUp() {
        service = OccupyService.openInMemory()
        api = LocalOccupyApi(service)
        semester = service.insertSemester(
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
                usageName = "운영체제", userName = "이교수", startDate = semester.regularStartDate, endDate = semester.regularEndDate,
                roomOccupancies = listOf(
                    RoomOccupancyDTO(
                        usageId = RoomUsageId(0), days = setOf(DayOfWeek.MONDAY),
                        startDate = semester.regularStartDate, endDate = semester.regularEndDate,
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

    private fun rule() = api.findUsage(usageId)!!.roomOccupancies.single()

    private fun on(date: String) = api.effectiveOccupanciesBetween(d(date), d(date)).map {
        Triple(if (it.classroomId == room301.id) "301" else "302", it.startTime, it.endTime)
    }

    @Test
    fun restoringOnlyMondayLeavesNoExceptionToBlockAnEarlierEndTime() {
        val initial = rule()
        val period = ScheduleEditRequest(
            initial.id, d("2026-03-09"), EditRange.PERIOD, t("10:00"), t("10:30"), room301.id,
            effectiveFrom = d("2026-03-03"), effectiveTo = d("2026-03-15"), seen = initial,
        )
        assertIs<SaveResult.Saved<Unit>>(api.saveScheduleEdit(period))
        assertIs<SaveResult.Saved<Unit>>(api.restoreOccurrence(initial.id, period.date, rule()))
        assertTrue(rule().deltas.isEmpty())
        val earlier = ScheduleEditRequest(
            initial.id, d("2026-03-16"), EditRange.ALL, t("08:00"), t("10:00"), room301.id, seen = rule(),
        )
        assertNull(api.reviewScheduleEdit(earlier).issue)
        assertIs<SaveResult.Saved<Unit>>(api.saveScheduleEdit(earlier))
        assertEquals(listOf(Triple("301", t("08:00"), t("10:00"))), on("2026-03-09"))
    }

    @Test
    fun splittingAtLastModifiedMondayDropsOnlyTheEmptyTail() {
        val initial = rule()
        val period = ScheduleEditRequest(
            initial.id, d("2026-03-09"), EditRange.PERIOD, t("10:00"), t("10:30"), room301.id,
            effectiveFrom = d("2026-03-02"), effectiveTo = d("2026-03-15"), seen = initial,
        )
        assertIs<SaveResult.Saved<Unit>>(api.saveScheduleEdit(period))
        val split = ScheduleEditRequest(
            initial.id, period.date, EditRange.FROM, t("08:00"), t("10:00"), room301.id,
            effectiveFrom = period.date, seen = rule(),
        )
        assertNull(api.reviewScheduleEdit(split).issue)
        assertIs<SaveResult.Saved<Unit>>(api.saveScheduleEdit(split))
        assertEquals(listOf(Triple("301", t("10:00"), t("10:30"))), on("2026-03-02"))
        assertEquals(listOf(Triple("301", t("08:00"), t("10:00"))), on("2026-03-09"))
        assertTrue(api.findUsage(usageId)!!.roomOccupancies.last().deltas.isEmpty())
    }

    @Test
    fun moveConfirmationUsesAllAffectedRoomsAndRespectsKeptMoves() {
        val first = rule()
        val move = ScheduleEditRequest(first.id, d("2026-04-06"), EditRange.ONLY, t("09:00"), t("10:30"), room302.id, seen = first)
        assertIs<SaveResult.Saved<Unit>>(api.saveScheduleEdit(move))
        val all = move.copy(range = EditRange.ALL, seen = rule())
        assertTrue(api.reviewScheduleEdit(all).needsMoveConfirm)
        assertTrue(api.reviewScheduleEdit(all.copy(range = EditRange.FROM, effectiveFrom = move.date)).needsMoveConfirm)
        val timeOnly = all.copy(classroomId = room301.id, endTime = t("11:00"))
        assertFalse(api.reviewScheduleEdit(timeOnly).needsMoveConfirm)
        assertFalse(api.reviewScheduleEdit(timeOnly.copy(range = EditRange.FROM, effectiveFrom = d("2026-04-13"))).needsMoveConfirm)
        assertTrue(api.reviewScheduleEdit(timeOnly.copy(date = d("2026-04-13"), alignModified = true)).needsMoveConfirm)
        assertTrue(api.reviewScheduleEdit(timeOnly.copy(range = EditRange.FROM, effectiveFrom = move.date)).needsMoveConfirm)
    }

    @Test
    fun periodTemporaryModifyAndRestoreWorkAcrossMultipleWeeks() {
        val initial = rule()
        val req = ScheduleEditRequest(
            occupancyId = initial.id,
            date = d("2026-04-06"),
            range = EditRange.PERIOD,
            startTime = t("13:00"),
            endTime = t("14:30"),
            classroomId = room302.id,
            effectiveFrom = d("2026-04-06"),
            effectiveTo = d("2026-04-20"),
            reason = "공사 기간 이동",
            seen = initial,
        )
        val review = api.reviewScheduleEdit(req)
        assertNull(review.issue)
        assertTrue(review.changed)
        assertTrue(review.needsMoveConfirm)
        assertEquals(3, review.affectedCount)

        assertIs<SaveResult.Saved<Unit>>(api.saveScheduleEdit(req))

        // 기간 앞뒤는 원래 강의실·시간 유지, 기간 안의 3주만 변경됨
        assertEquals(listOf(Triple("301", t("09:00"), t("10:30"))), on("2026-03-30"))
        assertEquals(listOf(Triple("302", t("13:00"), t("14:30"))), on("2026-04-06"))
        assertEquals(listOf(Triple("302", t("13:00"), t("14:30"))), on("2026-04-13"))
        assertEquals(listOf(Triple("302", t("13:00"), t("14:30"))), on("2026-04-20"))
        assertEquals(listOf(Triple("301", t("09:00"), t("10:30"))), on("2026-04-27"))

        val modified = rule()
        assertEquals(1, modified.deltas.size)
        assertEquals(d("2026-04-06")..d("2026-04-20"), modified.deltas.single().let { it.startDate..it.endDate })
        assertEquals("공사 기간 이동", modified.deltas.single().reason)

        // 기간 전체 원래대로 복원
        assertIs<SaveResult.Saved<Unit>>(api.restoreOccurrence(modified.id, d("2026-04-06"), modified, d("2026-04-20")))
        assertEquals(emptyList(), rule().deltas)
        assertEquals(listOf(Triple("301", t("09:00"), t("10:30"))), on("2026-04-13"))
    }

    @Test
    fun periodModifyPreservesExistingCanceledDaysInsideThePeriod() {
        // 4/13 하루를 먼저 휴강 처리한 뒤 4/6~4/20 기간을 302호로 일시 이동하면 4/13 휴강은 그대로 유지된다.
        api.deleteOccupancy(rule().id, EditScope.OnlyDate(d("2026-04-13")))
        val current = rule()
        val req = ScheduleEditRequest(
            occupancyId = current.id,
            date = d("2026-04-06"),
            range = EditRange.PERIOD,
            startTime = t("09:00"),
            endTime = t("10:30"),
            classroomId = room302.id,
            effectiveFrom = d("2026-04-06"),
            effectiveTo = d("2026-04-20"),
            reason = "2주 이동",
            seen = current,
        )
        val review = api.reviewScheduleEdit(req)
        assertNull(review.issue)
        assertEquals(2, review.affectedCount)

        assertIs<SaveResult.Saved<Unit>>(api.saveScheduleEdit(req))
        assertEquals(listOf(Triple("302", t("09:00"), t("10:30"))), on("2026-04-06"))
        assertEquals(emptyList(), on("2026-04-13"))
        assertEquals(listOf(Triple("302", t("09:00"), t("10:30"))), on("2026-04-20"))
    }

    @Test
    fun periodSuspensionRecordsCancelDeltaAndReplacesOverlappingModify() {
        val initial = rule()
        // 4/13에 먼저 하루 일시 변경을 둔 뒤 4/6~4/20 기간 휴강 실행
        assertIs<SaveResult.Saved<Unit>>(
            api.saveScheduleEdit(
                ScheduleEditRequest(
                    initial.id, d("2026-04-13"), EditRange.ONLY, t("09:00"), t("10:30"), room302.id, seen = initial,
                ),
            ),
        )
        val target = PeekTarget(usageId, rule().id, d("2026-04-06"))
        val ready = assertIs<CancelAction.Ready>(api.prepareCancel(target, CancelOption.PERIOD, rule(), d("2026-04-06"), d("2026-04-20")))
        assertFalse(ready.removesUsage)
        ready.submit(api)

        assertEquals(listOf(Triple("301", t("09:00"), t("10:30"))), on("2026-03-30"))
        assertEquals(emptyList(), on("2026-04-06"))
        assertEquals(emptyList(), on("2026-04-13"))
        assertEquals(emptyList(), on("2026-04-20"))
        assertEquals(listOf(Triple("301", t("09:00"), t("10:30"))), on("2026-04-27"))

        val delta = rule().deltas.single()
        assertEquals(ExceptionType.CANCEL, delta.type)
        assertEquals(d("2026-04-06")..d("2026-04-20"), delta.startDate..delta.endDate)
    }

    @Test
    fun periodDeleteOnBlockCutsMiddleOrRemovesWholeWhenAllOccurrencesCovered() {
        val blockSaved = service.createUsage(
            RoomUsageDTO(
                usageType = UsageType.BLOCK, semesterId = semester.id, appliedOn = d("2026-02-10"), headcount = 1,
                usageName = "정기 점검", userName = "관리실", startDate = d("2026-05-04"), endDate = d("2026-05-25"),
                roomOccupancies = listOf(
                    RoomOccupancyDTO(
                        usageId = RoomUsageId(0), days = setOf(DayOfWeek.MONDAY),
                        startDate = d("2026-05-04"), endDate = d("2026-05-25"),
                        classroomId = room302.id, startTime = t("18:00"), endTime = t("20:00"), deltas = emptyList(),
                    ),
                ),
                usingPrograms = emptyList(),
            ),
        )
        val blockId = assertIs<SaveResult.Saved<RoomUsageId>>(blockSaved).value
        val blockRule = api.findUsage(blockId)!!.roomOccupancies.single()

        // 5/11~5/18 중간 2주 삭제 -> 앞(5/4)과 뒤(5/25) 두 규칙으로 나뉜다.
        assertFalse(api.reviewDeleteOccupancy(blockRule.id, EditScope.Period(d("2026-05-11"), d("2026-05-18"))).removesUsage)
        api.deleteOccupancy(blockRule.id, EditScope.Period(d("2026-05-11"), d("2026-05-18")), seen = blockRule)

        val split = api.findUsage(blockId)!!.roomOccupancies
        assertEquals(2, split.size)
        assertEquals(listOf(d("2026-05-04"), d("2026-05-25")), api.effectiveOccupancies(room302.id, d("2026-05-01"), d("2026-05-31")).map { it.date })

        // 잘못된 기간은 거절된다.
        val err = assertFailsWith<ApiException> {
            api.reviewDeleteOccupancy(split.first().id, EditScope.Period(d("2026-05-10"), d("2026-05-01")))
        }
        assertEquals(ApiError.INVALID, err.error)
    }
}
