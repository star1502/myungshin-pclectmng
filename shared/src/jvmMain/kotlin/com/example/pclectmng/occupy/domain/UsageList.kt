package com.example.pclectmng.occupy.domain

import com.example.pclectmng.occupy.DTO.effectiveOccupancies

import com.example.pclectmng.occupy.DTO.ConflictDTO
import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.DTO.UsageListDTO
import com.example.pclectmng.occupy.DTO.UsageRowDTO
import com.example.pclectmng.occupy.DTO.UsageRowStatus
import com.example.pclectmng.occupy.api.UsageListQuery
import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.model.kindOf
import kotlinx.datetime.LocalDate

/**
 * 사용·수업 목록을 만든다. [usages] 는 볼 범위의 신청(월별이면 모든 학기, 아니면 그 학기), [conflicts] 는 무시하지 않은 중복이다.
 *  - 수업 목록에는 정규수업, 사용 목록에는 그 밖의 유형이 나온다.
 *  - 월별이면 그 달에 실제 사용이 있는 신청만 나오고, 횟수·일정·날짜별 변경도 그 달 것만 센다.
 *  - 중복 수는 무시하지 않은 서로 다른 일정 쌍의 수다(월별이면 그 달에 겹치는 쌍).
 *  - 상태는 취소·폐강, 중복, 종료일이 [today] 보다 앞선 미확정 예약 순으로 하나만 고른다.
 *  - 검색어는 사용 이름·사용자·신청서 작성자·부서, 일정의 강의실, 일시 이동한 강의실 이름에서 찾는다.
 */
fun usageList(
    usages: List<RoomUsageDTO>,
    conflicts: List<ConflictDTO>,
    roomName: Map<ClassroomId, String>,
    query: UsageListQuery,
    today: LocalDate,
): UsageListDTO {
    val month = query.month?.let { LocalDate(it.year, it.month, 1) }
    val conflictPairs = conflicts.filter { month == null || it.date.year == month.year && it.date.month == month.month }
        .flatMap { listOf(it.usageId1 to (it.occupancyId1 to it.occupancyId2), it.usageId2 to (it.occupancyId1 to it.occupancyId2)) }
        .distinct().groupBy({ it.first }, { it.second }).mapValues { it.value.size }
    val all = usages.filter { (it.usageType == UsageType.REGULAR_CLASS) == query.classes }.mapNotNull { u ->
        val counts = u.roomOccupancies.associateWith { rule -> u.effectiveOccupancies(rule, month).count() }
        if (month != null && counts.values.none { it > 0 }) return@mapNotNull null
        val rules = counts.filterValues { month == null || it > 0 }.keys.toList()
        val changes = rules.flatMap { rule ->
            // 그 기간(달)의 실제 사용에 적용된 날짜별 변경
            val applied = u.effectiveOccupancies(rule, month).mapNotNull { it.exceptionId }.toSet()
            rule.deltas.filter { it.id in applied }
        }
        val conflictCount = conflictPairs[u.id] ?: 0
        UsageRowDTO(
            usage = u, rules = rules, count = counts.values.sum(), kind = kindOf(u.usageType, u.isPending),
            changes = changes, conflictCount = conflictCount,
            status = when {
                u.isCanceled -> UsageRowStatus.CANCELED
                conflictCount > 0 -> UsageRowStatus.CONFLICT
                u.isPending && u.endDate < today -> UsageRowStatus.UNCONFIRMED
                else -> null
            },
        )
    }
    val q = query.text.trim()
    val shown = all.filter { r ->
        (query.withCanceled || !r.usage.isCanceled) &&
            (!query.onlyMoved || r.changes.isNotEmpty()) &&
            (query.kinds.isEmpty() || r.kind in query.kinds) &&
            (!query.onlyConflicts || r.conflictCount > 0) &&
            (q.isEmpty() || listOfNotNull(r.usage.usageName, r.usage.userName, r.usage.applicantName, r.usage.department).any { it.contains(q, ignoreCase = true) } ||
                r.rules.any { roomName[it.classroomId].orEmpty().contains(q, ignoreCase = true) } ||
                r.changes.any { roomName[it.newClassroomId].orEmpty().contains(q, ignoreCase = true) })
    }
    return UsageListDTO(all, shown)
}
