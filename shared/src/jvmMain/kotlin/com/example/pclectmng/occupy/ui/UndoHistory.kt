package com.example.pclectmng.occupy.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.pclectmng.occupy.api.ApiError
import com.example.pclectmng.occupy.api.ApiException
import com.example.pclectmng.occupy.api.UndoSupport
import java.nio.file.Files
import java.nio.file.Path

/** 되돌릴 수 있는 저장 단계 수 */
private const val UndoLimit = 20

/** 되돌리기 한 단계: 저장하기 직전 내용을 복사한 파일과, 저장한 뒤의 다른 곳 변경 번호([UndoSupport.dataVersion]) */
internal class UndoStep(val label: String, val file: Path, val version: Long)

/** 되돌리기·다시 하기 이력. 파일 복사와 복원은 작업 스레드에서 실행되고, 이력과 표시 이름은 화면 스레드에서 바뀐다. */
internal class UndoHistory(private val support: UndoSupport) : AutoCloseable {
    private val directory = lazy { runCatching { Files.createTempDirectory("pclectmng-undo") }.getOrNull() }
    private val undoDir by directory
    private var undoCount = 0
    private val undoStack = ArrayDeque<UndoStep>()
    private val redoStack = ArrayDeque<UndoStep>()

    /** 되돌릴 수 있는 작업과 다시 할 수 있는 작업의 이름(없으면 null). 화면의 단추 도움말에 쓴다. */
    var undoLabel by mutableStateOf<String?>(null)
        private set
    var redoLabel by mutableStateOf<String?>(null)
        private set

    /** 저장 직전 내용을 복사한다. 복사에 실패하면 null(그 저장은 되돌릴 수 없다). */
    fun takePoint(): Path? {
        val dir = undoDir ?: return null
        val file = dir.resolve("step-${undoCount++}.sqlite")
        return runCatching { support.point(file) }.map { file }.getOrNull()
    }

    fun stepAfter(file: Path) = UndoStep("", file, runCatching { support.dataVersion() }.getOrDefault(-1))

    /** 저장한 작업을 되돌리기 목록에 넣는다. 새로 저장하면 다시 하기 목록은 비운다. 최근 [UndoLimit]단계만 남긴다. 넣었으면 true */
    fun remember(step: UndoStep?, label: String?): Boolean {
        if (step == null) return false
        if (label == null) {
            Files.deleteIfExists(step.file)
            return false
        }
        undoStack.addLast(UndoStep(label, step.file, step.version))
        while (undoStack.size > UndoLimit) Files.deleteIfExists(undoStack.removeFirst().file)
        redoStack.forEach { Files.deleteIfExists(it.file) }
        redoStack.clear()
        refreshUndoLabels()
        return true
    }

    private fun refreshUndoLabels() {
        undoLabel = undoStack.lastOrNull()?.label
        redoLabel = redoStack.lastOrNull()?.label
    }

    /** 다른 곳에서 파일을 바꿔 쌓인 단계가 맞지 않게 되면 모두 버린다. */
    fun clear() {
        (undoStack + redoStack).forEach { Files.deleteIfExists(it.file) }
        undoStack.clear()
        redoStack.clear()
        refreshUndoLabels()
    }

    fun next(redo: Boolean): UndoStep? = (if (redo) redoStack else undoStack).lastOrNull()

    /** 복원 전에 현재 내용을 보관해 반대 방향으로도 이동할 수 있게 한다. */
    fun restore(step: UndoStep): UndoStep {
        if (support.dataVersion() != step.version) {
            throw ApiException(ApiError.INVALID, "다른 창이나 AI 연결에서 파일이 바뀌어 되돌릴 수 없습니다. 바뀐 내용을 확인하세요.")
        }
        val now = step.file.resolveSibling("step-${undoCount++}.sqlite")
        return runCatching {
            support.point(now)
            support.restore(step.file)
            UndoStep(step.label, now, support.dataVersion())
        }.onFailure { Files.deleteIfExists(now) }.getOrThrow()
    }

    fun complete(redo: Boolean, back: UndoStep) {
        val from = if (redo) redoStack else undoStack
        val to = if (redo) undoStack else redoStack
        Files.deleteIfExists(from.removeLast().file)
        to.addLast(back)
        refreshUndoLabels()
    }

    override fun close() {
        clear()
        if (!directory.isInitialized()) return
        val dir = undoDir ?: return
        try {
            Files.deleteIfExists(dir)
        } catch (e: java.io.IOException) {
            System.err.println("되돌리기 임시 폴더를 지우지 못함: $e")
        }
    }
}
