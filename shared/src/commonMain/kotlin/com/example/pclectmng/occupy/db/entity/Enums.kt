package com.example.pclectmng.occupy.db.entity

/** classroom.campus */
enum class Campus(val label: String) {
    CAMPUS_1("1캠"),
    CAMPUS_2("2캠"),
}

/** classroom_program.install_type */
enum class InstallType(val label: String) {
    DEFAULT("기본 제공"),
    USER_INSTALLED("사용자 설치"),
}

/** room_usage.usage_type */
enum class UsageType(val label: String) {
    REGULAR_CLASS("정규수업"),
    NON_REGULAR_CLASS("정규수업 이외"),
    EXAM_RENTAL("시험대여"),
    EXTERNAL_RENTAL("외부대여"),
}

/** occupancy_exception.exception_type */
enum class ExceptionType(val label: String) {
    CANCEL("취소"),
    MODIFY("변경"),
}
