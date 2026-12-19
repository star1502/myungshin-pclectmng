package com.example.pclectmng.occupy.ui.conflicts

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import com.example.pclectmng.occupy.seed.Semester2026_2
import com.example.pclectmng.occupy.service.LocalOccupyApi
import com.example.pclectmng.occupy.service.OccupyService
import com.example.pclectmng.occupy.ui.AppState
import org.jetbrains.skia.EncodedImageFormat
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 중복 화면에서 여러 쌍을 한꺼번에 처리하는 칸을 2026-2 예시 데이터로 그려 누르며 본다.
 * 예시 데이터에는 입학시험 블록과 수업·대여, 504 논사소×청년취업 등 실제로 겹치는 일정이 ‘처리할 중복’에 남아 있다.
 * UI_SNAPSHOT_DIR을 주면 각 단계를 PNG로 남긴다.
 */
@OptIn(ExperimentalComposeUiApi::class)
class ConflictBulkScreenTest {
    private val out = System.getenv("UI_SNAPSHOT_DIR")?.let { Path.of(it).also(Files::createDirectories) }

    private fun ImageComposeScene.nodes(): List<SemanticsNode> {
        fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::all)
        return semanticsOwners.flatMap { all(it.rootSemanticsNode) }
    }

    private fun SemanticsNode.text() = config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }.orEmpty()

    private fun ImageComposeScene.has(text: String) = nodes().any { it.text().startsWith(text) }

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

                // ‘상대와 겹친 날짜 모두’를 고르면 청년취업 쪽은 논사소와 겹친 6일을 한꺼번에 옮기거나 휴강할 수 있다.
                scene.click("상대와 겹친 날짜 모두")
                scene.snapshot("c02-all-days")
                assertTrue(scene.has("${com.example.pclectmng.occupy.ui.common.quoted(exam.usageName, "과", "와")} 겹친 6회"))
                assertTrue(scene.has("겹친 6회 모두 휴강"))
                assertTrue(scene.has("겹친 날짜 모두 비어 있는 강의실"))

                // 보이는 쌍을 모두 고르면 아래에 한꺼번에 처리하는 칸이 뜬다. 사유를 고르고 모두 무시한다.
                scene.click("보이는 ${pairs.size}쌍 모두 고르기")
                assertTrue(scene.has("고른 중복 ${pairs.size}쌍 · ${conflicts.size}회"))
                scene.click("합반 수업") { found -> found.minBy { it.boundsInRoot.left } }
                scene.snapshot("c03-bulk-bar")
                scene.click("${pairs.size}쌍 무시")
                assertEquals(emptyList(), api.conflicts())
                // 예시 데이터에 처음부터 있던 무시(백주년 504 토요일 수업)는 그대로 두고, 고른 쌍에만 사유가 붙는다.
                assertEquals(pairs.keys, api.overlapIgnores().filter { it.reason == "합반 수업" }.map { it.occupancyId1 to it.occupancyId2 }.toSet())
            } finally {
                scene.close()
            }
        }
    }
}
