package com.example.pclectmng.occupy.ui.list

import com.example.pclectmng.occupy.api.ApiError
import com.example.pclectmng.occupy.api.ApiException
import com.example.pclectmng.occupy.model.TargetKind
import com.example.pclectmng.occupy.seed.MessageScenarios
import com.example.pclectmng.occupy.service.LocalOccupyApi
import com.example.pclectmng.occupy.service.OccupyService
import com.example.pclectmng.occupy.ui.AppState
import kotlinx.datetime.LocalDate
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UsageExportTest {
    private val dir = Files.createTempDirectory("usage-export")
    private val file = dir.resolve("선택한 신청.xlsx")
    private val db = OccupyService.openInMemory()
    private val api = LocalOccupyApi(db)
    private val ids = MessageScenarios.load(db, LocalDate(2026, 12, 18))
    private val selection = listOf(ids.getValue(MessageScenarios.H01), ids.getValue(MessageScenarios.H04))
    private val state = AppState(api, dir.resolve("test.db"))

    @AfterTest
    fun close() {
        db.close()
        Files.deleteIfExists(file)
        Files.delete(dir)
    }

    @Test
    fun aStaleSelectionCannotReplaceThePreviousWorkbookOrShowSuccess() {
        state.exportUsageWorkbook(file, selection, null)
        val saved = Files.readAllBytes(file)
        XSSFWorkbook(saved.inputStream()).use { book ->
            val sheet = book.getSheetAt(0)
            val names = (4..sheet.lastRowNum).map { sheet.getRow(it).getCell(5).stringCellValue }
            assertEquals(listOf(MessageScenarios.H01, MessageScenarios.H04).sorted(), names.sorted())
            assertEquals("Excel ${names.size}건 저장 완료", state.toast)
        }

        api.deleteUsages(listOf(selection.last()))
        val failure = assertFailsWith<ApiException> { api.usageWorkbook(selection, null) }
        assertEquals(ApiError.NOT_FOUND, failure.error)
        assertEquals(TargetKind.USAGE, failure.target)
        state.exportUsageWorkbook(file, selection, null)
        assertContentEquals(saved, Files.readAllBytes(file))
        assertNull(state.toast)
        assertTrue(state.error.orEmpty().contains(failure.message.orEmpty()))
    }

    @Test
    fun noFileIsCreatedForAnInvalidSelection() {
        api.deleteUsages(listOf(selection.last()))
        for (invalid in listOf(emptyList(), selection, listOf(selection.first(), selection.first()))) {
            state.exportUsageWorkbook(file, invalid, LocalDate(2026, 11, 1))
            assertFalse(Files.exists(file))
            assertNull(state.toast)
            assertTrue(state.error.orEmpty().startsWith("Excel 저장 실패"))
        }
    }
}
