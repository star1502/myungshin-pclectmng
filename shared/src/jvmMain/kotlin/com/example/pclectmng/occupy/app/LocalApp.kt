package com.example.pclectmng.occupy.app

import com.example.pclectmng.occupy.api.ApiException
import com.example.pclectmng.occupy.db.StorageFailure
import com.example.pclectmng.occupy.service.LocalOccupyApi
import com.example.pclectmng.occupy.service.OccupyService
import com.example.pclectmng.occupy.service.toApiException
import com.example.pclectmng.occupy.service.whileOpening
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.Recent
import java.nio.file.Path

/**
 * 화면과 저장소를 잇는 조립 지점. 화면([AppState])에는 [com.example.pclectmng.occupy.api.OccupyApi]만 건넨다.
 * 웹 서버로 나누면 여기서 [LocalOccupyApi] 대신 서버를 호출하는 구현을 건네면 된다.
 */
fun openLocalApp(path: Path): AppState {
    // 파일의 상태 때문에 열지 못하면 사용자에게 보여 줄 문장을 붙여 던진다.
    val service = try {
        OccupyService.openInteractive(path)
    } catch (e: StorageFailure) {
        throw e.toApiException()
    }
    return try {
        AppState(LocalOccupyApi(service), path, onClose = service::close).also { Recent.add(path) }
    } catch (e: Exception) {
        // 화면을 만들며 처음 읽다가 실패하면 연 파일을 닫는다.
        service.close()
        throw (e as? ApiException)?.whileOpening() ?: e
    }
}
