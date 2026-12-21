package com.example.pclectmng.occupy.db

import com.example.pclectmng.occupy.model.TargetKind

/**
 * 읽거나 고치거나 지우려는 대상이 저장소에 없다(다른 곳에서 먼저 지웠을 수 있다).
 * 무엇이 없는지는 [kind]에 담긴다. 컬렉션 함수에서 나는 일반 [NoSuchElementException]과는 이 타입으로 구별한다.
 */
class MissingTargetException(val kind: TargetKind) : NoSuchElementException("찾는 ${kind.label} 없음")

/** 고치거나 지운 행이 없으면 대상이 없는 것이다. 조용히 넘어가지 않고 [MissingTargetException]으로 알린다. */
internal fun found(changed: Int, kind: TargetKind) {
    if (changed == 0) missing(kind)
}

/** 찾는 대상이 없다. */
internal fun missing(kind: TargetKind): Nothing = throw MissingTargetException(kind)
