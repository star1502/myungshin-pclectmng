package com.example.pclectmng.occupy.model

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/** 날짜별 변경까지 적용한 일정 한 건에서 겹침을 판단하는 데 필요한 값. */
interface OccupancySlot {
    val occupancyId: RoomOccupancyId
    val date: LocalDate
    val classroomId: ClassroomId
    val startTime: LocalTime
    val endTime: LocalTime
}

/** 끝 시각과 다음 시작 시각이 같으면 겹치지 않는다. */
fun OccupancySlot.overlapsTime(start: LocalTime, end: LocalTime): Boolean = startTime < end && start < endTime

/** 강의실과 날짜가 같은 일정 중 겹치는 두 건을 작은 일정 ID부터 한 쌍씩 넘긴다. */
internal fun <T : OccupancySlot> List<T>.forEachDuplicate(visit: (T, T) -> Unit) {
    for (group in groupBy { it.classroomId to it.date }.values) {
        if (group.size < 2) continue
        val sorted = group.sortedBy { it.occupancyId }
        for (i in sorted.indices) {
            val a = sorted[i]
            for (j in i + 1 until sorted.size) {
                val b = sorted[j]
                if (a.occupancyId != b.occupancyId && a.overlapsTime(b.startTime, b.endTime)) visit(a, b)
            }
        }
    }
}
