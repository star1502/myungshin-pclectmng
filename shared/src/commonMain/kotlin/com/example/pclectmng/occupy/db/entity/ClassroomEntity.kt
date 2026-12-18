package com.example.pclectmng.occupy.db.entity

import com.example.pclectmng.occupy.model.*

import kotlinx.datetime.LocalDate

/**
 * 강의실 (classroom). (campus, name) 은 UNIQUE.
 * 설치된 프로그램(1:N)은 [ClassroomProgramEntity] 으로 표현한다.
 */
data class ClassroomEntity(
    val id: ClassroomId = ClassroomId(0),
    val campus: Campus,
    val name: String,
    /** 수용정원 */
    val capacity: Int,
) {
    init {
        requireNotBlank(name, "name")
        require(capacity >= 0) { "capacity 는 0 이상이어야 합니다: $capacity" }
    }
}
