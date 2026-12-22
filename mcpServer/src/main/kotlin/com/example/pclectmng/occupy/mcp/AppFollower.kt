package com.example.pclectmng.occupy.mcp

import com.example.pclectmng.occupy.api.ApiException
import com.example.pclectmng.occupy.app.LocalApi
import com.example.pclectmng.occupy.app.openLocalApi
import io.modelcontextprotocol.kotlin.sdk.types.CallToolResult
import io.modelcontextprotocol.kotlin.sdk.types.TextContent
import java.nio.file.Path
import kotlinx.serialization.json.JsonObject

internal const val APP_IS_OFF = "‘강의실 사용관리’ 프로그램이 꺼져 있거나 열어 둔 파일이 없습니다. 사용자에게 프로그램을 켜고 파일을 열어 달라고 한 뒤 다시 시도하세요."

/**
 * 데스크톱 앱을 따라간다. 앱이 켜져 있는 동안에만 앱에서 열어 둔 파일로 도구를 실행한다.
 * [openFile]은 앱에서 지금 열어 둔 파일이다(없으면 null).
 *
 * 파일이 바뀌면 앞 파일에서 받은 확인 번호는 버린다. 한 파일에서 확인한 내용이 다른 파일에 등록되지 않게 한다.
 */
internal class AppFollower(private val openFile: () -> Path?) : AutoCloseable {
    private class Opened(val path: Path, val local: LocalApi) {
        val tools = BookingTools(local.api)
    }

    private var opened: Opened? = null

    /** 앱에서 파일을 바꾸거나 앱을 끄면 열어 둔 파일을 놓는다. 도구를 부르지 않는 동안에도 주기적으로 부른다. */
    @Synchronized
    fun releaseIfChanged() {
        if (opened != null && opened?.path != openFile()) close()
    }

    @Synchronized
    fun call(tool: McpTool, arguments: JsonObject): CallToolResult {
        releaseIfChanged()
        val now = try {
            opened ?: openFile()?.let { Opened(it, openLocalApi(it)) }?.also { opened = it }
        } catch (e: ApiException) {
            return refused(e.message)
        } ?: return refused(APP_IS_OFF)
        return answer(tool, now.tools, arguments, now.path.fileName.toString(), now.local.activityLog::append)
    }

    @Synchronized
    override fun close() {
        opened?.local?.close()
        opened = null
    }

    private fun refused(message: String) = CallToolResult(content = listOf(TextContent(message)), isError = true)
}
