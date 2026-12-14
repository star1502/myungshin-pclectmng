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
