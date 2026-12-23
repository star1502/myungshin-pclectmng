package com.example.pclectmng.occupy.service

import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.ClassroomProgramDTO
import com.example.pclectmng.occupy.DTO.ConflictDTO
import com.example.pclectmng.occupy.DTO.EffectiveOccupancyDTO
import com.example.pclectmng.occupy.DTO.HolidayDTO
import com.example.pclectmng.occupy.DTO.ProgramDTO
import com.example.pclectmng.occupy.DTO.RoomOccupancyDTO
import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.DTO.SuppressDuplicateOccupancyDTO
import com.example.pclectmng.occupy.model.EditScope
import com.example.pclectmng.occupy.db.ScheduleChange
import com.example.pclectmng.occupy.db.SqliteConnector
import com.example.pclectmng.occupy.model.Campus
import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.model.ExceptionType
import com.example.pclectmng.occupy.model.ProgramId
import com.example.pclectmng.occupy.model.RoomOccupancyDeltaId
import com.example.pclectmng.occupy.model.RoomOccupancyId
import com.example.pclectmng.occupy.db.entity.RoomUsageEntity
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.model.SemesterId
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import java.nio.file.Path
import com.example.pclectmng.occupy.api.SaveResult
import com.example.pclectmng.occupy.db.SaveResult as DbSaveResult

/**
 * 저장소를 DTO로 읽고 쓰는 창구. [SqliteConnector]를 감싸고 엔티티 대신 DTO로 주고받는다.
 * 화면에서는 이 클래스를 직접 쓰지 않고 [LocalOccupyApi]가 구현하는 [com.example.pclectmng.occupy.api.OccupyApi]만 쓴다.
 *
 * - 강의실은 설치된 프로그램([ClassroomDTO.programs])을, 장소사용은 세부내역(과 그 예외)·필요한 프로그램을 함께 읽어 온다.
 * - 쓰기 메서드는 DTO에 함께 담긴 값 중 각 메서드 설명에 적은 것만 저장한다.
 * - [SqliteConnector]와 같이 스레드 안전하지 않다.
 */
class OccupyService(private val db: SqliteConnector) : AutoCloseable {

    companion object {
        const val SCHEMA_VERSION = SqliteConnector.SCHEMA_VERSION

        fun open(file: Path): OccupyService = OccupyService(SqliteConnector.open(file))

        internal fun openInteractive(file: Path): OccupyService = OccupyService(SqliteConnector.openInteractive(file))

        fun openInMemory(): OccupyService = OccupyService(SqliteConnector.openInMemory())
    }

    override fun close() = db.close()

    /** 되돌리기용 복사·복원과 다른 곳의 변경 번호([SqliteConnector.dataVersion]) */
    fun backupTo(target: Path) = db.backupTo(target)
    fun restoreFrom(source: Path) = db.restoreFrom(source)
    fun dataVersion(): Long = db.dataVersion()

    /** [block]을 하나의 트랜잭션으로 실행한다. 예외가 나면 전부 되돌린다. */
    fun <T> transaction(block: OccupyService.() -> T): T = db.transaction { this@OccupyService.block() }

    // =====================================================================
    //  학기
    // =====================================================================

    fun semesters(): List<SemesterDTO> = db.semesters().map { it.toDTO() }

    fun insertSemester(s: SemesterDTO): SemesterDTO = db.insertSemester(s.toEntity()).toDTO()

    fun updateSemester(s: SemesterDTO) = db.updateSemester(s.toEntity())

    /** 사용이 남아 있으면 실패한다. */
    fun deleteSemester(id: SemesterId) = db.deleteSemester(id)

    // =====================================================================
    //  공휴일
    // =====================================================================

    /** 공휴일 목록(날짜순). */
    fun holidays(): List<HolidayDTO> = db.holidays().map { it.toDTO() }

    /** 그 날짜에 이미 공휴일이 있으면 실패한다. */
    fun insertHoliday(h: HolidayDTO) = db.insertHoliday(h.toEntity())

    fun deleteHoliday(date: LocalDate) = db.deleteHoliday(date)

    // =====================================================================
    //  강의실·프로그램
    // =====================================================================

    /** 강의실 목록. 각 강의실에 설치된 프로그램(이름순)을 함께 담는다. */
    fun classrooms(campus: Campus? = null): List<ClassroomDTO> {
        val programs = db.programs()
        val installed = db.classroomPrograms().groupBy({ it.classroomId }, { it.programId })
        return db.classrooms(campus).map { c ->
            val ids = installed[c.id].orEmpty().toSet()
            c.toDTO(programs.filter { it.id in ids }.map { it.toDTO() })
        }
    }

    /** 강의실을 추가한다. 프로그램은 추가한 뒤 [installProgram]으로 설치하므로 [ClassroomDTO.programs]는 비어 있어야 한다. */
    fun insertClassroom(c: ClassroomDTO): ClassroomDTO {
        require(c.programs.isEmpty()) { "강의실을 추가한 뒤 installProgram 으로 프로그램을 설치하세요." }
        return db.insertClassroom(c.toEntity()).toDTO(emptyList())
    }

    /** 캠퍼스·이름·정원을 바꾼다. [ClassroomDTO.programs]는 저장하지 않는다. */
    fun updateClassroom(c: ClassroomDTO) = db.updateClassroom(c.toEntity())

    /** 일정이 남아 있으면 실패한다. */
    fun deleteClassroom(id: ClassroomId) = db.deleteClassroom(id)

    fun programs(): List<ProgramDTO> = db.programs().map { it.toDTO() }

    fun insertProgram(p: ProgramDTO): ProgramDTO = db.insertProgram(p.toEntity()).toDTO()

    fun renameProgram(id: ProgramId, name: String) = db.renameProgram(id, name)

    fun deleteProgram(id: ProgramId) = db.deleteProgram(id)

    /** 프로그램을 설치한 강의실이나 필요로 하는 신청이 있는지 */
    fun programInUse(id: ProgramId): Boolean = db.programInUse(id)

    /** 모든 강의실의 프로그램 설치 정보(설치 구분·설치일·설치자). */
    fun classroomPrograms(): List<ClassroomProgramDTO> = db.classroomPrograms().map { it.toDTO() }

    /** 강의실에 프로그램을 설치한다. 이미 있으면 설치 정보를 덮어쓴다. */
    fun installProgram(cp: ClassroomProgramDTO) = db.installProgram(cp.toEntity())

    fun uninstallProgram(classroomId: ClassroomId, programId: ProgramId) = db.uninstallProgram(classroomId, programId)

    // =====================================================================
    //  장소사용
    // =====================================================================

    /** 장소사용 1건과 그 세부내역(예외 포함)·필요한 프로그램. */
    fun findUsage(id: RoomUsageId): RoomUsageDTO? = db.findUsage(id)?.let { u ->
        val deltas = db.exceptionsOfUsage(id).groupBy({ it.occupancyId }, { it.toDTO() })
        u.toDTO(
            occupancies = db.occupanciesOf(id).map { it.toDTO(deltas[it.id].orEmpty()) },
            programs = db.requiredPrograms(id).map { it.toDTO() },
        )
    }

    fun usagesOf(semesterId: SemesterId, includeCanceled: Boolean = false): List<RoomUsageDTO> =
        withParts(db.usagesOf(semesterId, includeCanceled))

    /** 모든 학기의 장소사용(취소된 것 포함). */
    fun allUsages(): List<RoomUsageDTO> = withParts(db.usages(null))

    internal fun usagesDuring(period: ClosedRange<LocalDate>): List<RoomUsageDTO> = withParts(db.usages(period))

    /**
     * 장소사용 1건을 [RoomUsageDTO.roomOccupancies] 세부내역, [RoomUsageDTO.usingPrograms] 필요한 프로그램과 함께 저장한다.
     * 예외는 저장한 뒤에 걸 수 있으므로 각 세부내역의 [RoomOccupancyDTO.deltas]는 비어 있어야 한다.
     * 새 중복이 생기면 [suppressReason]이 없을 때 저장하지 않고 [SaveResult.Conflicted]를 돌려준다.
     * [allowDuplicates]면 사유 없이도 저장하고 새 중복은 처리되지 않은 채 남는다.
     */
    fun createUsage(usage: RoomUsageDTO, suppressReason: String? = null, allowDuplicates: Boolean = false): SaveResult<RoomUsageId> {
        require(usage.roomOccupancies.all { it.deltas.isEmpty() }) { "새 장소사용에는 예외를 넣을 수 없습니다. 저장한 뒤 추가하세요." }
        return db.createUsage(
            usage.toEntity(),
            usage.roomOccupancies.map { it.toEntity() },
            usage.usingPrograms.map { it.id }.toSet(),
            suppressReason,
            allowDuplicates,
        ).toDTO()
    }

    /** [usage]를 등록하면 생길 중복을 미리 본다. 아무것도 저장하지 않는다. */
    fun previewUsageConflicts(usage: RoomUsageDTO): List<ConflictDTO> =
        db.previewUsageConflicts(usage.toEntity(), usage.roomOccupancies.map { it.toEntity() }).map { it.toDTO() }

    /**
     * 장소사용의 기본 정보(유형·확정 여부·신청일·인원·사용 이름·사용자·부서·연락처·메모)와
     * 필요한 프로그램([RoomUsageDTO.usingPrograms])을 저장한다. 학기·기간·취소 여부·세부내역·예외는 바꾸지 않는다.
     */
    fun updateUsageInfo(usage: RoomUsageDTO) =
        db.updateUsageInfo(usage.toEntity(), usage.usingPrograms.map { it.id }.toSet())

    fun replaceUsage(
        usage: RoomUsageDTO, suppressReason: String? = null, allowDuplicates: Boolean = false,
        splitSources: Map<Int, RoomOccupancyId> = emptyMap(),
    ) =
        db.replaceUsage(usage.toEntity(), usage.roomOccupancies.map { it.toEntity() },
            usage.usingPrograms.map { it.id }.toSet(), suppressReason, allowDuplicates, splitSources).toDTO()

    fun previewReplacement(usage: RoomUsageDTO, splitSources: Map<Int, RoomOccupancyId> = emptyMap()) =
        db.previewReplacement(usage.toEntity(), usage.roomOccupancies.map { it.toEntity() },
            usage.usingPrograms.map { it.id }.toSet(), splitSources).map { it.toDTO() }

    fun deleteUsage(id: RoomUsageId) = db.deleteUsage(id)

    fun deleteOccupancy(id: RoomOccupancyId, scope: EditScope) = db.deleteOccupancy(id, scope)

    /** [deleteOccupancy]가 마지막 일정을 지워 신청까지 없애는지 */
    fun deleteOccupancyRemovesUsage(id: RoomOccupancyId, scope: EditScope): Boolean = db.deleteOccupancyRemovesUsage(id, scope)

    fun cancelUsage(usageId: RoomUsageId) = db.cancelUsage(usageId)

    fun restoreUsage(usageId: RoomUsageId, suppressReason: String? = null): SaveResult<Unit> =
        db.restoreUsage(usageId, suppressReason).toDTO()

    fun confirmUsage(usageId: RoomUsageId) = db.confirmUsage(usageId)

    // =====================================================================
    //  세부내역·예외
    // =====================================================================

    internal fun usageOfOccupancy(id: RoomOccupancyId): RoomUsageDTO? =
        db.findOccupancy(id)?.let { findUsage(it.usageId) }

    /** 모든 세부내역(각각의 예외 포함). */
    fun allOccupancies(): List<RoomOccupancyDTO> {
        val deltas = db.allExceptions().groupBy({ it.occupancyId }, { it.toDTO() })
        return db.allOccupancies().map { it.toDTO(deltas[it.id].orEmpty()) }
    }

    /** 세부내역 [occupancyId]를 [scope] 범위에서 [change]대로 바꾼다. */
    fun editOccupancy(
        occupancyId: RoomOccupancyId,
        scope: EditScope,
        change: ScheduleChange,
        suppressReason: String? = null,
        alignModified: Boolean = false,
        resetFirst: Boolean = false,
    ): SaveResult<Unit> = db.editOccupancy(occupancyId, scope, change, suppressReason, alignModified, resetFirst).toDTO()

    /**
     * 일정 수정 대화상자의 저장: [occ]를 [scope] 범위에서 적힌 값(시간·강의실)으로 맞춘다.
     * 하루만 고치는데 값이 규칙과 같으면 그 날짜를 규칙대로 되돌린다. 그 밖에는 기존 예외의 해제까지 포함해
     * 변경 전후를 한 번만 비교한다([editOccupancy]의 resetFirst).
     */
    fun saveScheduleEdit(
        occ: RoomOccupancyDTO, scope: EditScope, startTime: LocalTime, endTime: LocalTime, classroomId: ClassroomId,
        alignModified: Boolean = false, suppressReason: String? = null, moveReason: String? = null,
    ): SaveResult<Unit> {
        if (startTime == occ.startTime && endTime == occ.endTime && classroomId == occ.classroomId) {
            when (scope) {
                is EditScope.OnlyDate -> return restoreOccurrence(occ.id, scope.date, suppressReason)
                is EditScope.Period -> return restoreExceptionsIn(occ.id, scope.from, scope.to, setOf(ExceptionType.MODIFY), suppressReason)
                else -> Unit
            }
        }
        val change = ScheduleChange(
            classroomId = classroomId.takeIf { it != occ.classroomId },
            startTime = startTime.takeIf { it != occ.startTime || (scope !is EditScope.OnlyDate && scope !is EditScope.Period) },
            endTime = endTime.takeIf { it != occ.endTime },
            reason = moveReason?.trim()?.ifEmpty { null },
        )
        return editOccupancy(occ.id, scope, change, suppressReason, alignModified, resetFirst = true)
    }

    /** [occ]의 [sourceDate] 하루를 [targetDate] 날짜([classroomId], [startTime]~[endTime])로 옮긴다. */
    fun moveOccurrenceToDate(
        occ: RoomOccupancyDTO,
        sourceDate: LocalDate,
        targetDate: LocalDate,
        startTime: LocalTime,
        endTime: LocalTime,
        classroomId: ClassroomId,
        reason: String? = null,
        suppressReason: String? = null,
    ): SaveResult<Unit> = db.moveOccurrenceToDate(
        occupancyId = occ.id,
        sourceDate = sourceDate,
        targetDate = targetDate,
        startTime = startTime,
        endTime = endTime,
        classroomId = classroomId,
        reason = reason,
        suppressReason = suppressReason,
    ).toDTO()

    /** 세부내역 [occupancyId]의 [date] 하루 사용분을 취소한다. 그 날짜에 이미 변경이 있으면 취소가 대신한다. */
    fun cancelOccurrence(occupancyId: RoomOccupancyId, date: LocalDate) = db.cancelOccurrence(occupancyId, date)

    /** 세부내역 [occupancyId]의 [date] 하루를 규칙대로 되돌린다. 그 날짜에 걸린 변경·취소를 걷는다. */
    fun restoreOccurrence(occupancyId: RoomOccupancyId, date: LocalDate, suppressReason: String? = null) = db.restoreOccurrence(occupancyId, date, suppressReason).toDTO()

    /** 세부내역 [occupancyId]의 [from]~[to] 기간에서 [types] 예외를 걷어 규칙대로 되돌린다. */
    fun restoreExceptionsIn(
        occupancyId: RoomOccupancyId,
        from: LocalDate,
        to: LocalDate,
        types: Set<ExceptionType> = ExceptionType.entries.toSet(),
        suppressReason: String? = null,
    ) = db.restoreExceptionsIn(occupancyId, from, to, types, suppressReason).toDTO()

    fun deleteException(exceptionId: RoomOccupancyDeltaId) = db.deleteException(exceptionId).toDTO()

    // =====================================================================
    //  사용현황·중복
    // =====================================================================

    /** [classroomId] 강의실의 [from]~[to] 실제 사용분(예외 적용, 취소 제외). */
    fun effectiveOccupancies(classroomId: ClassroomId, from: LocalDate, to: LocalDate): List<EffectiveOccupancyDTO> =
        db.effectiveOccupancies(classroomId, from, to).map { it.toDTO() }

    /** 모든 강의실의 [from]~[to] 실제 사용분. */
    fun effectiveOccupanciesBetween(from: LocalDate, to: LocalDate): List<EffectiveOccupancyDTO> =
        db.effectiveOccupanciesBetween(from, to).map { it.toDTO() }

    internal fun effectiveOccupanciesFrom(from: LocalDate): List<EffectiveOccupancyDTO> =
        db.effectiveOccupanciesFrom(from).map { it.toDTO() }

    /** 무시 처리되지 않은 중복. 인자를 주면 그 강의실/기간으로 좁힌다. */
    fun conflicts(classroomId: ClassroomId? = null, from: LocalDate? = null, to: LocalDate? = null): List<ConflictDTO> =
        db.conflicts(classroomId, from, to).map { it.toDTO() }

    fun allDuplicates(): List<ConflictDTO> = db.allDuplicates().map { it.toDTO() }

    fun suppressDuplicateOccupancies(): List<SuppressDuplicateOccupancyDTO> = db.suppressDuplicateOccupancies().map { it.toDTO() }

    /** 두 세부내역의 중복 경고를 사유와 함께 무시한다. */
    fun suppressDuplicate(suppression: SuppressDuplicateOccupancyDTO) = db.suppressDuplicate(suppression.toEntity())

    fun unsuppressDuplicate(occupancyIdA: RoomOccupancyId, occupancyIdB: RoomOccupancyId) = db.unsuppressDuplicate(occupancyIdA, occupancyIdB)

    // =====================================================================
    //  변환 도우미
    // =====================================================================

    /** 여러 장소사용의 세부내역(예외 포함)·필요한 프로그램을 한꺼번에 읽어 붙인다. 순서는 [findUsage]와 같다. */
    private fun withParts(usages: List<RoomUsageEntity>): List<RoomUsageDTO> {
        if (usages.isEmpty()) return emptyList()
        val parts = db.usageParts(usages.map { it.id })
        val deltas = parts.deltas.groupBy({ it.occupancyId }, { it.toDTO() })
        val occupanciesByUsage = parts.rules
            .sortedWith(compareBy({ it.startDate }, { it.days.min() }, { it.startTime }, { it.id }))
            .groupBy({ it.usageId }, { it.toDTO(deltas[it.id].orEmpty()) })
        val needed = parts.programs.groupBy({ it.usageId }, { it.programId })
        val programs = db.programs()
        return usages.map { u ->
            val programIds = needed[u.id].orEmpty().toSet()
            u.toDTO(
                occupancies = occupanciesByUsage[u.id].orEmpty(),
                programs = programs.filter { it.id in programIds }.map { it.toDTO() },
            )
        }
    }

    private fun <T> DbSaveResult<T>.toDTO(): SaveResult<T> = when (this) {
        is DbSaveResult.Saved -> SaveResult.Saved(value, suppressedConflicts.map { it.toDTO() })
        is DbSaveResult.Conflicted -> SaveResult.Conflicted(conflicts.map { it.toDTO() })
    }
}
