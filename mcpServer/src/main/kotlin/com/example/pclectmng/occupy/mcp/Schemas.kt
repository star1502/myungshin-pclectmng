package com.example.pclectmng.occupy.mcp

import com.example.pclectmng.occupy.model.UsageType
import io.modelcontextprotocol.kotlin.sdk.types.ToolSchema
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

// 도구 인자의 JSON Schema를 짧게 적는 함수들

internal fun schema(vararg properties: Pair<String, JsonObject>, required: List<String> = emptyList()) =
    ToolSchema(properties = JsonObject(properties.toMap()), required = required)

internal fun text(description: String) = typed("string", description)

internal fun int(description: String) = typed("integer", description)

internal fun choice(values: List<String>) = buildJsonObject {
    put("type", "string")
    putJsonArray("enum") { values.forEach { add(it) } }
}

internal fun list(item: JsonObject, description: String? = null) = buildJsonObject {
    put("type", "array")
    description?.let { put("description", it) }
    put("items", item)
}

private fun typed(type: String, description: String) = buildJsonObject {
    put("type", type)
    put("description", description)
}

private fun obj(vararg properties: Pair<String, JsonObject>) = buildJsonObject {
    put("type", "object")
    put("properties", JsonObject(properties.toMap()))
    putJsonArray("required") { properties.forEach { add(it.first) } }
}

internal val DAYS = list(choice(DAY_NAMES), "반복 요일")

internal fun bookingSchema() = schema(
    "type" to choice(UsageType.entries.map { it.label }),
    "pending" to typed("boolean", "확정 전 예약이면 true, 확정된 사용이면 false. 분명하지 않으면 사용자에게 묻는다."),
    "semester" to text("학기 이름. 예: 2026-2"),
    "name" to text("사용 이름(과목명과 분반, 행사명 등)"),
    "user" to text("사용자(담당 교수 등 실제로 쓰는 사람)"),
    "headcount" to int("사용 인원. 정해지지 않았으면 뺀다."),
    "applicant" to text("신청서 작성자. 사용자와 다를 때만"),
    "department" to text("사용 부서"),
    "contact" to text("연락처"),
    "memo" to text("메모"),
    "applied_on" to text("신청일 YYYY-MM-DD. 없으면 오늘"),
    "programs" to list(text("프로그램 이름"), "필요한 프로그램"),
    "weekly" to list(
        obj(
            "from" to text("시작일 YYYY-MM-DD"), "to" to text("종료일 YYYY-MM-DD"), "days" to DAYS,
            "start" to text("시작 시각 HH:MM"), "end" to text("종료 시각 HH:MM"),
            "rooms" to list(text("강의실 이름"), "모두 함께 쓰는 강의실"),
        ),
        "매주 반복 일정",
    ),
    "dates" to list(
        obj("date" to text("YYYY-MM-DD"), "start" to text("시작 시각 HH:MM"), "end" to text("종료 시각 HH:MM"), "room" to text("강의실 이름")),
        "날짜 지정 일정",
    ),
    required = listOf("type", "pending", "semester", "name", "user"),
)
