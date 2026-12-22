package com.example.pclectmng.occupy.mcp

import com.example.pclectmng.occupy.api.AiLimits
import com.example.pclectmng.occupy.format.parseTime
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull

/**
 * 도구의 인자가 잘못됐다. [message]는 AI에 그대로 전달된다.
 * [wrongFormat]이면 AI에서 인자의 이름이나 형식을 틀린 것이어서, 앱의 내역에는 인자 이름이 든 문장 대신 쉬운 말로 보인다.
 */
class BadArgument(override val message: String, val wrongFormat: Boolean = false) : RuntimeException(message)

internal fun bad(message: String): Nothing = throw BadArgument(message)

/**
 * 자동 차단 정책([AiLimits])에 해당하는 비정상적인 요청. 이 요청이 들어오면 AI 요청 차단 스위치가 꺼진다.
 * [message]는 꺼진 까닭으로 앱 화면에 보인다.
 */
class AbnormalRequest(override val message: String) : RuntimeException(message)

internal fun abnormal(reason: String): Nothing = throw AbnormalRequest(reason)

internal fun badFormat(message: String): Nothing = throw BadArgument(message, wrongFormat = true)

/**
 * 도구 인자를 읽는다. 잘못된 값은 버리거나 고쳐 읽지 않고 거절한다.
 * [known]에 없는 이름도 거절한다. 이름이 틀린 값이 조용히 빠진 채 등록되지 않게 한다.
 */
internal class Arguments(private val json: JsonObject, private val known: Set<String>, private val where: String = "") {
    init {
        (json.keys - known).firstOrNull()?.let { badFormat("${where}알 수 없는 인자입니다: $it. 쓸 수 있는 인자: ${known.joinToString()}") }
    }

    private fun value(key: String): JsonElement? = json[key]?.takeUnless { it is JsonNull }

    fun has(key: String) = value(key) != null

    fun textOrNull(key: String): String? = value(key)?.let { text(it, key) }?.trim()?.ifEmpty { null }

    fun text(key: String): String = textOrNull(key) ?: missing(key)

    fun int(key: String): Int? = value(key)?.let { (it as? JsonPrimitive)?.takeUnless { p -> p.isString }?.intOrNull ?: badFormat("$where${key}에는 정수를 넣으세요.") }

    fun boolean(key: String): Boolean =
        (value(key) ?: missing(key)).let { (it as? JsonPrimitive)?.takeUnless { p -> p.isString }?.booleanOrNull ?: badFormat("$where${key}에는 true나 false를 넣으세요.") }

    fun ints(key: String): List<Int> = array(key).map { (it as? JsonPrimitive)?.takeUnless { p -> p.isString }?.intOrNull ?: badFormat("$where${key}에는 정수를 넣으세요.") }

    fun texts(key: String): List<String> = array(key).map { text(it, key).trim() }

    fun objects(key: String, known: Set<String>): List<Arguments> = array(key).mapIndexed { i, e ->
        Arguments(e as? JsonObject ?: badFormat("$where${key}의 항목은 객체여야 합니다."), known, "$where$key ${i + 1}번째: ")
    }

    fun dateOrNull(key: String): LocalDate? = textOrNull(key)?.let { date(it, key) }

    fun date(key: String): LocalDate = date(text(key), key)

    fun dates(key: String): List<LocalDate> = texts(key).map { date(it, key) }

    fun time(key: String): LocalTime = parseTime(text(key)) ?: badFormat("$where${key}의 시각을 읽을 수 없습니다. 예: 09:00")

    fun days(key: String): Set<DayOfWeek> = texts(key).map { name ->
        DAY_NAMES.indexOf(name).takeIf { it >= 0 }?.let { DayOfWeek.entries[it] } ?: badFormat("$where${key}에는 월, 화, 수, 목, 금, 토, 일 중에서 넣으세요: $name")
    }.toSet()

    private fun date(text: String, key: String): LocalDate =
        runCatching { LocalDate.parse(text) }.getOrNull() ?: badFormat("$where${key}의 날짜를 읽을 수 없습니다: $text. 예: 2026-09-01")

    private fun array(key: String): List<JsonElement> = value(key)?.let { it as? JsonArray ?: badFormat("$where${key}에는 배열을 넣으세요.") }.orEmpty()

    private fun text(e: JsonElement, key: String): String {
        val text = (e as? JsonPrimitive)?.takeIf { it.isString }?.content ?: badFormat("$where${key}에는 문자열을 넣으세요.")
        if (text.length > AiLimits.MAX_TEXT) abnormal(AiLimits.TEXT)
        return text
    }

    private fun missing(key: String): Nothing = badFormat("$where${key} 값이 필요합니다.")
}

internal val DAY_NAMES = listOf("월", "화", "수", "목", "금", "토", "일")
