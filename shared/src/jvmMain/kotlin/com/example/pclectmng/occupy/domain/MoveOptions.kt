package com.example.pclectmng.occupy.domain

import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.EffectiveOccupancyDTO
import com.example.pclectmng.occupy.DTO.MoveBlock
import com.example.pclectmng.occupy.DTO.MoveOptionsDTO
import com.example.pclectmng.occupy.DTO.RoomOccupancyDTO
import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.model.UsageType
import kotlinx.datetime.LocalDate

/**
 * 겹친 일정 [rule]의 [date] 하루를 옮길 수 있는 강의실. [busy]는 그 날짜의 모든 실제 사용이다.
 *  - 그 날짜의 실제 시간에 비어 있는 다른 강의실이 후보이고, 정원과 필요한 프로그램을 채우는 곳이 앞에 온다.
 *  - 대여불가는 옮기지 않는다.
 */
fun moveOptions(usage: RoomUsageDTO, rule: RoomOccupancyDTO, date: LocalDate, rooms: List<ClassroomDTO>, busy: List<EffectiveOccupancyDTO>): MoveOptionsDTO {
    if (usage.usageType == UsageType.BLOCK) return MoveOptionsDTO(emptyList(), emptySet(), MoveBlock.BLOCK_USAGE)
    val delta = rule.deltas.firstOrNull { date in it.startDate..it.endDate }
    val start = delta?.newStartTime ?: rule.startTime
    val end = delta?.newEndTime ?: rule.endTime
    val here = delta?.newClassroomId ?: rule.classroomId
    val fits = fitRooms(rooms.filter { it.id != here }, rule.headcount ?: usage.headcount ?: 0, usage.usingPrograms.map { it.id }, busy, start..<end).filter { it.isFree }
    val free = fits.map { it.room }
    val suitable = fits.filter { it.isSuitable }.map { it.room }
    return MoveOptionsDTO(
        free = suitable + (free - suitable.toSet()),
        suitable = suitable.map { it.id }.toSet(),
        blocked = if (free.isEmpty()) MoveBlock.NO_FREE_ROOM else null,
        needsConfirm = usage.usageType == UsageType.REGULAR_CLASS,
    )
}
