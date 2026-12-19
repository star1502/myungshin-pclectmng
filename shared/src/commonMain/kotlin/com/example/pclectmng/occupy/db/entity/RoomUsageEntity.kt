package com.example.pclectmng.occupy.db.entity

import com.example.pclectmng.occupy.model.*

import kotlinx.datetime.LocalDate

/**
 * 장소사용 신청 1건(room_usage).
 * 세부 장소 점유(1:N)는 [RoomOccupancyEntity.usageId]로, 필요한 프로그램(N:M)은 [RoomUsageProgramEntity]로 표현한다.
 */
data class RoomUsageEntity(
    val id: RoomUsageId = RoomUsageId(0),
    /** 정규수업/정규수업 이외/시험대여/외부대여/사용 블록 */
    val usageType: UsageType,
    val isPending: Boolean = false,
    val semesterId: SemesterId,
    /** 신청날짜 */
    val appliedOn: LocalDate,
    /** 사용인원 */
    val headcount: Int?,
    /** 사용이름(과목명, 행사명 등) */
    val usageName: String,
    /** 사용자명(정규수업·신청서의 담당 교수 등 실제로 쓰는 사람) */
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
) {
    init {
        require(headcount == null || headcount > 0) { "headcount 는 1 이상이어야 합니다: $headcount" }
        requireNotBlank(usageName, "usageName")
        requireNotBlank(userName, "userName")
        requireNotBlank(applicantName, "applicantName")
        requireNotBlank(department, "department")
        requireNotBlank(userContact, "userContact")
        requirePeriod(startDate, endDate, "장소사용")
    }
}

/** 장소사용-프로그램 매핑(room_usage_program). PK = (usageId, programId) */
data class RoomUsageProgramEntity(
    val usageId: RoomUsageId,
    val programId: ProgramId,
)
