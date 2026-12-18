package com.example.pclectmng.occupy.api

import com.example.pclectmng.occupy.DTO.UsageRowDTO
import com.example.pclectmng.occupy.model.ClassroomId

/** 같은 기간과 유형의 목록에 검색어와 표시 조건만 다시 적용한다. 행의 횟수와 상태는 그대로 쓴다. */
fun UsageListQuery.filterRows(rows: List<UsageRowDTO>, roomName: Map<ClassroomId, String>): List<UsageRowDTO> {
    val q = text.trim()
    return rows.filter { r ->
        (withCanceled || !r.usage.isCanceled) &&
            (!onlyMoved || r.changes.isNotEmpty()) &&
            (kinds.isEmpty() || r.kind in kinds) &&
            (!onlyConflicts || r.conflictCount > 0) &&
            (q.isEmpty() || listOfNotNull(r.usage.usageName, r.usage.userName, r.usage.applicantName, r.usage.department).any { it.contains(q, ignoreCase = true) } ||
                r.rules.any { roomName[it.classroomId].orEmpty().contains(q, ignoreCase = true) } ||
                r.changes.any { roomName[it.newClassroomId].orEmpty().contains(q, ignoreCase = true) })
    }
}
