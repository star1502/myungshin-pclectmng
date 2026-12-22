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
import com.example.pclectmng.occupy.app.AiRequestBox
import com.example.pclectmng.occupy.app.AiSwitch
import com.example.pclectmng.occupy.app.OpenDatabase
import com.example.pclectmng.occupy.app.SingleInstanceLock
import com.example.pclectmng.occupy.app.openLocalApp
import com.example.pclectmng.occupy.mcp.AiConnector
import com.example.pclectmng.occupy.mcp.MCP_ARGUMENT
import com.example.pclectmng.occupy.mcp.runMcpServer
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.Sheet
import org.jetbrains.skia.Image
import java.awt.Dimension
import java.awt.Taskbar
import java.awt.Window
import java.nio.file.Path
import javax.imageio.ImageIO
import javax.swing.JOptionPane
import javax.swing.SwingUtilities
import javax.swing.UIManager
import kotlin.system.exitProcess

/**
 * 실행 인자가 [MCP_ARGUMENT]이면 창을 띄우지 않고 AI 앱과 이야기하는 MCP 서버로 실행된다.
 * 실행 인자로 .sqlite 파일 경로를 주면 그 파일을 바로 연다. 없으면 시작 화면.
 * 실행 인자의 파일이 없으면 새로 만들지 않고 시작 화면에서 알린다(새 파일은 ‘새 데이터베이스 만들기’로만 만든다).
 * 같은 사용자 계정에서 이미 실행 중이면 알림만 띄우고 끝낸다([singleInstanceOrExit]).
 *
 * 화면에서 처리되지 않은 예외로 앱이 끝나면 프로세스도 끝내서, DB 커넥터의 종료 훅이 열린 파일을 닫게 한다.
 * (예외 뒤에 남은 스레드 때문에 창 없이 프로세스만 남아 파일이 열린 채로 있지 않도록.)
 */
fun main(args: Array<String>) {
    // AI 앱에서 연결 프로그램으로 실행한 경우: 창 없이 MCP 서버로만 동작한다. 앱과 함께 실행되므로 중복 실행 확인보다 먼저 가른다.
    if (args.singleOrNull() == MCP_ARGUMENT) {
        System.setProperty("java.awt.headless", "true")
        return runMcpServer()
    }
    val instance = singleInstanceOrExit()
    try {
        // 실행하는 동안 잠금을 유지한다. use가 끝에서 닫으므로 그때까지 참조가 남아 있다.
        instance.use { runApp(args) }
    } catch (e: Throwable) {
        e.printStackTrace()
        exitProcess(1)
    }
}

/**
 * 이미 실행 중이면 알리고 프로세스를 끝낸다. 한 PC의 두 창에서 같은 파일을 고치다 서로의 변경이 반영되지 않은 채 저장되는 일을 막는다.
 * 잠금 파일을 쓰지 못하는 PC에서는 막지 않고 실행한다. 두 번 실행되는 것보다 아예 실행하지 못하는 쪽이 더 나쁘다.
 */
private fun singleInstanceOrExit(): SingleInstanceLock? {
    val lock = try {
        SingleInstanceLock.tryAcquire()
    } catch (e: Exception) {
        System.err.println("중복 실행 확인을 건너뜀: 잠금 파일을 쓰지 못함")
        e.printStackTrace()
        return null
    }
    if (lock != null) return lock
    showAlreadyRunning()
    exitProcess(0)
}

private const val ALREADY_RUNNING = "강의실 사용관리가 이미 실행 중입니다.\n열려 있는 창을 사용하세요."

/** 운영체제 모양의 알림 창. 창 아이콘을 앱 아이콘으로 바꾼다(그대로 두면 Windows에서 Java 아이콘이 보인다). */
private fun showAlreadyRunning() {
    System.err.println(ALREADY_RUNNING)
    runCatching {
        SwingUtilities.invokeAndWait {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName())
            val dialog = JOptionPane(ALREADY_RUNNING, JOptionPane.INFORMATION_MESSAGE).createDialog("강의실 사용관리")
            object {}.javaClass.getResourceAsStream("/app-icon.png")?.use { dialog.setIconImage(ImageIO.read(it)) }
            dialog.isAlwaysOnTop = true // 소유 창이 없어 작업 표시줄에 안 보이므로, 다른 창 뒤에 숨지 않게 한다.
            dialog.isVisible = true // 닫을 때까지 기다린다.
            dialog.dispose()
        }
    }.onFailure { it.printStackTrace() } // 화면이 없는 환경 등: 위에서 찍은 문구로 대신한다.
}

/** 창 제목 표시줄·작업 표시줄에 보이는 아이콘. 패키지의 exe/app 아이콘과 같은 그림(scripts/make-icons.sh가 만든다). */
private val appIcon: Painter by lazy {
    val bytes = object {}.javaClass.getResourceAsStream("/app-icon.png")!!.use { it.readAllBytes() }
    BitmapPainter(Image.makeFromEncoded(bytes).toComposeImageBitmap())
}

/** 열어 둔 파일을 AI 연결(MCP 서버)에 알린다. 알리지 못해도 앱은 그대로 쓸 수 있다. */
private fun shareOpenFile(change: OpenDatabase.() -> Unit) {
    runCatching { OpenDatabase().change() }.onFailure { System.err.println("열어 둔 파일을 AI 연결에 알리지 못함: $it") }
}

/** 다른 프로그램을 쓰는 중에 AI의 등록 요청이 들어오면 작업 표시줄(Dock)의 아이콘으로 알린다. 창을 앞으로 꺼내 하던 일을 가로막지는 않는다. */
private fun callAttention(window: Window) {
    if (window.isActive || !Taskbar.isTaskbarSupported()) return
    val taskbar = Taskbar.getTaskbar()
    runCatching {
        if (taskbar.isSupported(Taskbar.Feature.USER_ATTENTION_WINDOW)) taskbar.requestWindowUserAttention(window)
        else if (taskbar.isSupported(Taskbar.Feature.USER_ATTENTION)) taskbar.requestUserAttention(true, false)
    }.onFailure { System.err.println("등록 요청을 작업 표시줄에 알리지 못함: $it") }
}

private fun runApp(args: Array<String>) = application {
    var app by remember { mutableStateOf<AppState?>(null) }
    var openError by remember { mutableStateOf<String?>(null) }
    val aiConnections = remember { AiConnector(AiConnector.thisProgram("com.example.pclectmng.occupy.MainKt")) }
    val windowState = rememberWindowState(size = DpSize(1600.dp, 900.dp))

    fun open(path: Path, create: Boolean = false) {
        runCatching { openLocalApp(path, create, aiConnections, AiRequestBox(), AiSwitch()) }
            .onSuccess {
                app?.close()
                app = it
                openError = null
                shareOpenFile { publish(it.file) }
            }
            .onFailure { e ->
                val message = "파일 열기에 실패했습니다. 올바른 파일인지 확인하세요. (${e.message})"
                app?.let { it.error = message } ?: run { openError = message }
            }
    }

    LaunchedEffect(Unit) { args.firstOrNull()?.let { open(Path.of(it)) } }

    Window(
        onCloseRequest = {
            shareOpenFile { clear() }
            app?.close()
            exitApplication()
        },
        title = "강의실 사용관리" + (app?.let { " — ${it.file.fileName}" } ?: ""),
        icon = appIcon,
        state = windowState,
        onKeyEvent = { e -> app?.onKey(e, wide = windowState.size.width >= 1280.dp) ?: false },
    ) {
        LaunchedEffect(Unit) { window.minimumSize = Dimension(720, 560) }
        val asking = app?.sheet is Sheet.AiRequests
        LaunchedEffect(asking) { if (asking) callAttention(window) }
        App(app, { open(it) }, openError, onCreate = { open(it, create = true) })
    }
}
