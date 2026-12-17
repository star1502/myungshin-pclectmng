package com.example.pclectmng.occupy.DTO

import com.example.pclectmng.occupy.db.entity.ProgramId
import com.example.pclectmng.occupy.db.entity.RoomUsageId
import com.example.pclectmng.occupy.db.entity.SemesterId
import com.example.pclectmng.occupy.db.entity.UsageType
import com.example.pclectmng.occupy.db.entity.requireNotBlank
import com.example.pclectmng.occupy.db.entity.requirePeriod
import kotlinx.datetime.LocalDate

/**
 * 장소사용 신청 1건 (room_usage).
 * 세부 장소 점유(1:N)는 [roomOccupancies] (예외는 각 [RoomOccupancyDTO.deltas]), 필요한 프로그램(N:M)은 [usingPrograms] 로 함께 담는다.
 */
data class RoomUsageDTO(
    val id: RoomUsageId = RoomUsageId(0),
    /** 정규수업/정규수업이외/시험대여/외부대여/사용블락 */
    val usageType: UsageType,
    val isPending: Boolean = false,
    val semesterId: SemesterId,
    /** 신청날짜 */
    val appliedOn: LocalDate,
    /** 사용인원 */
    val headcount: Int,
    /** 사용이름 (과목명, 행사명 등) */
    val usageName: String,
    /** 사용자명 (정규수업·신청서의 담당 교수 등 실제로 쓰는 사람) */
    val userName: String,
    /** 신청서 작성자. 사용자와 따로 적을 때만 있다. */
    val applicantName: String? = null,
    /** 사용부서 */
    val department: String? = null,
    /** 사용자연락처 */
    val userContact: String? = null,
    val startDate: LocalDate,
    val endDate: LocalDate,
    /** 취소여부 */
    val isCanceled: Boolean = false,
    val memo: String? = null,

    val roomOccupancies: List<RoomOccupancyDTO>,

    val usingPrograms: List<ProgramDTO>
) {
    init {
        require(headcount > 0) { "headcount 는 1 이상이어야 합니다: $headcount" }
        requireNotBlank(usageName, "usageName")
        requireNotBlank(userName, "userName")
        requireNotBlank(applicantName, "applicantName")
        requireNotBlank(department, "department")
        requireNotBlank(userContact, "userContact")
        requirePeriod(startDate, endDate, "장소사용")
    }

    /** 대여불가는 취소 상태가 없고 이미 취소한 신청은 다시 취소할 수 없으므로, 영구 삭제만 할 수 있다. */
    val onlyDeletable: Boolean get() = usageType == UsageType.BLOCK || isCanceled

    /** 취소를 부르는 말: 정규수업은 ‘폐강’, 그 밖은 ‘사용 취소’ */
    val cancelLabel: String get() = listOf(this).cancelLabel
}

/** 여러 신청을 한꺼번에 취소할 때 부르는 말: 모두 정규수업이면 ‘폐강’, 아니면 ‘사용 취소’ */
val Collection<RoomUsageDTO>.cancelLabel: String get() = if (all { it.usageType == UsageType.REGULAR_CLASS }) "폐강" else "사용 취소"
