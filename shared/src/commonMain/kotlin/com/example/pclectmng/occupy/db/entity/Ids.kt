package com.example.pclectmng.occupy.db.entity

import kotlin.jvm.JvmInline

/*
 * 테이블마다 따로 만든 ID 타입.
 * 모두 Long 하나를 감싼 value class 라서 실행할 때는 Long 과 같지만,
 * 강의실 ID 자리에 프로그램 ID 를 넣는 식의 실수는 컴파일 오류가 된다.
 * 값 0 은 "아직 저장되지 않은 행"을 뜻한다 (EntityRules.kt 참고).
 */

/** DB 에 저장되는 모든 ID. 커넥터가 SQL 에 값을 넣을 때 쓴다. */
sealed interface EntityId {
    val value: Long
}

/** semester.id */
@JvmInline
value class SemesterId(override val value: Long) : EntityId

/** classroom.id */
@JvmInline
value class ClassroomId(override val value: Long) : EntityId

/** program.id */
@JvmInline
value class ProgramId(override val value: Long) : EntityId

/** room_usage.id */
@JvmInline
value class RoomUsageId(override val value: Long) : EntityId

/** room_occupancy.id — 중복 쌍을 (작은 ID, 큰 ID) 순서로 맞추려고 비교할 수 있다. */
@JvmInline
value class RoomOccupancyId(override val value: Long) : EntityId, Comparable<RoomOccupancyId> {
    override fun compareTo(other: RoomOccupancyId): Int = value.compareTo(other.value)
}

/** room_occupancy_delta.id */
@JvmInline
value class RoomOccupancyDeltaId(override val value: Long) : EntityId
