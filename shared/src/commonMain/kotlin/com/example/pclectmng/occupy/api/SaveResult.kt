package com.example.pclectmng.occupy.api

import com.example.pclectmng.occupy.DTO.ConflictDTO

/**
 * 중복 검사가 따르는 저장의 결과.
 * 새 중복이 생겼는데 무시 사유가 없으면 아무것도 저장하지 않고 [Conflicted]를 돌려준다.
 */
sealed interface SaveResult<out T> {
    data class Saved<T>(val value: T, val suppressedConflicts: List<ConflictDTO>) : SaveResult<T>
    data class Conflicted(val conflicts: List<ConflictDTO>) : SaveResult<Nothing>
}
