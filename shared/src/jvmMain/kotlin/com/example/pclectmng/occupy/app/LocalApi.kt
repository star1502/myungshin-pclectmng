package com.example.pclectmng.occupy.app

import com.example.pclectmng.occupy.api.ApiError
import com.example.pclectmng.occupy.api.ApiException
import com.example.pclectmng.occupy.api.OccupyApi
import com.example.pclectmng.occupy.db.StorageFailure
import com.example.pclectmng.occupy.service.LocalOccupyApi
import com.example.pclectmng.occupy.service.OccupyService
import com.example.pclectmng.occupy.service.toApiException
import java.nio.file.Files
import java.nio.file.Path

/** 없는 파일과 빈(0바이트) 파일을 거절한다. SQLite에서는 둘 다 새 데이터베이스로 열리기 때문이다. */
internal fun requireDatabaseFile(path: Path) {
    if (!Files.exists(path)) throw ApiException(ApiError.FAILED, "ERR_NO_FILE: 데이터베이스 파일이 없습니다. 파일이 옮겨졌거나 이름이 바뀌었는지 확인하세요. 데이터베이스 파일 경로: ${path.toAbsolutePath()}")
    if (Files.isRegularFile(path) && Files.size(path) == 0L) throw ApiException(ApiError.FAILED, "ERR_EMPTY_FILE: 내용이 없는 빈 파일이어서 열지 않았습니다. 데이터베이스 파일이 맞는지 확인하세요. 데이터베이스 파일 경로: ${path.toAbsolutePath()}")
}

/** 화면 없이 연 데이터베이스 파일. 다 쓰면 닫는다. */
class LocalApi internal constructor(private val service: OccupyService, path: Path) : AutoCloseable {
    val api: OccupyApi = LocalOccupyApi(service)

    /** 이 파일의 MCP 동작 기록 */
    val activityLog = McpActivityLog(path)

    override fun close() = service.close()
}

/** 화면 없이 [path]를 연다(MCP 서버 등). 새 파일은 만들지 않는다. */
fun openLocalApi(path: Path): LocalApi {
    requireDatabaseFile(path)
    return try {
        LocalApi(OccupyService.open(path), path)
    } catch (e: StorageFailure) {
        throw e.toApiException()
    }
}
