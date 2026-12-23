package com.example.pclectmng.occupy.ui.booking

import com.example.pclectmng.occupy.api.BookingByEachDate
import com.example.pclectmng.occupy.model.UsageType
import kotlinx.datetime.LocalTime
import com.example.pclectmng.occupy.ui.Sheet
import com.example.pclectmng.occupy.model.ClassroomId
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.fail

class BookingFormStateTest {
    private val day = LocalDate(2026, 11, 3)
    private val form = BookingFormState(emptyList(), day, ClassroomId(1), null)

    @Test
    fun weekdaySearchOpensAWeeklyRuleForThePeriod() {
        val slot = Sheet.NewBookingAt(
            LocalDate(2026, 12, 22), LocalTime(15, 0), LocalTime(17, 0), ClassroomId(2), headcount = 30,
            weekdays = setOf(kotlinx.datetime.DayOfWeek.MONDAY, kotlinx.datetime.DayOfWeek.WEDNESDAY), until = LocalDate(2027, 1, 13),
        )
        val weekly = BookingFormState(emptyList(), day, ClassroomId(1), null, slot)
        assertEquals(0, weekly.mode)
        assertEquals(UsageType.NON_REGULAR_CLASS, weekly.type)
        assertEquals("2026. 12. 22.", weekly.from)
        assertEquals("2027. 1. 13.", weekly.to)
        val rule = weekly.rules.single()
        assertEquals(setOf(kotlinx.datetime.DayOfWeek.MONDAY, kotlinx.datetime.DayOfWeek.WEDNESDAY), rule.days)
        assertEquals("15:00" to "17:00", rule.startDate to rule.endDate)
        assertEquals(listOf(ClassroomId(2)), rule.rooms)
        assertEquals("30", weekly.headcount)
        assertEquals(emptySet(), weekly.picked)
        // 요일이 없으면 지금처럼 날짜 지정으로 열린다.
        val byDate = BookingFormState(emptyList(), day, ClassroomId(1), null, slot.copy(weekdays = emptySet(), until = null))
        assertEquals(1, byDate.mode)
        assertEquals(setOf(LocalDate(2026, 12, 22)), byDate.picked)
    }

    @Test
    fun moveConfirmationPrecedesSuppressReasonAndBlocksRepeatedSubmission() {
        fun unexpectedSave(): Unit = fail("확인을 마치기 전에 저장했습니다.")
        form.submit(true, movingClass = true, hasConflicts = true, ::unexpectedSave)
        assertEquals(BookingDialog.Move, form.dialog)
        form.submit(true, movingClass = false, hasConflicts = false, ::unexpectedSave)
        assertEquals(BookingDialog.Move, form.dialog)
        form.confirmMove(true, hasConflicts = true, ::unexpectedSave)
        assertEquals(BookingDialog.Conflicts, form.dialog)
        form.submit(true, movingClass = false, hasConflicts = false, ::unexpectedSave)
        form.dismiss()
        assertNull(form.dialog)
    }

    @Test
    fun onlyAConfirmedValidMoveWithoutConflictsSavesImmediately() {
        var saves = 0
        form.submit(false, movingClass = true, hasConflicts = false) { saves++ }
        assertNull(form.dialog)
        form.showConflicts()
        form.submit(true, movingClass = false, hasConflicts = false) { saves++ }
        form.dismiss()
        form.submit(true, movingClass = true, hasConflicts = false) { saves++ }
        assertEquals(0, saves)
        form.confirmMove(true, hasConflicts = false) { saves++ }
        form.confirmMove(true, hasConflicts = false) { saves++ }
        assertEquals(1, saves)
    }

    @Test
    fun reviewTracksBlankFieldsAndScheduleChangesButKeepsTypedValuesForSaving() {
        form.name = "수업"
        form.user = "담당자"
        val first = form.request().reviewKey()
        form.name = "수업 2"
        form.user = "다른 담당자"
        form.memo = "변경"
        val request = form.request()
        assertEquals(first, request.reviewKey())
        assertEquals("수업 2", request.name)
        assertEquals("다른 담당자", request.user)
        assertEquals("변경", request.memo)
        assertNotEquals(first, request.copy(name = "  ").reviewKey())
        assertNotEquals(first, request.copy(user = "").reviewKey())
        assertNotEquals(first, request.copy(headcount = "20").reviewKey())
        form.updateRule(0, form.rules.single().copy(startDate = "11:00"))
        assertNotEquals(first, form.request().reviewKey())
    }

    @Test
    fun dateEditsPreserveOtherLinesAndTheWeeklyDraft() {
        form.typeHeadcount("2명0")
        form.addRule()
        val weekly = form.request()
        assertEquals("20", weekly.headcount)
        assertEquals(2, weekly.rules.size)
        form.mode = 1
        assertEquals(emptySet(), form.picked)
        form.pick(day)
        form.addLine(day)
        form.updateLine(day, 1, form.defaults.copy(room = ClassroomId(2)))
        form.removeLine(day, 0)
        assertEquals(ClassroomId(2), form.request().dates.getValue(day).single().room)
        form.removeLine(day, 0)
        assertEquals(emptySet(), form.picked)
        form.mode = 0
        assertEquals(weekly, form.request())
    }

    @Test
    fun emptySlotOpensAsOneDatedLineThatFollowsTheCommonValues() {
        val slot = Sheet.NewBookingAt(LocalDate(2026, 11, 5), LocalTime(14, 0), LocalTime(15, 0))
        val form = BookingFormState(emptyList(), day, ClassroomId(1), null, slot)
        val request = form.request()
        assertEquals(UsageType.NON_REGULAR_CLASS, request.type)
        assertEquals(false, request.weekly)
        assertEquals(mapOf(slot.date to listOf(BookingByEachDate("14:00", "15:00", ClassroomId(1)))), request.dates)
        form.defaults = form.defaults.copy(endDate = "16:00")
        assertEquals("16:00", form.request().dates.getValue(slot.date).single().endDate)
        form.addLine(slot.date)
        form.defaults = form.defaults.copy(endDate = "17:00")
        assertEquals(listOf("16:00", "16:00"), form.request().dates.getValue(slot.date).map { it.endDate })
        form.splitByDate(false)
        assertEquals(listOf("17:00"), form.request().dates.getValue(slot.date).map { it.endDate })
    }

    @Test
    fun selectingAPickedDateAgainOnlyShowsHowToRemoveIt() {
        val otherDay = LocalDate(2026, 11, 10)
        val noDefaultRoom = BookingFormState(emptyList(), day, null, null)
        noDefaultRoom.mode = 1
        noDefaultRoom.selectDate(otherDay)
        assertEquals(1, noDefaultRoom.request().dates.getValue(otherDay).size)
        assertEquals(null, noDefaultRoom.dateHint)
        // 고른 날짜를 다시 누르면 줄이 늘지 않고, 빼는 방법을 안내할 날짜만 남는다.
        noDefaultRoom.selectDate(otherDay)
        assertEquals(1, noDefaultRoom.request().dates.getValue(otherDay).size)
        assertEquals(otherDay, noDefaultRoom.dateHint)
        // 같은 날 시간을 더할 때는 ‘교시 추가’를 쓴다. 줄을 빼면 안내가 사라진다.
        noDefaultRoom.updateLine(otherDay, 0, noDefaultRoom.request().dates.getValue(otherDay).single().copy(room = ClassroomId(3)))
        noDefaultRoom.addLine(otherDay)
        assertEquals(listOf(ClassroomId(3), ClassroomId(3)), noDefaultRoom.request().dates.getValue(otherDay).map { it.room })
        noDefaultRoom.removeLine(otherDay, 1)
        assertEquals(null, noDefaultRoom.dateHint)
        noDefaultRoom.removeLine(otherDay, 0)
        assertEquals(false, otherDay in noDefaultRoom.picked)
    }

    @Test
    fun splittingAtADayCutsEveryLineThatSpansIt() {
        // #29 AI 융합과정처럼 두 줄(수 B112, 화·목 B113-A)이 12/22부터 바뀌는 신청을 고친다.
        fun rule(id: Long, days: Set<kotlinx.datetime.DayOfWeek>, room: Long) = com.example.pclectmng.occupy.DTO.RoomOccupancyDTO(
            id = com.example.pclectmng.occupy.model.RoomOccupancyId(id), usageId = com.example.pclectmng.occupy.model.RoomUsageId(9), days = days,
            startDate = LocalDate(2026, 11, 1), endDate = LocalDate(2027, 2, 25), classroomId = ClassroomId(room),
            startTime = LocalTime(18, 0), endTime = LocalTime(21, 0), deltas = emptyList(),
        )
        val usage = com.example.pclectmng.occupy.DTO.RoomUsageDTO(
            id = com.example.pclectmng.occupy.model.RoomUsageId(9), usageType = UsageType.NON_REGULAR_CLASS,
            semesterId = com.example.pclectmng.occupy.model.SemesterId(1), appliedOn = LocalDate(2026, 10, 1), headcount = 20,
            usageName = "AI 융합과정", userName = "담당자", startDate = LocalDate(2026, 11, 1), endDate = LocalDate(2027, 2, 25),
            roomOccupancies = listOf(
                rule(1, setOf(kotlinx.datetime.DayOfWeek.WEDNESDAY), 1),
                rule(2, setOf(kotlinx.datetime.DayOfWeek.TUESDAY, kotlinx.datetime.DayOfWeek.THURSDAY), 2),
            ),
            usingPrograms = emptyList(),
        )
        val form = BookingFormState(emptyList(), day, null, usage)
        assertEquals(2, form.splittable(LocalDate(2026, 12, 22)))
        assertEquals(0, form.splittable(LocalDate(2026, 11, 1)), "시작일에 나누면 앞쪽이 비므로 나누지 않는다")
        assertEquals(0, form.splittable(LocalDate(2027, 2, 26)))

        assertEquals(listOf(2, 3), form.splitFrom(LocalDate(2026, 12, 22)))
        assertEquals(2, form.focusRule)
        val rules = form.request().rules
        assertEquals(listOf(1L, 2L, null, null), rules.map { it.originalId?.value })
        assertEquals(listOf(null, null, 1L, 2L), rules.map { it.splitFromId?.value })
        assertEquals(listOf("2026. 11. 1." to "2026. 12. 21.", "2026. 11. 1." to "2026. 12. 21.", "2026. 12. 22." to "2027. 2. 25.", "2026. 12. 22." to "2027. 2. 25."), rules.map { it.sinceDate to it.untilDate })
        assertEquals(rules.take(2).map { it.days to it.rooms }, rules.drop(2).map { it.days to it.rooms }, "새 줄은 요일·강의실을 그대로 이어받는다")
        assertEquals(emptyList(), form.splitFrom(LocalDate(2026, 11, 1)))
        form.duplicateRule(2)
        assertNull(form.rules.last().splitFromId, "복제한 줄에는 원본 휴강을 이중으로 넣지 않는다")
    }

    @Test
    fun typedDatesAreAddedOnceAndBroughtIntoView() {
        val form = BookingFormState(emptyList(), day, ClassroomId(1), null)
        form.mode = 1
        assertEquals(LocalDate(2026, 11, 1), form.month)
        form.pick(day)
        // 격주 일요일처럼 띄엄띄엄한 날짜를 한 번에 적는다. 이미 고른 날짜(11/3)는 한 줄 그대로다.
        form.dateText = "12/13, 12/27 11/3"
        assertEquals(true, form.addTypedDates())
        assertEquals(listOf(day, LocalDate(2026, 12, 13), LocalDate(2026, 12, 27)), form.picked.sorted())
        assertEquals(1, form.perDate.getValue(day).size)
        assertEquals("", form.dateText)
        assertEquals(LocalDate(2026, 11, 1), form.month, "보이는 두 달 안이면 달력을 그대로 둔다")
        // 연도를 적지 않으면 달력에 보이는 두 달과 가까운 해로 본다. 보이지 않는 날짜면 달력을 그 달로 옮긴다.
        form.dateText = "1/13"
        form.addTypedDates()
        assertEquals(LocalDate(2027, 1, 13), form.picked.max())
        assertEquals(LocalDate(2027, 1, 1), form.month)
        form.dateText = "2026-09-03"
        form.addTypedDates()
        assertEquals(LocalDate(2026, 9, 3), form.picked.min())
        // 읽지 못하면 아무것도 더하지 않고 적은 글자를 남긴다.
        form.dateText = "9/31"
        assertEquals(false, form.addTypedDates())
        assertEquals("9/31", form.dateText)
        assertEquals(5, form.picked.size)
    }

    @Test
    fun datesAreReadWithOrWithoutTheYear() {
        val near = LocalDate(2026, 12, 1)
        fun read(text: String) = com.example.pclectmng.occupy.format.parseDates(text, near)
        assertEquals(listOf(LocalDate(2026, 9, 3), LocalDate(2026, 9, 10), LocalDate(2026, 10, 8)), read("9/3, 9/10 10.8"))
        assertEquals(listOf(LocalDate(2027, 1, 13)), read("1월 13일"))
        assertEquals(listOf(LocalDate(2026, 9, 3), LocalDate(2027, 3, 2)), read("2026-09-03 2027. 3. 2."))
        assertEquals(listOf(LocalDate(2026, 12, 13)), read("12/13; 12/13"))
        assertNull(read(""))
        assertNull(read("9/3/10"))
        assertNull(read("2/30"))
        assertNull(read("9/3, 오타 9/10"))
        assertNull(read("2/29"))
        assertEquals(listOf(LocalDate(2026, 12, 31), LocalDate(2027, 1, 4)), read("12/31 2027년 1월 4일"))
    }
}
