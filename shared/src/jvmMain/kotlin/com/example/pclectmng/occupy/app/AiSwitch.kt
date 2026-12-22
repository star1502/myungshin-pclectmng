package com.example.pclectmng.occupy.app

import com.example.pclectmng.occupy.DTO.AiSwitchState
import com.example.pclectmng.occupy.api.AiBreaker
import com.example.pclectmng.occupy.api.AiLimits
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import kotlin.time.Clock
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/**
 * AI 요청 차단 스위치(누전 차단기). 꺼져 있으면 MCP 서버에서는 조회를 포함한 모든 요청이 거절되고, 앱에서는 등록 요청을 받지 않는다.
 *
 *  - 상태는 사용자 폴더의 `.pclectmng/ai-switch-off`에 있다. 이 파일이 있으면 꺼진 것이다. 열어 둔 파일과 상관없이 이 PC의 이 계정에 하나다.
 *  - 끄는 것은 앱과 MCP 서버 양쪽에서 한다([AiLimits]의 자동 차단 정책). 켜는 것은 앱 화면에서 사용자가 직접 할 때만 한다.
 *  - 내용을 읽을 수 없는 파일도 꺼진 것으로 본다.
 */
class AiSwitch(private val file: Path = Path.of(System.getProperty("user.home"), ".pclectmng", "ai-switch-off")) : AiBreaker {

    override fun state(): AiSwitchState {
        if (!Files.exists(file)) return AiSwitchState(on = true)
        val lines = runCatching { Files.readString(file).split('\n', limit = 2) }.getOrDefault(emptyList())
        val at = lines.getOrNull(0)?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }
        return AiSwitchState(on = false, reason = lines.getOrNull(1)?.trim()?.ifEmpty { null }, at = at)
    }

    /** 끈다. 이미 꺼져 있으면 처음 꺼진 까닭과 시각을 그대로 둔다. */
    override fun turnOff(reason: String?) {
        if (Files.exists(file)) return
        Files.createDirectories(file.parent)
        // 읽는 쪽에서 쓰다 만 내용을 보지 않도록 다 적은 파일로 바꿔 놓는다.
        val draft = file.resolveSibling("${file.fileName}.${ProcessHandle.current().pid()}.tmp")
        val now = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
        Files.writeString(draft, "$now\n${reason.orEmpty().replace(Regex("[\\r\\n]+"), " ")}")
        Files.move(draft, file, REPLACE_EXISTING, ATOMIC_MOVE)
    }

    override fun turnOn() {
        Files.deleteIfExists(file)
    }
}
