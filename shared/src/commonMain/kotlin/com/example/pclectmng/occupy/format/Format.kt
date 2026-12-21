package com.example.pclectmng.occupy.format

import kotlin.math.abs
import kotlin.time.Clock
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number
import kotlinx.datetime.todayIn

// 화면과 입력 확인(등록 양식 등)이 함께 쓰는 날짜·시간 표기와 입력 해석(디자인 시스템 "숫자·날짜" 규칙).
// Compose에 의존하지 않는다. 화면 전용 표기는 ui/common/Format.kt에 있다.

fun today(): LocalDate = Clock.System.todayIn(TimeZone.currentSystemDefault())

fun dayName(d: DayOfWeek): String = "월화수목금토일"[d.isoDayNumber - 1].toString()

/** 12월 16일 (수). 올해가 아니면 2027년 3월 2일 (화) */
fun LocalDate.label(): String =
    (if (year == today().year) "" else "${year}년 ") + "${month.number}월 ${day}일 (${dayName(dayOfWeek)})"

/** 12월 16일. 올해가 아니면 연도 포함 */
fun LocalDate.short(): String = (if (year == today().year) "" else "${year}년 ") + "${month.number}월 ${day}일"

/** 9월 1일 – 12월 19일 */
fun period(from: LocalDate, to: LocalDate): String = if (from == to) from.short() else "${from.short()} – ${to.short()}"

fun LocalTime.hm(): String = "${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"

/** 2026-09-01, 2026. 9. 1., 2026/9/1 모두 받는다. */
fun parseDate(text: String): LocalDate? {
    val n = Regex("\\d+").findAll(text).map { it.value.toIntOrNull() ?: -1 }.toList()
    if (n.size != 3 || n[0] !in 1..9999) return null
    return runCatching { LocalDate(n[0], n[1], n[2]) }.getOrNull()
}

/** 쉼표·공백 등으로 구분한 날짜를 빠짐없이 읽는다. 연도가 없으면 선택한 학기의 가운데에 가까운 해를 쓴다. */
private val dateToken = Regex("""(?:(\d{4})\s*[-./년]\s*)?(\d{1,2})\s*[-./월]\s*(\d{1,2})(?:일|\.)?(?=$|[\s,;])""")
private val dateSeparator = Regex("""[\s,;]+""")

fun parseDates(text: String, near: LocalDate): List<LocalDate>? {
    val out = mutableSetOf<LocalDate>()
    var index = 0
    while (index < text.length) {
        index = dateSeparator.matchAt(text, index)?.range?.last?.plus(1) ?: index
        if (index == text.length) break
        val token = dateToken.matchAt(text, index) ?: return null
        val (year, month, day) = token.destructured
        val m = month.toInt()
        val d = day.toInt()
        val y = if (year.isNotEmpty()) year.toInt() else {
            // 먼저 정한 해에서 날짜가 유효해야 한다. 2/29를 인접한 윤년으로 넘기지 않는다.
            if (m !in 1..12) return null
            (near.year - 1..near.year + 1).minBy { candidate ->
                abs(LocalDate(candidate, m, 1).toEpochDays() + d - 1 - near.toEpochDays())
            }
        }
        if (y !in 1..9999) return null
        out += runCatching { LocalDate(y, m, d) }.getOrNull() ?: return null
        index = token.range.last + 1
    }
    return out.sorted().ifEmpty { null }
}

/** 10:30, 1030, 9:00을 받는다. */
fun parseTime(text: String): LocalTime? {
    val raw = text.trim()
    val (h, m) = when {
        raw.matches(Regex("[0-9]{1,2}:[0-9]{2}")) -> raw.substringBefore(':').toInt() to raw.substringAfter(':').toInt()
        raw.matches(Regex("[0-9]{4}")) -> raw.take(2).toInt() to raw.drop(2).toInt()
        raw.matches(Regex("[0-9]{1,2}")) -> raw.toInt() to 0
        else -> return null
    }
    if (h !in 0..23 || m !in 0..59) return null
    return LocalTime(h, m)
}

/** 받침에 따라 조사를 붙인다: withJosa("SPSS 29", "이", "가") */
fun withJosa(word: String, withBatchim: String, without: String): String {
    val last = word.lastOrNull { it.isLetterOrDigit() } ?: return word + without
    val batchim = when (last) {
        in '가'..'힣' -> (last - '가') % 28 != 0
        in '0'..'9' -> last in "0136789"
        else -> last.lowercaseChar() in "lmnr"
    }
    return word + if (batchim) withBatchim else without
}
