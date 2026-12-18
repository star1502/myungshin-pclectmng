package com.example.pclectmng.occupy.db

import com.example.pclectmng.occupy.model.TargetKind

/**
 * 읽거나 고치거나 지우려는 대상이 저장소에 없다 (다른 곳에서 먼저 지웠을 수 있다).
 * 무엇이 없는지는 [kind] 로 알린다. 컬렉션 함수가 던지는 일반 [NoSuchElementException] 과는 이 타입으로 구별한다.
 */
class MissingTargetException(val kind: TargetKind) : NoSuchElementException("찾는 ${kind.label} 없음")
