package com.example.pclectmng.occupy.domain

import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.EffectiveOccupancyDTO
import com.example.pclectmng.occupy.db.entity.ProgramId
import kotlinx.datetime.LocalTime

/**
 * 강의실 하나가 찾는 조건에 맞는지 ([fitRooms]). 맞지 않는 까닭을 모두 담고, 어떤 까닭을 보여 줄지는 화면이 고른다.
 * [busy] 는 찾는 시간과 겹치는 그 강의실의 사용(받은 순서), [missingPrograms] 는 설치되지 않은 필요한 프로그램(받은 순서)이다.
 */
data class RoomFit(
    val room: ClassroomDTO,
    val busy: List<EffectiveOccupancyDTO>,
    val tooSmall: Boolean,
    val missingPrograms: List<ProgramId>,
) {
    /** 찾는 시간에 비어 있다 */
    val isFree: Boolean get() = busy.isEmpty()

    /** 정원과 필요한 프로그램을 채운다 */
    val isSuitable: Boolean get() = !tooSmall && missingPrograms.isEmpty()
}

/**
 * 빈 강의실 찾기·강의실 추천의 공통 판단. [rooms] 를 순서대로 조건과 맞춰 본다.
 *  - 정원이 [minCapacity] 보다 작으면 [RoomFit.tooSmall].
 *  - [programs] 중 그 강의실에 설치되지 않은 것이 [RoomFit.missingPrograms].
 *  - [time] (끝 시각은 포함하지 않음)과 겹치는 [occupancies] 중 그 강의실의 것이 [RoomFit.busy]. [time] 이 없으면 사용은 보지 않는다.
 */
fun fitRooms(
    rooms: List<ClassroomDTO>,
    minCapacity: Int = 0,
    programs: Collection<ProgramId> = emptyList(),
    occupancies: List<EffectiveOccupancyDTO> = emptyList(),
    time: OpenEndRange<LocalTime>? = null,
): List<RoomFit> {
    val overlapping = if (time == null) emptyMap() else occupancies
        .filter { it.startTime < time.endExclusive && time.start < it.endTime }
        .groupBy { it.classroomId }
    return rooms.map { room ->
        RoomFit(
            room = room,
            busy = overlapping[room.id].orEmpty(),
            tooSmall = room.capacity < minCapacity,
            missingPrograms = programs.filter { pid -> room.programs.none { it.id == pid } },
        )
    }
}
