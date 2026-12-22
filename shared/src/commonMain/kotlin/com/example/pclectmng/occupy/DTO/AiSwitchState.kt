package com.example.pclectmng.occupy.DTO

import kotlinx.datetime.LocalDateTime

/** AI 요청 차단 스위치의 상태. [reason]은 자동으로 꺼진 까닭이며, 사용자가 직접 껐으면 null이다. [at]은 꺼진 시각이다. */
data class AiSwitchState(val on: Boolean, val reason: String? = null, val at: LocalDateTime? = null)
