package com.example.pclectmng.occupy.ui.mcp

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.pclectmng.occupy.DTO.AiSwitchState
import com.example.pclectmng.occupy.DTO.McpActivityDTO
import com.example.pclectmng.occupy.DTO.McpOutcome
import com.example.pclectmng.occupy.api.AiAnswer
import com.example.pclectmng.occupy.api.AiBreaker
import com.example.pclectmng.occupy.api.AiRequest
import com.example.pclectmng.occupy.api.AiRequests
import com.example.pclectmng.occupy.model.RoomUsageId
import java.util.concurrent.Executor

/** 열린 파일의 AI 요청과 차단 상태. 등록 결과가 기록 파일에도 들어와도 한 번만 알린다. */
internal class AiInbox(
    private val readMcpActivities: () -> List<McpActivityDTO>?,
    private val aiRequests: AiRequests?,
    private val aiSwitch: AiBreaker?,
    private val worker: Executor?,
    private val onDiscard: () -> Unit,
    private val onError: (String) -> Unit,
) {
    /** MCP로 수행된 동작(오래된 것부터) */
    var mcpActivities by mutableStateOf(runCatching(readMcpActivities).getOrNull().orEmpty())
        private set

    /** 새로 등록됐지만 아직 결과 창으로 알리지 않은 신청 */
    private var aiPending = emptyList<RoomUsageId>()

    /** 이 창에서 저장한 신청. 기록에서 다시 읽어도 한 번만 알린다. */
    private var aiSaved = emptySet<RoomUsageId>()

    /** 아직 처리하지 않은 등록 요청과, 이미 처리한 요청의 번호 */
    var waiting = emptyList<AiRequest>()
        private set
    private var aiAnswered = emptySet<String>()

    /**
     * AI 요청 차단 스위치의 상태. 스위치가 없는 화면(테스트 등)에서는 null이다.
     * 켜는 것은 [switchAi]로만 한다. 스위치의 파일이 화면 밖에서 지워져도 켜진 것으로 보지 않는다.
     */
    var aiSwitchState by mutableStateOf(aiSwitch?.let { runCatching(it::state).getOrDefault(AiSwitchState(on = false)) })
        private set

    internal class McpNews(val activities: List<McpActivityDTO>?, val requests: List<AiRequest>?, val switch: AiSwitchState? = null, val abnormal: String? = null)

    /** 등록 요청과 MCP 동작 기록을 읽는다. 파일을 읽으므로 화면 스레드 밖에서 부른다. 읽지 못하면 다음 차례에 다시 읽는다. */
    internal fun pollMcp() = McpNews(
        runCatching(readMcpActivities).getOrNull(), runCatching { aiRequests?.waiting() }.getOrNull(),
        runCatching { aiSwitch?.state() }.getOrNull(), runCatching { aiRequests?.abnormal() }.getOrNull(),
    )

    /** 스위치를 사용자가 직접 켜거나 끈다. 끄면 기다리던 등록 요청을 버린다. */
    fun switchAi(on: Boolean) {
        val switch = aiSwitch ?: return
        try {
            if (on) switch.turnOn() else switch.turnOff(null)
            aiSwitchState = switch.state()
        } catch (e: java.io.IOException) {
            onError("AI 요청 차단 스위치의 상태를 저장하지 못했습니다. 다시 시도하세요. (${e.message})")
            return
        }
        if (!on) dropAiRequests()
    }

    /** 자동 차단 정책에 해당해 스위치가 꺼졌다. [state]는 꺼진 뒤의 상태이다. */
    private fun aiTripped(state: AiSwitchState) {
        aiSwitchState = state
        dropAiRequests()
        onError("비정상적인 AI 요청이 들어와 AI 요청 차단 스위치가 자동으로 꺼졌습니다. 까닭: ${state.reason ?: "확인할 수 없음"}. ‘AI 사용 등록’ 화면에서 내역을 확인한 뒤 스위치를 켜세요.")
    }

    /** 기다리던 등록 요청을 버리고 확인하는 창을 닫는다. 저장하는 중인 한 건은 끝까지 저장된다. */
    private fun dropAiRequests() {
        waiting = emptyList()
        onDiscard()
        fun discard() {
            runCatching { aiRequests?.discardAll() }.onFailure { System.err.println("AI 요청을 버리지 못함: $it") }
        }
        worker?.execute(::discard) ?: discard()
    }

    /** 스위치의 파일과 들어온 요청을 보고 스위치의 상태를 맞춘다. 꺼져 있으면 true */
    private fun aiIsOff(news: McpNews): Boolean {
        val switch = aiSwitch ?: return false
        val mine = aiSwitchState ?: return false
        val file = news.switch
        if (mine.on && file != null && !file.on) aiTripped(file)
        else if (mine.on && news.abnormal != null) {
            runCatching { switch.turnOff(news.abnormal) }.onFailure { System.err.println("AI 요청 자동 차단 상태를 저장하지 못함: $it") }
            aiTripped(runCatching(switch::state).getOrNull()?.takeIf { !it.on } ?: AiSwitchState(on = false, reason = news.abnormal))
        } else if (!mine.on) {
            // 화면에서 켜지 않았는데 파일이 지워졌으면 다시 적는다. 들어온 요청은 받지 않고 버린다.
            if (file?.on == true) {
                runCatching { switch.turnOff(mine.reason) }.onFailure { System.err.println("AI 요청 차단 상태를 복구하지 못함: $it") }
            }
            if (news.requests?.isNotEmpty() == true) dropAiRequests()
        }
        return aiSwitchState?.on == false
    }

    /** 새 요청이 한 차례 더 들어오지 않았을 때만 확인 창을 열 수 있다. */
    fun receive(news: McpNews): Boolean {
        val off = aiIsOff(news)
        val before = waiting
        if (news.requests != null && !off) waiting = news.requests.filter { it.id !in aiAnswered }
        if (news.activities != null) {
            // 기록 파일을 지워 새로 시작했으면 지금 있는 것이 모두 새 기록이다.
            val known = mcpActivities.size.takeIf { news.activities.take(it) == mcpActivities } ?: 0
            aiPending += news.activities.drop(known).filter { it.outcome == McpOutcome.REGISTERED }.mapNotNull { it.usageId }.filter { it !in aiSaved }
            mcpActivities = news.activities
        }
        return waiting == before
    }

    fun markAnswered(request: AiRequest) {
        aiAnswered += request.id
    }

    fun registered(ids: List<RoomUsageId>) {
        aiSaved += ids
        aiPending += ids
    }

    fun takePending(): List<RoomUsageId> = aiPending.also { aiPending = emptyList() }

    internal fun answerAiRequest(request: AiRequest, answer: AiAnswer) {
        markAnswered(request)
        worker?.execute { tellAi(request, answer) } ?: tellAi(request, answer)
    }

    fun tellAi(request: AiRequest, answer: AiAnswer) {
        runCatching { aiRequests?.answer(request, answer) }.onFailure { System.err.println("등록 요청의 결과를 AI에 알리지 못함: $it") }
    }
}
