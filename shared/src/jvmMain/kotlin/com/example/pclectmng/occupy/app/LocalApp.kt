package com.example.pclectmng.occupy.app

import com.example.pclectmng.occupy.service.LocalOccupyApi
import com.example.pclectmng.occupy.service.OccupyService
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.Recent
import java.nio.file.Path

/**
 * 화면과 저장소를 잇는 조립 지점. 화면([AppState])에는 [com.example.pclectmng.occupy.api.OccupyApi]만 건넨다.
 * 웹 서버로 나누면 여기서 [LocalOccupyApi] 대신 서버를 호출하는 구현을 건네면 된다.
 */
fun openLocalApp(path: Path): AppState {
    val service = OccupyService.open(path)
    return AppState(LocalOccupyApi(service), path, onClose = service::close).also { Recent.add(path) }
}
