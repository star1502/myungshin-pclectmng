package com.example.pclectmng.occupy.api

/** [OccupyApi] 가 요청을 거절한 갈래. 화면은 예외의 종류나 저장소의 오류 문구가 아니라 이 값으로 안내를 고른다. */
enum class ApiError {
    /** 다른 기록이 쓰고 있는 항목을 지우려 했거나, 없어진 항목을 가리킨다 */
    IN_USE,

    /** 이름 등이 이미 있는 것과 겹친다 */
    DUPLICATE,

    /** 일정 기간이 신청 기간을 벗어났다 */
    OUTSIDE_USAGE,

    /** 그 날짜에 이미 날짜별 변경이 있다 */
    EXCEPTION_OVERLAP,

    /** 업무 규칙에 어긋난 요청. [ApiException.message] 가 사용자에게 보여 줄 문장이다 */
    INVALID,

    /** 대상이 없다 (다른 곳에서 먼저 지웠을 수 있다) */
    NOT_FOUND,

    /** 그 밖의 실패 (저장소 잠금 등). [ApiException.message] 는 원인 설명이다 */
    FAILED,
}

/** [OccupyApi] 의 모든 실패. 실패한 요청은 아무것도 저장하지 않는다. */
class ApiException(val error: ApiError, message: String?, cause: Throwable? = null) : RuntimeException(message, cause)
