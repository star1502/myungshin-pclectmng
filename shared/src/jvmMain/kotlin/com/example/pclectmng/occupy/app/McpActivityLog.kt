package com.example.pclectmng.occupy.app

import com.example.pclectmng.occupy.DTO.McpActivityDTO
import com.example.pclectmng.occupy.DTO.McpOutcome
import com.example.pclectmng.occupy.model.RoomUsageId
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption.APPEND
import java.nio.file.StandardOpenOption.CREATE
import kotlinx.datetime.LocalDateTime

/**
 * MCP 동작 기록. 데이터베이스 파일 옆의 `<파일 이름>.mcp.log`에 한 줄에 하나씩, 칸을 탭으로 나누어 적는다.
 * MCP 서버에서 적고 데스크톱 앱에서 읽는다. 등록은 저장이 끝난 뒤에 적으므로, 기록이 보이면 데이터베이스에서도 읽힌다.
 * 지워도 데이터베이스에는 영향이 없다.
 */
class McpActivityLog(database: Path) {
    private val file: Path = database.toAbsolutePath().let { it.resolveSibling("${it.fileName}.mcp.log") }
    private var readSize = 0L

    fun append(activity: McpActivityDTO) {
        val cells = with(activity) { listOf(at.toString(), outcome.name, usageId?.value?.toString().orEmpty(), tool, summary) }
        val line = cells.joinToString("\t") { it.replace(Regex("[\\t\\r\\n]+"), " ") } + "\n"
        Files.write(file, line.toByteArray(), CREATE, APPEND)
    }

    /** 모든 기록(적은 순서). 앞서 읽은 뒤로 파일이 그대로면 null */
    fun readIfChanged(): List<McpActivityDTO>? {
        val size = if (Files.exists(file)) Files.size(file) else 0L
        if (size == readSize) return null
        val text = if (size == 0L) "" else Files.readString(file)
        readSize = size
        // 줄바꿈까지 적히지 않은 마지막 줄은 적는 중인 것이다. 다 적히면 크기가 바뀌어 다시 읽는다.
        return text.substringBeforeLast('\n', "").lines().mapNotNull(::parse)
    }

    private fun parse(line: String): McpActivityDTO? = runCatching {
        val (at, outcome, usageId, tool, summary) = line.split('\t', limit = 5)
        McpActivityDTO(LocalDateTime.parse(at), tool, McpOutcome.valueOf(outcome), summary, usageId.toLongOrNull()?.let(::RoomUsageId))
    }.getOrNull()
}
