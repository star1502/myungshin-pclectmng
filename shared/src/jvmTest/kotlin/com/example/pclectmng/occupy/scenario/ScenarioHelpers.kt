package com.example.pclectmng.occupy.scenario

import com.example.pclectmng.occupy.api.BookingByWeeklyPeriodicalRule

import com.example.pclectmng.occupy.DTO.RoomUsageDTO
import com.example.pclectmng.occupy.model.ClassroomId
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.model.UsageType
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate

/** 날짜 목록 비교 */
fun Sc.dates(claim: String, expected: List<LocalDate>, actual: List<LocalDate>, level: String = RUN) =
    check(claim, expected == actual, if (expected == actual) actual.s().ifEmpty { "(없음)" } else "${actual.s().ifEmpty { "(없음)" }} (기대: ${expected.s().ifEmpty { "(없음)" }})", level)

fun Sc.yes(claim: String, cond: Boolean, actual: Any?, level: String = RUN) = check(claim, cond, actual, level)

/** 공통 예제: 정규 외 ‘실습’ 20명, 사용자 ‘담당자’, A, 9/1~9/17 화·목 09:00~10:30 한 줄 */
fun Sc.common(
    env: Env, type: UsageType = UsageType.NON_REGULAR_CLASS, name: String = "실습", room: String = "A",
    pending: Boolean = false, dept: String? = null, contact: String? = null, memo: String? = null,
): RoomUsageId {
    val f = FormDriver.weekly(env, type, name, 20, "담당자", md("9/1"), md("9/17"), TUE_THU, "09:00", "10:30", listOf(env.room(room).id))
    f.pending = pending
    dept?.let { f.dept = it }; contact?.let { f.contact = it }; memo?.let { f.memo = it }
    val out = f.submit()
    step("공통 예제 등록 — 사용 등록 양식(${type.label} ‘$name’ 20명 ‘담당자’, 매주 반복 9/1~9/17 화·목 09:00–10:30, $room${if (pending) ", 확정 전 예약" else ""}) → BookingForm.check → createUsage: ${out.kind()}")
    return out.id()
}

/** 새 사용 등록(매주 반복 한 줄) */
fun Sc.addWeekly(
    env: Env, name: String, room: String, from: String, to: String, days: Set<DayOfWeek>, start: String, end: String,
    type: UsageType = UsageType.NON_REGULAR_CLASS, people: Int = 20, user: String = "담당자", reason: String? = null, pending: Boolean = false,
): FormOutcome {
    val f = FormDriver.weekly(env, type, name, people, user, md(from), md(to), days, start, end, listOf(env.room(room).id))
    f.pending = pending
    val out = f.submit(warnReason = reason)
    step("사용 등록 ‘$name’(${type.label}) 매주 ${days.sorted().joinToString("") { com.example.pclectmng.occupy.format.dayName(it) }} $from~$to $start–$end $room${reason?.let { ", 중복 사유 ‘$it’" } ?: ""} → ${out.kind()}")
    return out
}

/** 새 사용 등록(날짜 지정). [lines] = (M/D, 시작, 종료, 강의실) */
fun Sc.addDated(
    env: Env, name: String, lines: List<List<String>>, type: UsageType = UsageType.NON_REGULAR_CLASS, people: Int = 20,
    user: String = "담당자", reason: String? = null, pending: Boolean = false, memo: String? = null,
): FormOutcome {
    val f = FormDriver.dated(env, type, name, people, user, lines.map { (d, s, e, r) -> Triple(md(d), s to e, env.room(r).id) })
    f.pending = pending
    memo?.let { f.memo = it }
    val out = f.submit(warnReason = reason)
    step("사용 등록 ‘$name’(${type.label}) 날짜 지정 ${lines.joinToString { (d, s, e, r) -> "$d $s–$e $r" }}${reason?.let { ", 중복 사유 ‘$it’" } ?: ""} → ${out.kind()}")
    return out
}

/** 일정 수정 대화상자 저장 */
fun Sc.editSave(label: String, d: EditDriver, confirmMove: Boolean = true): EditOutcome {
    val call = d.callText()
    val out = d.save(confirmMove)
    step("$label: $call → ${out.kind()}")
    return out
}

/** 신청 수정 양식 제출 */
fun Sc.formSave(label: String, f: FormDriver, confirmMove: Boolean = true, reason: String? = null): FormOutcome {
    val summary = f.summary()
    val out = f.submit(confirmMove, reason)
    step("$label [$summary] → ${if (f.editing == null) "createUsage" else "replaceUsage"} → ${out.kind()}")
    return out
}

fun BookingByWeeklyPeriodicalRule.text(env: Env): String =
    "${days.sorted().joinToString("") { com.example.pclectmng.occupy.format.dayName(it) }} $startDate–$endDate ${rooms.joinToString("+") { env.roomName(it) }}" +
        (if (sinceDate != null || untilDate != null) " ${sinceDate ?: "(양식)"}~${untilDate ?: "(양식)"}" else "") + (originalId?.let { " (원래 #${it.value})" } ?: " (새 줄)")

fun Env.idsOf(vararg names: String): List<ClassroomId> = names.map { room(it).id }

/** 예시 DB 복사본에서 신청서 #N의 사용(메모가 ‘신청서 #N’으로 시작) */
fun Env.applicationUsages(): Map<Int, List<RoomUsageDTO>> {
    val re = Regex("^신청서 #(\\d+)(?!\\d)")
    return db.allUsages().mapNotNull { u -> u.memo?.let { re.find(it) }?.let { it.groupValues[1].toInt() to u } }.groupBy({ it.first }, { it.second })
}

fun Env.app(no: Int): RoomUsageDTO = applicationUsages()[no]?.singleOrNull() ?: error("신청서 #$no 사용이 하나가 아님")

