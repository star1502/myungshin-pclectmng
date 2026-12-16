/*
 * DB 엔티티 공통 규칙
 *
 *  - 엔티티 1개 = 테이블 1행. 프로퍼티는 컬럼과 1:1로 대응한다 (snake_case ↔ camelCase).
 *  - 이름: 테이블 행은 끝에 Entity, 뷰(v_*) 행은 끝에 View 를 붙인다.
 *    예) classroom → ClassroomEntity, v_conflict → ConflictView. 파일 이름도 클래스 이름을 따른다.
 *  - ID 는 테이블마다 다른 value class(Ids.kt)다. 값이 0 인 ID 는 "아직 저장되지 않은 행"을 뜻하고,
 *    저장 후에는 DB가 부여한 id 를 가진 복사본을 사용한다.
 *  - 각 엔티티의 init 블록은 schema.sql 의 CHECK 제약과 같은 규칙을 검사한다.
 *    DB 에 가기 전에 잘못된 값을 걸러내기 위한 것이며, 최종 판단은 DB 제약/트리거가 한다.
 */
package com.example.pclectmng.occupy.db.entity

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.plus

/** [date] 당일 또는 그 이후에 처음 오는 [dayOfWeek] 날짜. */
fun firstOnOrAfter(date: LocalDate, dayOfWeek: DayOfWeek): LocalDate {
    val offset = (dayOfWeek.isoDayNumber - date.dayOfWeek.isoDayNumber + 7) % 7
    return date.plus(offset, DateTimeUnit.DAY)
}

/** [date] 당일 또는 그 이후에 처음 오는, [days] 중 한 요일의 날짜. */
fun firstOnOrAfter(date: LocalDate, days: Set<DayOfWeek>): LocalDate = days.minOf { firstOnOrAfter(date, it) }

/**
 * 반복 요일의 DB 표기 (room_occupancy.days). 월요일부터 일요일까지 7글자이고, 쓰는 요일은 '1', 아니면 '0'.
 * 예) 화·목 → "0101000"
 */
fun Set<DayOfWeek>.toDayBits(): String = DayOfWeek.entries.joinToString("") { if (it in this) "1" else "0" }

/** [toDayBits] 의 반대. 월요일부터 차례로 담는다. */
fun dayBitsToSet(bits: String): Set<DayOfWeek> {
    require(bits.length == 7 && bits.all { it == '0' || it == '1' }) { "요일 표기는 0과 1로 된 7글자여야 합니다: $bits" }
    return DayOfWeek.entries.filterIndexed { i, _ -> bits[i] == '1' }.toSet()
}

/** 오류 메시지용 요일 이름: 화·목 */
internal fun Set<DayOfWeek>.names(): String = sorted().joinToString("·") { "월화수목금토일"[it.isoDayNumber - 1].toString() }

/** 세부내역(엔티티·DTO 공통)의 반복 규칙 검사. */
internal fun requireRule(days: Set<DayOfWeek>, startDate: LocalDate, endDate: LocalDate, startTime: LocalTime, endTime: LocalTime) {
    require(days.isNotEmpty()) { "반복 요일을 하나 이상 골라야 합니다." }
    requirePeriod(startDate, endDate, "세부내역")
    requireMinutePrecision(startTime, "startTime")
    requireMinutePrecision(endTime, "endTime")
    require(startTime < endTime) { "시작시각($startTime)이 종료시각($endTime)보다 빨라야 합니다." }
    require(firstOnOrAfter(startDate, days) <= endDate) { "$startDate~$endDate 기간에 ${days.names()}요일이 없습니다." }
}

/** [startDate]~[endDate] 에서 [days] 요일인 날짜들 (예외 미적용). */
internal fun ruleDates(days: Set<DayOfWeek>, startDate: LocalDate, endDate: LocalDate): Sequence<LocalDate> =
    generateSequence(firstOnOrAfter(startDate, days)) { it.plus(1, DateTimeUnit.DAY) }
        .takeWhile { it <= endDate }
        .filter { it.dayOfWeek in days }

internal fun requireNotBlank(value: String?, column: String) {
    require(value == null || value.isNotBlank()) { "$column 은(는) 공백일 수 없습니다." }
}

internal fun requirePeriod(start: LocalDate, end: LocalDate, what: String) {
    require(start <= end) { "$what 시작일($start)이 종료일($end)보다 늦습니다." }
}

internal fun requireMinutePrecision(time: LocalTime?, column: String) {
    require(time == null || (time.second == 0 && time.nanosecond == 0)) {
        "$column 은(는) 분 단위(HH:MM)여야 합니다: $time"
    }
}
