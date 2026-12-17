package com.example.pclectmng.occupy.format

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number
import kotlinx.datetime.toKotlinLocalDate

// 화면과 입력 확인(등록 양식 등)이 함께 쓰는 날짜·시간 표기와 입력 해석 — 디자인 시스템 "숫자·날짜" 규칙.
// Compose 에 기대지 않는다. 화면 전용 표기는 ui/common/Format.kt 에 있다.

fun today(): LocalDate = java.time.LocalDate.now().toKotlinLocalDate()

fun dayName(d: DayOfWeek): String = "월화수목금토일"[d.isoDayNumber - 1].toString()

/** 12월 16일 (수) — 올해가 아니면 2027년 3월 2일 (화) */
fun LocalDate.label(): String =
    (if (year == today().year) "" else "${year}년 ") + "${month.number}월 ${day}일 (${dayName(dayOfWeek)})"

/** 12월 16일 — 올해가 아니면 연도 포함 */
fun LocalDate.short(): String = (if (year == today().year) "" else "${year}년 ") + "${month.number}월 ${day}일"

/** 9월 1일 – 12월 19일 */
fun period(from: LocalDate, to: LocalDate): String = if (from == to) from.short() else "${from.short()} – ${to.short()}"

fun LocalTime.hm(): String = "%02d:%02d".format(hour, minute)

/** 2026-09-01, 2026. 9. 1., 2026/9/1 모두 받는다. */
fun parseDate(text: String): LocalDate? {
    val n = Regex("\\d+").findAll(text).map { it.value.toIntOrNull() ?: -1 }.toList()
    if (n.size != 3 || n[0] !in 1..9999) return null
    return runCatching { LocalDate(n[0], n[1], n[2]) }.getOrNull()
}

/** 10:30, 1030, 9:00 을 받는다. */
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
