package com.example.pclectmng.occupy.api

import com.example.pclectmng.occupy.DTO.AiApp
import com.example.pclectmng.occupy.DTO.AiConnectionDTO

/** AI 앱에서 이 프로그램을 쓰도록 잇거나 끊는다. 실패하면 [ApiException]을 던지고 AI 앱의 설정은 그대로 둔다. */
interface AiConnections {
    fun all(): List<AiConnectionDTO>
    fun connect(app: AiApp)
    fun disconnect(app: AiApp)
}
