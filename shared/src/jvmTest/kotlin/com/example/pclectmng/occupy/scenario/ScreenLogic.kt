package com.example.pclectmng.occupy.scenario

import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.ConflictDTO
import com.example.pclectmng.occupy.DTO.MoveBlock
import com.example.pclectmng.occupy.DTO.MoveOptionsDTO
import com.example.pclectmng.occupy.DTO.RoomOccupancyDTO
import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.DTO.UsageRowDTO
import com.example.pclectmng.occupy.api.UsageListQuery
import com.example.pclectmng.occupy.model.Kind
import com.example.pclectmng.occupy.model.RoomOccupancyId
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.ui.conflicts.moveConflictOccurrence
import com.example.pclectmng.occupy.ui.list.CheckedUsages
import com.example.pclectmng.occupy.ui.list.statusBadge
import com.example.pclectmng.occupy.ui.list.usageSummary
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

typealias ListRow = UsageRowDTO

/** 사용 목록(classes=false)·수업 목록(classes=true). month가 있으면 월별. 행·횟수·상태 계산과 필터 적용은 화면과 같이 OccupyApi.usageList에서 한다. */
class ListView(val env: Env, val classes: Boolean, val month: LocalDate? = null) {
    private fun list(query: String = "", kinds: Set<Kind> = emptySet(), onlyConflicts: Boolean = false, onlyMoved: Boolean = false, onlyCanceled: Boolean = false) =
        env.api.usageList(UsageListQuery(env.semester.id, classes, month, query, kinds, onlyConflicts, onlyMoved, onlyCanceled))

    /** 필터를 걸기 전의 모든 행 */
    val all: List<ListRow> = list().all

    fun rows(query: String = "", kinds: Set<Kind> = emptySet(), onlyConflicts: Boolean = false, onlyMoved: Boolean = false, onlyCanceled: Boolean = false): List<ListRow> =
        list(query, kinds, onlyConflicts, onlyMoved, onlyCanceled).shown

    fun status(r: ListRow): String? = r.statusBadge(classes)?.text

    fun footer(rows: List<ListRow>): String = usageSummary(rows)

    fun row(id: RoomUsageId): ListRow? = all.firstOrNull { it.usage.id == id }

    internal fun selection(checked: Set<RoomUsageId>, visible: List<ListRow>) = CheckedUsages(all, visible, checked)
}

/** 중복 상세 한쪽의 이동 후보. 옮길 수 있는지와 후보는 화면과 같이 OccupyApi.moveOptions에서 판단한다. */
class MoveSide(val rule: RoomOccupancyDTO, val usage: RoomUsageDTO, val start: LocalTime, val end: LocalTime, val options: MoveOptionsDTO) {
    val free get() = options.free
    val suitable get() = options.free.filter { it.id in options.suitable }
    /** 추천(정원·프로그램 충족) 먼저, 나머지 빈 방 뒤 */
    val candidates get() = options.free
    /** 대여불가 쪽에는 이동·날짜 삭제가 없다. */
    val actionsShown get() = options.blocked != MoveBlock.BLOCK_USAGE
    /** 빈 방이 있어야 이동 입력이 나온다. */
    val moveShown get() = actionsShown && free.isNotEmpty()
}

/** 중복 쌍 하나의 [index] 번째 날짜에서 두 쪽(ConflictsScreen.kt의 OpenDetail) */
fun Env.openConflict(pair: Pair<RoomOccupancyId, RoomOccupancyId>, index: Int = 0, dates: List<ConflictDTO>? = null): Pair<ConflictDTO, List<MoveSide>> {
    val list = dates ?: api.conflicts().filter { it.occupancyId1 == pair.first && it.occupancyId2 == pair.second }.sortedBy { it.date }
    val first = list[index]
    val rules = api.allOccupancies().associateBy { it.id }
    val sides = listOf(
        Triple(rules.getValue(pair.first), first.startTime1, first.endTime1),
        Triple(rules.getValue(pair.second), first.startTime2, first.endTime2),
    ).map { (rule, st, et) -> MoveSide(rule, api.findUsage(rule.usageId)!!, st, et, api.moveOptions(rule.id, first.date)) }
    return first to sides
}

/** 중복 상세의 ‘적용’. 적용 버튼이 꺼져 있으면 null */
fun Env.applyConflictMove(side: MoveSide, date: LocalDate, target: ClassroomDTO?, note: String): List<ConflictDTO>? {
    if (target == null || note.isBlank() || target !in side.candidates || !side.moveShown) return null
    state.error = null
    var result: List<ConflictDTO>? = null
    state.moveConflictOccurrence(side.usage, side.rule, date, target, note) { result = it }
    return result
}
