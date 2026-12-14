package com.example.pclectmng.occupy

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.example.pclectmng.occupy.ui.App
import com.example.pclectmng.occupy.ui.AppState
import java.awt.Dimension
import java.nio.file.Path

/** 실행 인자로 .sqlite 파일 경로를 주면 그 파일을 바로 연다. 없으면 시작 화면. */
fun main(args: Array<String>) = application {
    var app by remember { mutableStateOf<AppState?>(null) }
    var openError by remember { mutableStateOf<String?>(null) }
    val windowState = rememberWindowState(size = DpSize(1600.dp, 900.dp))

    fun open(path: Path) {
        runCatching { AppState.open(path) }
            .onSuccess {
                app?.close()
                app = it
                openError = null
            }
            .onFailure { e ->
                val message = "${path.fileName} 파일이 열리지 않았어요. 강의실 사용관리 파일(.sqlite)인지 확인해 주세요. (${e.message})"
                app?.let { it.error = message } ?: run { openError = message }
            }
    }

    LaunchedEffect(Unit) { args.firstOrNull()?.let { open(Path.of(it)) } }

    Window(
        onCloseRequest = {
            app?.close()
            exitApplication()
        },
        title = "강의실 사용관리" + (app?.let { " — ${it.file.fileName}" } ?: ""),
        state = windowState,
        onKeyEvent = { e -> app?.onKey(e, wide = windowState.size.width >= 1280.dp) ?: false },
    ) {
        LaunchedEffect(Unit) { window.minimumSize = Dimension(720, 560) }
        App(app, ::open, openError)
    }
}
