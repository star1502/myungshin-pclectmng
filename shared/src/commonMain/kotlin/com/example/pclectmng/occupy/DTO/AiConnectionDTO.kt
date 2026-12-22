package com.example.pclectmng.occupy.DTO

/** 사용 등록을 맡길 수 있는 AI 앱 */
enum class AiApp(val label: String) {
    CLAUDE("Claude"),
    ANTIGRAVITY("Antigravity"),
    CHATGPT("ChatGPT"),
}

enum class AiConnectionState {
    /** 이 PC에서 AI 앱의 설정 폴더를 찾지 못했다. */
    NOT_INSTALLED,
    DISCONNECTED,
    CONNECTED,

    /** 연결해 두었지만 지금 프로그램의 위치와 다르거나 꺼져 있다(프로그램 폴더를 옮긴 경우 등). */
    OUTDATED,
}

data class AiConnectionDTO(val app: AiApp, val state: AiConnectionState)
