package com.example.pclectmng.occupy

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.example.pclectmng.occupy.ui.App
import com.example.pclectmng.occupy.app.openLocalApp
import com.example.pclectmng.occupy.ui.AppState
import org.jetbrains.skia.Image
import java.awt.Dimension
import java.nio.file.Path
import kotlin.system.exitProcess

/**
 * 실행 인자로 .sqlite 파일 경로를 주면 그 파일을 바로 연다. 없으면 시작 화면.
 *
 * 화면에서 처리되지 않은 예외로 앱이 끝나면 프로세스도 끝내서, DB 커넥터의 종료 훅이 열린 파일을 닫게 한다.
 * (예외 뒤에 남은 스레드 때문에 창 없이 프로세스만 살아 파일을 붙잡고 있지 않도록.)
 */
fun main(args: Array<String>) {
    try {
        runApp(args)
    } catch (e: Throwable) {
        e.printStackTrace()
        exitProcess(1)
    }
}

/** 창 제목 표시줄·작업 표시줄에 보이는 아이콘. 패키지의 exe/app 아이콘과 같은 그림(scripts/make-icons.sh 가 만든다). */
private val appIcon: Painter by lazy {
    val bytes = object {}.javaClass.getResourceAsStream("/app-icon.png")!!.use { it.readAllBytes() }
    BitmapPainter(Image.makeFromEncoded(bytes).toComposeImageBitmap())
}

private fun runApp(args: Array<String>) = application {
    var app by remember { mutableStateOf<AppState?>(null) }
    var openError by remember { mutableStateOf<String?>(null) }
    val windowState = rememberWindowState(size = DpSize(1600.dp, 900.dp))

    fun open(path: Path) {
        runCatching { openLocalApp(path) }
            .onSuccess {
                app?.close()
                app = it
                openError = null
            }
            .onFailure { e ->
                val message = "파일 열기에 실패했습니다. 올바른 파일인지 확인하세요. (${e.message})"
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
        icon = appIcon,
        state = windowState,
        onKeyEvent = { e -> app?.onKey(e, wide = windowState.size.width >= 1280.dp) ?: false },
    ) {
        LaunchedEffect(Unit) { window.minimumSize = Dimension(720, 560) }
        App(app, ::open, openError)
    }
}
