package com.example.pclectmng.occupy.ui.conflicts

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Density
import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.api.BookingByEachDate
import com.example.pclectmng.occupy.api.BookingRequest
import com.example.pclectmng.occupy.api.BookingByWeeklyPeriodicalRule
import com.example.pclectmng.occupy.api.EditRange
import com.example.pclectmng.occupy.api.ConflictApproval
import com.example.pclectmng.occupy.api.SaveResult
import com.example.pclectmng.occupy.api.ScheduleEditRequest
import com.example.pclectmng.occupy.model.Campus
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.seed.Semester2026_2
import com.example.pclectmng.occupy.service.LocalOccupyApi
import com.example.pclectmng.occupy.service.OccupyService
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.OnUiThread
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Rule
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * 중복 화면에서 여러 쌍을 한꺼번에 처리하는 칸을 2026-2 예시 데이터로 그려 누르며 본다.
 * 예시 데이터에는 입학시험 블록과 수업·대여, 504 논사소×청년취업 등 실제로 겹치는 일정이 ‘사유 없는 중복’에 남아 있다.
 * UI_SNAPSHOT_DIR을 주면 각 단계를 PNG로 남긴다.
 */
@OptIn(ExperimentalComposeUiApi::class)
class ConflictBulkScreenTest {
    @get:Rule val ui = OnUiThread()

    private val out = System.getenv("UI_SNAPSHOT_DIR")?.let { Path.of(it).also(Files::createDirectories) }

    private fun ImageComposeScene.nodes(): List<SemanticsNode> {
        fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::all)
        return semanticsOwners.flatMap { all(it.rootSemanticsNode) }
    }

    private fun SemanticsNode.text() = config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }.orEmpty()

    private fun ImageComposeScene.has(text: String) = nodes().any { it.text().startsWith(text) }

    /** 누를 수 있는 칸에 합쳐진 글자까지 보아 [text]가 들어 있는지 */
    private fun ImageComposeScene.mentions(text: String) = nodes().any { text in it.text() }

    /** 글자가 [text]로 시작하는 칸 가운데 [pick]을 누른다(여럿이면 기본은 왼쪽 위의 것). */
    private fun ImageComposeScene.click(text: String, pick: (List<SemanticsNode>) -> SemanticsNode = { it.minBy { n -> n.boundsInRoot.left + n.boundsInRoot.top } }) {
        val found = nodes().filter { it.text().startsWith(text) && it.config.contains(androidx.compose.ui.semantics.SemanticsActions.OnClick) }
        assertTrue(found.isNotEmpty(), "‘$text’ 칸이 없음")
        val at = pick(found).boundsInRoot.center
        sendPointerEvent(PointerEventType.Move, at)
        sendPointerEvent(PointerEventType.Press, at)
        sendPointerEvent(PointerEventType.Release, at)
        render()
        render()
    }

    /** 글자가 [match]에 맞는 누를 수 있는 칸 가운데 왼쪽 위의 것을 누른다. */
    private fun ImageComposeScene.clickWhere(match: (String) -> Boolean) {
        val found = nodes().filter { match(it.text()) && it.config.contains(androidx.compose.ui.semantics.SemanticsActions.OnClick) }
        assertTrue(found.isNotEmpty(), "맞는 칸이 없음")
        val at = found.minBy { n -> n.boundsInRoot.left + n.boundsInRoot.top }.boundsInRoot.center
        sendPointerEvent(PointerEventType.Move, at)
        sendPointerEvent(PointerEventType.Press, at)
        sendPointerEvent(PointerEventType.Release, at)
        render()
        render()
    }

    private fun ImageComposeScene.snapshot(name: String) {
        val png = render().encodeToData(EncodedImageFormat.PNG)?.bytes ?: return
        out?.let { Files.write(it.resolve("$name.png"), png) }
    }

    @Test
    fun manyPairsAreHandledFromOneScreen() {
        OccupyService.openInMemory().use { db ->
            Semester2026_2.load(db)
            val api = LocalOccupyApi(db)
            val rooms = api.classrooms()
            val conflicts = api.conflicts()
            val pairs = conflicts.groupBy { it.occupancyId1 to it.occupancyId2 }
            assertTrue(pairs.size > 1)
            val state = AppState(api, Path.of("test.db"))
            // #28 청년취업(백주년 504 수·목·금)과 #40 논리적사고와소프트웨어(요일마다 한 줄)는 6일 겹치지만 쌍마다 2일씩 나뉜다.
            val usages = api.selectedUsages(conflicts.flatMap { listOf(it.usageId1, it.usageId2) }.distinct()).associateBy { it.id }
            val youth = usages.values.single { it.usageName == "청년취업사관학교 대학특성화분야 과정" }
            val exam = usages.values.single { it.usageName.startsWith("논리적사고와소프트웨어") && conflicts.any { c -> setOf(c.usageId1, c.usageId2) == setOf(it.id, youth.id) } }
            val between = conflicts.filter { setOf(it.usageId1, it.usageId2) == setOf(youth.id, exam.id) }
            assertEquals(6, between.map { it.date }.distinct().size)
            assertTrue(between.groupBy { it.occupancyId1 to it.occupancyId2 }.size > 1)
            state.conflictPair = between.first().let { it.occupancyId1 to it.occupancyId2 }
            val scene = ImageComposeScene(1440, 1100, Density(1f)) { ConflictsScreen(state, rooms, conflicts) }
            try {
                scene.render()
                scene.snapshot("c01-open")
                assertTrue(scene.has("보이는 ${pairs.size}쌍 모두 고르기"))

                // 여러 날 겹친 쌍은 처리할 범위가 ‘겹친 날짜 모두’로 열린다. 처리 방법은 처음에 아무것도 골라져 있지 않다.
                // 청년취업 쪽 선택지는 논사소와 겹친 6일 모두를 한꺼번에 휴강하거나 옮긴다.
                assertTrue(scene.has("겹친 날짜 모두"))
                scene.clickWhere { it.startsWith("‘청년취업") && it.contains("모두 휴강") }
                scene.snapshot("c02-all-days")
                assertTrue(scene.mentions("6회 휴강"))
                scene.clickWhere { it.startsWith("‘청년취업") && it.contains("다른 강의실로 옮기기") }
                assertTrue(scene.mentions("‘${youth.usageName}’ 6회"))
                assertTrue(scene.mentions("6회 옮기기"))
                assertTrue(scene.mentions("빈 곳"))

                // 보이는 쌍을 모두 고르면 아래에 한꺼번에 처리하는 칸이 뜬다. ‘일괄 사유 입력’을 누르면 사유 입력 창이 뜬다.
                scene.click("보이는 ${pairs.size}쌍 모두 고르기")
                assertTrue(scene.has("고른 중복 ${pairs.size}쌍 · ${conflicts.size}회"))
                scene.snapshot("c03-bulk-bar")
                scene.click("일괄 사유 입력")
                assertTrue(scene.has("고른 중복 ${pairs.size}쌍의 사유를 입력하세요"))
                // 사유 없이 누르면 빨간 안내만 나오고 저장하지 않는다.
                scene.click("${pairs.size}쌍에 사유 입력")
                assertTrue(scene.mentions("중복 사유를 입력하세요."))
                assertEquals(pairs.size, api.conflicts().groupBy { it.occupancyId1 to it.occupancyId2 }.size, "사유를 입력하기 전에는 저장하지 않음")
                scene.click("합반 수업") { found -> found.minBy { it.boundsInRoot.left } }
                scene.snapshot("c03-bulk-dialog")
                scene.click("${pairs.size}쌍에 사유 입력")
                scene.render()
                assertEquals(emptyList(), api.conflicts())
                // 예시 데이터에 처음부터 있던 무시(백주년 504 토요일 수업)는 그대로 두고, 고른 쌍에만 사유가 붙는다.
                assertEquals(pairs.keys, api.suppressDuplicateOccupancies().filter { it.reason == "합반 수업" }.map { it.occupancyId1 to it.occupancyId2 }.toSet())
            } finally {
                scene.close()
            }
        }
    }

    @Test
    fun searchingByTemporarilyMovedRoomFindsTheConflictPair() {
        OccupyService.openInMemory().use { db ->
            val api = LocalOccupyApi(db)
            val sem = api.saveSemester(
                SemesterDTO(
                    name = "2026-2",
                    regularStartDate = LocalDate(2026, 9, 1), regularEndDate = LocalDate(2026, 12, 21),
                    seasonalStartDate = LocalDate(2026, 12, 22), seasonalEndDate = LocalDate(2027, 1, 13),
                    vacationStartDate = LocalDate(2027, 1, 14), vacationEndDate = LocalDate(2027, 2, 28),
                ),
            )
            val roomA = api.saveClassroom(ClassroomDTO(campus = Campus.CAMPUS_1, name = "A실", capacity = 30, programs = emptyList()), emptyList())
            val roomB = api.saveClassroom(ClassroomDTO(campus = Campus.CAMPUS_1, name = "B실", capacity = 30, programs = emptyList()), emptyList())
            val target = LocalDate(2026, 9, 8)
            val id1 = assertIs<SaveResult.Saved<RoomUsageId>>(
                api.saveBooking(
                    BookingRequest(
                        type = UsageType.NON_REGULAR_CLASS, semesterId = sem.id, name = "원래수업", headcount = "20", user = "담당자",
                        weekly = true, from = "2026-09-01", to = "2026-09-15",
                        rules = listOf(BookingByWeeklyPeriodicalRule(days = setOf(DayOfWeek.TUESDAY), startDate = "09:00", endDate = "11:00", rooms = listOf(roomA.id))),
                    ),
                ),
            ).value
            val rule1 = api.findUsage(id1)!!.roomOccupancies.single()
            assertIs<SaveResult.Saved<Unit>>(
                api.saveScheduleEdit(
                    ScheduleEditRequest(rule1.id, target, EditRange.ONLY, LocalTime(9, 0), LocalTime(11, 0), roomB.id, reason = "임시 이동", seen = rule1),
                ),
            )
            val req2 = BookingRequest(
                type = UsageType.NON_REGULAR_CLASS, semesterId = sem.id, name = "기존B실수업", headcount = "20", user = "담당자2",
                weekly = false, dates = mapOf(target to listOf(BookingByEachDate("09:00", "11:00", roomB.id))),
            )
            val preview = api.reviewBooking(req2).conflicts
            assertEquals(1, preview.size)
            assertIs<SaveResult.Saved<RoomUsageId>>(api.saveBooking(req2, ConflictApproval(preview, "", leaveUnresolved = true)))

            val state = AppState(api, Path.of("test.db"))
            val scene = ImageComposeScene(1440, 900, Density(1f)) { ConflictsScreen(state, api.classrooms(), api.conflicts()) }
            try {
                scene.render()
                val search = scene.nodes().first { it.config.contains(SemanticsActions.SetText) }
                assertTrue(search.config[SemanticsActions.SetText].action!!.invoke(AnnotatedString("B실")))
                scene.render()
                scene.render()
                assertTrue(scene.has("보이는 1쌍 모두 고르기"))
                assertTrue(scene.has("원래수업"))
            } finally {
                scene.close()
            }
        }
    }
}
