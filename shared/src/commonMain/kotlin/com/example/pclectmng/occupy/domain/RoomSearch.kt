package com.example.pclectmng.occupy.domain

import com.example.pclectmng.occupy.DTO.RoomFitDTO

import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.EffectiveOccupancyDTO
import com.example.pclectmng.occupy.model.ProgramId
import com.example.pclectmng.occupy.model.overlapsTime
import kotlinx.datetime.LocalTime

/**
 * 빈 강의실 찾기·강의실 추천의 공통 판단. [rooms]를 순서대로 조건과 맞춰 본다.
 *  - 쓸 수 있는 자리(정원에서 고장 PC 수를 뺀 값)가 [minCapacity]보다 적으면 [RoomFitDTO.tooSmall].
 *  - [programs] 중 그 강의실에 설치되지 않은 것이 [RoomFitDTO.missingPrograms].
 *  - [time] (끝 시각은 포함하지 않음)과 겹치는 [occupancies] 중 그 강의실의 것이 [RoomFitDTO.busy]. [time]이 없으면 사용은 보지 않는다.
 */
fun fitRooms(
    rooms: List<ClassroomDTO>,
    minCapacity: Int = 0,
    programs: Collection<ProgramId> = emptyList(),
    occupancies: List<EffectiveOccupancyDTO> = emptyList(),
    time: OpenEndRange<LocalTime>? = null,
): List<RoomFitDTO> {
    val overlapping = if (time == null) emptyMap() else occupancies
        .filter { it.overlapsTime(time.start, time.endExclusive) }
        .groupBy { it.classroomId }
    return rooms.map { room ->
        RoomFitDTO(
            room = room,
            busy = overlapping[room.id].orEmpty(),
            tooSmall = room.usableSeats < minCapacity,
            missingPrograms = programs.filter { pid -> room.programs.none { it.id == pid } },
        )
    }
}
