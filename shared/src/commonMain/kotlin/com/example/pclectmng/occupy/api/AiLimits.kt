package com.example.pclectmng.occupy.api

import com.example.pclectmng.occupy.DTO.AiSwitchState

/**
 * AI 요청 차단 스위치(누전 차단기). 꺼져 있으면 AI의 요청은 조회를 포함해 모두 거절되고, 앱에서는 등록 요청을 받지 않는다.
 * 끄는 것은 자동 차단 정책([AiLimits])에 따라 어디서나 하고, 켜는 것은 사용자가 화면에서 직접 할 때만 한다.
 */
interface AiBreaker {
    fun state(): AiSwitchState

    /** 끈다. [reason]은 자동으로 꺼진 까닭이며, 사용자가 직접 끄면 null이다. 이미 꺼져 있으면 처음 꺼진 까닭과 시각을 그대로 둔다. */
    fun turnOff(reason: String?)

    fun turnOn()
}

/**
 * 자동 차단 정책의 한도. 하나라도 넘는 요청이 들어오면 [AiSwitch]가 꺼진다.
 * 정상적인 사용에서는 닿지 않을 만큼 넉넉하게 잡는다. 한도에 가까운 정상 요청이 있으면 값을 올린다.
 */
object AiLimits {
    /** 글자로 된 값 하나의 길이 */
    const val MAX_TEXT = 2_000

    /** 신청 한 건의 일정 하나가 걸치는 기간(3년) */
    const val MAX_PERIOD_DAYS = 1_096

    /** 신청 한 건의 사용 횟수 */
    const val MAX_USES = 5_000

    /** 한 번에 요청하거나 처리를 기다리는 등록 요청의 수 */
    const val MAX_REQUESTS = 200

    /** 요청 파일 하나의 크기(바이트). 한도 안의 신청은 이보다 작다. */
    const val MAX_REQUEST_BYTES = 1_000_000L

    /** 화면과 문서에 보이는 정책. 차례와 번호는 docs/mcp-server.md와 같다. */
    val policies = listOf(
        "글자로 된 값 하나가 2,000자를 넘는 요청",
        "일정 하나의 기간이 3년을 넘는 등록 확인",
        "신청 한 건의 사용 횟수가 5,000회를 넘는 등록 확인",
        "한 번에 ${MAX_REQUESTS}건을 넘는 등록 요청",
        "형식이 맞지 않거나 이 프로그램에서 만들지 않는 값이 든 등록 요청 파일",
    )

    const val TEXT = "글자 수가 한도를 넘는 값이 들어 있음"
    const val PERIOD = "일정의 기간이 3년을 넘음"
    const val USES = "신청 한 건의 사용 횟수가 한도를 넘음"
    const val REQUESTS = "한 번에 들어온 등록 요청이 한도를 넘음"
    const val FILE = "형식이 맞지 않는 등록 요청 파일이 있음"
}
