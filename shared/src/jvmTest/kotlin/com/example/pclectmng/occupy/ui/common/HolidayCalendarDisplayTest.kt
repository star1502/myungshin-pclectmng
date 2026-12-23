package com.example.pclectmng.occupy.ui.common

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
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
import com.example.pclectmng.occupy.ui.OnUiThread
import com.example.pclectmng.occupy.ui.TimetableMode
import com.example.pclectmng.occupy.ui.View
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Rule

@OptIn(ExperimentalComposeUiApi::class)
class HolidayCalendarDisplayTest {
    @get:Rule val ui = OnUiThread()

    private val holidayDate = LocalDate(2026, 10, 9) // 금요일(한글날)

    @Test
    fun holidaysAreDisplayedOnCalendarsAndTimetablesWithoutDroppingRegularClasses() {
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
            val saved = db.createUsage(
                RoomUsageDTO(
                    usageType = UsageType.REGULAR_CLASS, semesterId = sem.id, appliedOn = LocalDate(2026, 9, 1),
                    headcount = 30, usageName = "자료구조", userName = "김교수",
                    startDate = sem.regularStartDate, endDate = sem.regularEndDate,
                    roomOccupancies = listOf(
                        RoomOccupancyDTO(
                            usageId = RoomUsageId(0), days = setOf(DayOfWeek.FRIDAY),
                            startDate = sem.regularStartDate, endDate = sem.regularEndDate,
                            classroomId = room.id, startTime = LocalTime(10, 0), endTime = LocalTime(12, 0), deltas = emptyList(),
                        ),
                    ),
                    usingPrograms = emptyList(),
                ),
            )
            val usageId = assertIs<SaveResult.Saved<RoomUsageId>>(saved).value
            val countBefore = db.effectiveOccupancies(room.id, sem.regularStartDate, sem.regularEndDate).size

            val api = LocalOccupyApi(db)
            val state = AppState(api, Path.of("holiday-test.db"))
            state.day = holidayDate

            fun renderApp(view: View, mode: TimetableMode = TimetableMode.WEEK, width: Int = 1440, height: Int = 900): ByteArray {
                state.go(view, room.id)
                state.timetableMode = mode
                val scene = ImageComposeScene(width, height, Density(1f)) { App(state, {}) }
                try {
                    return scene.render().use { it.encodeToData(EncodedImageFormat.PNG)!!.use { d -> d.bytes } }
                } finally {
                    scene.close()
                }
            }

            fun renderPicker(holidays: Map<LocalDate, String>): ByteArray {
                val scene = ImageComposeScene(340, 460, Density(1f)) {
                    CompositionLocalProvider(LocalPalette provides ScreenPalette) {
                        Box(Modifier) {
                            DatePickerPopup(
                                anchor = holidayDate, range = holidayDate..holidayDate, semesters = listOf(sem),
                                unit = NavUnit.Week, hoverRows = true, onPick = {}, onClose = {}, holidays = holidays,
                            )
                        }
                    }
                }
                try {
                    return scene.render().use { it.encodeToData(EncodedImageFormat.PNG)!!.use { d -> d.bytes } }
                } finally {
                    scene.close()
                }
            }

            val weekBefore = renderApp(View.Week)
            val monthBefore = renderApp(View.Week, mode = TimetableMode.MONTH)
            val compactBefore = renderApp(View.Week, width = 760, height = 720)
            val overviewBefore = renderApp(View.Overview)
            val pickerBefore = renderPicker(emptyMap())

            state.write { addHoliday(holidayDate, "한글날") }

            // 공휴일이 추가되어도 정규수업 횟수·점유는 기존 정책대로 그대로 유지된다.
            assertEquals(countBefore, db.effectiveOccupancies(room.id, sem.regularStartDate, sem.regularEndDate).size)
            assertEquals(listOf(usageId), db.effectiveOccupancies(room.id, holidayDate, holidayDate).map { it.usageId })

            // 주간·월간·하루 보기·전체 현황·달력 팝업 모두 공휴일 표시가 그려진다.
            assertFalse(weekBefore.contentEquals(renderApp(View.Week)))
            assertFalse(monthBefore.contentEquals(renderApp(View.Week, mode = TimetableMode.MONTH)))
            assertFalse(compactBefore.contentEquals(renderApp(View.Week, width = 760, height = 720)))
            assertFalse(overviewBefore.contentEquals(renderApp(View.Overview)))
            assertFalse(pickerBefore.contentEquals(renderPicker(mapOf(holidayDate to "한글날"))))
        }
    }
}
