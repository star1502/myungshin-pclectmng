package com.example.pclectmng.occupy.api

import com.example.pclectmng.occupy.model.TargetKind

/** [OccupyApi] 가 요청을 처리하지 못한 갈래. 받는 쪽은 예외의 종류가 아니라 이 값으로 경우를 나눈다. */
enum class ApiError {
    /** 다른 기록이 쓰고 있는 항목을 지우려 했거나, 없어진 항목을 가리킨다 */
    IN_USE,

    /** 이름 등이 이미 있는 것과 겹친다 */
    DUPLICATE,

    /** 일정 기간이 신청 기간을 벗어났다 */
    OUTSIDE_USAGE,

    /** 그 날짜에 이미 날짜별 변경이 있다 */
    EXCEPTION_OVERLAP,

    /** 업무 규칙에 어긋난 요청 */
    INVALID,

    /** 대상이 없다 (다른 곳에서 먼저 지웠을 수 있다). 무엇이 없는지는 [ApiException.target] 이 알린다 */
    NOT_FOUND,

    /** 예상하지 못한 실패 (저장소 잠금, 코드의 실수 등). 요청이 거절된 것이 아니다 */
    FAILED,
}

/**
 * [OccupyApi] 의 모든 실패. 실패한 요청은 아무것도 저장하지 않는다.
 *
 * 결과는 값과 문장을 함께 싣는다: [error] 는 실패의 갈래, [target] 은 [ApiError.NOT_FOUND] 일 때 없는 대상의 종류,
 * [message] 는 사용자에게 그대로 보여 줄 문장이다. 문장은 [OccupyApi] 를 구현하는 쪽이 정하고, 받는 쪽(화면)은 만들지 않는다.
 */
class ApiException(
    val error: ApiError,
    override val message: String,
    cause: Throwable? = null,
    val target: TargetKind? = null,
) : RuntimeException(message, cause)
