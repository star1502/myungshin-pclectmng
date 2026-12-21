package com.example.pclectmng.occupy.ui.booking

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Density
import com.example.pclectmng.occupy.DTO.effectiveOccupancies
import com.example.pclectmng.occupy.api.ConflictApproval
import com.example.pclectmng.occupy.api.SaveResult
import com.example.pclectmng.occupy.model.EditScope
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.seed.Semester2026_2
import com.example.pclectmng.occupy.seed.Semester2026_2.date
import com.example.pclectmng.occupy.service.LocalOccupyApi
import com.example.pclectmng.occupy.service.OccupyService
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.OnUiThread
import com.example.pclectmng.occupy.ui.Sheet
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalTime
import org.junit.Rule
import java.nio.file.Path
import java.util.concurrent.Executor
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** 예시 학기의 원래 신청과 중복을 그대로 둔 채 신청 수정 및 등록 경로를 검증한다. */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class BookingRegressionTest {
    @get:Rule val ui = OnUiThread()

    private val db = OccupyService.openInMemory()
    private val api = LocalOccupyApi(db, today = { date("2026-12-20") })
    private val ids = Semester2026_2.load(db).created
    private fun usage(no: Int) = api.findUsage(ids.entries.single { it.key.startsWith("#$no ") }.value)!!
    private fun edit(no: Int) = BookingFormState(api.semesters(), date("2026-12-01"), null, usage(no))
    @AfterTest fun close() = db.close()

    @Test
    fun aPeriodChangeSurvivesTwoSplitsButDoesNotSpreadToNewWeekdays() {
        val rule = usage(27).roomOccupancies.single()
        assertIs<SaveResult.Saved<Unit>>(db.saveScheduleEdit(
            rule, EditScope.Period(date("2026-12-16"), date("2026-12-31")),
            LocalTime(10, 0), LocalTime(17, 0), rule.classroomId, moveReason = "한시적 시간 조정",
        ))
        val form = edit(27)
        form.splitFrom(date("2026-12-22"))
        form.splitFrom(date("2026-12-28"))
        form.updateRule(1, form.rules[1].copy(days = rule.days + DayOfWeek.TUESDAY))
        val review = api.reviewBooking(form.request())
        assertTrue(review.droppedChanges.isEmpty())
        assertEquals(1, usage(27).roomOccupancies.single().deltas.size, "미리보기는 원본을 보존한다")
        assertIs<SaveResult.Saved<RoomUsageId>>(api.saveBooking(form.request()))
        val saved = usage(27)
        val times = saved.effectiveOccupancies().associate { it.date to (it.startTime to it.endTime) }
        for (day in listOf("12-16", "12-21", "12-23", "12-28", "12-31")) {
            assertEquals(LocalTime(10, 0) to LocalTime(17, 0), times[date("2026-$day")], day)
        }
        assertEquals(rule.startTime to rule.endTime, times[date("2026-12-22")])
        assertEquals(setOf("한시적 시간 조정"), saved.roomOccupancies.flatMap { it.deltas }.map { it.reason }.toSet())
    }

    @Test
    fun changedConflictCanBeReopenedOrGivenANewReasonWithoutChangingUnrelatedPairs() {
        val youth = usage(28).id
        val exam = usage(40).id
        val otherSuppressions = api.suppressDuplicateOccupancies().toSet()
        fun open() = api.conflicts().filter { setOf(it.usageId1, it.usageId2) == setOf(youth, exam) }
        val pairs = open().map { it.occupancyId1 to it.occupancyId2 }.distinct()
        assertEquals(3, pairs.size)
        api.suppressDuplicates(pairs, "이전 사유")
        fun change(start: String) = edit(28).apply { updateRule(0, rules.single().copy(startDate = start)) }.request()
        val first = change("10:00")
        val seen = api.reviewBooking(first).conflicts
        assertEquals(8, seen.size)
        val keep = seen.filterNot { it.usageId1 == exam || it.usageId2 == exam }
        val saved = assertIs<SaveResult.Saved<RoomUsageId>>(api.saveBooking(first, ConflictApproval(seen, "새 사유", leave = keep)))
        assertEquals(6, saved.suppressedConflicts.size)
        assertEquals(3, api.suppressDuplicateOccupancies().count { it.reason == "새 사유" })
        assertEquals(emptyList(), open())
        val second = change("11:00")
        val approval = ConflictApproval(api.reviewBooking(second).conflicts, "", leaveUnresolved = true)
        assertIs<SaveResult.Saved<RoomUsageId>>(api.saveBooking(second, approval))
        assertEquals(6, open().size)
        assertEquals(otherSuppressions, api.suppressDuplicateOccupancies().toSet())
    }

    private fun ImageComposeScene.nodes(): List<SemanticsNode> {
        fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::all)
        return semanticsOwners.flatMap { all(it.rootSemanticsNode) }
    }

    private fun ImageComposeScene.frame() = repeat(5) { render().close() }

    private fun ImageComposeScene.typeIn(index: Int, text: String) {
        val field = nodes().filter { it.config.contains(SemanticsActions.SetText) }[index]
        assertTrue(field.config[SemanticsActions.SetText].action!!.invoke(AnnotatedString(text)))
        frame()
    }

    private fun ImageComposeScene.press(key: Key, ctrl: Boolean = false) {
        sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown, isCtrlPressed = ctrl))
        sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp, isCtrlPressed = ctrl))
        frame()
    }

    @Test
    fun pendingDatesAreValidatedAndSavedWithCtrlEnter() {
        val state = AppState(api, Path.of("test.db"))
        state.day = date("2027-02-01")
        state.roomId = usage(27).roomOccupancies.single().classroomId
        state.sheet = Sheet.NewBooking
        val rooms = api.classrooms()
        val scene = ImageComposeScene(1440, 900, Density(1f)) {
            if (state.sheet != null) BookingSheet(state, rooms, defaultType = UsageType.EXAM_RENTAL)
        }
        try {
            scene.frame()
            scene.typeIn(0, "날짜 입력 검증")
            scene.typeIn(2, "담당자")
            repeat(7) { scene.press(Key.Tab) }
            scene.typeIn(4, "8/29, 9/31")
            assertTrue(
                scene.nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }.any { it.text == "날짜를 읽지 못했어요. 9/3, 2026-09-03처럼 적어 주세요." },
                "잘못된 날짜 입력 직후 미리보기 오류 표시",
            )
            scene.press(Key.Enter, ctrl = true)
            assertEquals(0, state.revision)
            scene.typeIn(4, "8/29, 9/12")
            assertTrue(
                scene.nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }.none { it.text == "날짜를 읽지 못했어요. 9/3, 2026-09-03처럼 적어 주세요." },
                "올바른 날짜로 고치면 미리보기 오류 제거",
            )
            scene.press(Key.Enter, ctrl = true)
            assertNull(state.error)
            assertNull(state.sheet)
            val saved = db.allUsages().single { it.usageName == "날짜 입력 검증" }
            assertEquals(listOf(date("2026-08-29"), date("2026-09-12")), saved.roomOccupancies.map { it.startDate }.sorted())
        } finally { scene.close() }
    }

    @Test
    fun submitWaitsForTheReviewOfTheLastTypedDateAndItsConflictGroup() {
        // 검사를 보류해 화면에는 첫 날짜의 ‘중복 없음’만 보이는 시점에 Ctrl+Enter를 누른다.
        val jobs = ArrayDeque<Runnable>()
        val state = AppState(api, Path.of("test.db"), worker = Executor { jobs.add(it) }, post = { it() })
        state.day = date("2026-12-06")
        state.roomId = usage(28).roomOccupancies.single().classroomId
        state.sheet = Sheet.NewBooking
        val rooms = api.classrooms()
        val scene = ImageComposeScene(1440, 900, Density(1f)) {
            if (state.sheet != null) BookingSheet(state, rooms, defaultType = UsageType.EXAM_RENTAL)
        }
        fun settle() {
            repeat(20) {
                scene.frame()
                if (jobs.isEmpty()) return
                while (jobs.isNotEmpty()) jobs.removeFirst().run()
            }
            error("화면의 조회가 끝나지 않았습니다.")
        }
        try {
            settle()
            scene.typeIn(0, "중복 확인 대기")
            scene.typeIn(2, "담당자")
            scene.typeIn(4, "12/6")
            settle()
            repeat(7) { scene.press(Key.Tab) }
            scene.typeIn(4, "12/6, 12/9")
            scene.press(Key.Enter, ctrl = true)
            assertEquals(0, state.revision)
            settle()
            assertTrue(scene.nodes().any { it.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text == "처리되지 않은 중복 2건" })
            scene.press(Key.Enter)
            settle()
            assertEquals(0, state.revision)
            val leave = scene.nodes().single { it.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text == "처리할 중복으로 남기고 등록" }
            assertTrue(leave.config[SemanticsActions.OnClick].action!!.invoke())
            settle()
            assertNull(state.sheet)
            val saved = db.allUsages().single { it.usageName == "중복 확인 대기" }
            assertEquals(listOf(date("2026-12-06"), date("2026-12-09")), saved.roomOccupancies.map { it.startDate }.sorted())
            assertEquals(2, api.conflicts().count { it.usageId1 == saved.id || it.usageId2 == saved.id })
        } finally { scene.close() }
    }

    @Test
    fun lostChangesNeedExplicitConfirmationEvenWhenOnlyPartOfThePeriodIsRemoved() {
        val rule = usage(27).roomOccupancies.single()
        assertIs<SaveResult.Saved<Unit>>(db.saveScheduleEdit(
            rule, EditScope.Period(date("2026-12-16"), date("2026-12-31")),
            LocalTime(10, 0), LocalTime(17, 0), rule.classroomId,
        ))
        val original = usage(27)
        val state = AppState(api, Path.of("test.db"))
        val rooms = api.classrooms()
        state.sheet = Sheet.EditInfo(original.id)
        val scene = ImageComposeScene(1440, 900, Density(1f)) {
            if (state.sheet != null) BookingSheet(state, rooms, editing = original)
        }
        try {
            scene.frame()
            val fields = scene.nodes().filter { it.config.contains(SemanticsActions.SetText) }
            val end = fields.indexOfFirst { it.config.getOrNull(SemanticsProperties.EditableText)?.text == "2027. 2. 25." }
            assertTrue(end >= 0)
            scene.typeIn(end, "2026-12-21")
            val submit = scene.nodes().first { it.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text == "수정 확인" }
            assertTrue(submit.config[SemanticsActions.OnClick].action!!.invoke())
            scene.frame()
            val texts = scene.nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }.map { it.text }
            assertTrue(texts.any { "12월 23일" in it }, texts.joinToString())
            assertTrue("날짜별 변경·휴강 기록을 지우시겠습니까?" in texts)
            assertEquals(original, usage(27))
            scene.press(Key.Enter)
            assertEquals(original, usage(27))
            assertEquals(0, state.revision)
        } finally { scene.close() }
    }
}
