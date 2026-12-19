package com.example.pclectmng.occupy.ui.export

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.RoomOccupancyDTO
import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.api.SaveResult
import com.example.pclectmng.occupy.model.Campus
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.service.LocalOccupyApi
import com.example.pclectmng.occupy.service.OccupyService
import com.example.pclectmng.occupy.ui.App
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.Sheet
import com.example.pclectmng.occupy.ui.common.PrintPalette
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

@OptIn(ExperimentalComposeUiApi::class)
class ExportPendingFilterTest {
    @Test
    fun excludePendingOmitsPendingReservationsFromPrintSheetAndmatchesConfirmedOnlySheet() {
        OccupyService.openInMemory().use { db ->
            val sem = db.insertSemester(
                SemesterDTO(
                    name = "2026-2",
                    regularStartDate = LocalDate(2026, 9, 1), regularEndDate = LocalDate(2026, 12, 21),
                    seasonalStartDate = LocalDate(2026, 12, 22), seasonalEndDate = LocalDate(2027, 1, 13),
                    vacationStartDate = LocalDate(2027, 1, 14), vacationEndDate = LocalDate(2027, 2, 28),
                ),
            )
            val room = db.insertClassroom(ClassroomDTO(campus = Campus.CAMPUS_1, name = "101", capacity = 40, programs = emptyList()))
            val monday = LocalDate(2026, 10, 5)
            val sunday = LocalDate(2026, 10, 11)

            val confirmed = db.createUsage(
                RoomUsageDTO(
                    usageType = UsageType.NON_REGULAR_CLASS, semesterId = sem.id, appliedOn = monday,
                    headcount = 20, usageName = "확정 특강", userName = "박강사",
                    isPending = false,
                    startDate = monday, endDate = monday,
                    roomOccupancies = listOf(
                        RoomOccupancyDTO(
                            usageId = RoomUsageId(0), days = setOf(DayOfWeek.MONDAY),
                            startDate = monday, endDate = monday,
                            classroomId = room.id, startTime = LocalTime(10, 0), endTime = LocalTime(12, 0), deltas = emptyList(),
                        ),
                    ),
                    usingPrograms = emptyList(),
                ),
            )
            val confirmedId = assertIs<SaveResult.Saved<RoomUsageId>>(confirmed).value

            val pending = db.createUsage(
                RoomUsageDTO(
                    usageType = UsageType.NON_REGULAR_CLASS, semesterId = sem.id, appliedOn = monday,
                    headcount = 15, usageName = "보류 예약", userName = "최학생",
                    isPending = true,
                    startDate = LocalDate(2026, 10, 6), endDate = LocalDate(2026, 10, 6),
                    roomOccupancies = listOf(
                        RoomOccupancyDTO(
                            usageId = RoomUsageId(0), days = setOf(DayOfWeek.TUESDAY),
                            startDate = LocalDate(2026, 10, 6), endDate = LocalDate(2026, 10, 6),
                            classroomId = room.id, startTime = LocalTime(14, 0), endTime = LocalTime(16, 0), deltas = emptyList(),
                        ),
                    ),
                    usingPrograms = emptyList(),
                ),
            )
            val pendingId = assertIs<SaveResult.Saved<RoomUsageId>>(pending).value

            val all = db.effectiveOccupancies(room.id, monday, sunday)
            assertEquals(setOf(confirmedId, pendingId), filterExportBookings(all, excludePending = false).map { it.usageId }.toSet())
            assertEquals(listOf(confirmedId), filterExportBookings(all, excludePending = true).map { it.usageId })

            val confirmedOnly = all.filter { !it.isPending }
            val withPendingPng = renderPng {
                PrintSheet(room, monday, all, emptySet(), "", "", PrintPalette, excludePending = false)
            }
            val excludedPng = renderPng {
                PrintSheet(room, monday, all, emptySet(), "", "", PrintPalette, excludePending = true)
            }
            val referenceExcludedPng = renderPng {
                PrintSheet(room, monday, confirmedOnly, emptySet(), "", "", PrintPalette, excludePending = true)
            }

            assertFalse(withPendingPng.contentEquals(excludedPng))
            assertContentEquals(referenceExcludedPng, excludedPng)

            // 내보내기 모달 자체도 예외 없이 렌더링되는지 확인한다.
            val state = AppState(LocalOccupyApi(db), Path.of("export-pending.db"))
            state.day = monday
            state.roomId = room.id
            state.sheet = Sheet.Export
            val scene = ImageComposeScene(1440, 900, Density(1f)) { App(state, {}) }
            try {
                assertTrue(scene.render().width > 0)
            } finally {
                scene.close()
            }
        }
    }
}
