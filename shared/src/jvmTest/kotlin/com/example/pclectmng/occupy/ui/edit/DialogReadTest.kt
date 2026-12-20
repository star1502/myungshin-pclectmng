package com.example.pclectmng.occupy.ui.edit

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.example.pclectmng.occupy.api.ApiError
import com.example.pclectmng.occupy.api.ApiException
import com.example.pclectmng.occupy.api.BookingRequest
import com.example.pclectmng.occupy.api.OccupyApi
import com.example.pclectmng.occupy.api.ScheduleEditTarget
import com.example.pclectmng.occupy.model.RoomOccupancyId
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.model.TargetKind
import com.example.pclectmng.occupy.seed.MessageScenarios
import com.example.pclectmng.occupy.service.LocalOccupyApi
import com.example.pclectmng.occupy.service.OccupyService
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.OnUiThread
import com.example.pclectmng.occupy.ui.PeekTarget
import com.example.pclectmng.occupy.ui.common.ApiRead
import com.example.pclectmng.occupy.ui.common.rememberApiRead
import kotlinx.datetime.LocalDate
import org.junit.Rule
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

@OptIn(ExperimentalComposeUiApi::class)
class DialogReadTest {
    @get:Rule val ui = OnUiThread()

    private val db = OccupyService.openInMemory()
    private val api = LocalOccupyApi(db)
    private val ids = MessageScenarios.load(db, LocalDate(2026, 12, 18))
    private val usage = api.findUsage(ids.getValue(MessageScenarios.H01))!!
    private val rule = usage.roomOccupancies.single()
    private val day = LocalDate(2026, 11, 3)
    private val busy = ApiException(ApiError.FAILED, "데이터베이스가 사용 중입니다.")

    @AfterTest
    fun close() = db.close()

    @Test
    fun retryReadsAgainWithoutChangingTheRevision() {
        val state = AppState(api, Path.of("test.db"))
        lateinit var read: ApiRead<ScheduleEditTarget>
        var attempts = 0
        val scene = ImageComposeScene(800, 600, Density(1f)) {
            read = state.rememberApiRead(day) {
                if (++attempts == 1) throw busy
                scheduleEditTarget(usage.id, rule.id, day)
            }
        }
        try {
            repeat(2) { scene.render().close() }
            assertEquals(1, attempts)
            assertSame(busy, read.error)
            read.retry()
            scene.render().close()
            assertEquals(rule, read.result!!.getOrThrow().rule)
            assertEquals(2, attempts)
            assertEquals(0, state.revision)
        } finally {
            scene.close()
        }
    }

    @Test
    fun failedInitialReadDoesNotEscapeTheEditDialog() {
        var attempts = 0
        val locked = object : OccupyApi by api {
            override fun scheduleEditTarget(usageId: RoomUsageId, occupancyId: RoomOccupancyId?, date: LocalDate?): ScheduleEditTarget {
                attempts++
                throw busy
            }
        }
        val state = AppState(locked, Path.of("test.db"))
        val rooms = api.classrooms()
        val scene = ImageComposeScene(800, 600, Density(1f)) {
            EditDialog(state, PeekTarget(usage.id, rule.id, day), rooms)
        }
        try {
            repeat(2) { scene.render().close() }
            assertEquals(1, attempts)
            assertEquals(usage, api.findUsage(usage.id))
        } finally {
            scene.close()
        }
    }

    @Test
    fun failedUsageAndFormReadsStopBeforeTheNextStep() {
        val rooms = api.classrooms()
        for (failAt in 1..3) {
            var step = 0
            fun reading() {
                if (++step == failAt) throw busy
            }
            val locked = object : OccupyApi by api {
                override fun selectedUsages(ids: List<RoomUsageId>) = run { reading(); api.selectedUsages(ids) }
                override fun programs() = run { reading(); api.programs() }
                override fun reviewBooking(request: BookingRequest) = run { reading(); api.reviewBooking(request) }
            }
            val state = AppState(locked, Path.of("test.db"))
            val scene = ImageComposeScene(1200, 800, Density(1f)) { UsageInfoDialog(state, usage.id, rooms) }
            try {
                repeat(2) { scene.render().close() }
                assertEquals(failAt, step)
            } finally {
                scene.close()
            }
        }
        assertEquals(usage, api.findUsage(usage.id))
    }

    @Test
    fun bulkDialogRejectsPartialOrEmptySelections() {
        val state = AppState(api, Path.of("test.db"))
        val missing = RoomUsageId(9999)
        for (ids in listOf(emptyList(), listOf(missing), listOf(usage.id, missing), listOf(usage.id, usage.id))) {
            val scene = ImageComposeScene(800, 600, Density(1f)) { BulkCancelDialog(state, ids) }
            try {
                scene.render().close()
                val error = assertFailsWith<ApiException> { api.selectedUsages(ids) }
                assertEquals(if (missing in ids) ApiError.NOT_FOUND else ApiError.INVALID, error.error)
            } finally {
                scene.close()
            }
        }
        assertEquals(usage, api.findUsage(usage.id))
    }

    @Test
    fun editTargetMustStillBelongToThisUsageAndOccurOnTheSelectedDay() {
        val other = ids.getValue(MessageScenarios.T01)
        assertEquals(TargetKind.OCCUPANCY, assertFailsWith<ApiException> { api.scheduleEditTarget(other, rule.id, day) }.target)
        assertEquals(ApiError.INVALID, assertFailsWith<ApiException> { api.scheduleEditTarget(usage.id, rule.id, null) }.error)
        db.cancelOccurrence(rule.id, day)
        assertEquals(ApiError.INVALID, assertFailsWith<ApiException> { api.scheduleEditTarget(usage.id, rule.id, day) }.error)
        api.deleteUsages(listOf(usage.id))
        assertEquals(TargetKind.USAGE, assertFailsWith<ApiException> { api.scheduleEditTarget(usage.id, rule.id, day) }.target)
    }
}
