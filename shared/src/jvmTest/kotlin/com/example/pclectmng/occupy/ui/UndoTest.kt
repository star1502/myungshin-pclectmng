package com.example.pclectmng.occupy.ui

import com.example.pclectmng.occupy.service.LocalOccupyApi
import com.example.pclectmng.occupy.service.OccupyService
import kotlinx.datetime.LocalDate
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** 되돌리기(Ctrl+Z)·다시 하기(Ctrl+Shift+Z): 저장 직전 내용으로 돌아가고, 그사이 다른 곳에서 파일을 바꿨으면 되돌리지 않는다. */
class UndoTest {
    private val dir = Files.createTempDirectory("undo-test")
    private val file = dir.resolve("test.sqlite")
    private val service = OccupyService.open(file)
    private val state = AppState(LocalOccupyApi(service), file)

    @AfterTest
    fun close() {
        state.close()
        service.close()
        dir.toFile().deleteRecursively()
    }

    private val day = LocalDate(2026, 10, 9)
    private fun names() = state.api.holidays().map { it.name }

    @Test
    fun undoAndRedoASave() {
        state.write("공휴일이 추가됨") { addHoliday(day, "한글날") }
        assertTrue(state.toastUndoable)
        assertEquals("공휴일이 추가됨", state.undoLabel)
        state.undo()
        assertEquals(emptyList(), names())
        assertEquals("되돌림: 공휴일이 추가됨", state.toast)
        assertNull(state.undoLabel)
        assertEquals("공휴일이 추가됨", state.redoLabel)
        state.redo()
        assertEquals(listOf("한글날"), names())
        // 새로 저장하면 다시 하기 목록은 비워진다.
        state.undo()
        state.write("공휴일이 추가됨") { addHoliday(day, "임시") }
        assertNull(state.redoLabel)
        assertEquals(listOf("임시"), names())
    }

    @Test
    fun keepsOnlyTheLastTwentySteps() {
        repeat(25) { state.write("공휴일 ${it + 1}") { addHoliday(LocalDate(2026, 10, 1 + it), "휴일 ${it + 1}") } }
        repeat(25) { state.undo() }
        // 앞의 5개는 되돌릴 수 없다.
        assertEquals((1..5).map { "휴일 $it" }, names())
        assertEquals("되돌릴 작업 없음", state.toast)
    }

    @Test
    fun aFailedSaveIsNotAStep() {
        state.write("공휴일이 추가됨") { addHoliday(day, "한글날") }
        state.write("공휴일이 추가됨") { addHoliday(day, "같은 날") }
        assertNotNull(state.error)
        state.error = null
        state.undo()
        assertEquals(emptyList(), names())
    }

    @Test
    fun aChangeFromElsewhereBlocksUndo() {
        state.write("공휴일이 추가됨") { addHoliday(day, "한글날") }
        // 다른 창(또는 AI 연결)이 같은 파일을 바꾼다.
        OccupyService.open(file).use { it.insertHoliday(com.example.pclectmng.occupy.DTO.HolidayDTO(LocalDate(2026, 12, 25), "성탄절")) }
        state.undo()
        assertEquals("다른 창이나 AI 연결에서 파일이 바뀌어 되돌릴 수 없습니다. 바뀐 내용을 확인하세요.", state.error)
        assertEquals(setOf("한글날", "성탄절"), names().toSet())
        // 쌓인 단계는 버려진다.
        assertNull(state.undoLabel)
    }
}
