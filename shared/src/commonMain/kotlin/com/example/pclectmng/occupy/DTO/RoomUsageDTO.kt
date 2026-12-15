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
 * 세부 장소 점유(1:N)는 [RoomOccupancyDTO.usageId] 로, 필요한 프로그램(N:M)은 [RoomUsageProgramDTO] 으로 표현한다.
 */
data class RoomUsageDTO(
    val id: RoomUsageId = RoomUsageId(0),
    /** 정규수업/정규수업이외/시험대여/외부대여 */
    val usageType: UsageType,
    val isPending: Boolean = false,
    val semesterId: SemesterId,
    /** 신청날짜 */
    val appliedOn: LocalDate,
    /** 사용인원 */
    val headcount: Int,
    /** 사용이름 (과목명, 행사명 등) */
    val usageName: String,
    /** 사용자명 */
    val userName: String,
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

    val roomOccupancyDeltas: List<RoomOccupancyDeltaDTO>,

    val usingPrograms: List<ProgramDTO>
) {
    init {
        require(headcount > 0) { "headcount 는 1 이상이어야 합니다: $headcount" }
        requireNotBlank(usageName, "usageName")
        requireNotBlank(userName, "userName")
        requireNotBlank(department, "department")
        requireNotBlank(userContact, "userContact")
        requirePeriod(startDate, endDate, "장소사용")
    }
}
