package com.example.pclectmng.occupy.DTO

import com.example.pclectmng.occupy.model.Campus
import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.model.requireNotBlank

/**
 * 강의실(classroom). (campus, name)은 UNIQUE.
 * 설치된 프로그램은 [programs]로 함께 담는다. 설치 구분·설치일·설치자는 [ClassroomProgramDTO]로 따로 조회한다.
 */
data class ClassroomDTO(
    val id: ClassroomId = ClassroomId(0),
    val campus: Campus,
    val name: String,
    /** 수용정원 */
    val capacity: Int,
    /** 보유 프로그램 */
    val programs: List<ProgramDTO>,
    /** 운영 메모. 이 강의실을 배정할 때 알릴 주의 사항 */
    val note: String? = null,
    /** 고장 PC 수. 정원에서 빼고 인원과 비교한다. */
    val brokenSeats: Int = 0,
) {
    init {
        requireNotBlank(name, "name")
        require(capacity >= 0) { "capacity 는 0 이상이어야 합니다: $capacity" }
        requireNotBlank(note, "note")
        require(brokenSeats >= 0) { "brokenSeats 는 0 이상이어야 합니다: $brokenSeats" }
    }

    /** 쓸 수 있는 자리: 정원에서 고장 PC 수를 뺀 값 */
    val usableSeats: Int get() = (capacity - brokenSeats).coerceAtLeast(0)

    /** 정원 표시. 고장 PC가 있으면 함께 적는다(예: ‘40석(고장 2)’). */
    val seatsLabel: String get() = if (brokenSeats > 0) "${capacity}석(고장 $brokenSeats)" else "${capacity}석"
}
