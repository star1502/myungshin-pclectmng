package com.example.pclectmng.occupy.mcp

import com.example.pclectmng.occupy.api.AiRequest
import com.example.pclectmng.occupy.api.ApiException
import com.example.pclectmng.occupy.app.AiRequestBox
import com.example.pclectmng.occupy.app.LocalApi
import com.example.pclectmng.occupy.app.openLocalApi
import io.modelcontextprotocol.kotlin.sdk.types.CallToolResult
import io.modelcontextprotocol.kotlin.sdk.types.TextContent
import java.nio.file.Path
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonObject

internal const val APP_IS_OFF = "‘강의실 사용관리’ 프로그램이 꺼져 있거나 열어 둔 파일이 없습니다. 사용자에게 프로그램을 켜고 파일을 열어 달라고 한 뒤 다시 시도하세요."

/** 사용자가 앱에서 ‘등록’을 누르기를 기다리는 시간. AI 앱에서는 보통 60초가 지나면 응답이 없는 것으로 본다. */
private val APPROVAL_WAIT = 45.seconds
private val APPROVAL_CHECK_EVERY = 500.milliseconds

/**
 * 데스크톱 앱을 따라간다. 앱이 켜져 있는 동안에만 앱에서 열어 둔 파일로 도구를 실행한다.
 * [openFile]은 앱에서 지금 열어 둔 파일이다(없으면 null).
 *
 * 파일이 바뀌면 앞 파일에서 받은 확인 번호는 버린다. 한 파일에서 확인한 내용이 다른 파일에 등록되지 않게 한다.
 */
internal class AppFollower(private val openFile: () -> Path?, private val requests: AiRequestBox = AiRequestBox()) : AutoCloseable {
    private class Opened(val path: Path, val local: LocalApi, requests: AiRequestBox) {
        val tools = BookingTools(local.api, object : ApprovalDesk {
            override fun submit(request: AiRequest) = requests.submit(path, request)
            override fun isWaiting(id: String) = requests.isWaiting(id)
            override fun answerOf(id: String) = requests.answerOf(id)
            override fun forget(id: String) = requests.forget(id)
        })
    }

    private var opened: Opened? = null

    /** 앱에서 파일을 바꾸거나 앱을 끄면 열어 둔 파일을 놓는다. 도구를 부르지 않는 동안에도 주기적으로 부른다. */
    @Synchronized
    fun releaseIfChanged() {
        if (opened != null && opened?.path != openFile()) close()
    }

    /**
     * 도구를 실행한다. 등록 요청이면 사용자가 앱에서 처리할 때까지 [wait]만큼 기다린다.
     * 기다리는 동안에는 잠그지 않으므로 다른 요청이 처리되고, 앱이 꺼지면 바로 알린다.
     */
    suspend fun callAndWait(tool: McpTool, arguments: JsonObject, wait: Duration = APPROVAL_WAIT): CallToolResult {
        val until = TimeSource.Monotonic.markNow() + wait
        while (true) {
            call(tool, arguments, last = until.hasPassedNow())?.let { return it }
            delay(APPROVAL_CHECK_EVERY)
        }
    }

    /** 도구를 한 번 실행한다. [last]가 아니면 사용자가 아직 처리하지 않은 등록 요청에는 null을 돌려준다. */
    @Synchronized
    fun call(tool: McpTool, arguments: JsonObject, last: Boolean): CallToolResult? {
        releaseIfChanged()
        val file = opened?.path ?: openFile() ?: return refused(APP_IS_OFF)
        val now = try {
            opened ?: Opened(file, openLocalApi(file), requests).also { opened = it }
        } catch (e: ApiException) {
            return refused(withoutPath(e.message, file))
        }
        val result = attempt(tool, now.tools, arguments)
        if (!last && result.getOrNull()?.isWaiting == true) return null
        return answer(tool, arguments, result, now.path, now.local.activityLog::append)
    }

    @Synchronized
    override fun close() {
        opened?.local?.close()
        opened = null
    }

    private fun refused(message: String) = CallToolResult(content = listOf(TextContent(message)), isError = true)
}
