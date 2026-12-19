package com.example.pclectmng.occupy.ui

import com.example.pclectmng.occupy.DTO.ConflictDTO
import com.example.pclectmng.occupy.api.OccupyApi
import com.example.pclectmng.occupy.api.SaveResult

// 작업 스레드 없이 만든 AppState에서는 저장 결과가 부른 자리에서 바로 전달된다. 테스트에서는 그 결과를 돌려받아 쓴다.

/** [AppState.write]의 결과. 실패했으면 null */
fun <T> AppState.writeNow(done: String? = null, call: OccupyApi.() -> T): T? {
    var value: T? = null
    write(done, then = { value = it }, call = call)
    return value
}

/** [AppState.save]의 결과. 저장되면 빈 목록, 새 중복이 있으면 그 목록, 오류면 null */
fun AppState.saveNow(done: String, call: OccupyApi.() -> SaveResult<*>): List<ConflictDTO>? {
    var value: List<ConflictDTO>? = null
    save(done, then = { value = it }, call = call)
    return value
}
