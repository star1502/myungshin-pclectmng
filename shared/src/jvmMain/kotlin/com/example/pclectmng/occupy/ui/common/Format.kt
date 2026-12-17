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

/** 매주 월·수 */
fun weekly(days: Collection<DayOfWeek>) = "매주 " + days.sorted().joinToString("·") { dayName(it) }

/** 일정(반복 규칙) 한 줄: 매주 화·목 12:00–13:15 또는 12월 16일 (수) 10:30–12:00 */
fun RoomOccupancyDTO.ruleLabel(): String =
    if (startDate == endDate) "${startDate.label()} ${timeRange(startTime, endTime)}"
    else "${weekly(days)} ${timeRange(startTime, endTime)}"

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

/**
 * [date] 가 정규학기 몇 주차인지. 정규학기 밖이면 null.
 * 주차는 달력의 주(월~일)가 아니라 개강일부터 7일씩 센다 — 개강이 수요일이면 1주차는 수요일 ~ 다음 주 화요일.
 */
fun weekOfTerm(s: SemesterDTO, date: LocalDate): Int? =
    if (date in s.regularStartDate..s.regularEndDate) s.regularStartDate.daysUntil(date) / 7 + 1 else null

fun termLabel(s: SemesterDTO?, date: LocalDate): String {
    if (s == null) return "학기 밖"
    return "${s.name} · ${weekOfTerm(s, date)?.let { "${it}주차" } ?: termKind(s, date)}"
}

/**
 * 여러 날(주간표에 보이는 날들)의 기간 표시. 주간표는 월요일부터라 개강 요일이 월요일이 아니면
 * 한 주에 두 주차가 걸친다: 2026-2 · 15–16주차. 정규학기 뒤 계절학기·방학이 섞이면 함께 적는다: 2026-2 · 16주차 · 계절학기.
 * 학기가 둘 걸치면 더 많은 날이 속한 학기로 적는다.
 */
fun termLabel(semesters: List<SemesterDTO>, days: List<LocalDate>): String {
    val s = days.mapNotNull { semesterOf(semesters, it) }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
        ?: return "학기 밖"
    val inTerm = days.filter { semesterOf(semesters, it) == s }
    val weeks = inTerm.mapNotNull { weekOfTerm(s, it) }.distinct().sorted()
    val parts = listOfNotNull(
        when (weeks.size) {
            0 -> null
            1 -> "${weeks.single()}주차"
            else -> "${weeks.first()}–${weeks.last()}주차"
        },
    ) + inTerm.filter { weekOfTerm(s, it) == null }.map { termKind(s, it) }.distinct()
    return "${s.name} · ${parts.joinToString(" · ")}"
}

/**
 * 미니 달력 한 줄(일~토)의 학기 주차 표시: 정규학기면 `14`, 계절학기면 `계절1`, 그 밖이면 빈 글자.
 * 줄의 월요일(없으면 그 줄의 다른 날)을 기준으로 센다.
 */
fun weekLabel(semesters: List<SemesterDTO>, row: List<LocalDate>): String {
    val order = row.sortedBy { if (it.dayOfWeek == DayOfWeek.SUNDAY) 7 else it.dayOfWeek.isoDayNumber }
    for (d in order) {
        val s = semesterOf(semesters, d) ?: continue
        weekOfTerm(s, d)?.let { return "$it" }
        if (d in s.seasonalStartDate..s.seasonalEndDate) return "계절${s.seasonalStartDate.daysUntil(d) / 7 + 1}"
    }
    return ""
}

/** 학기 이름 "2026-2" 를 화면 표기 "2026학년도 2학기" 로. 다른 꼴의 이름은 그대로. */
fun semesterTitle(name: String): String = semesterParts(name)?.let { (y, t) -> "${y}학년도 $t" } ?: name

/** "2026-2" → ("2026", "2학기"). 학년도와 학기로 나눌 수 없으면 null */
fun semesterParts(name: String): Pair<String, String>? {
    Regex("""^(\d{4})\s*-\s*(\d)$""").find(name.trim())?.let { return it.groupValues[1] to "${it.groupValues[2]}학기" }
    Regex("""^(\d{4})학년도\s*(.+)$""").find(name.trim())?.let { return it.groupValues[1] to it.groupValues[2].trim() }
    return null
}

/** 12월 22일–24일 / 12월 30일–1월 2일 (붙여 쓰는 짧은 기간) */
fun shortSpan(from: LocalDate, to: LocalDate): String = when {
    from == to -> from.short()
    from.year == to.year && from.month == to.month -> "${from.short()}–${to.day}일"
    else -> "${from.short()}–${to.short()}"
}

fun termKind(s: SemesterDTO?, date: LocalDate): String = when {
    s == null -> "학기 밖"
    date in s.regularStartDate..s.regularEndDate -> "정규학기"
    date in s.seasonalStartDate..s.seasonalEndDate -> "계절학기"
    date in s.vacationStartDate..s.vacationEndDate -> "방학"
    else -> "학기 사이"
}

fun dates(from: LocalDate, to: LocalDate): List<LocalDate> =
    generateSequence(from) { it.plus(1, DateTimeUnit.DAY) }.takeWhile { it <= to }.toList()

// 사용 유형 코딩 — 정규 외·외부 대여는 같은 색, 확정 전이면 예약 색(연한 파랑), 사용 블락은 실습실 엑셀의 '예약불가' 분홍

enum class Kind(val tag: String, val prefix: String) {
    Regular("정규수업", ""),
    Exam("시험 대여", "시험 · "),
    NonRegular("정규 외", "정규 외 · "),
    External("외부 대여", "외부 · "),
    Reserved("대여 예약", "예약 · "),
    Block("대여불가", "대여불가 · "),
}

fun kindOf(type: UsageType, pending: Boolean): Kind = when {
    pending -> Kind.Reserved
    type == UsageType.REGULAR_CLASS -> Kind.Regular
    type == UsageType.EXAM_RENTAL -> Kind.Exam
    type == UsageType.NON_REGULAR_CLASS -> Kind.NonRegular
    type == UsageType.EXTERNAL_RENTAL -> Kind.External
    else -> Kind.Block
}

/** 월 보기에 나오는 대여 일정 — 정규수업과 사용 블락은 빼고 정규 외·시험 대여·외부 대여·대여 예약만 */
val Kind.isRental: Boolean get() = this == Kind.Exam || this == Kind.NonRegular || this == Kind.External || this == Kind.Reserved

/** 유형 바탕·글자(= 세로 막대)·인쇄 테두리·고를 때 채우는 진한 색 */
data class KindColors(
    val bg: androidx.compose.ui.graphics.Color,
    val fg: androidx.compose.ui.graphics.Color,
    val line: androidx.compose.ui.graphics.Color,
    val strong: androidx.compose.ui.graphics.Color,
)

fun MSPalette.of(kind: Kind): KindColors = when (kind) {
    Kind.Regular -> KindColors(catRegularBg, catRegularFg, catRegularLine, catRegularStrong)
    Kind.Exam -> KindColors(catExamBg, catExamFg, catExamLine, catExamStrong)
    Kind.NonRegular, Kind.External -> KindColors(catRentalBg, catRentalFg, catRentalLine, catRentalStrong)
    Kind.Reserved -> KindColors(catReservedBg, catReservedFg, catReservedLine, catReservedStrong)
    Kind.Block -> KindColors(catBlockBg, catBlockFg, catBlockLine, catBlockStrong)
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
