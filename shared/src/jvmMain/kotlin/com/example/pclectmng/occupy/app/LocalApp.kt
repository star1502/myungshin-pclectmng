package com.example.pclectmng.occupy.app

import com.example.pclectmng.occupy.ui.tour.TourSeen
import com.example.pclectmng.occupy.ui.tour.CoreTour
import java.util.concurrent.Executors
import com.example.pclectmng.occupy.api.AiBreaker
import com.example.pclectmng.occupy.api.AiConnections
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
 *
 * 새 데이터베이스는 [create]로 열 때만 만든다. 그냥 열 때는 없는 파일과 빈(0바이트) 파일을 열지 않는다.
 * 틀린 경로나 복사하다 만 파일이 조용히 빈 데이터베이스가 되어, 자료가 사라진 것처럼 보이는 일을 막는다.
 * [create]로 열어도 이미 내용이 있는 파일은 지우지 않고 그대로 연다.
 * [aiConnections]를 주면 ‘AI 사용 등록’ 화면에 AI 앱과 연결하는 단추가 나온다.
 * [aiRequests]를 주면 AI에서 보낸 등록 요청을 확인하는 창이 뜬다. 창에서 ‘등록’을 눌러야 저장된다.
 * [aiSwitch]를 주면 ‘AI 사용 등록’ 화면에 AI 요청 차단 스위치가 나온다.
 */
fun openLocalApp(path: Path, create: Boolean = false, aiConnections: AiConnections? = null, aiRequests: AiRequestBox? = null, aiSwitch: AiBreaker? = null): AppState {
    if (!create) requireDatabaseFile(path)
    // 파일의 상태 때문에 열지 못하면 사용자에게 보여 줄 문장을 붙여 던진다.
    val service = try {
        OccupyService.openInteractive(path)
    } catch (e: StorageFailure) {
        throw e.toApiException()
    }
    return try {
        // 내보내기처럼 오래 걸리는 작업은 화면 스레드 밖의 스레드 하나에서 차례로 실행한다.
        val worker = Executors.newSingleThreadExecutor { Thread(it, "pclectmng-worker").apply { isDaemon = true } }
        val seenTours = TourSeen.get()
        AppState(
            LocalOccupyApi(service), path, worker, readMcpActivities = McpActivityLog(path)::readIfChanged, aiConnections = aiConnections,
            aiRequests = aiRequests?.openFor(path, McpActivityLog(path)), aiSwitch = aiSwitch, onClose = { worker.shutdown(); service.close() },
            seenTours = seenTours.toMutableSet(), onTourEnd = TourSeen::add,
        ).also {
            Recent.add(path)
            // 이 컴퓨터에서 처음 여는 것이면 핵심 안내를 띄운다.
            if (CoreTour.id !in seenTours) it.tours.start(CoreTour)
        }
    } catch (e: Exception) {
        // 화면을 만들며 처음 읽다가 실패하면 연 파일을 닫는다.
        service.close()
        throw (e as? ApiException)?.whileOpening() ?: e
    }
}
