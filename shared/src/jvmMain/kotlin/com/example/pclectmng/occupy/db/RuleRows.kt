package com.example.pclectmng.occupy.db

import com.example.pclectmng.occupy.db.entity.RoomOccupancyDeltaEntity
import com.example.pclectmng.occupy.db.entity.RoomOccupancyEntity
import com.example.pclectmng.occupy.model.ExceptionType
import com.example.pclectmng.occupy.model.RoomOccupancyDeltaId
import com.example.pclectmng.occupy.model.RoomOccupancyId
import com.example.pclectmng.occupy.model.TargetKind
import com.example.pclectmng.occupy.model.ruleEditOf
import com.example.pclectmng.occupy.model.splitAt
import com.example.pclectmng.occupy.model.toDayBits
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/**
 * 일정(규칙, room_occupancy)과 그 날짜별 변경(예외, room_occupancy_delta)의 행 단위 수정.
 * 여기서는 규칙을 나누거나 줄이거나 지우고, 기간에 걸린 예외를 나누거나 걷는다. 이때 쓰이는 조회 [exceptionsOf]도 여기에 있다.
 * 무엇을 고칠지는 [SqliteConnector]에서 검사해 정하고, 쓰기 함수는 그쪽의 트랜잭션 안에서 호출된다.
 */
internal class RuleRows(private val sql: SqliteSession) {
    fun exceptionsOf(occupancyId: RoomOccupancyId): List<RoomOccupancyDeltaEntity> =
        sql.query("SELECT * FROM room_occupancy_delta WHERE occupancy_id = ? ORDER BY start_date", occupancyId) {
            it.toOccupancyException()
        }

    fun shorten(id: RoomOccupancyId, last: LocalDate) {
        sql.execute("DELETE FROM room_occupancy_delta WHERE occupancy_id = ? AND start_date > ?", id, last)
        sql.execute("UPDATE room_occupancy_delta SET end_date = ? WHERE occupancy_id = ? AND end_date > ?", last, id, last)
        sql.execute("UPDATE room_occupancy SET end_date = ? WHERE id = ?", last, id)
    }

    fun removeRule(id: RoomOccupancyId) {
        found(sql.execute("DELETE FROM room_occupancy WHERE id = ?", id), TargetKind.OCCUPANCY)
    }

    /**
     * [date] 하루를 예외가 없는 날로 만든다. 하루치 변경·취소가 그 날짜의 기존 예외를 대신할 수 있게 먼저 부른다.
     * 그 날짜만의 예외는 지우고, 기간 예외는 [date] 하루만 빼고 앞뒤로 나눠 다른 날짜의 예외는 그대로 둔다.
     */
    fun clearExceptionOn(occupancy: RoomOccupancyEntity, date: LocalDate) {
        require(occupancy.occursOn(date)) { "$date 은(는) 세부내역 ${occupancy.id} 의 사용 날짜가 아닙니다." }
        clearExceptionsIn(occupancy, date..date)
    }

    /** [range] 기간에서 [types]에 속하는 예외를 걷는다. 기간 밖으로 걸친 예외는 남는 앞뒤 기간만 유지한다. */
    fun clearExceptionsIn(
        occupancy: RoomOccupancyEntity,
        range: ClosedRange<LocalDate>,
        types: Set<ExceptionType> = ExceptionType.entries.toSet(),
    ) {
        if (range.start > range.endInclusive) return
        val dayBefore = range.start.minus(1, DateTimeUnit.DAY)
        val dayAfter = range.endInclusive.plus(1, DateTimeUnit.DAY)
        for (x in exceptionsOf(occupancy.id)) {
            if (x.type !in types || x.endDate < range.start || x.startDate > range.endInclusive) continue
            val before = if (x.startDate <= dayBefore) x.startDate..minOf(x.endDate, dayBefore) else null
            val after = if (x.endDate >= dayAfter) maxOf(x.startDate, dayAfter)..x.endDate else null
            when {
                before != null && after != null -> {
                    sql.execute("UPDATE room_occupancy_delta SET end_date = ? WHERE id = ?", before.endInclusive, x.id)
                    insertException(x.copy(id = RoomOccupancyDeltaId(0), startDate = after.start))
                }
                before != null -> sql.execute("UPDATE room_occupancy_delta SET end_date = ? WHERE id = ?", before.endInclusive, x.id)
                after != null -> sql.execute("UPDATE room_occupancy_delta SET start_date = ? WHERE id = ?", after.start, x.id)
                else -> sql.execute("DELETE FROM room_occupancy_delta WHERE id = ?", x.id)
            }
        }
    }

    /**
     * [old]를 [from] 전날까지로 줄이고 [from]부터는 [change]를 적용한 새 규칙으로 나눈다. 반환값은 새 규칙의 ID다.
     * [from]은 첫 사용일 뒤여야 한다. 첫 사용일이나 그 앞부터 바꾸는 수정은 나누지 않는다([ruleEditOf]).
     * 중복 무시 기록은 새 규칙으로 옮기지 않는다.
     */
    fun splitOccupancy(old: RoomOccupancyEntity, from: LocalDate, change: ScheduleChange): RoomOccupancyId {
        require(from <= old.endDate) { "$from 은(는) 세부내역 종료일(${old.endDate}) 이후입니다." }
        require(from > old.firstOccurrence) { "$from 은(는) 첫 사용일(${old.firstOccurrence}) 뒤가 아니어서 나눌 수 없습니다." }
        val dayBefore = from.minus(1, DateTimeUnit.DAY)
        // 1) from부터의 새 규칙(트리거가 예외 기간을 검사하므로 새 규칙을 먼저 만든다)
        val newId = insertOccupancy(change.applyTo(old, startDate = from))
        // 2) 예외를 기간에 맞게 나누거나 옮긴다. 나누는 기간은 저장 전 검사와 같은 [splitAt]으로 정한다.
        for (x in exceptionsOf(old.id)) {
            val (before, after) = (x.startDate..x.endDate).splitAt(from)
            when {
                after == null -> Unit
                before == null -> sql.execute("UPDATE room_occupancy_delta SET occupancy_id = ? WHERE id = ?", newId, x.id)
                else -> {
                    sql.execute("UPDATE room_occupancy_delta SET end_date = ? WHERE id = ?", before.endInclusive, x.id)
                    insertException(x.copy(id = RoomOccupancyDeltaId(0), occupancyId = newId, startDate = after.start))
                }
            }
        }
        // 3) 기존 규칙을 from 전날까지로 줄인다.
        sql.execute("UPDATE room_occupancy SET end_date = ? WHERE id = ?", dayBefore, old.id)
        return newId
    }

    fun insertOccupancy(o: RoomOccupancyEntity): RoomOccupancyId = sql.insert(
        """INSERT INTO room_occupancy (usage_id, days, start_date, end_date, classroom_id, start_time, end_time, headcount)
           VALUES (?, ?, ?, ?, ?, ?, ?, ?)""",
        o.usageId, o.days.toDayBits(), o.startDate, o.endDate, o.classroomId, o.startTime, o.endTime, o.headcount,
    ) { RoomOccupancyId(it) }

    fun updateOccupancy(o: RoomOccupancyEntity) {
        sql.execute(
            """UPDATE room_occupancy
                  SET usage_id = ?, days = ?, start_date = ?, end_date = ?, classroom_id = ?, start_time = ?, end_time = ?, headcount = ?
                WHERE id = ?""",
            o.usageId, o.days.toDayBits(), o.startDate, o.endDate, o.classroomId, o.startTime, o.endTime, o.headcount, o.id,
        )
    }

    fun insertException(x: RoomOccupancyDeltaEntity): RoomOccupancyDeltaId = sql.insert(
        """INSERT INTO room_occupancy_delta (occupancy_id, exception_type, start_date, end_date,
                                            new_start_time, new_end_time, new_classroom_id, reason)
           VALUES (?, ?, ?, ?, ?, ?, ?, ?)""",
        x.occupancyId, x.type, x.startDate, x.endDate, x.newStartTime, x.newEndTime, x.newClassroomId, x.reason,
    ) { RoomOccupancyDeltaId(it) }
}
