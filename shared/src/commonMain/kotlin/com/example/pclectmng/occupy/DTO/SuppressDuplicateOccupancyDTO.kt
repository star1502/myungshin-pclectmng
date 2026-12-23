package com.example.pclectmng.occupy.DTO

import com.example.pclectmng.occupy.model.rule

import com.example.pclectmng.occupy.model.RoomOccupancyId


/**
 * 겹치는 장소사용 무시 Case(suppress_duplicate_occupancy).
 * 같은 쌍이 두 번 저장되지 않도록 항상 occupancyId1 < occupancyId2이다. [of]로 만들면 순서를 맞춰 준다.
 */
data class SuppressDuplicateOccupancyDTO(
    val occupancyId1: RoomOccupancyId,
    val occupancyId2: RoomOccupancyId,
    /** 사유메모(필수) */
    val reason: String,
) {
    init {
        require(occupancyId1 < occupancyId2) { "occupancyId1 < occupancyId2 여야 합니다: $occupancyId1, $occupancyId2" }
        rule(reason.isNotBlank()) { "중복 사유를 입력해야 합니다." }
    }

    companion object {
        fun of(occupancyIdA: RoomOccupancyId, occupancyIdB: RoomOccupancyId, reason: String) =
            SuppressDuplicateOccupancyDTO(minOf(occupancyIdA, occupancyIdB), maxOf(occupancyIdA, occupancyIdB), reason)
    }
}
