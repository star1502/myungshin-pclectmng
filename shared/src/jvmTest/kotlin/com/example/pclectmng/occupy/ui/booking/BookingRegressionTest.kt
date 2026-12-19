package com.example.pclectmng.occupy.ui.booking

import com.example.pclectmng.occupy.api.OverlapApproval
import com.example.pclectmng.occupy.api.SaveResult
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.seed.Semester2026_2
import com.example.pclectmng.occupy.seed.Semester2026_2.date
import com.example.pclectmng.occupy.service.LocalOccupyApi
import com.example.pclectmng.occupy.service.OccupyService
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** 예시 학기의 원래 신청과 중복을 그대로 둔 채 신청 수정 및 등록 경로를 검증한다. */
class BookingRegressionTest {
    private val db = OccupyService.openInMemory()
    private val api = LocalOccupyApi(db, today = { date("2026-12-20") })
    private val ids = Semester2026_2.load(db).created
    private fun usage(no: Int) = api.findUsage(ids.entries.single { it.key.startsWith("#$no ") }.value)!!
    private fun edit(no: Int) = BookingFormState(api.semesters(), date("2026-12-01"), null, usage(no))
    @AfterTest fun close() = db.close()

    @Test
    fun changedOverlapCanBeReopenedOrGivenANewReasonWithoutChangingUnrelatedPairs() {
        val youth = usage(28).id
        val exam = usage(40).id
        val otherIgnores = api.overlapIgnores().toSet()
        fun open() = api.conflicts().filter { setOf(it.usageId1, it.usageId2) == setOf(youth, exam) }
        val pairs = open().map { it.occupancyId1 to it.occupancyId2 }.distinct()
        assertEquals(3, pairs.size)
        api.ignoreOverlaps(pairs, "이전 사유")
        fun change(start: String) = edit(28).apply { updateRule(0, rules.single().copy(start = start)) }.request()
        val first = change("10:00")
        val seen = api.reviewBooking(first).conflicts
        assertEquals(8, seen.size)
        val keep = seen.filterNot { it.usageId1 == exam || it.usageId2 == exam }
        val saved = assertIs<SaveResult.Saved<RoomUsageId>>(api.saveBooking(first, OverlapApproval(seen, "새 사유", leave = keep)))
        assertEquals(6, saved.ignoredConflicts.size)
        assertEquals(3, api.overlapIgnores().count { it.reason == "새 사유" })
        assertEquals(emptyList(), open())
        val second = change("11:00")
        val approval = OverlapApproval(api.reviewBooking(second).conflicts, "", leaveUnresolved = true)
        assertIs<SaveResult.Saved<RoomUsageId>>(api.saveBooking(second, approval))
        assertEquals(6, open().size)
        assertEquals(otherIgnores, api.overlapIgnores().toSet())
    }
}
