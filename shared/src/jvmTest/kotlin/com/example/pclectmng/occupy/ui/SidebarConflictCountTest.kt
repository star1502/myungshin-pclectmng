package com.example.pclectmng.occupy.ui

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.api.BookingByEachDate
import com.example.pclectmng.occupy.api.BookingRequest
import com.example.pclectmng.occupy.api.ConflictApproval
import com.example.pclectmng.occupy.api.SaveResult
import com.example.pclectmng.occupy.model.Campus
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.service.LocalOccupyApi
import com.example.pclectmng.occupy.service.OccupyService
import kotlinx.datetime.LocalDate
import org.junit.Rule
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** 사이드바의 중복 건수 배지와 중복 화면에는 선택된 학기의 중복만 나온다. */
@OptIn(ExperimentalComposeUiApi::class)
class SidebarConflictCountTest {
    @get:Rule val ui = OnUiThread()

    /** 사이드바에서 누를 수 있는 칸 중 이름이 [name]인 것의 글자(배지 포함) */
    private fun ImageComposeScene.navText(name: String): String {
        fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::all)
        return semanticsOwners.flatMap { all(it.rootSemanticsNode) }
            .filter { it.config.contains(SemanticsActions.OnClick) && it.boundsInRoot.left < 200f }
            .map { n -> n.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }.orEmpty() }
            .first { it == name || it.startsWith("$name ") }
    }

    private fun ImageComposeScene.shows(text: String): Boolean {
        fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::all)
        return semanticsOwners.flatMap { all(it.rootSemanticsNode) }
            .any { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text } }
    }

    @Test
    fun badgesCountOnlyTheSelectedSemester() {
        OccupyService.openInMemory().use { db ->
            val api = LocalOccupyApi(db)
            val fall = api.saveSemester(
                SemesterDTO(
                    name = "2026-2",
                    regularStartDate = LocalDate(2026, 9, 1), regularEndDate = LocalDate(2026, 12, 21),
                    seasonalStartDate = LocalDate(2026, 12, 22), seasonalEndDate = LocalDate(2027, 1, 13),
                    vacationStartDate = LocalDate(2027, 1, 14), vacationEndDate = LocalDate(2027, 2, 28),
                ),
            )
            val spring = api.saveSemester(
                SemesterDTO(
                    name = "2027-1",
                    regularStartDate = LocalDate(2027, 3, 1), regularEndDate = LocalDate(2027, 6, 21),
                    seasonalStartDate = LocalDate(2027, 6, 22), seasonalEndDate = LocalDate(2027, 7, 13),
                    vacationStartDate = LocalDate(2027, 7, 14), vacationEndDate = LocalDate(2027, 8, 31),
                ),
            )
            val empty = api.saveSemester(
                SemesterDTO(
                    name = "2027-2",
                    regularStartDate = LocalDate(2027, 9, 1), regularEndDate = LocalDate(2027, 12, 21),
                    seasonalStartDate = LocalDate(2027, 12, 22), seasonalEndDate = LocalDate(2028, 1, 13),
                    vacationStartDate = LocalDate(2028, 1, 14), vacationEndDate = LocalDate(2028, 2, 29),
                ),
            )
            val room = api.saveClassroom(ClassroomDTO(campus = Campus.CAMPUS_1, name = "A실", capacity = 30, programs = emptyList()), emptyList())

            fun overlap(semester: SemesterDTO, date: LocalDate) = listOf("먼저", "나중").forEach { name ->
                val request = BookingRequest(
                    type = UsageType.NON_REGULAR_CLASS, semesterId = semester.id, name = "$name $date", headcount = "20", user = "담당자",
                    weekly = false, dates = mapOf(date to listOf(BookingByEachDate("09:00", "11:00", room.id))),
                )
                val conflicts = api.reviewBooking(request).conflicts
                val approval = if (conflicts.isEmpty()) null else ConflictApproval(conflicts, "", leaveUnresolved = true)
                assertIs<SaveResult.Saved<RoomUsageId>>(api.saveBooking(request, approval))
            }
            // 2026-2에는 두 쌍(정규학기 하나, 방학 마지막 날 하나), 2027-1에는 한 쌍(개강일 다음 날), 2027-2에는 없음
            overlap(fall, LocalDate(2026, 9, 8))
            overlap(fall, LocalDate(2027, 2, 28))
            overlap(spring, LocalDate(2027, 3, 2))

            val state = AppState(api, Path.of("test.db"))
            state.selectSemester(fall)
            val scene = ImageComposeScene(1440, 1000, Density(1f)) { MainWindow(state, onOpen = {}) }
            try {
                fun badges(): Pair<String, String> {
                    repeat(3) { scene.render() }
                    return scene.navText("중복") to scene.navText("A실")
                }
                assertEquals("중복 2" to "A실 2", badges())
                state.selectSemester(spring)
                assertEquals("중복 1" to "A실 1", badges())
                state.selectSemester(empty)
                assertEquals("중복" to "A실", badges())

                // 중복 화면의 두 탭도 학기를 따라 바뀐다. 2026-2의 한 쌍은 무시해 둔다.
                val ignored = api.conflicts().first { it.date == LocalDate(2026, 9, 8) }
                state.write { suppressDuplicate(ignored.occupancyId1, ignored.occupancyId2, "합반 수업") }
                state.go(View.Conflicts)
                listOf(fall to (1 to 1), spring to (1 to 0), empty to (0 to 0)).forEach { (semester, counts) ->
                    state.selectSemester(semester)
                    repeat(3) { scene.render() }
                    assertTrue(scene.shows("사유 없는 중복 ${counts.first}"), semester.name)
                    assertTrue(scene.shows("사유 있는 중복 ${counts.second}"), semester.name)
                }
            } finally {
                scene.close()
            }
        }
    }
}
