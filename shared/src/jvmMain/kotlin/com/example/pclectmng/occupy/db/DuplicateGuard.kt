package com.example.pclectmng.occupy.db

import com.example.pclectmng.occupy.db.entity.ConflictView
import com.example.pclectmng.occupy.db.entity.SuppressDuplicateOccupancyEntity
import com.example.pclectmng.occupy.model.RoomOccupancyId
import com.example.pclectmng.occupy.model.TargetKind
import com.example.pclectmng.occupy.model.rule
import kotlinx.datetime.LocalDate

/**
 * 저장으로 새로 생기는 중복의 검사와 중복 무시 기록(suppress_duplicate_occupancy)의 수정.
 * 검사하며 저장하는 방식은 [saveCheckingDuplicates]에, 저장해 보고 되돌리는 미리보기는 [previewConflicts]에 있다.
 * 둘 다 [SqliteConnector.transaction]과 같은 세션의 트랜잭션 안에서 실행된다.
 */
internal class DuplicateGuard(private val sql: SqliteSession, private val schedules: OccupancyQueries) {
    fun suppressDuplicate(suppression: SuppressDuplicateOccupancyEntity) {
        sql.execute(
            """INSERT INTO suppress_duplicate_occupancy (occupancy_id_1, occupancy_id_2, reason) VALUES (?, ?, ?)
               ON CONFLICT (occupancy_id_1, occupancy_id_2) DO UPDATE SET reason = excluded.reason""",
            suppression.occupancyId1, suppression.occupancyId2, suppression.reason,
        )
    }

    fun unsuppressDuplicate(occupancyIdA: RoomOccupancyId, occupancyIdB: RoomOccupancyId) {
        found(
            sql.execute(
                "DELETE FROM suppress_duplicate_occupancy WHERE occupancy_id_1 = ? AND occupancy_id_2 = ?",
                minOf(occupancyIdA, occupancyIdB), maxOf(occupancyIdA, occupancyIdB),
            ),
            TargetKind.SUPPRESS_DUPLICATE,
        )
    }

    /** [from]의 중복 무시 기록 가운데 [to]와 실제로 겹치는 상대의 것만 같은 사유로 [to]에도 남긴다. */
    fun divideSuppressDuplicates(from: RoomOccupancyId, to: RoomOccupancyId) {
        val duplicatePartners = schedules.duplicates().mapNotNull {
            when (to) {
                it.occupancyId1 -> it.occupancyId2
                it.occupancyId2 -> it.occupancyId1
                else -> null
            }
        }.toSet()
        for (suppression in schedules.suppressDuplicateOccupancies()) {
            val partner = when (from) {
                suppression.occupancyId1 -> suppression.occupancyId2
                suppression.occupancyId2 -> suppression.occupancyId1
                else -> continue
            }
            if (partner in duplicatePartners) suppressDuplicate(SuppressDuplicateOccupancyEntity.of(to, partner, suppression.reason))
        }
    }

    /**
     * [block]을 트랜잭션으로 실행하고, 실행 전에 없던 중복이 생겼는지 본다.
     * 새 중복이 있는데 [suppressReason]이 없으면 되돌리고 [SaveResult.Conflicted],
     * 사유가 있으면 새 중복 쌍을 모두 그 사유로 무시 처리하고 [SaveResult.Saved].
     *
     * 같은 쌍이 같은 날짜에 겹치더라도 시간이 달라지면 새 중복으로 본다(무시해 둔 쌍도 다시 검토하도록).
     * 새로 겹칠 수 있는 기간을 아는 호출은 [from]~[to] 안에서만 전후를 비교한다.
     * [keepUnresolved]를 켜면 실행 전에 무시되지 않은 중복이던 쌍·날짜는 시간이 달라져도 새 중복으로 보지 않는다.
     * [allowDuplicates]를 켜면 사유가 없어도 새 중복을 그대로 둔 채 저장한다. 그 중복은 무시 처리되지 않고 남는다.
     */
    fun <T> saveCheckingDuplicates(
        suppressReason: String?,
        from: LocalDate? = null,
        to: LocalDate? = null,
        keepUnresolved: Boolean = false,
        allowDuplicates: Boolean = false,
        block: () -> T,
    ): SaveResult<T> {
        rule(suppressReason == null || suppressReason.isNotBlank()) { "무시 사유가 비어 있습니다." }
        return try {
            sql.transaction {
                val before = schedules.duplicates(from, to).toSet()
                val unresolved = if (keepUnresolved) schedules.unsuppressed(before).map { it.pairOnDate() }.toSet() else emptySet()
                val value = block()
                val introduced = schedules.duplicates(from, to).filterNot { it in before || it.pairOnDate() in unresolved }
                if (introduced.isNotEmpty() && suppressReason == null) {
                    if (!allowDuplicates) throw DuplicateDetected(introduced)
                    // 기존에 무시한 쌍에 새 겹침이 생겨 다시 확인한 경우에도 이번 선택을 따른다.
                    // 일부에만 사유를 남기는 요청은 이 트랜잭션 안에서 고른 쌍의 사유를 다시 기록한다.
                    val reopened = introduced.map { it.occupancyId1 to it.occupancyId2 }.toSet()
                    for (suppression in schedules.suppressDuplicateOccupancies()) {
                        if (suppression.occupancyId1 to suppression.occupancyId2 in reopened) unsuppressDuplicate(suppression.occupancyId1, suppression.occupancyId2)
                    }
                    return@transaction SaveResult.Saved(value, emptyList())
                }
                if (suppressReason != null && introduced.isNotEmpty()) {
                    introduced.map { it.occupancyId1 to it.occupancyId2 }.distinct().forEach { (a, b) ->
                        suppressDuplicate(SuppressDuplicateOccupancyEntity(a, b, suppressReason))
                    }
                }
                SaveResult.Saved(value, introduced)
            }
        } catch (e: DuplicateDetected) {
            SaveResult.Conflicted(e.conflicts)
        }
    }

    private class DuplicateDetected(val conflicts: List<ConflictView>) : RuntimeException(null, null, false, false)

    /** 시간을 뺀 중복의 정체: 어느 강의실에서 어느 날짜에 어느 두 세부내역이 겹치는지 */
    private fun ConflictView.pairOnDate() = listOf(classroomId, date, occupancyId1, occupancyId2)

    /**
     * [save]를 실제로 해 보고 생길 중복을 돌려준 뒤, 바꾼 것을 모두 되돌린다.
     * 저장과 같은 코드를 거치므로 미리 본 중복과 저장할 때의 중복이 같다.
     */
    fun previewConflicts(save: () -> SaveResult<*>): List<ConflictView> {
        var found = emptyList<ConflictView>()
        try {
            sql.transaction {
                found = (save() as? SaveResult.Conflicted)?.conflicts.orEmpty()
                throw PreviewRollback()
            }
        } catch (_: PreviewRollback) {
        }
        return found
    }

    private class PreviewRollback : RuntimeException(null, null, false, false)
}
