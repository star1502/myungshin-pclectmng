package com.example.pclectmng.occupy.ui.booking

import com.example.pclectmng.occupy.api.BookingDate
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
    fun moveConfirmationPrecedesOverlapReasonAndBlocksRepeatedSubmission() {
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
        form.updateRule(0, form.rules.single().copy(start = "11:00"))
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
        // 보고 있던 날짜는 처음부터 골라져 있다.
        assertEquals(setOf(day), form.picked)
        form.addLine(day)
        form.updateLine(day, 1, form.defaults.copy(room = ClassroomId(2)))
        form.removeLine(day, 0)
        assertEquals(ClassroomId(2), form.request().dates.getValue(day).single().room)
        form.removeLine(day, 0)
        assertEquals(emptySet(), form.picked)
        form.pick(day)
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
        assertEquals(mapOf(slot.date to listOf(BookingDate("14:00", "15:00", ClassroomId(1)))), request.dates)
        form.defaults = form.defaults.copy(end = "16:00")
        assertEquals("16:00", form.request().dates.getValue(slot.date).single().end)
        form.addLine(slot.date)
        form.defaults = form.defaults.copy(end = "17:00")
        assertEquals(listOf("16:00", "16:00"), form.request().dates.getValue(slot.date).map { it.end })
        form.splitByDate(false)
        assertEquals(listOf("17:00"), form.request().dates.getValue(slot.date).map { it.end })
    }

    @Test
    fun selectingSameDateMultipleTimesAppendsScheduleLines() {
        val otherDay = LocalDate(2026, 11, 10)
        val noDefaultRoom = BookingFormState(emptyList(), day, null, null)
        noDefaultRoom.mode = 1
        noDefaultRoom.selectDate(otherDay)
        assertEquals(1, noDefaultRoom.request().dates.getValue(otherDay).size)
        noDefaultRoom.updateLine(otherDay, 0, noDefaultRoom.request().dates.getValue(otherDay).single().copy(room = ClassroomId(3)))
        noDefaultRoom.selectDate(otherDay)
        noDefaultRoom.selectDate(otherDay)
        val lines = noDefaultRoom.request().dates.getValue(otherDay)
        assertEquals(3, lines.size)
        assertEquals(listOf(ClassroomId(3), ClassroomId(3), ClassroomId(3)), lines.map { it.room })
        noDefaultRoom.removeLine(otherDay, 2)
        assertEquals(2, noDefaultRoom.request().dates.getValue(otherDay).size)
        noDefaultRoom.removeLine(otherDay, 1)
        assertEquals(1, noDefaultRoom.request().dates.getValue(otherDay).size)
        noDefaultRoom.removeLine(otherDay, 0)
        assertEquals(false, otherDay in noDefaultRoom.picked)
    }
}
