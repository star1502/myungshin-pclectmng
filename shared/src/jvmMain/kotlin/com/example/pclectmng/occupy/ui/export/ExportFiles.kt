package com.example.pclectmng.occupy.ui.export

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject

internal fun saveFile(target: Path, replace: Boolean = true, write: (Path) -> Unit) {
    val temp = Files.createTempFile(target.toAbsolutePath().parent, ".pclect-", ".tmp")
    try {
        write(temp)
        if (replace) Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING)
        else Files.move(temp, target)
    } finally {
        Files.deleteIfExists(temp)
    }
}

/**
 * 여러 파일을 한꺼번에 저장한다. 모두 임시 파일로 쓴 뒤에 제자리로 옮기므로, 쓰는 도중 실패하면(디스크가 가득 참 등)
 * 아무 파일도 생기거나 바뀌지 않는다. 첫 파일만 기존 파일을 바꿀 수 있고(저장 창에서 덮어쓰기를 확인한 파일) 나머지는 새 파일이어야 한다.
 * 옮기다 실패하면 이번에 만든 파일을 지운다. 기존 파일은 맨 마지막에 바꾸므로 그 전에 실패하면 그대로 남는다.
 */
internal fun saveFiles(targets: List<Path>, write: (Int, Path) -> Unit) {
    require(targets.isNotEmpty())
    val temps = mutableListOf<Path>()
    val placed = mutableListOf<Path>()
    try {
        targets.forEachIndexed { i, target ->
            val temp = Files.createTempFile(target.toAbsolutePath().parent, ".pclect-", ".tmp").also(temps::add)
            write(i, temp)
        }
        for (i in 1 until targets.size) {
            Files.move(temps[i], targets[i])
            placed.add(targets[i])
        }
        Files.move(temps[0], targets[0], StandardCopyOption.REPLACE_EXISTING)
    } catch (e: Exception) {
        placed.forEach { runCatching { Files.deleteIfExists(it) } }
        throw e
    } finally {
        temps.forEach { runCatching { Files.deleteIfExists(it) } }
    }
}

/** 미리보기와 같은 글꼴과 배치를 유지하도록 한 장씩 렌더링한다. */
internal fun savePdf(path: Path, count: Int, portrait: Boolean, render: (Int) -> ByteArray) {
    require(count > 0)
    PDDocument().use { document ->
        val a4 = PDRectangle.A4
        val size = if (portrait) a4 else PDRectangle(a4.height, a4.width)
        repeat(count) { i ->
            val page = PDPage(size)
            document.addPage(page)
            val image = PDImageXObject.createFromByteArray(document, render(i), "page-$i")
            PDPageContentStream(document, page).use { it.drawImage(image, 0f, 0f, size.width, size.height) }
        }
        document.save(path.toFile())
    }
}
