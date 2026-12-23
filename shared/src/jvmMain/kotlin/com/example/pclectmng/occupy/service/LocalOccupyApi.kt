package com.example.pclectmng.occupy.service

import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

import com.example.pclectmng.occupy.model.TargetKind

import com.example.pclectmng.occupy.DTO.AboutDTO
import com.example.pclectmng.occupy.DTO.allowedPeriod
import com.example.pclectmng.occupy.format.period
import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.ClassroomProgramDTO
import com.example.pclectmng.occupy.DTO.ConflictDTO
import com.example.pclectmng.occupy.DTO.EffectiveOccupancyDTO
import com.example.pclectmng.occupy.DTO.effectiveOccupancies
import com.example.pclectmng.occupy.DTO.HolidayDTO
import com.example.pclectmng.occupy.DTO.MoveOptionsDTO
import com.example.pclectmng.occupy.DTO.ProgramDTO
import com.example.pclectmng.occupy.DTO.RoomFitDTO
import com.example.pclectmng.occupy.DTO.RoomOccupancyDTO
import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.DTO.SuppressDuplicateOccupancyDTO
import com.example.pclectmng.occupy.DTO.UsageListDTO
import com.example.pclectmng.occupy.api.ApiError
import com.example.pclectmng.occupy.api.ApiException
import com.example.pclectmng.occupy.api.UndoSupport
import com.example.pclectmng.occupy.api.BookingRequest
import com.example.pclectmng.occupy.api.BookingReview
import com.example.pclectmng.occupy.api.DeleteOccupancyReview
import com.example.pclectmng.occupy.api.EditRange
import com.example.pclectmng.occupy.api.OccupyApi
import com.example.pclectmng.occupy.api.ConflictApproval
import com.example.pclectmng.occupy.api.RoomSearchQuery
import com.example.pclectmng.occupy.api.SaveResult
import com.example.pclectmng.occupy.api.ScheduleEditRequest
import com.example.pclectmng.occupy.api.ScheduleEditReview
import com.example.pclectmng.occupy.api.ScheduleEditTarget
import com.example.pclectmng.occupy.api.UsageListQuery
import com.example.pclectmng.occupy.db.ConstraintViolation
import com.example.pclectmng.occupy.domain.BookingForm
import com.example.pclectmng.occupy.domain.check
import com.example.pclectmng.occupy.domain.dropsModified
import com.example.pclectmng.occupy.domain.scope
import com.example.pclectmng.occupy.domain.fitRooms
import com.example.pclectmng.occupy.domain.nextSemester
import com.example.pclectmng.occupy.export.usageWorkbookBytes
import com.example.pclectmng.occupy.format.label
import com.example.pclectmng.occupy.format.today
import com.example.pclectmng.occupy.model.Campus
import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.model.EditScope
import com.example.pclectmng.occupy.model.ExceptionType
import com.example.pclectmng.occupy.model.ProgramId
import com.example.pclectmng.occupy.model.RoomOccupancyId
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.model.SemesterId
import com.example.pclectmng.occupy.model.UsageType
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.LocalTime
import kotlinx.datetime.toKotlinLocalTime
import com.example.pclectmng.occupy.domain.moveOptions as decideMoveOptions
import com.example.pclectmng.occupy.domain.reviewScheduleEdit as decideScheduleEdit
import com.example.pclectmng.occupy.domain.usageList as buildUsageList

/**
 * [OccupyApi]를 이 프로세스 안의 저장소([OccupyService])로 구현한다. 웹 서버로 나누면 이 클래스가 서버 쪽 처리기가 된다.
 *
 *  - 호출 하나를 트랜잭션 하나로 실행한다. 실패하면 그 호출에서 한 일은 전부 되돌린다.
 *  - 저장소·규칙 위반 예외는 모두 [ApiException]으로 바꿔 내보낸다.
 *  - 화면에서 보낸 값은 저장 직전에 저장소에서 다시 읽은 자료와 견주어 검사한다.
 *  - 오늘 날짜와 지금 시각은 [today]·[now]로 이쪽에서 정한다.
 */
class LocalOccupyApi(
    private val service: OccupyService,
    private val today: () -> LocalDate = ::today,
    private val now: () -> LocalTime = { java.time.LocalTime.now().toKotlinLocalTime() },
) : OccupyApi, UndoSupport {

    private val lock = ReentrantLock()

    override fun point(file: java.nio.file.Path) = lock.withLock { service.backupTo(file) }

    override fun restore(file: java.nio.file.Path) = lock.withLock { service.restoreFrom(file) }

    override fun dataVersion(): Long = lock.withLock { service.dataVersion() }

    /**
     * 호출 하나를 트랜잭션 하나로 실행하고, 실패를 갈래와 문장을 갖춘 [ApiException]으로 내보낸다.
     * [say]는 이 동작에서 그 갈래의 실패를 더 알맞게 알리는 문장이다(없으면 갈래의 기본 문장).
     */
    private fun <T> call(vararg say: Pair<ApiError, String>, block: OccupyService.() -> T): T = try {
        // 화면 스레드와 작업 스레드에서 함께 불려도 호출이 하나씩 차례로 실행되게 한다(연결은 하나다).
        lock.withLock { service.transaction(block) }
    } catch (e: Exception) {
        val failure = e.toApiException()
        throw say.firstOrNull { it.first == failure.error }?.let { ApiException(failure.error, it.second, failure, failure.target) } ?: failure
    }

    private fun invalid(message: String): Nothing = throw ApiException(ApiError.INVALID, message)

    private fun notFound(kind: TargetKind): Nothing = throw ApiException(ApiError.NOT_FOUND, missingSentence(kind), target = kind)

    // =====================================================================
    //  기준 정보
    // =====================================================================

    override fun about(): AboutDTO = call {
        AboutDTO(OccupyService.SCHEMA_VERSION, semesters().sumOf { usagesOf(it.id, includeCanceled = true).size })
    }

    override fun semesters(): List<SemesterDTO> = call { semesters() }

    override fun suggestNextSemester(): SemesterDTO = call { nextSemester(semesters(), today()) }

    // 0일 경우 기존에 존재하지 않던 학기 DTO
    override fun saveSemester(semester: SemesterDTO): SemesterDTO = call(ApiError.DUPLICATE to "이미 존재하는 학기입니다.") {
        if (semester.id.value != 0L) {
            // 기간을 줄여 이 학기의 사용이 학기 범위(직전 방학 시작일~방학 종료일) 밖으로 넘어가면 저장하지 않는다. 취소된 사용도 학기에 남는 기록이라 함께 본다.
            val whole = semester.allowedPeriod(semesters())
            val outside = usagesOf(semester.id, true).filter { it.startDate < whole.start || it.endDate > whole.endInclusive }
            if (outside.isNotEmpty()) invalid(
                "이 학기의 사용 ${outside.size}건이 새 기간(${period(whole.start, whole.endInclusive)})을 벗어납니다. " +
                    outside.take(3).joinToString(", ") { "‘${it.usageName}’ ${period(it.startDate, it.endDate)}" } + (if (outside.size > 3) " 외" else "") +
                    ". 사용 기간을 먼저 고치세요.",
            )
        }
        if (semester.id.value == 0L) insertSemester(semester) else semester.also { updateSemester(it) }
    }

    override fun deleteSemester(id: SemesterId) = call(ApiError.IN_USE to "신청 내역이 있는 학기는 삭제할 수 없습니다.") { deleteSemester(id) }

    override fun holidays(): List<HolidayDTO> = call { holidays() }

    override fun addHoliday(date: LocalDate, name: String): HolidayDTO = call(ApiError.DUPLICATE to "같은 날짜의 공휴일이 이미 존재합니다.") {
        if (name.isBlank()) invalid("공휴일 이름을 입력하세요.")
        HolidayDTO(date, name.trim()).also { insertHoliday(it) }
    }

    override fun deleteHoliday(date: LocalDate) = call { deleteHoliday(date) }

    // 강의실 조회
    override fun classrooms(campus: Campus?): List<ClassroomDTO> = call { classrooms(campus) }

    //강의실에 설치된 프로그램
    override fun classroomPrograms(): List<ClassroomProgramDTO> = call { classroomPrograms() }

    override fun saveClassroom(room: ClassroomDTO, installs: List<ClassroomProgramDTO>): ClassroomDTO = call(ApiError.DUPLICATE to "같은 이름의 강의실이 이미 존재합니다.") {
        if (room.brokenSeats > room.capacity) invalid("고장 PC 수는 정원 이하로 입력하세요.")
        val saved = if (room.id.value == 0L) insertClassroom(room.copy(programs = emptyList())) else room.also { updateClassroom(it) }
        val wanted = installs.map { it.copy(classroomId = saved.id) }
        val current = classroomPrograms().filter { it.classroomId == saved.id }
        current.filter { old -> wanted.none { it.programId == old.programId } }.forEach { uninstallProgram(saved.id, it.programId) }
        (wanted - current.toSet()).forEach { installProgram(it) }
        saved
    }

    override fun deleteClassroom(id: ClassroomId) = try {
        call {
            if (classroomPrograms().any { it.classroomId == id }) throw ApiException(ApiError.IN_USE, ROOM_IN_USE)
            deleteClassroom(id)
        }
    } catch (e: ApiException) {
        if (e.error != ApiError.IN_USE) throw e
        // 지난 사용도 외래 키로 보호된다. 앞으로의 사용이 있으면 확인하는 사이에 다른 곳에서 등록한 것이다.
        val upcoming = upcomingOccupancies().any { it.classroomId == id }
        throw ApiException(
            ApiError.IN_USE,
            if (upcoming) "다른 인스턴스에서 이 강의실에 먼저 사용을 등록했습니다." else ROOM_IN_USE,
            e,
        )
    }

    override fun upcomingOccupancies(): List<EffectiveOccupancyDTO> = call {
        val day = today()
        val time = now()
        effectiveOccupanciesFrom(day).filter { it.date > day || it.endTime > time }
    }

    // =====================================================================
    //  프로그램 관련
    // =====================================================================
    override fun programs(): List<ProgramDTO> = call { programs() }

    override fun addProgram(name: String): ProgramDTO = call(ApiError.DUPLICATE to "같은 이름의 프로그램이 이미 존재합니다.") { insertProgram(ProgramDTO(name = name.trim())) }

    override fun renameProgram(id: ProgramId, name: String) = call(ApiError.DUPLICATE to "같은 이름의 프로그램이 이미 존재합니다.") { renameProgram(id, name.trim()) }

    override fun deleteProgram(id: ProgramId) = call {
        // 화면에서는 쓰이지 않는 프로그램만 지울 수 있다. 확인 창을 연 사이 다른 곳에서 설치했거나 신청에 넣었으면 지우지 않는다.
        if (programInUse(id)) throw ApiException(ApiError.IN_USE, PROGRAM_IN_USE)
        deleteProgram(id)
    }

    // =====================================================================
    //  강의실 사용 조회
    // =====================================================================

    override fun findUsage(id: RoomUsageId): RoomUsageDTO? = call { findUsage(id) }

    private fun checkSelection(ids: List<RoomUsageId>) {
        if (ids.isEmpty()) invalid("처리할 신청을 선택하세요.")
        if (ids.distinct().size != ids.size) invalid("같은 신청이 여러 번 선택되었습니다. 다시 선택하세요.")
    }

    private fun OccupyService.requireSelection(ids: List<RoomUsageId>): List<RoomUsageDTO> {
        checkSelection(ids)
        return ids.map { findUsage(it) ?: notFound(TargetKind.USAGE) }
    }

    override fun selectedUsages(ids: List<RoomUsageId>): List<RoomUsageDTO> = call { requireSelection(ids) }

    override fun usagesOf(semesterId: SemesterId, includeCanceled: Boolean): List<RoomUsageDTO> = call { usagesOf(semesterId, includeCanceled) }

    override fun allUsages(): List<RoomUsageDTO> = call { allUsages() }

    override fun allOccupancies(): List<RoomOccupancyDTO> = call { allOccupancies() }

    override fun effectiveOccupancies(classroomId: ClassroomId, from: LocalDate, to: LocalDate): List<EffectiveOccupancyDTO> =
        call { effectiveOccupancies(classroomId, from, to) }

    override fun effectiveOccupanciesBetween(from: LocalDate, to: LocalDate): List<EffectiveOccupancyDTO> =
        call { effectiveOccupanciesBetween(from, to) }

    override fun conflicts(classroomId: ClassroomId?, from: LocalDate?, to: LocalDate?): List<ConflictDTO> =
        call { conflicts(classroomId, from, to) }

    override fun allDuplicates(): List<ConflictDTO> = call { allDuplicates() }

    override fun suppressDuplicateOccupancies(): List<SuppressDuplicateOccupancyDTO> = call { suppressDuplicateOccupancies() }

    override fun usageList(query: UsageListQuery): UsageListDTO = call {
        val period = query.month?.let {
            val first = LocalDate(it.year, it.month, 1)
            first..first.plus(1, DateTimeUnit.MONTH).minus(1, DateTimeUnit.DAY)
        }
        val usages = if (period != null) usagesDuring(period) else query.semesterId?.let { usagesOf(it, includeCanceled = true) }.orEmpty()
        if (usages.isEmpty()) return@call UsageListDTO(emptyList(), emptyList())
        // 다른 학기와도 겹칠 수 있으므로 중복은 학기 대신 신청의 실제 기간으로 좁힌다.
        val from = period?.start ?: usages.minOf { it.startDate }
        val to = period?.endInclusive ?: usages.maxOf { it.endDate }
        buildUsageList(usages, conflicts(from = from, to = to), classrooms().associate { it.id to it.name }, query, today(), holidays().map { it.date }.toSet())
    }

    override fun findRooms(query: RoomSearchQuery): List<RoomFitDTO> = call {
        val occupancies = busyOn(query.dates.distinct().sorted())
        fitRooms(classrooms(query.campus), query.minCapacity, query.programs, occupancies, query.start..<query.end)
    }

    override fun moveOptions(occupancyId: RoomOccupancyId, date: LocalDate): MoveOptionsDTO = call {
        val (usage, rule) = load(occupancyId)
        decideMoveOptions(usage, rule, date, classrooms(), effectiveOccupanciesBetween(date, date))
    }

    override fun moveOptions(occupancyId: RoomOccupancyId, dates: List<LocalDate>): MoveOptionsDTO = call {
        val days = dates.distinct().sorted()
        if (days.isEmpty()) invalid(NO_DATES_CHOSEN)
        val (usage, rule) = load(occupancyId)
        decideMoveOptions(usage, rule, days, classrooms(), busyOn(days))
    }

    /** [days] 날짜들의 모든 실제 사용. 멀리 떨어진 두 날짜 사이의 학기까지 펼치지 않도록 같은 달 안에서만 묶어 달마다 한 번씩 읽는다. */
    private fun OccupyService.busyOn(days: List<LocalDate>): List<EffectiveOccupancyDTO> {
        val wanted = days.toSet()
        return days.groupBy { it.year to it.month }.values.flatMap { month ->
            effectiveOccupanciesBetween(month.min(), month.max()).filter { it.date in wanted }
        }
    }

    /** 일정 [id]와 그 신청을 저장소에서 다시 읽는다(날짜별 변경 포함). */
    private fun OccupyService.load(id: RoomOccupancyId): Pair<RoomUsageDTO, RoomOccupancyDTO> {
        val usage = usageOfOccupancy(id) ?: notFound(TargetKind.OCCUPANCY)
        return usage to usage.roomOccupancies.first { it.id == id }
    }

    // =====================================================================
    //  사용 등록·신청 수정·확정·취소
    // =====================================================================

    /**
     * 양식이 번호로 가리킨 학기와 수정하는 신청을 저장소에서 다시 읽어 붙인다. 원래 일정의 번호가 그 신청의 것인지도 확인한다.
     * 수정하는 신청이 양식을 열 때 읽은 것([BookingRequest.editingSeen])과 다르면 거절한다. 낡은 양식의 값으로 덮어쓰이지 않게 한다.
     */
    private fun OccupyService.formOf(request: BookingRequest): BookingForm {
        val editing = request.editingId?.let { findUsage(it) ?: notFound(TargetKind.USAGE) }
        if (editing != null && !editing.unchangedSince(request.editingSeen)) invalid(USAGE_CHANGED)
        val known = editing?.roomOccupancies.orEmpty().map { it.id }.toSet()
        val referenced = request.rules.flatMap { listOfNotNull(it.originalId, it.splitFromId) } + request.dates.values.flatten().mapNotNull { it.originalId }
        if (request.rules.any { it.originalId != null && it.splitFromId != null }) invalid(USAGE_CHANGED)
        if (referenced.any { it !in known }) invalid(USAGE_CHANGED)
        val all = semesters()
        val semester = all.find { it.id == request.semesterId }
        return BookingForm(request, semester, editing, today(), semester?.allowedPeriod(all))
    }

    override fun reviewBooking(request: BookingRequest): BookingReview = call {
        val rooms = classrooms()
        val form = try {
            formOf(request)
        } catch (e: ApiException) {
            return@call BookingReview(
                emptyList(), emptyList(), listOf("중복 확인 실패 · ${previewSentence(e)}"), emptyList(), emptyList(), emptyList(),
                movingClass = false, people = request.headcount.toIntOrNull() ?: 0, start = null, end = null, total = 0,
                conflicts = emptyList(), conflictCheckFailed = true,
            )
        }
        val check = form.check(rooms, programs())
        val semester = form.semester
        val start = check.start
        val end = check.end
        val preview = runCatching {
            if (semester == null || start == null || end == null) emptyList()
            else {
                val draft = RoomUsageDTO(
                    id = form.editing?.id ?: RoomUsageId(0), usageType = form.type, isPending = request.pending && form.type != UsageType.BLOCK,
                    semesterId = semester.id, appliedOn = form.editing?.appliedOn ?: today(), headcount = 1, usageName = "미리보기", userName = "미리보기",
                    startDate = start, endDate = end, roomOccupancies = check.occupancies, usingPrograms = emptyList(),
                )
                if (form.editing == null) previewUsageConflicts(draft) else previewReplacement(draft, check.splitSources)
            }
        }
        // 추천: 정원·프로그램이 맞고, 이 신청의 모든 날짜·시간에 비어 있는 강의실. 일정을 아직 적지 않았으면 정원·프로그램만 본다.
        val fit = fitRooms(rooms, form.people, form.requiredPrograms).filter { it.isSuitable }.map { it.room }
        val slots = check.occupancies.flatMap { o -> o.occurrenceDates().map { Triple(it, o.startTime, o.endTime) }.toList() }
        val taken = if (fit.isEmpty() || slots.isEmpty() || start == null || end == null) emptySet()
        else effectiveOccupanciesBetween(start, end)
            .filter { b -> b.usageId != form.editing?.id && slots.any { (d, s, e) -> b.date == d && b.startTime < e && s < b.endTime } }
            .map { it.classroomId }.toSet()
        BookingReview(
            occupancies = check.occupancies, labels = check.labels,
            problems = check.problems + listOfNotNull(
                // 어긋나는 날짜는 양식 확인에서 이미 알렸다. 같은 까닭으로 미리보기가 실패한 것은 다시 적지 않는다.
                preview.exceptionOrNull()?.takeUnless { it is ConstraintViolation.ExceptionTimeInverted && check.problems.isNotEmpty() }
                    ?.let { "중복 확인 실패 · ${previewSentence(it)}" },
            ),
            notes = check.notes, usedRooms = check.usedRooms,
            suitableRooms = fit.filter { it.id !in taken },
            movingClass = check.movingClass, people = form.people, start = start, end = end, total = check.total,
            conflicts = preview.getOrDefault(emptyList()), conflictCheckFailed = preview.isFailure,
            droppedChanges = check.droppedChanges,
        )
    }

    override fun saveBooking(request: BookingRequest, approval: ConflictApproval?): SaveResult<RoomUsageId> = call(ApiError.IN_USE to GONE_WHILE_BOOKING) {
        val form = formOf(request)
        val programs = programs()
        // 양식을 여는 동안 다른 곳에서 지운 학기·프로그램을 가리키면, 빼고 저장하지 않고 거절한다.
        if (request.semesterId != null && form.semester == null || form.requiredPrograms.any { id -> programs.none { it.id == id } }) {
            throw ApiException(ApiError.IN_USE, GONE_WHILE_BOOKING)
        }
        val check = form.check(classrooms(), programs)
        val semester = form.semester
        val start = check.start
        val end = check.end
        if (check.problems.isNotEmpty() || semester == null || start == null || end == null) {
            invalid(check.problems.firstOrNull() ?: "일정을 입력하세요.")
        }
        val editing = form.editing
        if (editing?.isCanceled == true) invalid("취소된 신청은 수정할 수 없습니다.")
        val usage = RoomUsageDTO(
            id = editing?.id ?: RoomUsageId(0), memo = request.memo.trim().ifEmpty { null },
            usageType = form.type, isPending = request.pending && form.type != UsageType.BLOCK, semesterId = semester.id,
            appliedOn = form.appliedOn ?: today(), headcount = form.people.takeIf { it > 0 }, usageName = form.name.trim(), userName = form.user.trim(),
            applicantName = request.applicant.trim().ifEmpty { null }, department = request.department.trim().ifEmpty { null },
            userContact = request.contact.trim().ifEmpty { null }, startDate = start, endDate = end,
            roomOccupancies = check.occupancies, usingPrograms = programs.filter { it.id in form.requiredPrograms },
        )
        fun save(reason: String?, leave: Boolean = false) = if (editing == null) createUsage(usage, reason, leave)
            else replaceUsage(usage, reason, leave, check.splitSources)
        val result = save(null)
        val reason = approval?.reason?.trim()?.ifEmpty { null }
        // 사유 없이 그대로 등록하기로 했으면 중복을 처리하지 않은 채 저장한다.
        val leave = reason == null && approval?.leaveUnresolved == true
        if (result !is SaveResult.Conflicted || reason == null && !leave) return@call result
        // 첫 시도는 중복이 있어 되돌려졌다. 화면에서 확인한 중복과 같을 때만 사유를 붙여 저장한다.
        // 확인한 뒤 다른 곳에서 등록한 일정과의 중복까지 같은 사유로 무시되지 않게 한다.
        val own: (RoomUsageId) -> Boolean = { if (editing != null) it == editing.id else findUsage(it) == null }
        if (result.conflicts.map { it.apartFrom(own) }.toSet() != approval.conflicts.map { it.apartFrom(own) }.toSet()) return@call result
        val kept = approval.leave.map { it.apartFrom(own) }.toSet()
        if (reason == null || kept.isEmpty()) return@call save(reason, leave)
        // 일부만 사유로 무시한다. 사유 없이 저장한 뒤, 남기기로 한 중복과 같은 일정 쌍이 아닌 쌍에만 사유를 기록한다.
        // 새 신청은 저장하면 [own]으로 가려지지 않으므로 견줄 값은 저장 전에 만든다.
        val approved = approval.conflicts.map { it.apartFrom(own) }.toSet() - kept
        val saved = save(null, leave = true)
        if (saved !is SaveResult.Saved) return@call saved
        val mine: (RoomUsageId) -> Boolean = { it == saved.value }
        val now = conflicts().filter { mine(it.usageId1) || mine(it.usageId2) }
        val leftPairs = now.filter { it.apartFrom(mine) in kept }.map { it.occupancyId1 to it.occupancyId2 }.toSet()
        val suppressed = now.filter { it.apartFrom(mine) in approved && (it.occupancyId1 to it.occupancyId2) !in leftPairs }
        suppressed.map { it.occupancyId1 to it.occupancyId2 }.distinct().forEach { (a, b) ->
            suppressDuplicate(SuppressDuplicateOccupancyDTO.of(a, b, reason))
        }
        SaveResult.Saved(saved.value, suppressed)
    }

    override fun confirmUsages(ids: List<RoomUsageId>) = call { ids.forEach { confirmUsage(it) } }

    override fun cancelUsages(ids: List<RoomUsageId>) = call {
        checkSelection(ids)
        ids.forEach { cancelUsage(it) }
    }

    override fun restoreUsage(id: RoomUsageId, approval: ConflictApproval?, seen: RoomUsageDTO?): SaveResult<Unit> = call {
        val usage = findUsage(id) ?: notFound(TargetKind.USAGE)
        if (seen != null && !usage.unchangedSince(seen)) invalid(USAGE_CHANGED)
        if (!usage.isCanceled) invalid("취소된 신청이 아닙니다.")
        val result = restoreUsage(id, null)
        val reason = approval?.reason?.trim()?.ifEmpty { null }
        if (result !is SaveResult.Conflicted || reason == null) return@call result
        if (result.conflicts.toSet() != approval.conflicts.toSet()) return@call result
        restoreUsage(id, reason)
    }

    override fun deleteUsages(ids: List<RoomUsageId>) = call {
        checkSelection(ids)
        ids.forEach { deleteUsage(it) }
    }

    // =====================================================================
    //  일정 수정·삭제
    // =====================================================================

    override fun scheduleEditTarget(usageId: RoomUsageId, occupancyId: RoomOccupancyId?, date: LocalDate?): ScheduleEditTarget = call {
        if (occupancyId == null || date == null) invalid("수정할 일정을 다시 선택하세요.")
        val usage = findUsage(usageId) ?: notFound(TargetKind.USAGE)
        val rule = usage.roomOccupancies.firstOrNull { it.id == occupancyId } ?: notFound(TargetKind.OCCUPANCY)
        if (usage.isCanceled) invalid("취소된 신청의 일정은 수정할 수 없습니다.")
        if (!rule.heldOn(date)) {
            invalid("선택한 날짜에 일정이 없습니다.")
        }
        ScheduleEditTarget(usage.usageName, rule, date)
    }

    override fun reviewScheduleEdit(edit: ScheduleEditRequest): ScheduleEditReview = call {
        val (usage, occ) = load(edit.occupancyId)
        if (occ != edit.seen) return@call ScheduleEditReview(SCHEDULE_CHANGED, changed = false, needsMoveConfirm = false, affectedCount = null)
        val review = decideScheduleEdit(usage, occ, edit)
        val st = edit.startTime
        val et = edit.endTime
        if (st == null || et == null || st >= et) return@call review
        val single = !occ.isRepeated
        val dates: List<LocalDate> = when (edit.range) {
            EditRange.ONLY -> listOfNotNull(edit.targetDate ?: edit.date)
            EditRange.PERIOD -> {
                val f = edit.effectiveFrom
                val t = edit.effectiveTo
                if (f != null && t != null && f <= t) usage.effectiveOccupancies(occ).map { it.date }.filter { it in f..t }.toList() else emptyList()
            }
            EditRange.FROM -> edit.effectiveFrom?.let { f -> usage.effectiveOccupancies(occ).map { it.date }.filter { it >= f }.toList() }.orEmpty()
            EditRange.ALL -> if (single) listOfNotNull(edit.targetDate ?: edit.date) else usage.effectiveOccupancies(occ).map { it.date }.toList()
        }.distinct().sorted()
        val others = busyOn(dates).filter { it.occupancyId != occ.id }
        val roomFits = fitRooms(
            classrooms(),
            occ.headcount ?: usage.headcount ?: 0,
            usage.usingPrograms.map { it.id },
            others,
            st..<et,
        )
        review.copy(roomFits = roomFits)
    }

    override fun saveScheduleEdit(edit: ScheduleEditRequest, approval: ConflictApproval?): SaveResult<Unit> = call {
        val (usage, occ) = load(edit.occupancyId)
        // 수정 창을 연 뒤 다른 곳에서 고친 일정은, 창에 채워져 있던 옛 값으로 되돌리지 않도록 거절한다.
        if (occ != edit.seen) invalid(SCHEDULE_CHANGED)
        decideScheduleEdit(usage, occ, edit).issue?.let { invalid(it) }
        if (usage.isCanceled) invalid("취소된 신청의 일정은 수정할 수 없습니다.")
        val single = !occ.isRepeated
        val targetDate = edit.targetDate
        // 반복 일정의 하루를 다른 날짜로 옮기는 보강은 없다. 그날은 휴강하고 새 날짜는 따로 등록한다. 날짜를 옮기는 것은 한 번뿐인 일정만이다.
        if (!single && targetDate != null && targetDate != edit.date) invalid(REPEATED_DATE_MOVE)
        val movingDate = single && targetDate != null && targetDate != edit.date
        // 범위와 일시 변경을 지우는지는 저장 전 검사(decideScheduleEdit)와 같은 함수로 정한다.
        fun apply(reason: String?) = if (movingDate) {
            moveOccurrenceToDate(
                occ = occ,
                sourceDate = edit.date,
                targetDate = targetDate,
                startTime = edit.startTime!!,
                endTime = edit.endTime!!,
                classroomId = edit.classroomId,
                reason = edit.reason,
                suppressReason = reason,
            )
        } else {
            saveScheduleEdit(
                occ, checkNotNull(edit.scope()), edit.startTime!!, edit.endTime!!, edit.classroomId,
                alignModified = edit.dropsModified(occ),
                moveReason = edit.reason.takeIf { edit.range == EditRange.ONLY || edit.range == EditRange.PERIOD },
                suppressReason = reason,
            )
        }
        val result = apply(null)
        if (result !is SaveResult.Conflicted || approval == null) return@call result
        val suppressed = suppressDuplicateOccupancies().map { it.occupancyId1 to it.occupancyId2 }.toSet()
        if (result.conflicts.any { (it.occupancyId1 to it.occupancyId2) !in suppressed }) {
            invalid("기존 중복 사유가 변경되었습니다. 중복을 다시 확인하세요.")
        }
        // 첫 시도는 중복이 있으면 되돌려진다. 같은 트랜잭션 안에서 확인한 내용에만 사유를 붙인다.
        if (approval.reason.isBlank() || result.conflicts.toSet() != approval.conflicts.toSet()) return@call result
        apply(approval.reason.trim())
    }

    override fun moveOccurrence(occupancyId: RoomOccupancyId, date: LocalDate, classroomId: ClassroomId, reason: String): SaveResult<Unit> = call {
        val (usage, rule) = load(occupancyId)
        if (reason.isBlank()) invalid("이 날짜만 이동하는 사유를 입력하세요.")
        if (usage.isCanceled) invalid("취소된 신청의 일정은 옮길 수 없습니다.")
        val delta = rule.deltas.firstOrNull { date in it.startDate..it.endDate }
        if (!rule.heldOn(date)) invalid("선택한 날짜에 일정이 없습니다.")
        if (usage.usageType == UsageType.BLOCK) invalid("대여불가는 다른 강의실로 옮길 수 없습니다.")
        saveScheduleEdit(
            rule, EditScope.OnlyDate(date), delta?.newStartTime ?: rule.startTime, delta?.newEndTime ?: rule.endTime,
            classroomId, moveReason = reason.trim(),
        )
    }

    override fun moveOccurrences(occupancyId: RoomOccupancyId, dates: List<LocalDate>, classroomId: ClassroomId, reason: String): SaveResult<Unit> = call {
        val days = dates.distinct().sorted()
        if (days.isEmpty()) invalid(NO_DATES_CHOSEN)
        val (usage, rule) = load(occupancyId)
        if (reason.isBlank()) invalid("옮기는 사유를 입력하세요.")
        if (usage.isCanceled) invalid("취소된 신청의 일정은 옮길 수 없습니다.")
        if (usage.usageType == UsageType.BLOCK) invalid("대여불가는 다른 강의실로 옮길 수 없습니다.")
        days.forEach { date ->
            if (!rule.heldOn(date)) {
                invalid("${date.label()}에 일정이 없습니다.")
            }
        }
        // 날짜마다 하루 이동과 같이 저장한다. 그날 바꿔 둔 시간은 유지한다. 한 날짜라도 새 중복이 생기면 모두 되돌린다.
        val found = mutableListOf<ConflictDTO>()
        try {
            transaction {
                days.forEach { date ->
                    val delta = rule.deltas.firstOrNull { date in it.startDate..it.endDate }
                    val moved = saveScheduleEdit(
                        rule, EditScope.OnlyDate(date), delta?.newStartTime ?: rule.startTime, delta?.newEndTime ?: rule.endTime,
                        classroomId, moveReason = reason.trim(),
                    )
                    if (moved is SaveResult.Conflicted) found += moved.conflicts
                }
                if (found.isNotEmpty()) throw UndoAll()
            }
            SaveResult.Saved(Unit, emptyList())
        } catch (_: UndoAll) {
            SaveResult.Conflicted(found.distinct())
        }
    }

    override fun cancelOccurrences(occupancyId: RoomOccupancyId, dates: List<LocalDate>) = call {
        val days = dates.distinct().sorted()
        if (days.isEmpty()) invalid(NO_DATES_CHOSEN)
        val (usage, rule) = load(occupancyId)
        if (usage.isCanceled) invalid("취소된 신청의 일정은 휴강할 수 없습니다.")
        if (usage.usageType == UsageType.BLOCK) invalid("대여불가는 휴강할 수 없습니다.")
        if (!rule.isRepeated) invalid("반복하지 않는 일정은 휴강할 수 없습니다. 일정 삭제나 사용 취소를 쓰세요.")
        days.forEach { date ->
            if (!rule.heldOn(date)) {
                invalid("${date.label()}에 일정이 없습니다.")
            }
        }
        days.forEach { cancelOccurrence(occupancyId, it) }
    }

    override fun restoreOccurrence(occupancyId: RoomOccupancyId, date: LocalDate, seen: RoomOccupancyDTO?, endDate: LocalDate): SaveResult<Unit> = call {
        if (date > endDate) invalid("기간의 시작일과 종료일을 확인하세요.")
        val (usage, rule) = load(occupancyId)
        if (usage.isCanceled) invalid("취소된 신청의 일정은 수정할 수 없습니다.")
        // 확인 창에 보인 변경이 아니라 그 뒤에 다른 곳에서 저장한 변경을 걷게 되면 되돌리지 않는다.
        if (seen != null && rule != seen) invalid("일정이 변경되었습니다. 변경 내역을 다시 확인하세요.")
        if (date == endDate) {
            // 휴강한 날짜와 다른 곳에서 먼저 되돌린 날짜는 그대로 둔다.
            val changed = rule.occursOn(date) && rule.deltas.any { it.type == ExceptionType.MODIFY && date in it.startDate..it.endDate }
            if (!changed) invalid("이 날짜에는 일시 변경이 없습니다.")
            restoreOccurrence(occupancyId, date)
        } else {
            val changed = rule.occurrenceDates().any { day ->
                day in date..endDate && rule.deltas.any { it.type == ExceptionType.MODIFY && day in it.startDate..it.endDate }
            }
            if (!changed) invalid("이 기간에는 일시 변경이 없습니다.")
            restoreExceptionsIn(occupancyId, date, endDate, setOf(ExceptionType.MODIFY))
        }
    }

    override fun restoreCanceledOccurrence(
        occupancyId: RoomOccupancyId,
        from: LocalDate,
        to: LocalDate,
        seen: RoomOccupancyDTO?,
        approval: ConflictApproval?,
    ): SaveResult<Unit> = call {
        if (from > to) invalid("기간의 시작일과 종료일을 확인하세요.")
        val (usage, rule) = load(occupancyId)
        if (usage.isCanceled) invalid("취소된 신청의 일정은 수정할 수 없습니다.")
        if (seen != null && rule != seen) invalid("일정이 변경되었습니다. 변경 내역을 다시 확인하세요.")
        val hasCanceled = rule.occurrenceDates().any { day ->
            day in from..to && rule.deltas.any { it.type == ExceptionType.CANCEL && day in it.startDate..it.endDate }
        }
        if (!hasCanceled) invalid(if (from == to) "이 날짜에는 휴강 내역이 없습니다." else "이 기간에는 휴강 내역이 없습니다.")
        val result = restoreExceptionsIn(occupancyId, from, to, setOf(ExceptionType.CANCEL), null)
        val reason = approval?.reason?.trim()?.ifEmpty { null }
        if (result !is SaveResult.Conflicted || reason == null) return@call result
        if (result.conflicts.toSet() != approval.conflicts.toSet()) return@call result
        restoreExceptionsIn(occupancyId, from, to, setOf(ExceptionType.CANCEL), reason)
    }

    override fun cancelTarget(usageId: RoomUsageId, occupancyId: RoomOccupancyId?, date: LocalDate?): RoomUsageDTO = call {
        val usage = findUsage(usageId) ?: notFound(TargetKind.USAGE)
        if ((occupancyId == null) != (date == null)) invalid("삭제할 일정을 다시 선택하세요.")
        if (occupancyId != null && usage.roomOccupancies.none { it.id == occupancyId }) notFound(TargetKind.OCCUPANCY)
        usage
    }

    override fun reviewDeleteOccupancy(occupancyId: RoomOccupancyId, scope: EditScope): DeleteOccupancyReview =
        call { DeleteOccupancyReview(deleteOccupancyRemovesUsage(occupancyId, scope)) }

    override fun deleteOccupancy(occupancyId: RoomOccupancyId, scope: EditScope, review: DeleteOccupancyReview?, seen: RoomOccupancyDTO?) = call {
        // 삭제 창을 연 뒤 다른 곳에서 고친 일정(기간 연장, 요일 추가 등)은 확인한 것보다 많이 지워질 수 있으므로 지우지 않는다.
        if (seen != null && load(occupancyId).second != seen) invalid(DELETE_RANGE_CHANGED)
        // 다른 창에서 나머지 일정을 지웠다면 확인하지 않은 신청 삭제까지 진행하지 않는다.
        if (review != null && review.removesUsage != deleteOccupancyRemovesUsage(occupancyId, scope)) invalid(DELETE_RANGE_CHANGED)
        deleteOccupancy(occupancyId, scope)
    }

    // =====================================================================
    //  중복 무시
    // =====================================================================

    override fun suppressDuplicate(occupancyIdA: RoomOccupancyId, occupancyIdB: RoomOccupancyId, reason: String) = call {
        if (reason.isBlank()) invalid("중복 사유를 입력하세요.")
        suppressDuplicate(SuppressDuplicateOccupancyDTO.of(occupancyIdA, occupancyIdB, reason.trim()))
    }

    override fun unsuppressDuplicate(occupancyIdA: RoomOccupancyId, occupancyIdB: RoomOccupancyId) = call { unsuppressDuplicate(occupancyIdA, occupancyIdB) }

    override fun suppressDuplicates(pairs: List<Pair<RoomOccupancyId, RoomOccupancyId>>, reason: String) = call {
        if (pairs.isEmpty()) invalid("사유를 입력할 중복을 고르세요.")
        if (reason.isBlank()) invalid("중복 사유를 입력하세요.")
        pairs.map { (a, b) -> minOf(a, b) to maxOf(a, b) }.distinct().forEach { (a, b) ->
            suppressDuplicate(SuppressDuplicateOccupancyDTO.of(a, b, reason.trim()))
        }
    }

    override fun unsuppressDuplicates(pairs: List<Pair<RoomOccupancyId, RoomOccupancyId>>) = call {
        if (pairs.isEmpty()) invalid("사유를 지울 중복을 고르세요.")
        // 하나라도 없으면 예외가 나서 앞서 푼 쌍도 되돌려진다.
        pairs.map { (a, b) -> minOf(a, b) to maxOf(a, b) }.distinct().forEach { (a, b) -> unsuppressDuplicate(a, b) }
    }

    // =====================================================================
    //  내보내기
    // =====================================================================

    override fun usageWorkbook(usageIds: List<RoomUsageId>, month: LocalDate?): ByteArray = call {
        usageWorkbookBytes(requireSelection(usageIds), classrooms(), semesters(), month, holidays().map { it.date }.toSet(), today())
    }
}

/** 여러 날짜를 한꺼번에 다루는 호출에 날짜를 하나도 싣지 않았다. */
private const val NO_DATES_CHOSEN = "날짜를 하나 이상 고르세요."

/** 여러 날짜를 옮기다 한 날짜에서 중복이 생겨, 앞서 옮긴 날짜까지 되돌린다. */
private class UndoAll : RuntimeException(null, null, false, false)

/** 양식을 연 뒤 다른 곳에서 그 신청을 고쳤다. */
private const val USAGE_CHANGED = "신청이 변경되었습니다. 다시 열어 주세요."

/** 수정 창을 연 뒤 다른 곳에서 그 일정을 고쳤다. */
private const val SCHEDULE_CHANGED = "일정이 변경되었습니다. 다시 열어 주세요."

/**
 * 양식을 열 때 읽은 신청([seen])과 지금 저장소의 신청이 같은지. 기본 정보·일정·날짜별 변경을 모두 견준다.
 * 필요한 프로그램은 번호만 견준다(프로그램 이름만 바뀐 것은 이 신청의 변경이 아니다).
 */
private fun RoomUsageDTO.unchangedSince(seen: RoomUsageDTO?): Boolean =
    seen != null && copy(usingPrograms = emptyList()) == seen.copy(usingPrograms = emptyList()) &&
        usingPrograms.map { it.id }.toSet() == seen.usingPrograms.map { it.id }.toSet()

private const val PROGRAM_IN_USE = "이 프로그램을 설치한 강의실이나 필요로 하는 사용이 있으므로 삭제할 수 없습니다. 강의실 관리에서 설치를 해제하고, 사용의 필요한 프로그램에서 제외하세요."

/**
 * 중복에서 저장하려는 신청([own]) 쪽 일정의 번호를 뺀 값. 화면에서 확인한 중복과 저장할 때 생기는 중복을 견주는 데 쓴다.
 * 새 일정의 번호는 저장될 때 정해지므로 확인할 때와 다를 수 있다. 상대 일정의 번호와 강의실·날짜·두 시간은 그대로 견준다.
 */
private fun ConflictDTO.apartFrom(own: (RoomUsageId) -> Boolean): Any = Triple(
    classroomId, date,
    setOf(
        Triple(occupancyId1.takeUnless { own(usageId1) }, startTime1, endTime1),
        Triple(occupancyId2.takeUnless { own(usageId2) }, startTime2, endTime2),
    ),
)

/** 삭제를 확인한 뒤 다른 곳에서 그 일정이나 신청의 다른 일정을 고쳤다. */
private const val DELETE_RANGE_CHANGED = "신청의 일정이 변경되었습니다. 삭제 범위를 다시 확인하세요."

/** 반복 일정의 하루를 다른 날짜로 옮기려 했다. */
private const val REPEATED_DATE_MOVE = "반복 일정의 날짜는 옮길 수 없습니다. 그날은 휴강하고, 새 날짜는 사용 등록으로 따로 등록하세요."

private const val ROOM_IN_USE = "이 강의실에 지난 사용이나 취소된 사용의 기록, 또는 설치된 프로그램이 남아 있어 삭제할 수 없습니다. 기록은 지우지 말고 강의실을 그대로 두세요."

/** 양식을 여는 동안 다른 곳에서 학기·강의실·프로그램을 지웠다. */
internal const val GONE_WHILE_BOOKING = "다른 인스턴스에서 이 학기/강의실/프로그램을 삭제하여 사용 등록할 수 없습니다."
