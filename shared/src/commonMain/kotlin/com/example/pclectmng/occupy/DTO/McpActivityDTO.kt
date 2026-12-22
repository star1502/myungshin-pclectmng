package com.example.pclectmng.occupy.DTO

import com.example.pclectmng.occupy.model.RoomUsageId
import kotlinx.datetime.LocalDateTime

/** MCP 서버에서 처리한 요청 하나의 결과. [REGISTERED]만 데이터베이스를 바꾼 것이다. */
enum class McpOutcome(val label: String) {
    READ("조회"),
    REGISTERED("등록"),
    REJECTED("처리 실패"),

    /** 사용자가 앱에서 ‘등록 안 함’을 누름 */
    DECLINED("등록 안 함"),
}

/** MCP로 수행된 동작 하나. [tool]은 도구의 한국어 이름, [usageId]는 등록된 신청이다. */
data class McpActivityDTO(
    val at: LocalDateTime,
    val tool: String,
    val outcome: McpOutcome,
    val summary: String,
    val usageId: RoomUsageId? = null,
)
