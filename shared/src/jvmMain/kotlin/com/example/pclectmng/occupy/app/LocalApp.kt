package com.example.pclectmng.occupy.app

import java.util.concurrent.Executors
import com.example.pclectmng.occupy.api.ApiError
import com.example.pclectmng.occupy.api.ApiException
import com.example.pclectmng.occupy.db.StorageFailure
import com.example.pclectmng.occupy.service.LocalOccupyApi
import com.example.pclectmng.occupy.service.OccupyService
import com.example.pclectmng.occupy.service.toApiException
import com.example.pclectmng.occupy.service.whileOpening
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.Recent
import java.nio.file.Files
import java.nio.file.Path

/**
 * 화면과 저장소를 잇는 조립 지점. 화면([AppState])에는 [com.example.pclectmng.occupy.api.OccupyApi]만 건넨다.
 * 웹 서버로 나누면 여기서 [LocalOccupyApi] 대신 서버를 호출하는 구현을 건네면 된다.
 *
 * 새 데이터베이스는 [create]로 열 때만 만든다. 그냥 열 때는 없는 파일과 빈(0바이트) 파일을 열지 않는다.
 * 틀린 경로나 복사하다 만 파일이 조용히 빈 데이터베이스가 되어, 자료가 사라진 것처럼 보이는 일을 막는다.
 * [create]로 열어도 이미 내용이 있는 파일은 지우지 않고 그대로 연다.
 */
fun openLocalApp(path: Path, create: Boolean = false): AppState {
    if (!create) {
        if (!Files.exists(path)) throw ApiException(ApiError.FAILED, "ERR_NO_FILE: 데이터베이스 파일이 없습니다. 파일이 옮겨졌거나 이름이 바뀌었는지 확인하세요. 데이터베이스 파일 경로: ${path.toAbsolutePath()}")
        if (Files.isRegularFile(path) && Files.size(path) == 0L) throw ApiException(ApiError.FAILED, "ERR_EMPTY_FILE: 내용이 없는 빈 파일이어서 열지 않았습니다. 데이터베이스 파일이 맞는지 확인하세요. 데이터베이스 파일 경로: ${path.toAbsolutePath()}")
    }
    // 파일의 상태 때문에 열지 못하면 사용자에게 보여 줄 문장을 붙여 던진다.
    val service = try {
        OccupyService.openInteractive(path)
    } catch (e: StorageFailure) {
        throw e.toApiException()
    }
    return try {
        // 내보내기처럼 오래 걸리는 작업은 화면 스레드 밖의 스레드 하나에서 차례로 실행한다.
        val worker = Executors.newSingleThreadExecutor { Thread(it, "pclectmng-worker").apply { isDaemon = true } }
        AppState(LocalOccupyApi(service), path, worker, onClose = { worker.shutdown(); service.close() }).also { Recent.add(path) }
    } catch (e: Exception) {
        // 화면을 만들며 처음 읽다가 실패하면 연 파일을 닫는다.
        service.close()
        throw (e as? ApiException)?.whileOpening() ?: e
    }
}
