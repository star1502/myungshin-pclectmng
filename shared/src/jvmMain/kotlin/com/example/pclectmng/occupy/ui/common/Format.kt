package com.example.pclectmng.occupy.ui.common

import com.example.pclectmng.occupy.DTO.RoomOccupancyDTO
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.db.entity.UsageType
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.daysUntil
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.datetime.toKotlinLocalDate
import kotlinx.datetime.toKotlinLocalTime

// 날짜·시간 표기 — 디자인 시스템 "숫자·날짜" 규칙

fun today(): LocalDate = java.time.LocalDate.now().toKotlinLocalDate()
fun nowTime(): LocalTime = java.time.LocalTime.now().withSecond(0).withNano(0).toKotlinLocalTime()

fun dayName(d: DayOfWeek): String = "월화수목금토일"[d.isoDayNumber - 1].toString()

/** 12월 16일 (수) — 올해가 아니면 2027년 3월 2일 (화) */
fun LocalDate.label(): String =
    (if (year == today().year) "" else "${year}년 ") + "${month.number}월 ${day}일 (${dayName(dayOfWeek)})"

/** 12월 16일 — 올해가 아니면 연도 포함 */
fun LocalDate.short(): String = (if (year == today().year) "" else "${year}년 ") + "${month.number}월 ${day}일"

/** 9월 1일 – 12월 19일 */
fun period(from: LocalDate, to: LocalDate): String = if (from == to) from.short() else "${from.short()} – ${to.short()}"

fun LocalTime.hm(): String = "%02d:%02d".format(hour, minute)
fun timeRange(from: LocalTime, to: LocalTime) = "${from.hm()}–${to.hm()}"

/** 입력란에 보여 주는 날짜: 2026. 9. 1. */
fun LocalDate.input(): String = "$year. ${month.number}. $day."

/** 2026-09-01, 2026. 9. 1., 2026/9/1 모두 받는다. */
fun parseDate(text: String): LocalDate? {
    val n = Regex("\\d+").findAll(text).map { it.value.toInt() }.toList()
    if (n.size != 3) return null
    return runCatching { LocalDate(n[0], n[1], n[2]) }.getOrNull()
}

/** 10:30, 1030, 9:00 을 받는다. */
fun parseTime(text: String): LocalTime? {
    val digits = text.filter { it.isDigit() }
    val (h, m) = when {
        ':' in text -> text.split(':').let { it[0].trim().toIntOrNull() to it.getOrNull(1)?.trim()?.toIntOrNull() }
        digits.length == 4 -> digits.take(2).toInt() to digits.drop(2).toInt()
        digits.length in 1..2 -> digits.toInt() to 0
        else -> null to null
    }
    if (h == null || m == null || h !in 0..23 || m !in 0..59) return null
    return LocalTime(h, m)
}

/** 매주 월·수 */
fun weekly(days: Collection<DayOfWeek>) = "매주 " + days.sorted().joinToString("·") { dayName(it) }

/** 일정(반복 규칙) 한 줄: 매주 월 10:30–11:45 또는 12월 16일 (수) 10:30–12:00 */
fun RoomOccupancyDTO.ruleLabel(): String =
    if (startDate == endDate) "${startDate.label()} ${timeRange(startTime, endTime)}"
    else "${weekly(listOf(dayOfWeek))} ${timeRange(startTime, endTime)}"

/** 연락처는 보여 줄 때만 02-710-9312, 010-1234-5678 꼴로 맞춘다. */
fun phone(raw: String?): String {
    if (raw == null) return "—"
    val d = raw.filter { it.isDigit() }
    return when {
        d.length == 4 -> "내선 $d"
        d.startsWith("02") && d.length == 9 -> "${d.take(2)}-${d.substring(2, 5)}-${d.takeLast(4)}"
        d.startsWith("02") && d.length == 10 -> "${d.take(2)}-${d.substring(2, 6)}-${d.takeLast(4)}"
        d.length == 10 -> "${d.take(3)}-${d.substring(3, 6)}-${d.takeLast(4)}"
        d.length == 11 -> "${d.take(3)}-${d.substring(3, 7)}-${d.takeLast(4)}"
        else -> raw
    }
}

fun LocalDate.mondayOfWeek(): LocalDate = minus(dayOfWeek.isoDayNumber - 1, DateTimeUnit.DAY)

/** 학기 안의 기간 표시: 2026학년도 2학기 · 16주차 / 계절학기 / 방학 */
fun semesterOf(semesters: List<SemesterDTO>, date: LocalDate): SemesterDTO? = semesters.firstOrNull {
    date in it.regularStartDate..it.vacationEndDate
}

fun termLabel(s: SemesterDTO?, date: LocalDate): String {
    if (s == null) return "학기 밖"
    return when {
        date in s.regularStartDate..s.regularEndDate ->
            "${s.name} · ${s.regularStartDate.mondayOfWeek().daysUntil(date) / 7 + 1}주차"
        date in s.seasonalStartDate..s.seasonalEndDate -> "${s.name} · 계절학기"
        else -> "${s.name} · 방학"
    }
}

fun termKind(s: SemesterDTO?, date: LocalDate): String = when {
    s == null -> "학기 밖"
    date in s.regularStartDate..s.regularEndDate -> "정규학기"
    date in s.seasonalStartDate..s.seasonalEndDate -> "계절학기"
    else -> "방학"
}

fun dates(from: LocalDate, to: LocalDate): List<LocalDate> =
    generateSequence(from) { it.plus(1, DateTimeUnit.DAY) }.takeWhile { it <= to }.toList()

// 사용 유형 코딩 — 정규 외·외부 대여는 같은 색, 확정 전이면 예약 색, 사용 블락은 막힘을 뜻하는 진한 회색

enum class Kind(val tag: String, val prefix: String) {
    Regular("정규수업", ""),
    Exam("시험 대여", "시험 · "),
    NonRegular("정규 외", "정규 외 · "),
    External("외부 대여", "외부 · "),
    Reserved("대여 예약", "예약 · "),
    Block("사용 블락", "블락 · "),
}

fun kindOf(type: UsageType, pending: Boolean): Kind = when {
    pending -> Kind.Reserved
    type == UsageType.REGULAR_CLASS -> Kind.Regular
    type == UsageType.EXAM_RENTAL -> Kind.Exam
    type == UsageType.NON_REGULAR_CLASS -> Kind.NonRegular
    type == UsageType.EXTERNAL_RENTAL -> Kind.External
    else -> Kind.Block
}

data class KindColors(val bg: androidx.compose.ui.graphics.Color, val fg: androidx.compose.ui.graphics.Color, val line: androidx.compose.ui.graphics.Color)

fun CrPalette.of(kind: Kind): KindColors = when (kind) {
    Kind.Regular -> KindColors(catRegularBg, catRegularFg, catRegularLine)
    Kind.Exam -> KindColors(catExamBg, catExamFg, catExamLine)
    Kind.NonRegular, Kind.External -> KindColors(catRentalBg, catRentalFg, catRentalLine)
    Kind.Reserved -> KindColors(catReservedBg, catReservedFg, catReservedLine)
    Kind.Block -> KindColors(catBlockBg, catBlockFg, catBlockLine)
}

// 조사 — 받침에 따라 이/가, 을/를, 로/으로를 고른다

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

/** ‘이름’과 — 따옴표로 묶고 조사를 붙인다. */
fun quoted(word: String, withBatchim: String, without: String): String =
    "‘$word’" + withJosa(word, withBatchim, without).removePrefix(word)

/** 로/으로: 받침이 없거나 ㄹ 받침이면 ‘로’ */
fun withRo(word: String): String {
    val last = word.lastOrNull { it.isLetterOrDigit() } ?: return word + "로"
    val ro = when (last) {
        in '가'..'힣' -> (last - '가') % 28 == 0 || (last - '가') % 28 == 8
        in '0'..'9' -> last in "1789"
        else -> true
    }
    return word + if (ro) "로" else "으로"
}
