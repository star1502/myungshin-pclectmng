package com.example.pclectmng.occupy.model

/** 요청이 가리키는 대상의 종류. 대상이 없을 때 무엇이 없는지를 문장이 아니라 이 값으로 알린다. */
enum class TargetKind(val label: String) {
    SEMESTER("학기"),
    CLASSROOM("강의실"),
    PROGRAM("프로그램"),
    HOLIDAY("공휴일"),
    USAGE("신청"),
    OCCUPANCY("일정"),
    DATE_CHANGE("날짜별 변경"),
    SUPPRESS_DUPLICATE("사유 있는 중복"),
}
