package com.example.pclectmng.occupy.model

import kotlinx.datetime.LocalDate

/** "강의실 사용 수정" 의 세 가지 범위. */
sealed interface EditScope {
    /** 모든 사용 건수를 바꾼다 — 세부내역(반복 규칙) 자체를 수정한다. */
    data object All : EditScope

    /** [from] 날짜부터의 사용분만 바꾼다 — 세부내역을 [from] 기준으로 둘로 나눈다. */
    data class From(val from: LocalDate) : EditScope

    /** [date] 하루의 사용분만 바꾼다 — MODIFY 예외를 추가한다. */
    data class Only(val date: LocalDate) : EditScope
}
