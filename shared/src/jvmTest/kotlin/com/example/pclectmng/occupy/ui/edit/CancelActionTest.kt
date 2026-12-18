package com.example.pclectmng.occupy.ui.edit

import com.example.pclectmng.occupy.api.ApiError
import com.example.pclectmng.occupy.api.ApiException
import com.example.pclectmng.occupy.api.DeleteOccupancyReview
import com.example.pclectmng.occupy.api.OccupyApi
import com.example.pclectmng.occupy.model.EditScope
import com.example.pclectmng.occupy.model.RoomOccupancyId
import com.example.pclectmng.occupy.seed.MessageScenarios
import com.example.pclectmng.occupy.service.LocalOccupyApi
import com.example.pclectmng.occupy.service.OccupyService
import com.example.pclectmng.occupy.ui.PeekTarget
import kotlinx.datetime.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CancelActionTest {
    private val db = OccupyService.openInMemory()
    private val api = LocalOccupyApi(db)
    private val ids = MessageScenarios.load(db, LocalDate(2026, 12, 18))
    private val usage = api.findUsage(ids.getValue(MessageScenarios.H01))!!
    private val rule = usage.roomOccupancies.single()
    private val day = LocalDate(2026, 11, 3)
    private val target = PeekTarget(usage.id, rule.id, day)

    @AfterTest
    fun close() = db.close()

    @Test
    fun failedCheckHasNoActionAndRetryShowsTheLastRuleWarning() {
        val busy = object : OccupyApi by api {
            override fun reviewDeleteOccupancy(occupancyId: RoomOccupancyId, scope: EditScope): DeleteOccupancyReview =
                throw ApiException(ApiError.FAILED, "데이터베이스가 사용 중입니다.")
        }
        val blocked = assertIs<CancelAction.Blocked>(busy.prepareCancel(target, 2))
        assertEquals("데이터베이스가 사용 중입니다.", blocked.message)
        assertEquals(usage, api.findUsage(usage.id))

        val ready = assertIs<CancelAction.Ready>(api.prepareCancel(target, 2))
        assertTrue(ready.removesUsage)
        ready.submit(api)
        assertNull(api.findUsage(usage.id))
    }

    @Test
    fun switchingScopeChecksAgainAndDeletesOnlyTheReviewedDay() {
        val invalidDay = target.copy(date = LocalDate(2026, 11, 4))
        val blocked = assertIs<CancelAction.Blocked>(api.prepareCancel(invalidDay, 0))
        assertEquals("선택한 날짜에 일정이 없습니다.", blocked.message)
        assertTrue(assertIs<CancelAction.Ready>(api.prepareCancel(invalidDay, 2)).removesUsage)
        val ready = assertIs<CancelAction.Ready>(api.prepareCancel(target, 0))
        assertFalse(ready.removesUsage)
        ready.submit(api)
        val remaining = api.findUsage(usage.id)!!.roomOccupancies.single()
        assertEquals(rule.deltas.size + 1, remaining.deltas.size)
        assertTrue(remaining.deltas.any { it.startDate == day && it.endDate == day })
    }

    @Test
    fun missingRuleNeverOffersWholeUsageActions() {
        val two = api.findUsage(ids.getValue(MessageScenarios.T01))!!
        val id = two.roomOccupancies.first().id
        api.deleteOccupancy(id, EditScope.All)
        assertTrue(api.loadCancelTarget(PeekTarget(two.id, id, day)).isFailure)
        assertIs<CancelAction.Blocked>(api.prepareCancel(PeekTarget(two.id, id, day), 1))
        assertEquals(1, api.findUsage(two.id)!!.roomOccupancies.size)
    }

    @Test
    fun wholeUsageCancellationAndPermanentDeletionStaySeparate() {
        val whole = PeekTarget(usage.id)
        assertIs<CancelAction.Ready>(api.prepareCancel(whole, 0)).submit(api)
        assertTrue(api.findUsage(usage.id)!!.isCanceled)
        assertIs<CancelAction.Ready>(api.prepareCancel(whole, 1)).submit(api)
        assertTrue(api.loadCancelTarget(whole).isFailure)
    }
}
