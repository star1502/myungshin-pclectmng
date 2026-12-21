package com.example.pclectmng.occupy.DTO

import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.model.Kind
import com.example.pclectmng.occupy.model.ProgramId

/** 프로그램 정보 화면: 파일 형식 버전과 모든 학기의 신청 건수(취소 포함) */
data class AboutDTO(val schemaVersion: Int, val usageCount: Int)

/**
 * 강의실 하나가 찾는 조건에 맞는지. 맞지 않는 까닭을 모두 담고, 어떤 까닭을 보여 줄지는 화면에서 고른다.
 * [busy]는 찾는 시간과 겹치는 그 강의실의 사용(받은 순서), [missingPrograms]는 설치되지 않은 필요한 프로그램(받은 순서)이다.
 */
data class RoomFitDTO(
    val room: ClassroomDTO,
    val busy: List<EffectiveOccupancyDTO>,
    val tooSmall: Boolean,
    val missingPrograms: List<ProgramId>,
) {
    /** 찾는 시간에 비어 있다. */
    val isFree: Boolean get() = busy.isEmpty()

    /** 정원과 필요한 프로그램을 채운다. */
    val isSuitable: Boolean get() = !tooSmall && missingPrograms.isEmpty()
}

/** 사용·수업 목록의 상태 칸. 위에서부터 먼저 해당하는 것 하나만 보인다. */
enum class UsageRowStatus { CANCELED, CONFLICT, UNCONFIRMED }

/**
 * 사용·수업 목록의 한 행.
 * [rules]는 그 기간(월별이면 그 달)에 사용이 있는 일정, [count]는 그 기간의 실제 사용 횟수,
 * [changes]는 그 기간의 실제 사용에 걸린 날짜별 변경, [conflictCount]는 무시하지 않은 서로 다른 중복 쌍의 수다.
 * [usesRestDay]는 일자 지정 신청의 그 기간 실제 사용에 주말·공휴일이 들어 있는지다(정규수업은 토·일만 보고, 매주 반복 신청은 false).
 */
data class UsageRowDTO(
    val usage: RoomUsageDTO,
    val rules: List<RoomOccupancyDTO>,
    val count: Int,
    val kind: Kind,
    val changes: List<RoomOccupancyDeltaDTO>,
    val conflictCount: Int,
    val status: UsageRowStatus?,
    val usesRestDay: Boolean,
)

/** 사용·수업 목록. [all]은 필터를 걸기 전의 모든 행, [shown]은 필터에 맞는 행이다(둘 다 같은 순서). */
data class UsageListDTO(val all: List<UsageRowDTO>, val shown: List<UsageRowDTO>)

/** 겹친 날짜 하루를 다른 강의실로 옮길 수 없는 까닭 */
enum class MoveBlock { BLOCK_USAGE, NO_FREE_ROOM }

/**
 * 중복 화면에서 한쪽 일정의 하루를 옮길 곳.
 * [free]는 그 시간에 빈 강의실로, 정원과 필요한 프로그램을 채우는 곳([suitable])이 앞에 온다.
 * [blocked]가 있으면 옮길 수 없다. [needsConfirm]이면 정규수업이라 옮기기 전에 한 번 더 묻는다.
 */
data class MoveOptionsDTO(val free: List<ClassroomDTO>, val suitable: Set<ClassroomId>, val blocked: MoveBlock?, val needsConfirm: Boolean = false)
