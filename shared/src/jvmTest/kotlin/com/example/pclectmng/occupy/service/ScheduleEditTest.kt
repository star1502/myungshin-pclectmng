package com.example.pclectmng.occupy.service

import com.example.pclectmng.occupy.api.ApiError
import com.example.pclectmng.occupy.api.ApiException
import com.example.pclectmng.occupy.api.EditRange
import com.example.pclectmng.occupy.api.SaveResult
import com.example.pclectmng.occupy.api.ScheduleEditRequest

import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.RoomOccupancyDTO
import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.model.EditScope
import com.example.pclectmng.occupy.db.ScheduleChange
import com.example.pclectmng.occupy.model.Campus
import com.example.pclectmng.occupy.model.ExceptionType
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

/**
 * 일정 수정 대화상자의 저장([OccupyService.saveScheduleEdit]): 고친 날짜에 이미 날짜별 변경이 걸려 있을 때.
 * 대화상자는 그 날짜의 실제 값(변경된 값)을 보여 주고, 저장하면 고른 범위가 적힌 값이 되어야 한다.
 */
class ScheduleEditTest {
    private lateinit var service: OccupyService
    private lateinit var room301: ClassroomDTO
    private lateinit var room302: ClassroomDTO
    private var usageId = RoomUsageId(0)

    private fun d(s: String) = LocalDate.parse(s)
    private fun t(s: String) = LocalTime.parse(s)

    /** 월요일 09:00~10:30, 301호, 3/2~6/15 */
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

    /** 대화상자에서 여는 그대로: 예외를 함께 읽은 일정 */
    private fun rules() = service.findUsage(usageId)!!.roomOccupancies

    /** 그 날짜의 실제 사용: 강의실 이름과 시간 */
    private fun on(date: String) = service.effectiveOccupanciesBetween(d(date), d(date)).map {
        Triple(if (it.classroomId == room301.id) "301" else "302", it.startTime, it.endTime)
    }

    private fun save(occ: RoomOccupancyDTO, scope: EditScope, start: String, end: String, room: ClassroomDTO, alignModified: Boolean = false) =
        assertIs<SaveResult.Saved<Unit>>(service.transaction { saveScheduleEdit(occ, scope, t(start), t(end), room.id, alignModified) })

    @Test
    fun fromThisDateAlsoChangesTheDateThatWasAlreadyChanged() {
        // 4/6 하루만 13:00~14:30으로 바꿔 둔 상태에서, 4/6을 열어 14:00~15:30으로 고치고 ‘이 날짜부터 이후 모두’
        service.editOccupancy(rules().single().id, EditScope.OnlyDate(d("2026-04-06")), ScheduleChange(startTime = t("13:00"), endTime = t("14:30")))
        save(rules().single(), EditScope.From(d("2026-04-06")), "14:00", "15:30", room301)

        assertEquals(listOf(Triple("301", t("09:00"), t("10:30"))), on("2026-03-30"))
        assertEquals(listOf(Triple("301", t("14:00"), t("15:30"))), on("2026-04-06"))
        assertEquals(listOf(Triple("301", t("14:00"), t("15:30"))), on("2026-04-13"))
        assertEquals(emptyList(), rules().flatMap { it.deltas })
    }

    @Test
    fun fromThisDateKeepsChangesOnLaterDates() {
        val occ = rules().single()
        service.editOccupancy(occ.id, EditScope.OnlyDate(d("2026-04-06")), ScheduleChange(classroomId = room302.id))
        service.editOccupancy(occ.id, EditScope.OnlyDate(d("2026-04-20")), ScheduleChange(classroomId = room302.id))
        save(rules().single(), EditScope.From(d("2026-04-06")), "14:00", "15:30", room301)

        assertEquals(listOf(Triple("301", t("14:00"), t("15:30"))), on("2026-04-06"))
        // 다른 날짜에 따로 바꿔 둔 강의실은 남고, 시간은 새 규칙을 따른다.
        assertEquals(listOf(Triple("302", t("14:00"), t("15:30"))), on("2026-04-20"))
    }

    @Test
    fun onlyThisDateBackToTheRuleValuesRemovesTheChange() {
        // 302호로 옮겨 둔 4/6을 열어 다시 301호로. 적힌 값이 규칙과 같다.
        val occ = rules().single()
        service.editOccupancy(occ.id, EditScope.OnlyDate(d("2026-04-06")), ScheduleChange(classroomId = room302.id))
        assertEquals(listOf(Triple("302", t("09:00"), t("10:30"))), on("2026-04-06"))

        save(rules().single(), EditScope.OnlyDate(d("2026-04-06")), "09:00", "10:30", room301)

        assertEquals(listOf(Triple("301", t("09:00"), t("10:30"))), on("2026-04-06"))
        assertEquals(emptyList(), rules().single().deltas)
    }

    /** 301호 4/6 하루에 [start]~[end]로 겹쳐 쓰는 다른 신청. 겹치면 사유와 함께 저장한 뒤 무시를 풀어 ‘처리할 중복’으로 둔다. */
    private fun otherOn(room: ClassroomDTO, start: String, end: String, unresolved: Boolean = true): RoomOccupancyDTO {
        val semesterId = service.findUsage(usageId)!!.semesterId
        val created = service.createUsage(
            RoomUsageDTO(
                usageType = UsageType.NON_REGULAR_CLASS, semesterId = semesterId, appliedOn = d("2026-02-10"), headcount = 10,
                usageName = "특강", userName = "박강사", startDate = d("2026-04-06"), endDate = d("2026-04-06"),
                roomOccupancies = listOf(
                    RoomOccupancyDTO(
                        usageId = RoomUsageId(0), days = setOf(DayOfWeek.MONDAY), startDate = d("2026-04-06"), endDate = d("2026-04-06"),
                        classroomId = room.id, startTime = t(start), endTime = t(end), deltas = emptyList(),
                    ),
                ),
                usingPrograms = emptyList(),
            ),
            suppressReason = "임시",
        )
        val other = service.findUsage(assertIs<SaveResult.Saved<RoomUsageId>>(created).value)!!.roomOccupancies.single()
        if (unresolved) service.suppressDuplicateOccupancies().forEach { service.unsuppressDuplicate(it.occupancyId1, it.occupancyId2) }
        return other
    }

    private fun restore(date: String) = service.saveScheduleEdit(rules().single(), EditScope.OnlyDate(d(date)), t("09:00"), t("10:30"), room301.id)

    @Test
    fun timeChangeCanBeUndoneWhileTheSameUnresolvedDuplicateRemains() {
        // 4/6만 10:00~11:30으로 늦춘 날이 10:00~12:00 특강과 겹쳐 처리할 중복에 올라 있다. 규칙 시간(09:00~10:30)도 특강과 겹친다.
        service.editOccupancy(rules().single().id, EditScope.OnlyDate(d("2026-04-06")), ScheduleChange(startTime = t("10:00"), endTime = t("11:30")))
        otherOn(room301, "10:00", "12:00")
        assertEquals(1, service.conflicts().size)

        assertIs<SaveResult.Saved<Unit>>(restore("2026-04-06"))

        assertEquals(emptyList(), rules().single().deltas)
        // 중복은 그대로 처리할 중복에 남고, 무시 기록이 새로 생기지 않는다.
        assertEquals(listOf(t("09:00") to t("10:30")), service.conflicts().map { it.startTime1 to it.endTime1 })
        assertEquals(emptyList(), service.suppressDuplicateOccupancies())
        // 시간 변경을 걷었으므로 이제 그 날짜만 다른 강의실로 옮길 수 있다.
        assertIs<SaveResult.Saved<Unit>>(service.editOccupancy(rules().single().id, EditScope.OnlyDate(d("2026-04-06")), ScheduleChange(classroomId = room302.id, reason = "중복 해소")))
        assertEquals(emptyList(), service.conflicts())
    }

    @Test
    fun undoingAChangeIsStillBlockedByADuplicateThatWasNotThereOrWasSuppressed() {
        // 302호로 옮겨 둔 4/6: 돌아갈 301호 자리에 그날 겹치지 않던 특강이 들어와 있으면 막는다.
        service.editOccupancy(rules().single().id, EditScope.OnlyDate(d("2026-04-06")), ScheduleChange(classroomId = room302.id))
        otherOn(room301, "09:30", "10:00")
        assertIs<SaveResult.Conflicted>(restore("2026-04-06"))
        assertEquals(listOf(Triple("301", t("09:30"), t("10:00")), Triple("302", t("09:00"), t("10:30"))), on("2026-04-06").sortedBy { it.first })
    }

    @Test
    fun undoingATimeChangeUnderASuppressedDuplicateNeedsAReasonAgain() {
        // 무시해 둔 쌍은 겹치는 시간이 달라지면 다시 검토한다. 되돌릴 때도 같다.
        service.editOccupancy(rules().single().id, EditScope.OnlyDate(d("2026-04-06")), ScheduleChange(startTime = t("10:00"), endTime = t("11:30")))
        otherOn(room301, "10:00", "12:00", unresolved = false)
        assertEquals(emptyList(), service.conflicts())

        assertIs<SaveResult.Conflicted>(restore("2026-04-06"))
        assertEquals(listOf(ExceptionType.MODIFY), rules().single().deltas.map { it.type })
    }

    // ---- 상세의 ‘원래대로’ 버튼([LocalOccupyApi.restoreOccurrence]) ----

    private fun restoreFromPeek(date: String) = LocalOccupyApi(service).restoreOccurrence(rules().single().id, d(date))

    private fun rejected(date: String) = assertFailsWith<ApiException> { restoreFromPeek(date) }.let { it.error to it.message }

    @Test
    fun restoreButtonRemovesTheDayChangeAndItsReason() {
        service.editOccupancy(rules().single().id, EditScope.OnlyDate(d("2026-04-06")), ScheduleChange(classroomId = room302.id, reason = "PC 점검"))
        service.editOccupancy(rules().single().id, EditScope.OnlyDate(d("2026-04-20")), ScheduleChange(startTime = t("13:00"), endTime = t("14:30")))

        assertIs<SaveResult.Saved<Unit>>(restoreFromPeek("2026-04-06"))

        assertEquals(listOf(Triple("301", t("09:00"), t("10:30"))), on("2026-04-06"))
        // 다른 날짜의 일시 변경은 남는다.
        assertEquals(listOf(d("2026-04-20")), rules().single().deltas.map { it.startDate })
        assertEquals(listOf(Triple("301", t("13:00"), t("14:30"))), on("2026-04-20"))
    }

    @Test
    fun restoreButtonIsBlockedWhenTheOriginalPlaceIsTaken() {
        service.editOccupancy(rules().single().id, EditScope.OnlyDate(d("2026-04-06")), ScheduleChange(classroomId = room302.id, reason = "PC 점검"))
        otherOn(room301, "09:30", "10:00")

        val blocked = assertIs<SaveResult.Conflicted>(restoreFromPeek("2026-04-06"))

        assertEquals(listOf(d("2026-04-06")), blocked.conflicts.map { it.date })
        // 옮겨 둔 강의실과 사유는 그대로다.
        assertEquals(listOf(Triple("301", t("09:30"), t("10:00")), Triple("302", t("09:00"), t("10:30"))), on("2026-04-06").sortedBy { it.first })
        assertEquals(listOf("PC 점검"), rules().single().deltas.map { it.reason })
    }

    @Test
    fun restoreButtonLeavesDatesWithoutADayChangeAlone() {
        val occ = rules().single()
        assertEquals(ApiError.INVALID to "이 날짜에는 일시 변경이 없습니다.", rejected("2026-04-06"))
        // 사용일이 아닌 날짜
        assertEquals(ApiError.INVALID to "이 날짜에는 일시 변경이 없습니다.", rejected("2026-04-07"))
        // 휴강한 날짜는 되살아나지 않는다.
        service.deleteOccupancy(occ.id, EditScope.OnlyDate(d("2026-04-13")))
        assertEquals(ApiError.INVALID to "이 날짜에는 일시 변경이 없습니다.", rejected("2026-04-13"))
        assertEquals(emptyList(), on("2026-04-13"))
    }

    @Test
    fun restoreButtonIsRejectedOnACanceledUsage() {
        service.editOccupancy(rules().single().id, EditScope.OnlyDate(d("2026-04-06")), ScheduleChange(classroomId = room302.id))
        service.cancelUsage(usageId)

        assertEquals(ApiError.INVALID to "취소된 신청의 일정은 수정할 수 없습니다.", rejected("2026-04-06"))
        assertEquals(listOf(ExceptionType.MODIFY), rules().single().deltas.map { it.type })
    }

    @Test
    fun allDatesAlignsOrKeepsDateChanges() {
        val occ = rules().single()
        service.editOccupancy(occ.id, EditScope.OnlyDate(d("2026-04-06")), ScheduleChange(classroomId = room302.id))

        save(rules().single(), EditScope.All, "10:00", "11:30", room301)
        assertEquals(listOf(Triple("302", t("10:00"), t("11:30"))), on("2026-04-06"))
        assertEquals(listOf(ExceptionType.MODIFY), rules().single().deltas.map { it.type })

        save(rules().single(), EditScope.All, "11:00", "12:30", room301, alignModified = true)
        assertEquals(listOf(Triple("301", t("11:00"), t("12:30"))), on("2026-04-06"))
        assertEquals(emptyList(), rules().single().deltas)
    }

    @Test
    fun movingOneDayOfRepeatingRuleToAnotherDateCancelsOriginalAndCreatesMakeupAtomically() {
        val api = LocalOccupyApi(service)
        val initial = rules().single()
        val req = ScheduleEditRequest(
            occupancyId = initial.id,
            date = d("2026-04-06"),
            range = EditRange.ONLY,
            startTime = t("13:00"),
            endTime = t("14:30"),
            classroomId = room302.id,
            reason = "보강 이동",
            seen = initial,
            targetDate = d("2026-04-08"),
        )
        val review = api.reviewScheduleEdit(req)
        assertEquals(null, review.issue)
        assertEquals(true, review.changed)
        assertEquals(true, review.needsMoveConfirm)
        assertIs<SaveResult.Saved<Unit>>(api.saveScheduleEdit(req))

        // 원래 날짜(4/6)는 휴강 처리되고, 새 날짜(4/8)에 단발 일정이 추가됨
        assertEquals(emptyList(), on("2026-04-06"))
        assertEquals(listOf(Triple("302", t("13:00"), t("14:30"))), on("2026-04-08"))
        val updated = api.findUsage(usageId)!!.roomOccupancies
        assertEquals(2, updated.size)
        val cancelDelta = updated.first { it.id == initial.id }.deltas.single()
        assertEquals(ExceptionType.CANCEL, cancelDelta.type)
        assertEquals(d("2026-04-06"), cancelDelta.startDate)
        assertEquals("보강 이동", cancelDelta.reason)

        // 새 날짜에 이미 다른 사용이 있으면 휴강과 보강 모두 롤백됨
        otherOn(room302, "13:00", "14:00", unresolved = false) // 4/6에 생성됨 — 4/15 충돌 테스트를 위해 별도 생성
        val semesterId = service.findUsage(usageId)!!.semesterId
        service.createUsage(
            RoomUsageDTO(
                usageType = UsageType.NON_REGULAR_CLASS, semesterId = semesterId, appliedOn = d("2026-02-10"), headcount = 10,
                usageName = "선점 행사", userName = "최강사", startDate = d("2026-04-15"), endDate = d("2026-04-15"),
                roomOccupancies = listOf(
                    RoomOccupancyDTO(
                        usageId = RoomUsageId(0), days = setOf(DayOfWeek.WEDNESDAY), startDate = d("2026-04-15"), endDate = d("2026-04-15"),
                        classroomId = room302.id, startTime = t("13:00"), endTime = t("14:30"), deltas = emptyList(),
                    ),
                ),
                usingPrograms = emptyList(),
            ),
        )
        val current = api.findUsage(usageId)!!.roomOccupancies.first { it.id == initial.id }
        val conflictReq = ScheduleEditRequest(
            occupancyId = current.id,
            date = d("2026-04-13"),
            range = EditRange.ONLY,
            startTime = t("13:00"),
            endTime = t("14:30"),
            classroomId = room302.id,
            seen = current,
            targetDate = d("2026-04-15"),
        )
        assertIs<SaveResult.Conflicted>(api.saveScheduleEdit(conflictReq))
        assertEquals(listOf(Triple("301", t("09:00"), t("10:30"))), on("2026-04-13"))
    }

    @Test
    fun movingSingleOccurrenceToAnotherDateUpdatesRuleWithoutDelta() {
        val api = LocalOccupyApi(service)
        val semesterId = service.findUsage(usageId)!!.semesterId
        val created = service.createUsage(
            RoomUsageDTO(
                usageType = UsageType.EXAM_RENTAL, semesterId = semesterId, appliedOn = d("2026-02-10"), headcount = 20,
                usageName = "중간고사", userName = "김교수", startDate = d("2026-04-20"), endDate = d("2026-04-20"),
                roomOccupancies = listOf(
                    RoomOccupancyDTO(
                        usageId = RoomUsageId(0), days = setOf(DayOfWeek.MONDAY), startDate = d("2026-04-20"), endDate = d("2026-04-20"),
                        classroomId = room302.id, startTime = t("18:00"), endTime = t("20:00"), deltas = emptyList(),
                    ),
                ),
                usingPrograms = emptyList(),
            ),
        )
        val singleUsageId = assertIs<SaveResult.Saved<RoomUsageId>>(created).value
        val occ = api.findUsage(singleUsageId)!!.roomOccupancies.single()
        val req = ScheduleEditRequest(
            occupancyId = occ.id,
            date = d("2026-04-20"),
            range = EditRange.ALL,
            startTime = t("19:00"),
            endTime = t("21:00"),
            classroomId = room301.id,
            seen = occ,
            targetDate = d("2026-04-22"),
        )
        assertIs<SaveResult.Saved<Unit>>(api.saveScheduleEdit(req))
        val moved = api.findUsage(singleUsageId)!!
        assertEquals(d("2026-04-22"), moved.startDate)
        assertEquals(d("2026-04-22"), moved.endDate)
        assertEquals(emptyList(), moved.roomOccupancies.single().deltas)
        assertEquals(setOf(DayOfWeek.WEDNESDAY), moved.roomOccupancies.single().days)
        assertEquals(room301.id, moved.roomOccupancies.single().classroomId)
    }

    @Test
    fun reviewScheduleEditRoomFitsExcludesOwnOccupancyAndReportsBusyRoom() {
        val api = LocalOccupyApi(service)
        otherOn(room302, "09:00", "10:30", unresolved = false)
        val occ = rules().single()
        val req = ScheduleEditRequest(
            occupancyId = occ.id,
            date = d("2026-04-06"),
            range = EditRange.ONLY,
            startTime = t("09:00"),
            endTime = t("10:30"),
            classroomId = room301.id,
            seen = occ,
        )
        val fits = api.reviewScheduleEdit(req).roomFits.associateBy { it.room.id }
        assertEquals(true, fits.getValue(room301.id).isFree)
        assertEquals(false, fits.getValue(room302.id).isFree)
        assertEquals("특강", fits.getValue(room302.id).busy.single().usageName)
    }
}
