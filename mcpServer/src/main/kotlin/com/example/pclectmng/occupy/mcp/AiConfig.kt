package com.example.pclectmng.occupy.mcp

import com.example.pclectmng.occupy.DTO.AiConnectionState
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** 형식을 알 수 없어 고치면 안 되는 설정 */
internal class UnknownConfig(message: String) : Exception(message)

/** AI 앱의 설정 파일 내용. 우리 항목([SERVER_NAME]) 말고는 바꾸지 않는다. */
internal sealed interface AiConfig {
    fun state(command: List<String>): AiConnectionState
    fun connected(command: List<String>): String
    fun disconnected(): String
}

/** Claude와 Antigravity의 설정: `{"mcpServers": {"이름": {"command": …, "args": […]}}}` */
internal class JsonConfig(text: String) : AiConfig {
    private val root = if (text.isBlank()) JsonObject(emptyMap()) else try {
        Json.parseToJsonElement(text).asObject()
    } catch (e: SerializationException) {
        throw UnknownConfig(e.message.orEmpty())
    }
    private val servers = root[SERVERS]?.asObject() ?: JsonObject(emptyMap())

    override fun state(command: List<String>): AiConnectionState {
        val ours = servers[SERVER_NAME]?.asObject() ?: return AiConnectionState.DISCONNECTED
        val same = entry(command).all { (key, value) -> ours[key] == value }
        return if (same && ours[DISABLED] != JsonPrimitive(true)) AiConnectionState.CONNECTED else AiConnectionState.OUTDATED
    }

    override fun connected(command: List<String>) =
        withServers(servers + (SERVER_NAME to JsonObject(servers[SERVER_NAME]?.asObject().orEmpty() - DISABLED + entry(command))))

    override fun disconnected() = withServers(servers - SERVER_NAME)

    private fun entry(command: List<String>) = mapOf("command" to JsonPrimitive(command.first()), "args" to JsonArray(command.drop(1).map(::JsonPrimitive)))

    private fun withServers(servers: Map<String, JsonElement>) = pretty.encodeToString(JsonElement.serializer(), JsonObject(root + (SERVERS to JsonObject(servers)))) + "\n"

    private fun JsonElement.asObject() = this as? JsonObject ?: throw UnknownConfig("JSON 객체가 아님")

    private companion object {
        const val SERVERS = "mcpServers"
        const val DISABLED = "disabled"

        @OptIn(ExperimentalSerializationApi::class)
        val pretty = Json { prettyPrint = true; prettyPrintIndent = "  " }
    }
}

/**
 * ChatGPT의 설정: `[mcp_servers.이름]` 표. 사용자의 주석과 순서가 남도록 전체를 다시 쓰지 않고 우리 표의 줄만 바꾼다.
 * 같은 뜻의 다른 표기(`mcp_servers = {…}` 등)로 적혀 있으면 겹쳐 적을 수 있으므로 고치지 않는다.
 */
internal class TomlConfig(text: String) : AiConfig {
    private val newline = if ("\r\n" in text) "\r\n" else "\n"
    private val lines = text.removeSuffix("\n").removeSuffix("\r").let { if (it.isEmpty()) emptyList() else it.split(Regex("\r?\n")) }

    init {
        lines.find { OTHER_NOTATION.containsMatchIn(it) }?.let { throw UnknownConfig("다른 표기: $it") }
    }

    override fun state(command: List<String>): AiConnectionState {
        val ours = tables { it == TABLE }.firstOrNull()?.let { range -> lines.slice(range).map { it.packed() } } ?: return AiConnectionState.DISCONNECTED
        val body = ours.joinToString("")
        val same = entry(command).drop(1).take(2).all { it.packed() in body }
        return if (same && "enabled=false" !in ours) AiConnectionState.CONNECTED else AiConnectionState.OUTDATED
    }

    override fun connected(command: List<String>): String {
        val old = tables { it == TABLE }.firstOrNull()
        return if (old != null) joined(lines.take(old.first) + entry(command) + lines.drop(old.last + 1))
        else joined(lines + listOf("").filter { lines.isNotEmpty() && lines.last().isNotBlank() } + entry(command))
    }

    /** 도구별 허용 여부처럼 우리 표에 딸린 표(`[mcp_servers.이름.…]`)도 함께 지운다. */
    override fun disconnected(): String {
        val ours = tables { it == TABLE || it.startsWith("$TABLE.") }.flatten().toSet()
        return joined(lines.filterIndexed { i, _ -> i !in ours })
    }

    /** 이름이 [wanted]에 맞는 표들의 줄 범위. 다음 표 앞의 빈 줄과 주석은 다음 표의 것으로 본다. */
    private fun tables(wanted: (String) -> Boolean): List<IntRange> {
        val headers = lines.indices.filter { HEADER.containsMatchIn(lines[it]) }
        return headers.mapIndexedNotNull { i, start ->
            if (!wanted(HEADER.find(lines[start])!!.groupValues[1].filterNot { it.isWhitespace() || it == '"' || it == '\'' })) return@mapIndexedNotNull null
            var end = (headers.getOrNull(i + 1) ?: lines.size) - 1
            while (end > start && lines[end].trim().let { it.isEmpty() || it.startsWith("#") }) end--
            start..end
        }
    }

    // JSON의 문자열 표기는 TOML의 기본 문자열로도 읽힌다. 처음 실행할 때 느린 PC를 위해 기다리는 시간을 기본 10초보다 늘린다.
    private fun entry(command: List<String>) = listOf(
        "[$TABLE]",
        "command = ${JsonPrimitive(command.first())}",
        "args = [${command.drop(1).joinToString(", ") { JsonPrimitive(it).toString() }}]",
        "startup_timeout_sec = 30",
    )

    private fun joined(lines: List<String>) = lines.joinToString(newline).let { if (it.isEmpty()) "" else it + newline }

    private fun String.packed() = filterNot { it.isWhitespace() }.replace(",]", "]")

    private companion object {
        const val TABLE = "mcp_servers.$SERVER_NAME"
        val HEADER = Regex("""^\s*\[\[?([^\[\]]+)]""")
        val OTHER_NOTATION = Regex("""^\s*(["']?mcp_servers["']?\s*[=.]|["']?$SERVER_NAME["']?\s*[=.])""")
    }
}
