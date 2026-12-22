package com.example.pclectmng.occupy.api

import com.example.pclectmng.occupy.model.RoomUsageId

/** AI에서 보낸 등록 요청 하나. 사용자가 ‘등록’을 누르기 전에는 저장되지 않는다. [booking]의 사용자·연락처·신청서 작성자는 비어 있고, 등록할 때 사람이 입력한다. */
data class AiRequest(val id: String, val booking: BookingRequest)

/** 등록 요청의 신청을 확인한다. 사용자는 등록할 때 입력하므로, 비어 있어도 입력 오류로 세지 않는다. */
fun OccupyApi.reviewAiRequest(booking: BookingRequest): BookingReview = reviewBooking(booking.copy(user = "미입력"))

/** 등록 요청의 처리 결과 */
sealed interface AiAnswer {
    /** [total]회의 사용이 저장됨. [conflicts]는 처리하지 않고 ‘처리할 중복’에 남긴 중복의 수이다. */
    data class Registered(val usageId: RoomUsageId, val total: Int, val conflicts: Int = 0) : AiAnswer

    /** 사용자가 ‘등록 안 함’을 누름 */
    data object Declined : AiAnswer

    /** 입력 오류 등으로 저장할 수 없음 */
    data class Blocked(val reason: String) : AiAnswer
}

/** 열어 둔 파일에 들어온 AI의 등록 요청. 저장은 화면에서 [OccupyApi]로 하고, 여기에는 결과만 알린다. */
interface AiRequests {
    /** 아직 처리하지 않은 요청(들어온 순서) */
    fun waiting(): List<AiRequest>

    /** 처리 결과를 AI에 알리고 ‘AI 사용 등록’ 내역에 남긴다. */
    fun answer(request: AiRequest, answer: AiAnswer)

    /** 들어온 요청이 자동 차단 정책에 해당하면 그 까닭. 없으면 null */
    fun abnormal(): String? = null

    /** 처리하지 않은 요청을 모두 버린다(AI 요청 차단 스위치가 꺼졌을 때). */
    fun discardAll() {}
}
