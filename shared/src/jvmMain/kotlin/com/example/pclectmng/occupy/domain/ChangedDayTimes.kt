package com.example.pclectmng.occupy.domain

import com.example.pclectmng.occupy.DTO.RoomOccupancyDeltaDTO
import com.example.pclectmng.occupy.format.label
import com.example.pclectmng.occupy.model.ExceptionType
import kotlinx.datetime.LocalTime

/**
 * 일정의 시간을 [start]–[end]로 바꾸면 시작이 종료보다 늦거나 같아지는 날짜별 변경.
 * 하루만 시작이나 종료 한쪽을 바꿔 둔 날은 나머지 한쪽에 일정의 시각이 쓰인다. 그래서 일정의 시각이 바뀌면 그날이 어긋날 수 있다.
 * 시작과 종료를 둘 다 바꿔 둔 날과 강의실만 옮겨 둔 날은 어긋나지 않는다.
 */
internal fun List<RoomOccupancyDeltaDTO>.invertedBy(start: LocalTime, end: LocalTime): List<RoomOccupancyDeltaDTO> =
    filter { it.type == ExceptionType.MODIFY && (it.newStartTime ?: start) >= (it.newEndTime ?: end) }

/** 어긋나는 날짜([inverted])를 알리는 문장 */
internal fun invertedDaysSentence(inverted: List<RoomOccupancyDeltaDTO>): String {
    val days = inverted.sortedBy { it.startDate }.joinToString(", ") {
        if (it.startDate == it.endDate) it.startDate.label() else "${it.startDate.label()}–${it.endDate.label()}"
    }
    return "${days}의 시작, 종료 시간이 잘못되었습니다."
}
