package com.example.pclectmng.occupy.seed

import com.example.pclectmng.occupy.DTO.RoomOccupancyDTO
import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.DTO.ClassroomProgramDTO
import com.example.pclectmng.occupy.model.InstallType
import com.example.pclectmng.occupy.api.ApiError
import com.example.pclectmng.occupy.api.ConflictApproval
import com.example.pclectmng.occupy.api.ApiException
import com.example.pclectmng.occupy.api.BookingByEachDate
import com.example.pclectmng.occupy.api.BookingRequest
import com.example.pclectmng.occupy.api.BookingByWeeklyPeriodicalRule
import com.example.pclectmng.occupy.api.EditRange
import com.example.pclectmng.occupy.api.SaveResult
import com.example.pclectmng.occupy.api.ScheduleEditRequest
import com.example.pclectmng.occupy.format.hm
import com.example.pclectmng.occupy.format.label
import com.example.pclectmng.occupy.model.EditScope
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.seed.Semester2026_2.date
import com.example.pclectmng.occupy.seed.Semester2026_2.time
import com.example.pclectmng.occupy.service.LocalOccupyApi
import com.example.pclectmng.occupy.service.OccupyService
import com.example.pclectmng.occupy.ui.booking.BookingFormState
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 예제 데이터([MessageScenarios])를 새 DB에 넣고, docs/message-scenarios-complex.md의 시나리오마다
 * 화면에서 하는 조작과 같은 요청을 보내 문서에 적은 문구가 그대로 나오는지 본다.
 * 화면에서 만드는 문장(대화상자 제목 등)은 여기서 보지 않는다.
 *
 * 환경 변수
 *  - SEED_MESSAGES_DB_OUT: 이 경로에 예제 데이터를 넣은 DB 파일을 만든다(이미 있으면 덮어쓰지 않고 실패).
 */
class MessageScenariosSeedTest {

    private val today = date("2026-12-18")
    private lateinit var file: Path
    private lateinit var db: OccupyService
    private lateinit var api: LocalOccupyApi
    private lateinit var ids: Map<String, com.example.pclectmng.occupy.model.RoomUsageId>

    @BeforeTest
    fun setUp() {
        file = Files.createTempFile("pclectmng-messages", ".db").also(Files::delete)
        db = OccupyService.open(file)
        ids = MessageScenarios.load(db, today)
        api = LocalOccupyApi(db, today = { today })
    }

    @AfterTest
    fun tearDown() {
        db.close()
        Files.deleteIfExists(file)
    }

    private fun usage(name: String): RoomUsageDTO = api.findUsage(ids.getValue(name))!!
    private fun occ(name: String): RoomOccupancyDTO = usage(name).roomOccupancies.single()
    private fun room(name: String) = api.classrooms().first { it.name == name }
    private fun nameOf(id: com.example.pclectmng.occupy.model.RoomUsageId) = api.findUsage(id)!!.usageName

    /** 같은 파일을 연 둘째 창. [block]이 끝나면 닫는다. */
    private fun secondWindow(block: (LocalOccupyApi) -> Unit) = OccupyService.open(file).use { block(LocalOccupyApi(it, today = { today })) }

    private fun rejected(block: () -> Unit): Pair<ApiError, String> = assertFailsWith<ApiException> { block() }.let { it.error to it.message }

    /** 화면의 ‘신청 수정’ 양식이 처음 열렸을 때 전송되는 요청. */
    private fun editForm(u: RoomUsageDTO) = BookingRequest(
        editingId = u.id, editingSeen = u, type = u.usageType, pending = u.isPending, semesterId = u.semesterId, name = u.usageName,
        headcount = u.headcount.toString(), user = u.userName, weekly = true, from = u.startDate.toString(), to = u.endDate.toString(),
        rules = u.roomOccupancies.map {
            BookingByWeeklyPeriodicalRule(it.days, it.startTime.hm(), it.endTime.hm(), listOf(it.classroomId), it.id, it.startDate.toString(), it.endDate.toString())
        },
    )

    private fun BookingRequest.withRule(index: Int, change: (BookingByWeeklyPeriodicalRule) -> BookingByWeeklyPeriodicalRule) =
        copy(rules = rules.mapIndexed { i, r -> if (i == index) change(r) else r })

    private fun edit(name: String, day: String, range: EditRange, time: String, roomName: String? = null, from: String? = null): ScheduleEditRequest {
        val o = occ(name)
        val (st, et) = time.split("-").let { (a, b) -> time(a) to time(b) }
        return ScheduleEditRequest(o.id, date(day), range, st, et, roomName?.let { room(it).id } ?: o.classroomId, from?.let(::date), seen = o)
    }

    // ---------------------------------------------------------------------
    //  넣은 데이터
    // ---------------------------------------------------------------------

    @Test
    fun onlyTheTwoIntendedConflictsAreLeft() {
        // ‘중복’ 화면에 남는 쌍은 H08 하나, 무시한 쌍은 H06 하나다.
        val open = api.conflicts()
        assertEquals(setOf(setOf(MessageScenarios.H08_CLASS, MessageScenarios.H08_RENTAL)), open.map { setOf(nameOf(it.usageId1), nameOf(it.usageId2)) }.toSet())
        assertEquals(listOf(date("2026-11-03"), date("2026-11-10")), open.map { it.date })
        val suppressed = api.suppressDuplicateOccupancies().single()
        assertEquals("공동 시험", suppressed.reason)
        assertEquals(setOf(occ(MessageScenarios.H06_A).id, occ(MessageScenarios.H06_B).id), setOf(suppressed.occupancyId1, suppressed.occupancyId2))
    }

    @Test
    fun everyUsageKindIsPresent() {
        val all = api.allUsages()
        assertEquals(UsageType.entries.toSet(), all.map { it.usageType }.toSet())
        assertTrue(all.any { it.isPending } && all.any { it.isCanceled })
    }

    // ---------------------------------------------------------------------
    //  H: 창 하나
    // ---------------------------------------------------------------------

    @Test
    fun h01_h02_h03_shiftingTheScheduleBreaksTheShortenedDay() {
        // 하루만 종료를 당겨 둔 11/5가 새 시작(10:30)과 어긋난다. 저장 전에 그 날짜를 알린다.
        val sentence = "${date("2026-11-05").label()}의 시작, 종료 시간이 잘못되었습니다."
        val all = edit(MessageScenarios.H01, "2026-11-03", EditRange.ALL, "10:30-12:00")
        assertEquals(sentence, api.reviewScheduleEdit(all).issue)
        assertEquals(ApiError.INVALID to sentence, rejected { api.saveScheduleEdit(all) })

        val from = edit(MessageScenarios.H01, "2026-11-03", EditRange.FROM, "10:30-12:00", from = "2026-11-03")
        assertEquals(sentence, api.reviewScheduleEdit(from).issue)
        assertEquals(ApiError.INVALID to sentence, rejected { api.saveScheduleEdit(from) })

        val form = editForm(usage(MessageScenarios.H01)).withRule(0) { it.copy(startDate = "10:30", endDate = "12:00") }
        assertEquals(listOf(sentence), api.reviewBooking(form).problems)
        // 새 값으로 통일하면 저장된다.
        assertIs<SaveResult.Saved<Unit>>(api.saveScheduleEdit(all.copy(alignModified = true)))
    }

    @Test
    fun h04_editingTimeKeepsTheMovedRoom() {
        val request = edit(MessageScenarios.H04, "2026-11-02", EditRange.ONLY, "13:00-16:00", MessageScenarios.R103)
        assertNull(api.reviewScheduleEdit(request).issue)
        assertIs<SaveResult.Saved<Unit>>(api.saveScheduleEdit(request))
        val moved = occ(MessageScenarios.H04).deltas.single()
        assertEquals(room(MessageScenarios.R103).id, moved.newClassroomId)
        assertEquals("16:00", moved.newEndTime.toString())
    }

    @Test
    fun h05_restoringAMovedDayIsBlockedByTheRentalThatTookItsPlace() {
        val result = assertIs<SaveResult.Conflicted>(api.restoreOccurrence(occ(MessageScenarios.H04).id, date("2026-11-02")))
        val conflict = result.conflicts.single()
        assertEquals(room(MessageScenarios.R102).id to date("2026-11-02"), conflict.classroomId to conflict.date)
        assertEquals(setOf(MessageScenarios.H04, MessageScenarios.H05), setOf(nameOf(conflict.usageId1), nameOf(conflict.usageId2)))
        // 일정 수정에서 강의실을 원래 곳으로 골라도 같은 까닭으로 막힌다.
        assertIs<SaveResult.Conflicted>(api.saveScheduleEdit(edit(MessageScenarios.H04, "2026-11-02", EditRange.ONLY, "13:00-15:00", MessageScenarios.R102)))
    }

    @Test
    fun h06_onlyReviewedSuppressedConflictsCanBeApprovedAgain() {
        val request = edit(MessageScenarios.H06_A, "2026-11-04", EditRange.ONLY, "14:00-17:00")
        val found = assertIs<SaveResult.Conflicted>(api.saveScheduleEdit(request))
        val approved = ConflictApproval(found.conflicts, "시험 시간 연장")
        assertIs<SaveResult.Conflicted>(api.saveScheduleEdit(request, approved.copy(conflicts = emptyList())))
        assertIs<SaveResult.Saved<Unit>>(api.saveScheduleEdit(request, approved))
        assertTrue(api.suppressDuplicateOccupancies().any { it.reason == approved.reason })
        assertEquals("17:00", occ(MessageScenarios.H06_A).deltas.single().newEndTime.toString())
    }

    @Test
    fun h06_touchingASuppressedPairAsksAgain() {
        val day = assertIs<SaveResult.Conflicted>(api.saveScheduleEdit(edit(MessageScenarios.H06_A, "2026-11-04", EditRange.ONLY, "14:00-17:00")))
        assertEquals(listOf(date("2026-11-04")), day.conflicts.map { it.date })

        val form = editForm(usage(MessageScenarios.H06_A)).withRule(0) { it.copy(endDate = "17:00") }
        val review = api.reviewBooking(form)
        assertEquals(emptyList(), review.problems)
        assertEquals(8, review.conflicts.map { it.date }.distinct().size)
        assertIs<SaveResult.Conflicted>(api.saveBooking(form, null))
    }

    @Test
    fun h07_aUsageWithACanceledDayCannotBecomeABlock() {
        val form = editForm(usage(MessageScenarios.H07)).copy(type = UsageType.BLOCK)
        assertEquals(listOf("중복 확인 실패 · 취소 기록이 있는 신청은 대여불가로 바꿀 수 없습니다."), api.reviewBooking(form).problems)
    }

    @Test
    fun h08_moveChoicesOnTheConflictScreen() {
        val rental = occ(MessageScenarios.H08_RENTAL)
        val lecture = occ(MessageScenarios.H08_CLASS)
        val day = date("2026-11-10")
        val target = api.moveOptions(rental.id, day).free.first()
        assertIs<SaveResult.Saved<Unit>>(api.moveOccurrence(rental.id, day, target.id, "중복 해소"))
        val moved = occ(MessageScenarios.H08_RENTAL).deltas.single()
        assertEquals(target.id, moved.newClassroomId)
        assertEquals("11:30", moved.newStartTime.toString())
        // 11/3의 대여(30명): 비어 있지만 정원이 모자란 104호는 추천이 아니다.
        val forRental = api.moveOptions(rental.id, date("2026-11-03"))
        assertNull(forRental.blocked)
        assertTrue(room(MessageScenarios.R104) in forRental.free && room(MessageScenarios.R104).id !in forRental.suitable)
        assertTrue(room(MessageScenarios.R101).id in forRental.suitable)
        // 정규수업 쪽은 옮기기 전에 확인이 한 번 더 필요하다. 그 시간에 101호와 103호는 비어 있지 않다.
        val forLecture = api.moveOptions(lecture.id, date("2026-11-03"))
        assertTrue(forLecture.needsConfirm)
        assertTrue(room(MessageScenarios.ANNEX_203).id in forLecture.suitable)
        assertTrue(forLecture.free.none { it.name == MessageScenarios.R101 || it.name == MessageScenarios.R103 })
    }

    @Test
    fun conflictCanBeLeftUnresolvedWithoutAReason() {
        val room = room(MessageScenarios.ANNEX_203).id
        fun form(name: String) = BookingFormState(api.semesters(), today, room, null).apply {
            this.name = name
            user = "담당자"
            applyPeriod(date("2026-12-01"), date("2026-12-08"))
            updateRule(0, rules.single().copy(days = setOf(DayOfWeek.TUESDAY), startDate = "20:00", endDate = "21:00"))
        }
        val first = assertIs<SaveResult.Saved<RoomUsageId>>(api.saveBooking(form("먼저 등록").request())).value
        val request = form("겹치는 등록").request()
        val conflicts = assertIs<SaveResult.Conflicted>(api.saveBooking(request)).conflicts
        val suppressionsBefore = api.suppressDuplicateOccupancies()
        // 사유 없이 그대로 등록하면 저장되고, 중복은 무시 처리되지 않은 채 남는다.
        val second = assertIs<SaveResult.Saved<RoomUsageId>>(api.saveBooking(request, ConflictApproval(conflicts, "", leaveUnresolved = true))).value
        assertEquals(suppressionsBefore, api.suppressDuplicateOccupancies())
        val left = api.conflicts().filter { setOf(it.usageId1, it.usageId2) == setOf(first, second) }
        assertEquals(listOf("2026-12-01", "2026-12-08"), left.map { it.date.toString() }.sorted())
    }

    @Test
    fun differentPeriodsInTheSameRoomCanBeRegisteredTogether() {
        val room = room(MessageScenarios.ANNEX_203).id
        val form = BookingFormState(api.semesters(), today, room, null)
        form.name = "기간별 실습"
        form.user = "담당자"
        form.typeHeadcount("10")
        form.applyPeriod(date("2026-12-01"), date("2026-12-08"))
        form.updateRule(0, form.rules.single().copy(days = setOf(DayOfWeek.TUESDAY), startDate = "09:00", endDate = "10:15"))
        form.addPeriod()
        assertTrue(api.reviewBooking(form.request()).problems.isNotEmpty())
        form.updateRule(1, form.rules.last().copy(sinceDate = "2026-12-15", untilDate = "2026-12-22", startDate = "13:00", endDate = "14:00"))
        val saved = assertIs<SaveResult.Saved<RoomUsageId>>(api.saveBooking(form.request()))
        val rules = api.findUsage(saved.value)!!.roomOccupancies.sortedBy { it.startDate }
        assertEquals(listOf(room, room), rules.map { it.classroomId })
        assertEquals(listOf("2026-12-01", "2026-12-15"), rules.map { it.startDate.toString() })
        assertEquals(listOf("2026-12-08", "2026-12-22"), rules.map { it.endDate.toString() })
        assertEquals(listOf("09:00", "13:00"), rules.map { it.startTime.hm() })
    }

    /** H09의 양식: 두 강의실을 쓰는 외부 대여와 덧붙인 한 줄. [일정 추가]로 생긴 줄에는 앞줄의 강의실이 그대로 들어간다. */
    private fun campForm() = BookingRequest(
        type = UsageType.EXTERNAL_RENTAL, semesterId = api.semesters().single().id, name = "H09 코딩 캠프", headcount = "45", user = "담당자",
        weekly = true, from = "2026. 11. 2.", to = "2026. 11. 7.",
        rules = listOf(
            BookingByWeeklyPeriodicalRule(setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.SATURDAY), "13:30", "15:30",
                listOf(room(MessageScenarios.R101).id, room(MessageScenarios.R102).id)),
            BookingByWeeklyPeriodicalRule(setOf(DayOfWeek.WEDNESDAY), "15:00", "16:00", listOf(room(MessageScenarios.R101).id, room(MessageScenarios.R102).id)),
        ),
        requiredPrograms = setOf(api.programs().first { it.name == MessageScenarios.AMOS }.id),
    )

    @Test
    fun h09_oneBookingCollidesWithEveryKindOfUsage() {
        val review = api.reviewBooking(campForm())
        assertEquals(emptyList(), review.problems)
        assertEquals(10, review.total)
        assertEquals(
            listOf(
                "사용 인원이 101호 정원 (40)명을 초과합니다.", "사용 인원이 102호 정원 (40)명을 초과합니다.",
                "101호에는 AMOS가 설치되지 않았습니다.", "102호에는 AMOS가 설치되지 않았습니다.",
            ),
            review.notes,
        )
        // 겹치는 상대: 대여 예약, 시험 대여 둘, 외부 대여, 대여불가. 번호가 없는 것은 새 일정끼리다.
        val known = ids.values.toSet()
        val others = review.conflicts.flatMap { listOf(it.usageId1, it.usageId2) }.filter { it in known }.map(::nameOf).toSet()
        assertEquals(
            setOf(MessageScenarios.H13_PENDING, MessageScenarios.H06_A, MessageScenarios.H06_B, MessageScenarios.H05, MessageScenarios.H13_BLOCK),
            others,
        )
        assertEquals(2, review.conflicts.count { it.usageId1 !in known && it.usageId2 !in known })
        assertIs<SaveResult.Conflicted>(api.saveBooking(campForm(), null))
    }

    @Test
    fun h10_movingARegularClassAsksTwice() {
        val form = editForm(usage(MessageScenarios.H10)).withRule(0) { it.copy(rooms = listOf(room(MessageScenarios.R101).id)) }
        val review = api.reviewBooking(form)
        assertTrue(review.movingClass)
        assertEquals(setOf(MessageScenarios.H01, MessageScenarios.H10), review.conflicts.flatMap { listOf(nameOf(it.usageId1), nameOf(it.usageId2)) }.toSet())
        assertEquals(8, review.conflicts.map { it.date }.distinct().size)
    }

    @Test
    fun h11_aRoomWithOnlyPastRecordsLooksDeletableButIsNot() {
        val annex = room(MessageScenarios.ANNEX_201)
        assertTrue(api.upcomingOccupancies().none { it.classroomId == annex.id })
        assertEquals(ApiError.IN_USE to "이 강의실에 지난 사용이나 취소된 사용의 기록, 또는 설치된 프로그램이 남아 있어 삭제할 수 없습니다. 기록은 지우지 말고 강의실을 그대로 두세요.", rejected { api.deleteClassroom(annex.id) })
    }

    @Test
    fun h11_programsInstalledAfterConfirmationMustBeRemovedFirst() {
        val room = room(MessageScenarios.ANNEX_203)
        val program = api.programs().first()
        secondWindow { it.saveClassroom(room, listOf(ClassroomProgramDTO(room.id, program.id, InstallType.DEFAULT))) }
        assertEquals(ApiError.IN_USE, rejected { api.deleteClassroom(room.id) }.first)
        assertTrue(api.classroomPrograms().any { it.classroomId == room.id })
        api.saveClassroom(room, emptyList())
        api.deleteClassroom(room.id)
        assertTrue(api.classrooms().none { it.id == room.id })
    }

    @Test
    fun h12_aRoomWithUpcomingUsages() {
        val upcoming = api.upcomingOccupancies().filter { it.classroomId == room(MessageScenarios.ANNEX_202).id }
        assertEquals(2, upcoming.map { it.usageId }.distinct().size)
        // 정원을 20석으로 줄이면 넘치는 사용은 1건이다.
        assertEquals(1, upcoming.count { (it.headcount ?: 0) > 20 })
    }

    @Test
    fun h13_aBlockInTheSelectionAllowsOnlyPermanentDeletion() {
        assertTrue(usage(MessageScenarios.H13_BLOCK).onlyDeletable)
        assertTrue(usage(MessageScenarios.H13_PENDING).let { it.isPending && !it.onlyDeletable })
    }

    @Test
    fun h14_theFirstHalfOfASplitScheduleEndsBeforeTheSplit() {
        val firstHalf = usage(MessageScenarios.H14).roomOccupancies.first { it.classroomId == room(MessageScenarios.R103).id }
        val request = ScheduleEditRequest(
            firstHalf.id, date("2026-10-28"), EditRange.FROM, time("13:00"), time("14:30"), firstHalf.classroomId, effectiveFrom = date("2026-11-04"), seen = firstHalf,
        )
        assertEquals("적용 시작일이 일정 기간을 벗어났습니다.", api.reviewScheduleEdit(request).issue)
    }

    // ---------------------------------------------------------------------
    //  T: 두 창. api가 창 1, secondWindow가 창 2다.
    // ---------------------------------------------------------------------

    @Test
    fun t01_aRuleDeletedElsewhereWhileTheFormIsOpen() {
        val form = editForm(usage(MessageScenarios.T01))
        val inRoom102 = usage(MessageScenarios.T01).roomOccupancies.first { it.classroomId == room(MessageScenarios.R102).id }
        secondWindow { it.deleteOccupancy(inRoom102.id, EditScope.All) }
        assertEquals(ApiError.INVALID to "신청이 변경되었습니다. 다시 열어 주세요.", rejected { api.saveBooking(form, null) })
        assertEquals(listOf("중복 확인 실패 · 신청이 변경되었습니다. 다시 열어 주세요."), api.reviewBooking(form.copy(name = "T01 고침")).problems)
    }

    @Test
    fun t02_theWeekdayChangedElsewhereWhileADayIsBeingEdited() {
        val request = edit(MessageScenarios.T02, "2026-11-05", EditRange.ONLY, "16:00-19:00")
        val toFriday = editForm(usage(MessageScenarios.T02)).withRule(0) { it.copy(days = setOf(DayOfWeek.FRIDAY)) }
        secondWindow { assertIs<SaveResult.Saved<*>>(it.saveBooking(toFriday, null)) }
        // 수정 창을 연 뒤 일정이 바뀌었으므로, 창에 채워져 있던 값으로 저장하지 않는다.
        assertEquals(ApiError.INVALID to "일정이 변경되었습니다. 다시 열어 주세요.", rejected { api.saveScheduleEdit(request) })
        assertEquals("일정이 변경되었습니다. 다시 열어 주세요.", api.reviewScheduleEdit(request).issue)
    }

    @Test
    fun t03_theDestinationRoomWasTakenElsewhere() {
        val rental = occ(MessageScenarios.H08_RENTAL)
        val taken = BookingRequest(
            type = UsageType.NON_REGULAR_CLASS, semesterId = api.semesters().single().id, name = "T03 선점", headcount = "10", user = "담당자",
            weekly = false, dates = mapOf(date("2026-11-03") to listOf(BookingByEachDate("11:00", "13:00", room(MessageScenarios.R103).id))),
        )
        secondWindow { assertIs<SaveResult.Saved<*>>(it.saveBooking(taken, null)) }
        val result = assertIs<SaveResult.Conflicted>(api.moveOccurrence(rental.id, date("2026-11-03"), room(MessageScenarios.R103).id, "PC 점검"))
        val conflict = result.conflicts.single()
        assertEquals(listOf(time("11:00"), time("13:00"), time("11:00"), time("13:00")), listOf(conflict.startTime1, conflict.endTime1, conflict.startTime2, conflict.endTime2))
    }

    @Test
    fun t04_theReservationWasCanceledElsewhere() {
        val id = ids.getValue(MessageScenarios.T04)
        secondWindow { it.cancelUsages(listOf(id)) }
        assertEquals(ApiError.INVALID to "취소된 사용은 확정할 수 없습니다: ‘T04 가예약 시험’", rejected { api.confirmUsages(listOf(id)) })
    }

    @Test
    fun bulkSelectionIsAllOrNothingEvenIfTheLastItemDisappearsAfterReview() {
        val first = usage(MessageScenarios.H04)
        val other = usage(MessageScenarios.H01)
        val selection = listOf(first.id, other.id)
        assertEquals(listOf(first, other), api.selectedUsages(selection))
        secondWindow { it.deleteUsages(listOf(other.id)) }

        assertEquals(ApiError.NOT_FOUND, rejected { api.selectedUsages(selection) }.first)
        assertEquals(ApiError.NOT_FOUND, rejected { api.cancelUsages(selection) }.first)
        assertEquals(first, api.findUsage(first.id))
        assertEquals(ApiError.NOT_FOUND, rejected { api.deleteUsages(selection) }.first)
        assertEquals(first, api.findUsage(first.id))
        assertEquals(ApiError.INVALID, rejected { api.cancelUsages(emptyList()) }.first)
        assertEquals(ApiError.INVALID, rejected { api.deleteUsages(emptyList()) }.first)
    }

    @Test
    fun deletionBecomingPermanentRequiresAnotherReview() {
        val usage = usage(MessageScenarios.T01)
        val (first, other) = usage.roomOccupancies
        val review = api.reviewDeleteOccupancy(first.id, EditScope.All)
        assertEquals(false, review.removesUsage)
        secondWindow { it.deleteOccupancy(other.id, EditScope.All) }
        assertEquals(
            ApiError.INVALID to "신청의 일정이 변경되었습니다. 삭제 범위를 다시 확인하세요.",
            rejected { api.deleteOccupancy(first.id, EditScope.All, review) },
        )
        assertEquals(first, api.findUsage(usage.id)!!.roomOccupancies.single())
        val fresh = api.reviewDeleteOccupancy(first.id, EditScope.All)
        assertTrue(fresh.removesUsage)
        api.deleteOccupancy(first.id, EditScope.All, fresh)
        assertNull(api.findUsage(usage.id))
    }

    @Test
    fun t05_aUsageWasRegisteredInTheRoomBeingDeleted() {
        val annex = room(MessageScenarios.ANNEX_203)
        val soon = BookingRequest(
            type = UsageType.NON_REGULAR_CLASS, semesterId = api.semesters().single().id, name = "T05 먼저 등록", headcount = "10", user = "담당자",
            weekly = false, dates = mapOf(date("2027-01-05") to listOf(BookingByEachDate("10:00", "12:00", annex.id))),
        )
        secondWindow { assertIs<SaveResult.Saved<*>>(it.saveBooking(soon, null)) }
        assertEquals(ApiError.IN_USE to "다른 인스턴스에서 이 강의실에 먼저 사용을 등록했습니다.", rejected { api.deleteClassroom(annex.id) })
    }

    @Test
    fun cancelNeverDeletesBlockedSlotsEvenInABatch() {
        val course = usage(MessageScenarios.H01)
        val block = usage(MessageScenarios.H13_BLOCK)
        assertEquals(ApiError.INVALID, rejected { api.cancelUsages(listOf(course.id, block.id)) }.first)
        assertEquals(course, usage(MessageScenarios.H01))
        assertEquals(block, usage(MessageScenarios.H13_BLOCK))
        api.deleteUsages(listOf(block.id))
        assertNull(api.findUsage(block.id))
    }

    /** 다른 사용과 겹치지 않는 하루짜리 대여 양식. */
    private fun freeSlotForm(name: String) = BookingRequest(
        type = UsageType.NON_REGULAR_CLASS, semesterId = api.semesters().single().id, name = name, headcount = "10", user = "담당자",
        weekly = false, dates = mapOf(date("2026-11-06") to listOf(BookingByEachDate("09:00", "10:00", room(MessageScenarios.R101).id))),
    )

    @Test
    fun t06_theRequiredProgramWasDeletedElsewhere() {
        val stata = api.programs().first { it.name == MessageScenarios.STATA }
        val form = freeSlotForm("T06 통계 실습").copy(requiredPrograms = setOf(stata.id))
        assertEquals(emptyList(), api.reviewBooking(form).problems)
        secondWindow { it.deleteProgram(stata.id) }
        assertEquals(ApiError.IN_USE to "다른 인스턴스에서 이 학기/강의실/프로그램을 삭제하여 사용 등록할 수 없습니다.", rejected { api.saveBooking(form, null) })
    }

    @Test
    fun t07_theSameSlotWasBookedElsewhereAfterThePreview() {
        val review = api.reviewBooking(freeSlotForm("T07 창 1"))
        assertTrue(review.problems.isEmpty() && review.conflicts.isEmpty())
        secondWindow { assertIs<SaveResult.Saved<*>>(it.saveBooking(freeSlotForm("T07 창 2"), null)) }
        assertEquals(1, assertIs<SaveResult.Conflicted>(api.saveBooking(freeSlotForm("T07 창 1"), null)).conflicts.size)
    }

    @Test
    fun t08_theSuppressionWasAlreadyLiftedElsewhere() {
        val a = occ(MessageScenarios.H06_A).id
        val b = occ(MessageScenarios.H06_B).id
        secondWindow { it.unsuppressDuplicate(a, b) }
        assertEquals(ApiError.NOT_FOUND to "사유 있는 중복이 없습니다. 다른 곳에서 먼저 지웠을 수 있습니다.", rejected { api.unsuppressDuplicate(a, b) })
    }

    @Test
    fun t09_aDayWasCanceledElsewhereWhileTurningTheUsageIntoABlock() {
        val form = editForm(usage(MessageScenarios.T09)).copy(type = UsageType.BLOCK)
        assertTrue(api.reviewBooking(form).problems.any { it.contains("이미 등록된 신청") })
        assertEquals(ApiError.INVALID to "이미 등록된 신청은 대여불가로 바꿀 수 없습니다.", rejected { api.saveBooking(form) })
        val rule = occ(MessageScenarios.T09).id
        secondWindow { it.deleteOccupancy(rule, EditScope.OnlyDate(date("2026-11-06"))) }
        // 양식을 연 뒤 신청이 바뀌었으므로 먼저 거절된다. 다시 연 양식에서는 취소 기록 때문에 대여불가로 바꿀 수 없다.
        assertEquals(ApiError.INVALID to "신청이 변경되었습니다. 다시 열어 주세요.", rejected { api.saveBooking(form, null) })
        val reopened = editForm(usage(MessageScenarios.T09)).copy(type = UsageType.BLOCK)
        assertEquals(ApiError.INVALID to "취소 기록이 있는 신청은 대여불가로 바꿀 수 없습니다.", rejected { api.saveBooking(reopened, null) })
    }

    @Test
    fun t10_theDayWasAlreadyRestoredElsewhere() {
        val rule = occ(MessageScenarios.T10).id
        val day: LocalDate = date("2026-11-03")
        secondWindow { assertIs<SaveResult.Saved<Unit>>(it.restoreOccurrence(rule, day)) }
        assertEquals(ApiError.INVALID to "이 날짜에는 일시 변경이 없습니다.", rejected { api.restoreOccurrence(rule, day) })
    }

    // ---------------------------------------------------------------------
    //  앱에서 열어 볼 DB 파일
    // ---------------------------------------------------------------------

    @Test
    fun writesDatabaseFileWhenAsked() {
        val target = System.getenv("SEED_MESSAGES_DB_OUT")?.let { Path.of(it).toAbsolutePath() } ?: return
        check(!Files.exists(target)) { "$target 이(가) 이미 있어 덮어쓰지 않았어요. 지운 뒤 다시 실행해 주세요." }
        target.parent?.let(Files::createDirectories)
        OccupyService.open(target).use { MessageScenarios.load(it) }
    }
}
