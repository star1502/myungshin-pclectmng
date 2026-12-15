package com.example.pclectmng.occupy.db.entity

/** classroom.campus — label 은 화면 용어(디자인 시스템) */
enum class Campus(val label: String) {
    CAMPUS_1("1캠퍼스"),
    CAMPUS_2("2캠퍼스"),
}

/** classroom_program.install_type */
enum class InstallType(val label: String) {
    DEFAULT("기본 제공"),
    USER_INSTALLED("사용자 설치"),
}

/** room_usage.usage_type */
enum class UsageType(val label: String) {
    REGULAR_CLASS("정규수업"),
    NON_REGULAR_CLASS("정규 외"),
    EXAM_RENTAL("시험 대여"),
    EXTERNAL_RENTAL("외부 대여"),
    /** 대여불가 기간 등 강의실을 쓸 수 없게 막아 두는 사용 */
    BLOCK("사용 블락"),
}

/** room_occupancy_delta.exception_type */
enum class ExceptionType(val label: String) {
    CANCEL("취소"),
    MODIFY("변경"),
}
