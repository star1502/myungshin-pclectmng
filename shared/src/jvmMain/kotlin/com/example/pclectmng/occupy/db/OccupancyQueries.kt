package com.example.pclectmng.occupy.db

import com.example.pclectmng.occupy.db.entity.ConflictView
import com.example.pclectmng.occupy.db.entity.EffectiveOccupancyView
import com.example.pclectmng.occupy.db.entity.RoomOccupancyDeltaEntity
import com.example.pclectmng.occupy.db.entity.RoomOccupancyEntity
import com.example.pclectmng.occupy.db.entity.RoomUsageEntity
import com.example.pclectmng.occupy.db.entity.RoomUsageProgramEntity
import com.example.pclectmng.occupy.db.entity.SuppressDuplicateOccupancyEntity
import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.model.ExceptionType
import com.example.pclectmng.occupy.model.ProgramId
import com.example.pclectmng.occupy.model.RoomOccupancyId
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.model.effectiveDates
import com.example.pclectmng.occupy.model.forEachDuplicate
import com.example.pclectmng.occupy.model.ruleDates
import kotlinx.datetime.LocalDate

internal class UsageParts(
    val rules: List<RoomOccupancyEntity>,
    val deltas: List<RoomOccupancyDeltaEntity>,
    val programs: List<RoomUsageProgramEntity>,
)

/** 일정과 날짜별 변경을 읽고 실제 사용 및 중복을 계산한다. 저장 중에도 같은 세션의 변경을 읽는다. */
internal class OccupancyQueries(private val sql: SqliteSession) {
    /** 학기 순서와 각 학기 안에서의 신청 순서를 유지한다. 월별 목록은 그 달과 기간이 겹치는 신청만 읽는다. */
    fun usages(period: ClosedRange<LocalDate>?): List<RoomUsageEntity> {
        val filter = if (period == null) "" else "WHERE u.end_date >= ? AND u.start_date <= ?"
        val dates = if (period == null) emptyArray() else arrayOf(period.start, period.endInclusive)
        return sql.query(
            """SELECT u.* FROM room_usage u JOIN semester s ON s.id = u.semester_id
               $filter ORDER BY s.regular_start_date DESC, s.id, u.start_date, u.id""",
            *dates,
        ) { it.toRoomUsage() }
    }

    /** 선택한 신청의 일정·예외·프로그램만 읽는다. SQL 매개변수 수를 제한하기 위해 신청 번호를 나눈다. */
    fun parts(ids: List<RoomUsageId>): UsageParts {
        val rules = mutableListOf<RoomOccupancyEntity>()
        val deltas = mutableListOf<RoomOccupancyDeltaEntity>()
        val programs = mutableListOf<RoomUsageProgramEntity>()
        for (batch in ids.chunked(500)) {
            val args = batch.toTypedArray()
            val placeholders = batch.joinToString { "?" }
            rules += sql.query("SELECT * FROM room_occupancy WHERE usage_id IN ($placeholders)", *args) { it.toRoomOccupancy() }
            deltas += sql.query(
                """SELECT x.* FROM room_occupancy_delta x JOIN room_occupancy o ON o.id = x.occupancy_id
                   WHERE o.usage_id IN ($placeholders) ORDER BY x.start_date, x.id""",
                *args,
            ) { it.toOccupancyException() }
            programs += sql.query("SELECT * FROM room_usage_program WHERE usage_id IN ($placeholders)", *args) {
                RoomUsageProgramEntity(RoomUsageId(it.getLong("usage_id")), ProgramId(it.getLong("program_id")))
            }
        }
        return UsageParts(rules, deltas, programs)
    }

    fun allOccupancies(): List<RoomOccupancyEntity> = sql.query("SELECT * FROM room_occupancy ORDER BY id") { it.toRoomOccupancy() }

    fun allExceptions(): List<RoomOccupancyDeltaEntity> =
        sql.query("SELECT * FROM room_occupancy_delta ORDER BY start_date, id") { it.toOccupancyException() }

    fun suppressDuplicateOccupancies(): List<SuppressDuplicateOccupancyEntity> =
        sql.query("SELECT * FROM suppress_duplicate_occupancy ORDER BY occupancy_id_1, occupancy_id_2") {
            SuppressDuplicateOccupancyEntity(RoomOccupancyId(it.getLong("occupancy_id_1")), RoomOccupancyId(it.getLong("occupancy_id_2")), it.getString("reason"))
        }

    /**
     * 취소되지 않은 모든 신청의 실제 사용(날짜 → 시작 시각 → 세부내역순). [from]~[to]를 주면 그 기간만 펼친다.
     * 규칙을 날짜로 펼치고 예외를 적용하는 일은 화면용 계산과 같은 [effectiveDates]에서 한다.
     * (스키마의 뷰 v_effective_occupancy·v_duplicate·v_conflict는 같은 내용을 SQL로 볼 수 있게 남겨 둔 것이고, 앱에서는 읽지 않는다.)
     */
    fun effective(from: LocalDate? = null, to: LocalDate? = null, classroomId: ClassroomId? = null): List<EffectiveOccupancyView> {
        if (from != null && to != null && from > to) return emptyList()
        // 날짜별 변경은 날짜를 옮기지 않으므로 세 테이블 모두 같은 기간 조건으로 좁힐 수 있다.
        val period = buildString {
            if (from != null) append(" AND end_date >= ?")
            if (to != null) append(" AND start_date <= ?")
        }
        val dates = listOfNotNull(from, to).toTypedArray()
        val usages = sql.query("SELECT * FROM room_usage WHERE is_canceled = 0$period", *dates) {
            it.toRoomUsage()
        }.associateBy { it.id }
        if (usages.isEmpty()) return emptyList()
        val exceptions = sql.query("SELECT * FROM room_occupancy_delta WHERE 1=1$period", *dates) {
            it.toOccupancyException()
        }.groupBy { it.occupancyId }

        // 다른 강의실에서 옮겨 온 규칙을 포함하고, 옮겨 나간 날은 예외 적용 후에 제외한다.
        val room = if (classroomId == null) "" else """
            AND (classroom_id = ? OR id IN (
                SELECT occupancy_id FROM room_occupancy_delta WHERE new_classroom_id = ?
            ))
        """
        val rooms = if (classroomId == null) emptyArray() else arrayOf(classroomId, classroomId)
        val rules = sql.query("SELECT * FROM room_occupancy WHERE 1=1$period$room", *dates, *rooms) { it.toRoomOccupancy() }
        return rules.flatMap { o ->
            val u = usages[o.usageId] ?: return@flatMap emptyList()
            effectiveDates(
                ruleDates(o.days, o.startDate, o.endDate, from, to),
                exceptions[o.id].orEmpty(), { it.startDate..it.endDate }, { it.type == ExceptionType.CANCEL },
            ).mapNotNull { (date, x) ->
                val actualRoom = x?.newClassroomId ?: o.classroomId
                if (classroomId != null && actualRoom != classroomId) return@mapNotNull null
                EffectiveOccupancyView(
                    occupancyId = o.id, usageId = u.id, date = date,
                    classroomId = actualRoom, startTime = x?.newStartTime ?: o.startTime, endTime = x?.newEndTime ?: o.endTime,
                    exceptionId = x?.id, usageType = u.usageType, usageName = u.usageName, userName = u.userName,
                    department = u.department, headcount = o.headcount ?: u.headcount, isPending = u.isPending,
                )
            }.toList()
        }.sortedWith(compareBy({ it.date }, { it.startTime }, { it.occupancyId }))
    }

    /**
     * 같은 강의실·같은 날짜에 시간이 조금이라도 겹치는 실제 사용의 쌍(무시한 쌍 포함).
     * 날짜 → 강의실 → 세부내역순이고, 쌍은 항상 occupancyId1 < occupancyId2다. 끝 시각이 다음의 시작 시각과 같으면 겹치지 않는다.
     */
    fun duplicates(from: LocalDate? = null, to: LocalDate? = null, classroomId: ClassroomId? = null): List<ConflictView> =
        buildList {
            effective(from, to, classroomId).forEachDuplicate { a, b ->
                add(ConflictView(a.classroomId, a.date, a.occupancyId, a.usageId, a.startTime, a.endTime, b.occupancyId, b.usageId, b.startTime, b.endTime))
            }
        }.sortedWith(compareBy({ it.date }, { it.classroomId.value }, { it.occupancyId1 }, { it.occupancyId2 }))

    /** 무시 처리되지 않은 중복. 인자를 주면 그 강의실/기간으로 좁힌다. */
    fun conflicts(classroomId: ClassroomId? = null, from: LocalDate? = null, to: LocalDate? = null): List<ConflictView> =
        unsuppressed(duplicates(from, to, classroomId))

    fun unsuppressed(duplicates: Collection<ConflictView>): List<ConflictView> {
        if (duplicates.isEmpty()) return emptyList()
        val suppressed = suppressDuplicateOccupancies().map { it.occupancyId1 to it.occupancyId2 }.toSet()
        return duplicates.filter { (it.occupancyId1 to it.occupancyId2) !in suppressed }
    }
}
