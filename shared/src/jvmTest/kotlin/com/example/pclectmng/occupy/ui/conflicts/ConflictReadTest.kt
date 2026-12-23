package com.example.pclectmng.occupy.ui.conflicts

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import com.example.pclectmng.occupy.DTO.MoveBlock
import com.example.pclectmng.occupy.DTO.MoveOptionsDTO
import com.example.pclectmng.occupy.api.ApiError
import com.example.pclectmng.occupy.api.ApiException
import com.example.pclectmng.occupy.api.OccupyApi
import com.example.pclectmng.occupy.model.RoomOccupancyId
import com.example.pclectmng.occupy.seed.MessageScenarios
import com.example.pclectmng.occupy.service.LocalOccupyApi
import com.example.pclectmng.occupy.service.OccupyService
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.OnUiThread
import kotlinx.datetime.LocalDate
import org.junit.Rule
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalComposeUiApi::class)
class ConflictReadTest {
    @get:Rule val ui = OnUiThread()

    /** 처리 방법의 첫 ‘다른 강의실로 옮기기’ 선택지를 누른다. */
    private fun clickMoveOption(scene: ImageComposeScene) {
        fun all(n: androidx.compose.ui.semantics.SemanticsNode): List<androidx.compose.ui.semantics.SemanticsNode> = listOf(n) + n.children.flatMap(::all)
        val node = scene.semanticsOwners.flatMap { all(it.rootSemanticsNode) }.filter {
            it.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)?.joinToString(" ") { t -> t.text }.orEmpty().contains("다른 강의실로 옮기기") &&
                it.config.contains(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        }.minBy { it.boundsInRoot.top }
        val at = node.boundsInRoot.center
        scene.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Move, at)
        scene.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Press, at)
        scene.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Release, at)
        scene.render().close()
        scene.render().close()
    }

    @Test
    fun failedMoveOptionsAreDisplayedDifferentlyFromZeroFreeRooms() {
        OccupyService.openInMemory().use { db ->
            MessageScenarios.load(db, LocalDate(2026, 12, 18))
            val api = LocalOccupyApi(db)
            val rooms = api.classrooms()
            val conflicts = api.conflicts()
            val pair = conflicts.first()
            val rules = setOf(pair.occupancyId1, pair.occupancyId2)
            assertEquals(listOf(4, 6), rules.map { api.moveOptions(it, pair.date).free.size }.sorted())

            fun render(fail: Boolean): ByteArray {
                val calls = mutableListOf<RoomOccupancyId>()
                val source = object : OccupyApi by api {
                    override fun moveOptions(occupancyId: RoomOccupancyId, date: LocalDate): MoveOptionsDTO = answer(occupancyId)
                    override fun moveOptions(occupancyId: RoomOccupancyId, dates: List<LocalDate>): MoveOptionsDTO = answer(occupancyId)
                    private fun answer(occupancyId: RoomOccupancyId): MoveOptionsDTO {
                        calls += occupancyId
                        if (fail) throw ApiException(ApiError.FAILED, "강의실 조회 실패")
                        return MoveOptionsDTO(emptyList(), emptySet(), MoveBlock.NO_FREE_ROOM)
                    }
                }
                val state = AppState(source, Path.of("test.db"))
                val scene = ImageComposeScene(1440, 1100, Density(1f)) { ConflictsScreen(state, rooms, conflicts) }
                try {
                    scene.render().close()
                    // 처리 방법을 고르기 전에는 옮길 곳을 읽지 않는다. 옮기기 선택지를 고르면 그쪽의 옮길 곳만 읽는다.
                    assertEquals(0, calls.size)
                    clickMoveOption(scene)
                    val pixels = scene.render().use { image -> image.encodeToData()!!.use { it.bytes } }
                    assertEquals(1, calls.size)
                    assertTrue(calls.single() in rules)
                    return pixels
                } finally {
                    scene.close()
                }
            }
            assertFalse(render(true).contentEquals(render(false)))
        }
    }
}
