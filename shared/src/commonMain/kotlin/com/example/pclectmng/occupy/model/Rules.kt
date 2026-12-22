/*
 * DB 엔티티 공통 규칙
 *
 *  - 엔티티 1개 = 테이블 1행. 프로퍼티는 열과 1:1로 대응한다(snake_case ↔ camelCase).
 *  - 이름: 테이블 행은 끝에 Entity, 뷰(v_*) 행은 끝에 View를 붙인다.
 *    예: classroom → ClassroomEntity, v_conflict → ConflictView. 파일 이름도 클래스 이름을 따른다.
 *  - ID는 테이블마다 다른 value class(Ids.kt)다. 값이 0인 ID는 "아직 저장되지 않은 행"을 뜻한다.
 *    저장 후에는 DB에서 부여한 id를 가진 복사본을 사용한다.
 *  - 각 엔티티의 init 블록은 schema.sql의 CHECK 제약과 같은 규칙을 검사한다.
 *    DB에 가기 전에 잘못된 값을 걸러내기 위한 것이며, 최종 판단은 DB 제약/트리거에서 이루어진다.
 */
package com.example.pclectmng.occupy.model

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/** [date] 당일 또는 그 이후에 처음 오는 [dayOfWeek] 날짜. */
fun firstOnOrAfter(date: LocalDate, dayOfWeek: DayOfWeek): LocalDate {
    val offset = (dayOfWeek.isoDayNumber - date.dayOfWeek.isoDayNumber + 7) % 7
    return date.plus(offset, DateTimeUnit.DAY)
}

/** [date] 당일 또는 그 이후에 처음 오는, [days] 중 한 요일의 날짜. */
fun firstOnOrAfter(date: LocalDate, days: Set<DayOfWeek>): LocalDate = days.minOf { firstOnOrAfter(date, it) }

/**
 * 반복 요일의 DB 표기(room_occupancy.days). 월요일부터 일요일까지 7글자이고, 쓰는 요일은 '1', 아니면 '0'.
 * 예: 화·목 → "0101000"
 */
fun Set<DayOfWeek>.toDayBits(): String = DayOfWeek.entries.joinToString("") { if (it in this) "1" else "0" }

/** [toDayBits]의 반대. 월요일부터 차례로 담는다. */
fun dayBitsToSet(bits: String): Set<DayOfWeek> {
    require(bits.length == 7 && bits.all { it == '0' || it == '1' }) { "요일 표기는 0과 1로 된 7글자여야 합니다: $bits" }
    return DayOfWeek.entries.filterIndexed { i, _ -> bits[i] == '1' }.toSet()
}

/** 오류 메시지용 요일 이름: 화·목 */
internal fun Set<DayOfWeek>.names(): String = sorted().joinToString("·") { "월화수목금토일"[it.isoDayNumber - 1].toString() }

/** 세부내역의 반복 요일과 기간. 날짜별 변경을 적용하기 전의 규칙이다. */
interface WeeklyRule {
    val days: Set<DayOfWeek>
    val startDate: LocalDate
    val endDate: LocalDate

    /** 규칙상 첫 번째 사용 날짜. */
    val firstOccurrence: LocalDate get() = firstOnOrAfter(startDate, days)

    /** 규칙상 모든 사용 날짜(예외 미적용). */
    fun occurrenceDates(): Sequence<LocalDate> = ruleDates(days, startDate, endDate)

    /** 규칙상 사용 날짜가 둘 이상인 반복 일정인지(예외 미적용). 아니면 한 번뿐인 일정이다. */
    val isRepeated: Boolean get() = occurrenceDates().take(2).count() > 1

    /** [date]가 이 규칙의 사용 날짜인지. */
    fun occursOn(date: LocalDate): Boolean = date.dayOfWeek in days && date >= startDate && date <= endDate

    /** 휴강도 한 회로 세어, 예외를 남길 반복 요일이 해당 기간에 있는지 검사한다. */
    fun hasOccurrenceIn(period: ClosedRange<LocalDate>): Boolean =
        firstOnOrAfter(maxOf(startDate, period.start), days) <= minOf(endDate, period.endInclusive)
}

/** 저장소와 화면에서 날짜별 변경을 같은 기준으로 검사한다. */
internal fun requireDelta(
    type: ExceptionType,
    startDate: LocalDate,
    endDate: LocalDate,
    newStartTime: LocalTime?,
    newEndTime: LocalTime?,
    newClassroomId: ClassroomId?,
    reason: String?,
) {
    requirePeriod(startDate, endDate, "예외")
    rule(reason == null || reason.isNotBlank()) { "변경 사유를 입력하세요." }
    requireMinutePrecision(newStartTime, "newStartTime")
    requireMinutePrecision(newEndTime, "newEndTime")
    val hasChange = newStartTime != null || newEndTime != null || newClassroomId != null
    when (type) {
        ExceptionType.CANCEL -> require(!hasChange) { "취소 예외에는 변경값을 지정할 수 없습니다." }
        ExceptionType.MODIFY -> require(hasChange) { "변경 예외에는 변경값이 하나 이상 필요합니다." }
    }
    if (newStartTime != null && newEndTime != null) {
        rule(newStartTime < newEndTime) { "변경 시작시각($newStartTime)이 종료시각($newEndTime)보다 빨라야 합니다." }
    }
}

/** 세부내역(엔티티·DTO 공통)의 반복 규칙 검사. */
internal fun requireRule(days: Set<DayOfWeek>, startDate: LocalDate, endDate: LocalDate, startTime: LocalTime, endTime: LocalTime) {
    rule(days.isNotEmpty()) { "반복 요일을 하나 이상 골라야 합니다." }
    requirePeriod(startDate, endDate, "세부내역")
    requireMinutePrecision(startTime, "startTime")
    requireMinutePrecision(endTime, "endTime")
    rule(startTime < endTime) { "시작시각($startTime)이 종료시각($endTime)보다 빨라야 합니다." }
    rule(firstOnOrAfter(startDate, days) <= endDate) { "$startDate~$endDate 기간에 ${days.names()}요일이 없습니다." }
}

/** [startDate]~[endDate]에서 [days] 요일인 날짜들(예외 미적용). */
internal fun ruleDates(days: Set<DayOfWeek>, startDate: LocalDate, endDate: LocalDate): Sequence<LocalDate> =
    generateSequence(firstOnOrAfter(startDate, days)) { it.plus(1, DateTimeUnit.DAY) }
        .takeWhile { it <= endDate }
        .filter { it.dayOfWeek in days }

internal fun requireNotBlank(value: String?, column: String) {
    require(value == null || value.isNotBlank()) { "$column 은(는) 공백일 수 없습니다." }
}

internal fun requirePeriod(start: LocalDate, end: LocalDate, what: String) {
    rule(start <= end) { "$what 시작일($start)이 종료일($end)보다 늦습니다." }
}

internal fun requireMinutePrecision(time: LocalTime?, column: String) {
    require(time == null || (time.second == 0 && time.nanosecond == 0)) {
        "$column 은(는) 분 단위(HH:MM)여야 합니다: $time"
    }
}

/** 규칙의 사용 날짜 중 [from]~[to] 안의 것(끝을 주지 않으면 그쪽은 규칙의 기간 그대로). */
internal fun ruleDates(days: Set<DayOfWeek>, startDate: LocalDate, endDate: LocalDate, from: LocalDate?, to: LocalDate?): Sequence<LocalDate> {
    val first = if (from != null && from > startDate) from else startDate
    val last = if (to != null && to < endDate) to else endDate
    return if (first > last) emptySequence() else ruleDates(days, first, last)
}

/**
 * 규칙의 사용 날짜([dates])에 날짜별 예외를 적용한다. ‘실제 사용일’을 정하는 유일한 구현이다.
 * 시간표·중복 판정에 쓰이는 저장소의 계산과 목록·횟수에 쓰이는 계산이 모두 이것을 거친다.
 *
 * 날짜마다 그 날짜를 덮는 예외([period])를 찾아, 취소([cancels])면 그 날짜를 빼고 아니면 그 예외와 함께 돌려준다(없으면 null).
 * 같은 규칙의 예외 기간은 서로 겹치지 않는다(저장소의 트리거).
 */
fun <X : Any> effectiveDates(
    dates: Sequence<LocalDate>,
    exceptions: List<X>,
    period: (X) -> ClosedRange<LocalDate>,
    cancels: (X) -> Boolean,
): Sequence<Pair<LocalDate, X?>> = dates.mapNotNull { date ->
    val x = exceptions.firstOrNull { date in period(it) }
    if (x != null && cancels(x)) null else date to x
}

/**
 * 신청을 수정하면서 일정을 고칠 때, 날짜별 변경([delta])에서 남는 기간. 남지 않으면 null이다.
 * 고친 일정의 기간([newPeriod]) 안의 부분만 남고, 그 부분에 고치기 전 요일([oldDays])과 고친 요일([newDays])에
 * 모두 드는 날이 하루도 없으면 지워진다.
 * 저장(신청 수정)과 저장 전 검사(양식의 입력 오류)에 같은 판단이 쓰이도록 이것 하나로 정한다.
 */
fun keptDeltaPeriod(
    delta: ClosedRange<LocalDate>,
    newPeriod: ClosedRange<LocalDate>,
    oldDays: Set<DayOfWeek>,
    newDays: Set<DayOfWeek>,
): ClosedRange<LocalDate>? {
    val from = maxOf(delta.start, newPeriod.start)
    val to = minOf(delta.endInclusive, newPeriod.endInclusive)
    return if (from <= to && newDays.intersect(oldDays).any { firstOnOrAfter(from, it) <= to }) from..to else null
}

/** 기존 사용일에만 변경을 이어 준다. 새로 추가한 요일에 휴강이나 시간 변경이 번지지 않게 기간을 나눈다. */
fun WeeklyRule.keptDeltaPeriods(delta: ClosedRange<LocalDate>, oldDays: Set<DayOfWeek>): List<ClosedRange<LocalDate>> {
    val kept = keptDeltaPeriod(delta, startDate..endDate, oldDays, days) ?: return emptyList()
    val added = days - oldDays
    if (added.isEmpty()) return listOf(kept)
    val shared = days intersect oldDays
    return buildList {
        var from = kept.start
        for (day in ruleDates(added, kept.start, kept.endInclusive)) {
            if (firstOnOrAfter(from, shared) < day) add(from..day.minus(1, DateTimeUnit.DAY))
            from = day.plus(1, DateTimeUnit.DAY)
        }
        if (firstOnOrAfter(from, shared) <= kept.endInclusive) add(from..kept.endInclusive)
    }
}
