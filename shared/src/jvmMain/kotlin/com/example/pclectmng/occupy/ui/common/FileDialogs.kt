package com.example.pclectmng.occupy.ui.common

import java.nio.file.Path

/** Windows 기본 파일 대화상자. */
fun chooseFile(save: Boolean): Path? {
    val dialog = java.awt.FileDialog(null as java.awt.Frame?, if (save) "새 파일 만들기" else "파일 열기", if (save) java.awt.FileDialog.SAVE else java.awt.FileDialog.LOAD)
    try {
        if (save) dialog.file = "강의실.sqlite"
        dialog.isVisible = true
        val name = dialog.file ?: return null
        return Path.of(dialog.directory, if (save && !name.contains('.')) "$name.sqlite" else name)
    } finally {
        dialog.dispose()
    }
}

internal fun chooseExport(name: String, extension: String): Path? {
    val dialog = java.awt.FileDialog(null as java.awt.Frame?, "내보내기", java.awt.FileDialog.SAVE)
    try {
        dialog.file = "$name.$extension"
        dialog.isVisible = true
        val file = dialog.file ?: return null
        return Path.of(dialog.directory, if (file.endsWith(".$extension", true)) file else "$file.$extension")
    } finally {
        dialog.dispose()
    }
}
