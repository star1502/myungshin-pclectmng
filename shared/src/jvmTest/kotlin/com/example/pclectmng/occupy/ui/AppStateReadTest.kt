package com.example.pclectmng.occupy.ui

import com.example.pclectmng.occupy.api.ApiError
import com.example.pclectmng.occupy.api.ApiException
import com.example.pclectmng.occupy.api.OccupyApi
import com.example.pclectmng.occupy.service.LocalOccupyApi
import com.example.pclectmng.occupy.service.OccupyService
import kotlinx.datetime.LocalDate
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AppStateReadTest {
    @Test
    fun semesterReadFailureKeepsNavigationAndSaveStateIntact() {
        OccupyService.openInMemory().use { db ->
            val api = LocalOccupyApi(db)
            var locked = false
            val source = object : OccupyApi by api {
                override fun semesters() = if (locked) throw ApiException(ApiError.FAILED, "잠금") else api.semesters()
            }
            val state = AppState(source, Path.of("test.db"))
            state.go(View.List)
            state.datePicker = true
            val day = state.day
            val target = LocalDate(day.year + 1, 1, 1)

            locked = true
            state.jumpTo(target)
            assertEquals("잠금", state.readError)
            assertEquals(day, state.day)
            assertTrue(state.datePicker)
            assertFalse(state.monthlyList)
            assertNull(state.error)
            assertEquals(0, state.revision)

            locked = false
            state.readError = null
            state.jumpTo(target)
            assertEquals(target, state.day)
            assertFalse(state.datePicker)
            assertTrue(state.monthlyList)
        }
    }
}
