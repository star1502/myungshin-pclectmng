package com.example.pclectmng.occupy.api

import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.ConflictDTO
import com.example.pclectmng.occupy.DTO.RoomFitDTO
import com.example.pclectmng.occupy.DTO.RoomOccupancyDTO
import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.model.Campus
import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.model.Kind
import com.example.pclectmng.occupy.model.ProgramId
import com.example.pclectmng.occupy.model.RoomOccupancyId
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.model.SemesterId
import com.example.pclectmng.occupy.model.UsageType
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

// =====================================================================
//  사용 등록·신청 수정
// =====================================================================

/**
 * 매주 반복 일정 하나
 * 시간·날짜는 입력란 글자 그대로 보냄
 * 신청을 수정할 때 [originalId]는 이 줄의 원래 일정이고, [sinceDate]·[untilDate]는 이 줄만의 기간이다
 * (null이면 양식==이 반복이 바인딩되는 사용 신청의 기간).
 * [people]은 강의실별로 배정한 인원이다. 미기재된 강의실은 신청의 사용 인원을 쓴다.
 */
data class BookingByWeeklyPeriodicalRule(
    val days: Set<DayOfWeek> = emptySet(),
    val startDate: String = "09:00",
    val endDate: String = "10:15",
    val rooms: List<ClassroomId> = emptyList(),
    val originalId: RoomOccupancyId? = null,
    /**
     * 적용시작일
     */
    val sinceDate: String? = null,
    /**
     * 적용종료일
     */
    val untilDate: String? = null,
    val people: Map<ClassroomId, String> = emptyMap(),
    /** ‘이날부터 바꾸기’로 나눈 새 줄에서 날짜별 변경을 이어받을 원래 일정. 일반 복제에는 사용하지 않는다. */
    val splitFromId: RoomOccupancyId? = null,
)

/** 날짜 지정 신청 한 줄
 * 신청을 수정할 때 [originalId]는 원래 일정이다.
 * [people]은 이 강의실에 배정한 인원(비우면 신청의 사용 인원)이다. */
data class BookingByEachDate(
    val startDate: String,
    val endDate: String,
    val room: ClassroomId?,
    val originalId: RoomOccupancyId? = null,
    val people: String = ""
)

/**
 * 사용 등록·신청 수정 양식에 적힌 값. 글자는 입력란 그대로다.
 * [weekly]면 [from]·[to]·[rules] (매주 반복), 아니면 [dates] (날짜 지정)로 일정을 만든다.
 *
 * 화면에서 보내는 [BookingRequest]에 이 값이 들어 있고, 받는 쪽의 `domain.BookingForm`에는 그 요청이 그대로 담긴 채
 * 저장소에서 읽은 자료가 덧붙는다. 같은 값을 두 번 적지 않는다.
 */
interface BookingInput {
    val type: UsageType
    val name: String
    val headcount: String
    val user: String
    val weekly: Boolean
    val from: String
    val to: String

    /**
     * 매주 반복으로 신청 ㅇ시
     */
    val rules: List<BookingByWeeklyPeriodicalRule>

    /**
     * 각 날짜별로 신청 시
     */
    val dates: Map<LocalDate, List<BookingByEachDate>>

    /** 필요한 프로그램 */
    val requiredPrograms: Set<ProgramId>

    /** 사용 인원. 적지 않았거나 숫자가 아니면 0 */
    val people: Int get() = headcount.trim().toIntOrNull() ?: 0

    /** 사용 인원을 적지 않았는지. 인원이 정해지지 않은 신청은 비워 둔다. */
    val peopleBlank: Boolean get() = headcount.isBlank()
}

/**
 * 화면에서 보내는 양식 전체. 글자는 입력란 그대로 보내고 해석과 검사는 받는 쪽에서 한다.
 * [editingId]가 있으면 그 신청을 수정한다. 학기·수정하는 신청·원래 일정은 번호로 가리키고,
 * 일정을 만드는 데 쓰이지 않는 기본 정보(작성자·부서·연락처·메모·예약 여부)도 함께 싣는다.
 *
 * 수정할 때는 양식을 열 때 읽은 신청을 [editingSeen]에 그대로 싣는다. 저장소의 지금 값과 다르면(양식을 연 뒤 다른 곳에서
 * 고쳤으면) 확인과 저장이 모두 거절된다. 낡은 양식의 값으로 다른 곳의 변경이 덮어쓰이지 않게 한다.
 */
data class BookingRequest(
    /**
     * 기존 신청 수정일 경우에
     */
    val editingId: RoomUsageId? = null,
    val editingSeen: RoomUsageDTO? = null,
    override val type: UsageType,
    val pending: Boolean = false,
    val semesterId: SemesterId?,
    override val name: String,
    override val headcount: String,
    override val user: String,
    val applicant: String = "",
    val department: String = "",
    val contact: String = "",
    val memo: String = "",
    /** 신청서를 받은 날짜(입력란 그대로). 비우면 새 신청은 받는 쪽의 오늘, 수정하는 신청은 원래 날짜다. 지난 날짜도 받는다. */
    val appliedOn: String = "",
    override val weekly: Boolean,
    override val from: String = "",
    override val to: String = "",
    override val rules: List<BookingByWeeklyPeriodicalRule> = emptyList(),
    override val dates: Map<LocalDate, List<BookingByEachDate>> = emptyMap(),
    override val requiredPrograms: Set<ProgramId> = emptySet(),
) : BookingInput

/**
 * [BookingRequest]를 확인한 결과. 아무것도 저장하지 않는다.
 * [labels]는 [occupancies]와 같은 순서의 이름표, [problems]는 저장을 막는 입력 오류, [notes]는 저장은 되는 확인 사항,
 * [conflicts]는 저장하면 새로 생길 중복이다. [suitableRooms]는 인원과 필요한 프로그램을 채우는 강의실이다.
 */
data class BookingReview(
    val occupancies: List<RoomOccupancyDTO>,
    val labels: List<String>,
    val problems: List<String>,
    val notes: List<String>,
    val usedRooms: List<ClassroomDTO>,
    val suitableRooms: List<ClassroomDTO>,
    val movingClass: Boolean,
    val people: Int,
    val start: LocalDate?,
    val end: LocalDate?,
    val total: Int,
    val conflicts: List<ConflictDTO>,
    /** 중복을 확인하지 못했다([problems]에 까닭이 들어 있다). */
    val conflictCheckFailed: Boolean,
    /** 이번 수정으로 실제 사용일에서 사라지는 휴강·일시 변경. 저장하기 전에 확인한다. */
    val droppedChanges: List<String> = emptyList(),
)

// =====================================================================
//  일정 수정·삭제
// =====================================================================

enum class EditRange { ONLY, FROM, ALL, PERIOD }

/** 현재도 신청에 속하는 일정과 사용일을 확인한 뒤 수정 창에 보낼 값. */
data class ScheduleEditTarget(val usageName: String, val rule: RoomOccupancyDTO, val date: LocalDate)

/**
 * 시간표 블록의 일정 수정. [date]는 고른 블록의 날짜, [range]가 [EditRange.FROM]이면 [effectiveFrom]부터 바꾼다.
 * 시간과 적용 시작일은 해석하지 못한 입력이면 null로 보낸다.
 * [seen]은 수정 창을 열 때 읽은 일정(날짜별 변경 포함)이다. 저장소의 지금 값과 다르면 확인과 저장이 모두 거절된다.
 */
data class ScheduleEditRequest(
    val occupancyId: RoomOccupancyId,
    val date: LocalDate,
    val range: EditRange,
    val startTime: LocalTime?,
    val endTime: LocalTime?,
    val classroomId: ClassroomId,
    val effectiveFrom: LocalDate? = null,
    val effectiveTo: LocalDate? = null,
    /** 전체 수정에서 일시 변경된 날도 새 값으로 통일 */
    val alignModified: Boolean = false,
    /** 하루·기간 일시 수정의 변경 사유 */
    val reason: String? = null,
    val seen: RoomOccupancyDTO? = null,
    /** 하루만 수정·단발 일정 수정에서 옮길 날짜. [date]와 같으면 날짜를 바꾸지 않는다. */
    val targetDate: LocalDate? = date,
)

/**
 * [ScheduleEditRequest]를 확인한 결과.
 * [issue]가 있으면 저장할 수 없다. [changed]가 false면 바뀌는 것이 없어 저장할 것이 없다.
 * [needsMoveConfirm]은 정규수업의 강의실을 옮기므로 한 번 더 물어야 한다는 뜻이고, [affectedCount]는 지정한 날부터 바뀌는 횟수다.
 * [roomFits]는 고른 날짜·시간 기준으로 각 강의실이 비어 있는지, 정원과 프로그램을 채우는지다.
 */
data class ScheduleEditReview(
    val issue: String?,
    val changed: Boolean,
    val needsMoveConfirm: Boolean,
    val affectedCount: Int?,
    val roomFits: List<RoomFitDTO> = emptyList(),
)

/**
 * 사용자가 화면에서 확인한 중복과 해당 중복에만 적용할 사유.
 * [leaveUnresolved]면 사유 없이 저장하고, 그 중복은 무시 처리되지 않은 채 ‘처리할 중복’에 남는다(사용 등록·신청 수정에서만 쓴다).
 * [leave]는 [conflicts] 가운데 사유를 붙이지 않고 ‘처리할 중복’에 남길 것이다. [reason]은 나머지에만 기록된다(사용 등록·신청 수정에서만 쓴다).
 */
data class ConflictApproval(
    val conflicts: List<ConflictDTO>,
    val reason: String,
    val leaveUnresolved: Boolean = false,
    val leave: List<ConflictDTO> = emptyList(),
)

/** 일정 삭제를 확인한 결과. [removesUsage]면 마지막 일정이라 신청과 연결된 기록까지 영구 삭제된다. */
data class DeleteOccupancyReview(val removesUsage: Boolean)

// =====================================================================
//  목록·강의실 찾기
// =====================================================================

/**
 * 사용 목록([classes] = false)·수업 목록([classes] = true).
 * [month]가 있으면 그 달에 사용이 있는 모든 학기의 신청을, 없으면 [semesterId] 학기의 신청을 본다.
 */
data class UsageListQuery(
    val semesterId: SemesterId?,
    val classes: Boolean,
    val month: LocalDate? = null,
    val text: String = "",
    val kinds: Set<Kind> = emptySet(),
    val onlyConflicts: Boolean = false,
    val onlyMoved: Boolean = false,
    /** 취소된 사용(폐강된 수업)만 보기. 끄면 취소되지 않은 사용만 보인다. */
    val onlyCanceled: Boolean = false,
)

/** 빈 강의실 찾기: [dates] 모든 날의 [start]~[end]에 비어 있고 조건을 채우는지 강의실마다 알려 준다. */
data class RoomSearchQuery(
    val dates: List<LocalDate>,
    val start: LocalTime,
    val end: LocalTime,
    val minCapacity: Int = 0,
    val programs: List<ProgramId> = emptyList(),
    val campus: Campus? = null,
)
