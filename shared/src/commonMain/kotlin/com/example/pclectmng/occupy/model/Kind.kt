package com.example.pclectmng.occupy.model

/** 화면과 목록에서 쓰는 사용 구분. 확정 전이면 유형과 상관없이 대여 예약이다. */
enum class Kind(val tag: String, val prefix: String) {
    Regular("정규수업", ""),
    Exam("시험 대여", "시험 · "),
    NonRegular("정규 외", "정규 외 · "),
    External("외부 대여", "외부 · "),
    Reserved("확정 전 예약", "예약 · "),
    Block("대여불가", "대여불가 · "),
}

fun kindOf(type: UsageType, pending: Boolean): Kind = when {
    pending -> Kind.Reserved
    type == UsageType.REGULAR_CLASS -> Kind.Regular
    type == UsageType.EXAM_RENTAL -> Kind.Exam
    type == UsageType.NON_REGULAR_CLASS -> Kind.NonRegular
    type == UsageType.EXTERNAL_RENTAL -> Kind.External
    else -> Kind.Block
}

/** 대여 일정: 정규수업과 대여불가를 뺀 정규 외·시험 대여·외부 대여·대여 예약 */
val Kind.isRental: Boolean get() = this == Kind.Exam || this == Kind.NonRegular || this == Kind.External || this == Kind.Reserved
