package com.example.pclectmng.occupy.scenario

import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.ConflictDTO
import com.example.pclectmng.occupy.DTO.RoomOccupancyDTO
import com.example.pclectmng.occupy.DTO.RoomOccupancyDeltaDTO
import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.db.entity.ClassroomId
import com.example.pclectmng.occupy.db.entity.RoomOccupancyId
import com.example.pclectmng.occupy.db.entity.RoomUsageId
import com.example.pclectmng.occupy.db.entity.UsageType
import com.example.pclectmng.occupy.domain.RoomFit
import com.example.pclectmng.occupy.domain.fitRooms
import com.example.pclectmng.occupy.format.today
import com.example.pclectmng.occupy.ui.common.Kind
import com.example.pclectmng.occupy.ui.common.kindOf
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/*
 * 컴포저블 안에만 있는 목록·중복 화면의 식을 그대로 옮긴 것. 함수로 부를 수 없으므로 판정 수준은 ‘코드 확인’이다.
 *  - 사용·수업 목록: ui/list/ListScreen.kt:103-137, 270-276, 281-283
 *  - 중복 상세의 이동 후보: ui/conflicts/ConflictsScreen.kt:229-293
 */

class ListRow(val usage: RoomUsageDTO, val rules: List<RoomOccupancyDTO>, val count: Int) {
    val kind = kindOf(usage.usageType, usage.isPending)
}

/** 사용 목록(classes=false)·수업 목록(classes=true). month 가 있으면 월별 */
class ListView(val env: Env, val classes: Boolean, val month: LocalDate? = null) {
    private val db = env.db
    private val conflicts = db.conflicts() // MainWindow: remember(revision) { db.conflicts() } (App.kt:127)
    private val roomName: Map<ClassroomId, String> = db.classrooms().associate { it.id to it.name }

    // ListScreen.kt:103-111
    val all: List<ListRow> = run {
        val source = if (month != null) db.allUsages() else db.usagesOf(env.semester.id, includeCanceled = true)
        source.filter { (it.usageType == UsageType.REGULAR_CLASS) == classes }.mapNotNull { u ->
            val counts = u.roomOccupancies.associateWith { rule -> rule.effectiveOccurrences(month).count() }
            if (month != null && counts.values.none { it > 0 }) null
            else ListRow(u, counts.filterValues { month == null || it > 0 }.keys.toList(), counts.values.sum())
        }
    }

    // ListScreen.kt:113-114
    val conflictPairs: Map<RoomUsageId, Int> = conflicts.filter { month == null || it.date.year == month.year && it.date.month == month.month }
        .flatMap { listOf(it.usageId1 to (it.occupancyId1 to it.occupancyId2), it.usageId2 to (it.occupancyId1 to it.occupancyId2)) }
        .distinct().groupBy({ it.first }, { it.second }).mapValues { it.value.size }

    // ListScreen.kt:116-122
    val changes: Map<RoomUsageId, List<RoomOccupancyDeltaDTO>> = all.associate { row ->
        row.usage.id to row.rules.flatMap { rule ->
            val applied = rule.effectiveOccurrences(month).mapNotNull { it.delta }.toSet()
            rule.deltas.filter { it in applied }
        }
    }

    // ListScreen.kt:123-131
    fun rows(query: String = "", kinds: Set<Kind> = emptySet(), onlyConflicts: Boolean = false, onlyMoved: Boolean = false, withCanceled: Boolean = false): List<ListRow> {
        val q = query.trim()
        return all.filter { r ->
            (withCanceled || !r.usage.isCanceled) &&
                (!onlyMoved || changes[r.usage.id].orEmpty().isNotEmpty()) &&
                (kinds.isEmpty() || r.kind in kinds) &&
                (!onlyConflicts || (conflictPairs[r.usage.id] ?: 0) > 0) &&
                (q.isEmpty() || listOfNotNull(r.usage.usageName, r.usage.userName, r.usage.applicantName, r.usage.department).any { it.contains(q, ignoreCase = true) } ||
                    r.rules.any { roomName[it.classroomId].orEmpty().contains(q, ignoreCase = true) } ||
                    changes[r.usage.id].orEmpty().any { roomName[it.newClassroomId].orEmpty().contains(q, ignoreCase = true) })
        }
    }

    /** 상태 칸 (ListScreen.kt:270-276) */
    fun status(r: ListRow): String? {
        val u = r.usage
        val n = conflictPairs[u.id] ?: 0
        return when {
            u.isCanceled -> if (classes) "폐강" else "취소됨"
            n > 0 -> "중복 $n"
            u.isPending && u.endDate < today() -> "확정 안 됨"
            else -> null
        }
    }

    /** 아래 합계 줄 (ListScreen.kt:281-283) */
    fun footer(rows: List<ListRow>): String {
        val counts = rows.groupingBy { it.kind }.eachCount()
        return "${rows.size}건 · ${rows.sumOf { it.count }}회   " + Kind.entries.filter { (counts[it] ?: 0) > 0 }.joinToString("   ") { "${it.tag} ${counts[it]}" }
    }

    fun row(id: RoomUsageId): ListRow? = all.firstOrNull { it.usage.id == id }

    /** 선택 막대 (ListScreen.kt:132-137): 필터 밖 선택·처리 대상·확정 대상 */
    class Selection(val selectedRows: List<ListRow>, val outside: Set<RoomUsageId>, val confirmable: List<ListRow>, val visibleChecked: List<ListRow>)

    fun selection(checked: Set<RoomUsageId>, visible: List<ListRow>): Selection {
        val visibleIds = visible.map { it.usage.id }.toSet()
        val selectedRows = all.filter { it.usage.id in checked }
        val cancelable = selectedRows.filterNot { it.usage.isCanceled }
        return Selection(selectedRows, checked - visibleIds, cancelable.filter { it.usage.isPending }, visible.filter { it.usage.id in checked })
    }
}

/** 중복 상세 한쪽의 이동 후보 (ConflictsScreen.kt:229-253) */
class MoveSide(val rule: RoomOccupancyDTO, val usage: RoomUsageDTO, val start: LocalTime, val end: LocalTime, val fits: List<RoomFit>) {
    val free get() = fits.map { it.room }
    val suitable get() = fits.filter { it.isSuitable }.map { it.room }
    /** 추천(정원·프로그램 충족) 먼저, 나머지 빈 방 뒤 */
    val candidates get() = suitable + (free - suitable.toSet())
    /** 대여불가 쪽에는 이동·날짜 삭제가 없다 (ConflictsScreen.kt:247) */
    val actionsShown get() = usage.usageType != UsageType.BLOCK
    /** 빈 방이 있어야 이동 입력이 나온다 (ConflictsScreen.kt:254) */
    val moveShown get() = actionsShown && free.isNotEmpty()
    /** 이미 시간이 바뀐 날이면 이동 대신 안내 (ConflictsScreen.kt:258, 274-275) */
    val changedTime get() = start != rule.startTime || end != rule.endTime
}

/** 중복 쌍 하나의 [index] 번째 날짜에서 두 쪽 (ConflictsScreen.kt:204-229) */
fun Env.openConflict(pair: Pair<RoomOccupancyId, RoomOccupancyId>, index: Int = 0, dates: List<ConflictDTO>? = null): Pair<ConflictDTO, List<MoveSide>> {
    val list = dates ?: db.conflicts().filter { it.occupancyId1 == pair.first && it.occupancyId2 == pair.second }.sortedBy { it.date }
    val first = list[index]
    val rules = db.allOccupancies().associateBy { it.id }
    val rooms: List<ClassroomDTO> = db.classrooms()
    val busy = db.effectiveOccupanciesBetween(first.date, first.date)
    val sides = listOf(
        Triple(rules.getValue(pair.first), first.startTime1, first.endTime1),
        Triple(rules.getValue(pair.second), first.startTime2, first.endTime2),
    ).map { (rule, st, et) ->
        val u = db.findUsage(rule.usageId)!!
        val fits = fitRooms(rooms.filter { it.id != first.classroomId }, u.headcount, u.usingPrograms.map { it.id }, busy, st..<et).filter { it.isFree }
        MoveSide(rule, u, st, et, fits)
    }
    return first to sides
}

/** 중복 상세의 ‘적용’ (ConflictsScreen.kt:259-273, 282-290). 적용 버튼이 꺼져 있으면 null */
fun Env.applyConflictMove(side: MoveSide, date: LocalDate, target: ClassroomDTO?, note: String): List<ConflictDTO>? {
    if (target == null || note.isBlank() || target !in side.candidates || side.changedTime || !side.moveShown) return null
    state.error = null
    return state.save("${date} · ${side.usage.usageName} → ${target.name}") {
        editOccupancy(side.rule.id, com.example.pclectmng.occupy.db.EditScope.Only(date),
            com.example.pclectmng.occupy.db.ScheduleChange(classroomId = target.id, reason = note.trim()))
    }
}
