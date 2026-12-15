package com.example.pclectmng.occupy.DTO

import com.example.pclectmng.occupy.db.entity.Campus
import com.example.pclectmng.occupy.db.entity.ClassroomId
import com.example.pclectmng.occupy.db.entity.requireNotBlank

/**
 * 강의실 (classroom). (campus, name) 은 UNIQUE.
 * 설치된 프로그램(1:N)은 [ClassroomProgramDTO] 으로 표현한다.
 */
data class ClassroomDTO(
    val id: ClassroomId = ClassroomId(0),
    val campus: Campus,
    val name: String,
    /** 수용정원 */
    val capacity: Int,
    /** 보유 프로그램 */
    val programs: List<ProgramDTO>
) {
    init {
        requireNotBlank(name, "name")
        require(capacity >= 0) { "capacity 는 0 이상이어야 합니다: $capacity" }
    }
}
