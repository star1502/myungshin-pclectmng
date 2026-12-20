package com.example.pclectmng.occupy.api

import com.example.pclectmng.occupy.DTO.AboutDTO
import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.ClassroomProgramDTO
import com.example.pclectmng.occupy.DTO.ConflictDTO
import com.example.pclectmng.occupy.DTO.EffectiveOccupancyDTO
import com.example.pclectmng.occupy.DTO.HolidayDTO
import com.example.pclectmng.occupy.DTO.MoveOptionsDTO
import com.example.pclectmng.occupy.DTO.ProgramDTO
import com.example.pclectmng.occupy.DTO.RoomFitDTO
import com.example.pclectmng.occupy.DTO.RoomOccupancyDTO
import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.DTO.SuppressDuplicateOccupancyDTO
import com.example.pclectmng.occupy.DTO.UsageListDTO
import com.example.pclectmng.occupy.model.Campus
import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.model.EditScope
import com.example.pclectmng.occupy.model.ProgramId
import com.example.pclectmng.occupy.model.RoomOccupancyId
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.model.SemesterId
import kotlinx.datetime.LocalDate

/**
 * 화면에서 쓰는 유일한 창구. 이 인터페이스 뒤를 그대로 웹 서버로 옮길 수 있게 다음을 지킨다.
 *
 *  - 주고받는 것은 값뿐이다: `model`·`DTO`·`api` 패키지의 자료, 날짜·시간, 기본형. 함수나 저장소의 타입은 오가지 않는다.
 *  - 호출 하나가 사용자 동작 하나이고, 그 호출은 전부 저장되거나 전혀 저장되지 않는다. 여러 호출을 묶는 트랜잭션은 없다.
 *  - 업무 규칙은 받는 쪽에서 판단한다. 화면에서 보낸 값은 저장할 때 다시 검사하고, 오늘 날짜도 받는 쪽의 시계로 정한다.
 *  - 실패는 모두 [ApiException]이다. 중복 때문에 저장하지 않은 것은 실패가 아니라 [SaveResult.Conflicted]다.
 */
interface OccupyApi {

    // =====================================================================
    //  기준 정보: 학기·공휴일·강의실·프로그램
    // =====================================================================

    fun about(): AboutDTO

    fun semesters(): List<SemesterDTO>

    /** ‘학기 추가’의 기본값: 최근 학기 다음 반년 */
    fun suggestNextSemester(): SemesterDTO

    /** 학기를 추가하거나(id가 0) 고친다. 저장된 학기를 돌려준다. */
    fun saveSemester(semester: SemesterDTO): SemesterDTO

    /** 신청이 남아 있으면 [ApiError.IN_USE] */
    fun deleteSemester(id: SemesterId)

    /** 공휴일 목록(날짜순). 새 파일에는 하나도 없다. */
    fun holidays(): List<HolidayDTO>

    /** 공휴일을 추가한다. 그 날짜에 이미 공휴일이 있으면 [ApiError.DUPLICATE], 이름이 비어 있으면 [ApiError.INVALID]. */
    fun addHoliday(date: LocalDate, name: String): HolidayDTO

    fun deleteHoliday(date: LocalDate)

    /** 강의실 목록. 각 강의실에 설치된 프로그램(이름순)을 함께 담는다. */
    fun classrooms(campus: Campus? = null): List<ClassroomDTO>

    /** 모든 강의실의 프로그램 설치 정보(설치 구분·설치일·설치자) */
    fun classroomPrograms(): List<ClassroomProgramDTO>

    /**
     * 강의실을 추가하거나(id가 0) 캠퍼스·이름·정원을 고치고, 설치된 프로그램을 [installs]와 같게 맞춘다.
     * [ClassroomDTO.programs]는 보지 않는다. 저장된 강의실을 돌려준다.
     */
    fun saveClassroom(room: ClassroomDTO, installs: List<ClassroomProgramDTO>): ClassroomDTO

    /** 일정(지난 것 포함) 또는 설치된 프로그램이 하나라도 남아 있으면 [ApiError.IN_USE] */
    fun deleteClassroom(id: ClassroomId)

    /** 지금 이후의 실제 사용: 강의실 화면의 ‘완료되지 않은 사용’ */
    fun upcomingOccupancies(): List<EffectiveOccupancyDTO>

    fun programs(): List<ProgramDTO>

    fun addProgram(name: String): ProgramDTO

    fun renameProgram(id: ProgramId, name: String)

    /** 설치한 강의실이나 필요로 하는 신청이 하나라도 있으면 [ApiError.IN_USE] */
    fun deleteProgram(id: ProgramId)

    // =====================================================================
    //  조회
    // =====================================================================

    /** 신청 1건과 그 일정(날짜별 변경 포함)·필요한 프로그램 */
    fun findUsage(id: RoomUsageId): RoomUsageDTO?

    /** 선택한 신청을 입력 순서로 읽는다. 선택이 비었거나 중복되면 [ApiError.INVALID], 하나라도 없으면 [ApiError.NOT_FOUND]. */
    fun selectedUsages(ids: List<RoomUsageId>): List<RoomUsageDTO>

    fun usagesOf(semesterId: SemesterId, includeCanceled: Boolean = false): List<RoomUsageDTO>

    /** 모든 학기의 신청(취소된 것 포함) */
    fun allUsages(): List<RoomUsageDTO>

    /** 모든 일정(각각의 날짜별 변경 포함) */
    fun allOccupancies(): List<RoomOccupancyDTO>

    /** [classroomId] 강의실의 [from]~[to] 실제 사용(날짜별 변경 적용, 취소 제외) */
    fun effectiveOccupancies(classroomId: ClassroomId, from: LocalDate, to: LocalDate): List<EffectiveOccupancyDTO>

    /** 모든 강의실의 [from]~[to] 실제 사용 */
    fun effectiveOccupanciesBetween(from: LocalDate, to: LocalDate): List<EffectiveOccupancyDTO>

    /** 무시하지 않은 중복. 인자를 주면 그 강의실/기간으로 좁힌다. */
    fun conflicts(classroomId: ClassroomId? = null, from: LocalDate? = null, to: LocalDate? = null): List<ConflictDTO>

    /** 무시한 것까지 포함한 모든 겹침 */
    fun allDuplicates(): List<ConflictDTO>

    fun suppressDuplicateOccupancies(): List<SuppressDuplicateOccupancyDTO>

    /** 사용·수업 목록: 행마다 횟수·상태·중복 수를 계산하고 필터를 건다. */
    fun usageList(query: UsageListQuery): UsageListDTO

    /** 빈 강의실 찾기 */
    fun findRooms(query: RoomSearchQuery): List<RoomFitDTO>

    /** 겹친 일정 [occupancyId]의 [date] 하루를 옮길 수 있는 강의실 */
    fun moveOptions(occupancyId: RoomOccupancyId, date: LocalDate): MoveOptionsDTO

    /**
     * 겹친 일정 [occupancyId]의 [dates]를 한꺼번에 옮길 수 있는 강의실. 날짜마다 그날의 실제 시간에 비어 있는 곳만 후보가 된다.
     * 날짜가 비었으면 [ApiError.INVALID].
     */
    fun moveOptions(occupancyId: RoomOccupancyId, dates: List<LocalDate>): MoveOptionsDTO

    // =====================================================================
    //  사용 등록·신청 수정·확정·취소
    // =====================================================================

    /** 양식을 확인한다: 만들어질 일정, 입력 오류, 확인 사항, 새로 생길 중복. 저장하지 않는다. */
    fun reviewBooking(request: BookingRequest): BookingReview

    /**
     * 양식대로 신청을 등록하거나 수정한다. 입력 오류가 있으면 [ApiError.INVALID].
     * 새 중복이 생기면 저장하지 않고 [SaveResult.Conflicted]를 돌려준다. [approval]에 화면에서 확인한 중복과 사유를 실으면,
     * 지금 생기는 중복이 확인한 것과 같을 때만 그 사유로 무시하고 저장한다. 확인한 뒤 다른 곳에서 등록한 일정과의 중복이
     * 더 있으면 저장하지 않고 다시 [SaveResult.Conflicted]를 돌려준다.
     */
    fun saveBooking(request: BookingRequest, approval: ConflictApproval? = null): SaveResult<RoomUsageId>

    /** 확정 전 예약을 확정한다. 이미 확정된 건은 그대로 둔다. 취소된 건이 섞여 있으면 [ApiError.INVALID]. */
    fun confirmUsages(ids: List<RoomUsageId>)

    /** 사용 취소·폐강. 기록은 남는다. 대여불가가 하나라도 있으면 전체 요청을 거절한다. */
    fun cancelUsages(ids: List<RoomUsageId>)

    /**
     * 사용 취소·폐강된 신청을 다시 활성화한다.
     * 취소되어 있던 동안 같은 자리에 다른 일정이 들어와 새 중복이 생기면 저장하지 않고 [SaveResult.Conflicted]를 돌려주며,
     * [approval]에 확인한 중복과 사유를 실으면 무시하고 복원한다.
     */
    fun restoreUsage(id: RoomUsageId, approval: ConflictApproval? = null, seen: RoomUsageDTO? = null): SaveResult<Unit>

    /** 신청과 모든 일정·날짜별 변경·중복 무시 기록을 영구 삭제한다. */
    fun deleteUsages(ids: List<RoomUsageId>)

    // =====================================================================
    //  일정 수정·삭제
    // =====================================================================

    /** 열려는 일정이 신청에서 사라졌거나 해당 날짜에 사용하지 않으면 수정을 시작하지 않는다. */
    fun scheduleEditTarget(usageId: RoomUsageId, occupancyId: RoomOccupancyId?, date: LocalDate?): ScheduleEditTarget

    /** 일정 수정을 확인한다. 저장하지 않는다. */
    fun reviewScheduleEdit(edit: ScheduleEditRequest): ScheduleEditReview

    /**
     * 일정 수정을 저장한다. [reviewScheduleEdit]에서 막히는 요청이면 [ApiError.INVALID].
     * 새 중복은 [SaveResult.Conflicted]로 돌려준다. 이미 무시한 쌍의 변경은 [approval]로 다시 확인할 수 있다.
     */
    fun saveScheduleEdit(edit: ScheduleEditRequest, approval: ConflictApproval? = null): SaveResult<Unit>

    /**
     * 겹친 일정 [occupancyId]의 [date] 하루만 [classroomId]로 옮긴다. [reason]은 필수다.
     * 그날 변경한 시간은 유지한다. 대여불가이거나 휴강한 날짜이면 [ApiError.INVALID].
     */
    fun moveOccurrence(occupancyId: RoomOccupancyId, date: LocalDate, classroomId: ClassroomId, reason: String): SaveResult<Unit>

    /**
     * 겹친 일정 [occupancyId]의 [dates]를 모두 [classroomId]로 옮긴다. 날짜마다 [moveOccurrence]와 같이 처리하고 [reason]은 필수다.
     * 한 날짜라도 새 중복이 생기면 아무것도 옮기지 않고, 생길 중복을 모두 [SaveResult.Conflicted]로 돌려준다.
     */
    fun moveOccurrences(occupancyId: RoomOccupancyId, dates: List<LocalDate>, classroomId: ClassroomId, reason: String): SaveResult<Unit>

    /**
     * 반복 일정 [occupancyId]의 [dates]를 모두 휴강한다. 그 날짜의 일시 변경은 휴강으로 바뀐다.
     * 대여불가나 반복하지 않는 일정, 취소된 신청이거나 일정이 없는 날짜가 있으면 [ApiError.INVALID]이고 아무것도 휴강하지 않는다.
     */
    fun cancelOccurrences(occupancyId: RoomOccupancyId, dates: List<LocalDate>)

    /**
     * 일정 [occupancyId]의 [date]~[endDate]에 걸린 일시 변경을 걷어 원래 강의실과 시간으로 되돌린다. 변경 사유도 함께 지운다.
     * 그 날짜(또는 기간)에 일시 변경이 없거나 취소된 신청이면 [ApiError.INVALID].
     * 되돌린 자리에 새 중복이 생기면 저장하지 않고 [SaveResult.Conflicted]를 돌려준다.
     * [seen]은 되돌리기를 확인할 때 화면에 보인 일정(날짜별 변경 포함)이다. 저장소의 지금 값과 다르면 [ApiError.INVALID].
     * 확인한 뒤 다른 곳에서 다시 고친 변경과 그 사유가 함께 지워지지 않게 한다.
     */
    fun restoreOccurrence(occupancyId: RoomOccupancyId, date: LocalDate, seen: RoomOccupancyDTO? = null, endDate: LocalDate = date): SaveResult<Unit>

    /**
     * 일정 [occupancyId]의 [from]~[to] 기간에 걸린 휴강(취소 예외)을 해제해 원래 시간표로 되살린다.
     * 휴강해 있던 자리에 새 중복이 생기면 [SaveResult.Conflicted]를 돌려주고, [approval]에 확인한 중복과 사유를 실으면 무시하고 복원한다.
     */
    fun restoreCanceledOccurrence(
        occupancyId: RoomOccupancyId,
        from: LocalDate,
        to: LocalDate = from,
        seen: RoomOccupancyDTO? = null,
        approval: ConflictApproval? = null,
    ): SaveResult<Unit>

    /**
     * 일정 삭제·신청 처리 대화상자에서 다룰 신청. 일정 하나를 지울 때는 [occupancyId]와 [date]를 함께 주고, 신청 전체를 처리할 때는 둘 다 뺀다.
     * 신청이나 그 일정이 없으면 [ApiError.NOT_FOUND], 둘 중 하나만 주면 [ApiError.INVALID].
     * 다른 곳에서 일정을 먼저 지웠을 때 신청 전체 처리로 넘어가지 않게 한다.
     */
    fun cancelTarget(usageId: RoomUsageId, occupancyId: RoomOccupancyId? = null, date: LocalDate? = null): RoomUsageDTO

    /** 일정 삭제가 신청 자체를 없애는지 미리 본다. 저장하지 않는다. */
    fun reviewDeleteOccupancy(occupancyId: RoomOccupancyId, scope: EditScope): DeleteOccupancyReview

    /**
     * 일정을 [scope] 범위에서 지운다. 하루만이면 휴강(대여불가는 그 날짜를 기간에서 제외), 마지막 일정이면 신청까지 지운다.
     * 화면에서 확인한 [review]와 신청 삭제 여부가 달라졌으면 아무것도 지우지 않는다.
     * [seen]은 삭제 창을 열 때 읽은 일정(날짜별 변경 포함)이다. 저장소의 지금 값과 다르면 아무것도 지우지 않는다.
     * 확인한 뒤 다른 곳에서 기간을 늘린 일정이 확인한 것보다 많이 지워지지 않게 한다.
     */
    fun deleteOccupancy(occupancyId: RoomOccupancyId, scope: EditScope, review: DeleteOccupancyReview? = null, seen: RoomOccupancyDTO? = null)

    // =====================================================================
    //  중복 무시
    // =====================================================================

    /** 두 일정의 중복 경고를 사유와 함께 무시한다. 이미 무시한 쌍이면 사유를 바꾼다. */
    fun suppressDuplicate(occupancyIdA: RoomOccupancyId, occupancyIdB: RoomOccupancyId, reason: String)

    fun unsuppressDuplicate(occupancyIdA: RoomOccupancyId, occupancyIdB: RoomOccupancyId)

    /** 여러 일정 쌍의 중복을 같은 사유로 한꺼번에 무시한다. 이미 무시한 쌍이면 사유를 바꾼다. 고른 쌍이나 사유가 비었으면 [ApiError.INVALID]. */
    fun suppressDuplicates(pairs: List<Pair<RoomOccupancyId, RoomOccupancyId>>, reason: String)

    /** 여러 쌍의 중복 무시를 한꺼번에 푼다. 하나라도 무시 기록이 없으면 아무것도 풀지 않고 [ApiError.NOT_FOUND]. */
    fun unsuppressDuplicates(pairs: List<Pair<RoomOccupancyId, RoomOccupancyId>>)

    // =====================================================================
    //  내보내기
    // =====================================================================

    /**
     * [usageIds] 전부를 담은 신청서 목록 Excel(xlsx). 누락·중복 또는 빈 선택이면 파일 생성을 거부한다.
     * [month]가 있으면 날짜별 일정에 그 달의 날짜만 싣는다.
     */
    fun usageWorkbook(usageIds: List<RoomUsageId>, month: LocalDate?): ByteArray
}
