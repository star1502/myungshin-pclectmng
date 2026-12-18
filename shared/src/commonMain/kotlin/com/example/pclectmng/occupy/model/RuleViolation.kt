package com.example.pclectmng.occupy.model

import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.contract

/**
 * 업무 규칙에 어긋난 요청. [message] 는 사용자에게 보여 줄 문장이다.
 *
 * 규칙 위반은 반드시 이 예외로 알린다. `require`·`check` 가 던지는 일반 예외는 코드의 실수(잘못 부른 것)로 보고
 * 규칙 위반과 섞지 않는다 — 그래야 실수가 사용자에게 ‘요청이 거절됐다’로 보이지 않는다.
 */
class RuleViolation(message: String) : IllegalArgumentException(message)

/** [condition] 이 거짓이면 업무 규칙 위반([RuleViolation])이다. */
@OptIn(ExperimentalContracts::class)
inline fun rule(condition: Boolean, message: () -> String) {
    contract { returns() implies condition }
    if (!condition) throw RuleViolation(message())
}

/** 업무 규칙 위반([RuleViolation])으로 끝낸다. */
fun violation(message: String): Nothing = throw RuleViolation(message)
