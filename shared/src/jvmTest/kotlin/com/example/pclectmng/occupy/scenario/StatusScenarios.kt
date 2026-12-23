package com.example.pclectmng.occupy.scenario

import com.example.pclectmng.occupy.ui.edit.CancelOption
import com.example.pclectmng.occupy.api.BookingByWeeklyPeriodicalRule

import com.example.pclectmng.occupy.ui.common.input

import com.example.pclectmng.occupy.DTO.SuppressDuplicateOccupancyDTO
import com.example.pclectmng.occupy.model.ExceptionType
import com.example.pclectmng.occupy.model.RoomUsageId
import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.service.OccupyService
import com.example.pclectmng.occupy.model.Kind
import com.example.pclectmng.occupy.model.kindOf
import kotlinx.datetime.DayOfWeek.FRIDAY
import kotlinx.datetime.DayOfWeek.MONDAY
import kotlinx.datetime.DayOfWeek.SATURDAY
import kotlinx.datetime.DayOfWeek.SUNDAY
import kotlinx.datetime.DayOfWeek.THURSDAY
import kotlinx.datetime.DayOfWeek.TUESDAY
import kotlinx.datetime.DayOfWeek.WEDNESDAY
import kotlinx.datetime.LocalDate

/** 상세(Peek) 아래 버튼(Peek.kt:207-235) */
fun peekButtons(env: Env, id: RoomUsageId, fromTimetable: Boolean): List<String> {
    val u = env.usage(id)
    val canEditSchedule = fromTimetable && !u.isCanceled
    return buildList {
        if (u.isPending && !u.isCanceled) add("확정")
        if (canEditSchedule) { add("수정"); add("삭제"); add("⋯(신청 전체 수정·신청 전체 처리)") }
        else {
            if (!u.isCanceled) add("신청 수정")
            else if (u.usageType != UsageType.BLOCK) add(if (u.usageType == UsageType.REGULAR_CLASS) "폐강 해제" else "사용 취소 해제")
            add(when { u.onlyDeletable -> "영구 삭제"; u.usageType == UsageType.REGULAR_CLASS -> "폐강·삭제"; else -> "취소·삭제" })
        }
    }
}

/** OccupyService의 공개 메서드 이름(취소·삭제를 되돌리는 기능이 있는지 보려고) */
private val serviceMethods = OccupyService::class.java.methods.map { it.name }.toSet()

/** 6. 예약 확정·휴강·취소·폐강 S01~S15 */
fun statusScenarios(r: MutableList<Sc>) {

    r.scenario("S01", "예약 1건 확정", "확정 전 예약 표시가 원래 유형으로 바뀐다. 날짜·방·횟수는 그대로다.") {
        Env.common("S01").use { env ->
            val u = common(env, pending = true)
            val before = env.placement(u)
            val kindBefore = env.usage(u).let { kindOf(it.usageType, it.isPending).tag }
            obs("상세 버튼(시간표에서) ${peekButtons(env, u, true)}")
            env.state.write("예약 확정 완료") { confirmUsages(listOf(u)) }
            step("상세 → 확정 → 확인 (Peek.kt:211-214: confirmUsage)")
            val after = env.usage(u)
            eq("표시 유형 확정 전 예약 → 정규 외", "확정 전 예약 → 정규 외", "$kindBefore → ${kindOf(after.usageType, after.isPending).tag}")
            eq("날짜·방·횟수 그대로", before, env.placement(u))
        }
    }

    r.scenario("S02", "예약 여러 건 일괄 확정", "취소되지 않은 예약만 확정한다. 대상이 없으면 확정 버튼이 없다.") {
        Env.common("S02").use { env ->
            val p = common(env, pending = true, name = "예약")
            val c = common(env, room = "B", name = "확정")
            val x = common(env, room = "C", pending = true, name = "취소된 예약")
            env.usageAction(x, CancelOption.CANCEL_USAGE).let { (d, ok) -> step("‘취소된 예약’ 사용 취소: ${d.callText()} → $ok") }
            val list = ListView(env, false)
            // 취소된 사용은 ‘취소된 사용만 보기’에서만 보이므로 평소 목록에서는 선택되지 않는다.
            val visible = list.rows()
            val sel = list.selection(setOf(p, c, x), visible)
            obs("세 건 선택: 확정 대상 ${sel.confirmable.map { it.usage.usageName }} → 버튼 ‘확정 (${sel.confirmable.size}건)’")
            eq("확정 대상은 취소되지 않은 예약만", listOf("예약"), sel.confirmable.map { it.usage.usageName }, CODE)
            env.state.write("예약 확정") { confirmUsages(sel.confirmable.map { it.usage.id }) }
            step("확정 확인 (ListScreen.kt:289-296: confirmable.forEach { confirmUsage })")
            eq("결과: 예약 확정, 취소된 예약은 그대로", "예약 pending=false / 취소된 예약 pending=true 취소=true",
                "예약 pending=${env.usage(p).isPending} / 취소된 예약 pending=${env.usage(x).isPending} 취소=${env.usage(x).isCanceled}")
            val sel2 = ListView(env, false).selection(setOf(c, x), ListView(env, false).rows(onlyCanceled = true))
            eq("대상 없으면 확정 버튼 없음(ListScreen.kt:205)", 0, sel2.confirmable.size, CODE)
        }
    }

    r.scenario("S03", "확정 뒤 재검토 또는 기간이 지난 예약", "대여불가 외에는 상태 변경 가능. 지난 예약은 자동 확정·취소되지 않고, 다른 상태 표시가 우선하지 않으면 ‘확정 안 됨’이 보인다.") {
        Env.common("S03").use { env ->
            val u = common(env)
            val f1 = env.editForm(u); f1.pending = true; formSave("신청 수정: 확정 전 예약 체크", f1)
            val a = env.usage(u).isPending
            val f2 = env.editForm(u); f2.pending = false; formSave("신청 수정: 확정 전 예약 해제", f2)
            val b = env.usage(u).isPending
            eq("체크·해제로 상태 변경", "true→false", "$a→$b")
            check("대여불가는 체크 상자가 없다(BookingSheet.kt:251)", true, "if (type != UsageType.BLOCK)", CODE)
            val past = common(env, room = "B", pending = true, name = "지난 예약")
            val lv = ListView(env, false)
            obs("오늘 ${env.today}, ‘지난 예약’ 종료 ${env.usage(past).endDate}")
            eq("지난 예약은 자동 확정·취소 안 됨", "pending=true 취소=false", env.usage(past).let { "pending=${it.isPending} 취소=${it.isCanceled}" })
            eq("상태 칸 ‘확정 안 됨’", "확정 안 됨", lv.status(lv.row(past)!!), CODE)
            addDated(env, "겹침", listOf(listOf("9/8", "09:00", "10:00", "B")), reason = "확인")
            env.db.suppressDuplicateOccupancies().forEach { env.db.unsuppressDuplicate(it.occupancyId1, it.occupancyId2) }
            val lv2 = ListView(env, false)
            eq("중복이 있으면 ‘중복 n’이 우선(ListScreen.kt:271-274)", "중복 1", lv2.status(lv2.row(past)!!), CODE)
        }
    }

    r.scenario("S04", "반복 1회 휴강", "해당 날짜만 제외되어 5회가 남는다. 그날의 기존 일시 이동도 없어지고 다른 방이나 날짜에는 영향이 없다.") {
        Env.common("S04").use { env ->
            val u = common(env)
            val (d, ok) = env.deleteBlock(u, md("9/8"), CancelOption.ONLY)
            step("9/8 블록 → 삭제 → ${d.options} 중 ‘이 날만 삭제’: ${d.callText()} → $ok")
            dates("5회 남음(9/8 제외)", mds("9/1", "9/3", "9/10", "9/15", "9/17"), env.eff(u).map { it.date })
        }
        Env.common("S04b").use { env ->
            val u = common(env)
            editSave("M01: 9/8 하루만 B", env.edit(u, md("9/8")).set(room = env.room("B").id, note = "PC 점검"))
            val (d, ok) = env.deleteBlock(u, md("9/8"), CancelOption.ONLY, "B")
            step("(일시 이동한 날) B 의 9/8 블록 → 삭제 → 이 날만 삭제: ${d.callText()} → $ok")
            obs(env.describe(u))
            eq("9/8 이동 없어지고 취소만", listOf("CANCEL 9/8(화)"), env.rule(u).deltas.map { "${it.type} ${it.startDate.s()}" })
            yes("B 에 9/8 없음, A 다른 날 그대로", env.datesAt(u, "B").isEmpty() && env.datesAt(u, "A") == mds("9/1", "9/3", "9/10", "9/15", "9/17"), "B ${env.datesAt(u, "B").s()} / A ${env.datesAt(u, "A").s()}")
        }
    }

    r.scenario("S05", "조기 종강", "재무빅데이터분석 12/10 종강: 마지막 사용은 12/10이다. 전자는 휴강 2회를 기록하고 후자는 해당 줄의 종료일을 12/14로 줄인다.") {
        fun Sc.finance(env: Env) = FormDriver.weekly(env, UsageType.REGULAR_CLASS, "재무빅데이터분석 (001분반)", 30, "묘무지개", md("9/1"), md("12/21"), TUE_THU, "10:30", "11:45", listOf(env.room("명신관 105").id))
            .let { formSave("정규수업 화목 10:30–11:45 명신관 105 9/1~12/21", it).id() }
        Env.exampleBase("S05a").use { env ->
            val u = finance(env)
            listOf("12/15", "12/17").forEach { d -> env.deleteBlock(u, md(d), CancelOption.ONLY).let { (c, ok) -> step("$d 블록 → 이 날만 삭제: ${c.callText()} → $ok") } }
            eq("(하루씩) 마지막 사용 12/10", md("12/10").s(), env.eff(u).last().date.s())
            eq("(하루씩) 휴강 2회 기록", listOf("CANCEL 12/15(화)", "CANCEL 12/17(목)"), env.rule(u).deltas.map { "${it.type} ${it.startDate.s()}" })
        }
        Env.exampleBase("S05b").use { env ->
            val u = finance(env)
            env.deleteBlock(u, md("12/15"), CancelOption.FROM).let { (c, ok) -> step("12/15 블록 → 이 날부터 이후 일정 모두 삭제: ${c.callText()} → $ok") }
            eq("(이후 모두) 마지막 사용 12/10", md("12/10").s(), env.eff(u).last().date.s())
            eq("(이후 모두) 종료일 12/14", md("12/14").s(), env.rule(u).endDate.s())
            eq("(이후 모두) 취소 기록 없음", 0, env.rule(u).deltas.size)
        }
        Env.exampleCopy("S05").use { env ->
            val f = env.db.allUsages().single { it.usageName == "재무빅데이터분석 (001분반)" }
            obs("예시 DB: ${env.describe(f.id)}")
            eq("예시 DB 마지막 사용 12/10", md("12/10").s(), env.eff(f.id).last().date.s())
        }
    }

    r.scenario("S06", "정규수업 없이 기말시험으로 대체", "#63 12/21은 시험만 남는다. 직전 12/14의 시험·수업·시험 3개 구간은 그대로다.") {
        Env.exampleBase("S06").use { env ->
            val mob = FormDriver.weekly(env, UsageType.REGULAR_CLASS, "모바일로배우는영상제작 (001분반)", 30, "연해마", md("9/1"), md("12/21"), setOf(MONDAY, WEDNESDAY), "12:00", "13:15", listOf(env.room("명신관 103").id))
                .let { formSave("정규수업 월수 12:00–13:15 명신관 103", it).id() }
            val pre = FormDriver.dated(env, UsageType.EXAM_RENTAL, "논리적사고와소프트웨어 기말고사", 40, "손젓가락", listOf(Triple(md("12/21"), "09:00" to "21:00", env.room("명신관 103").id)))
            obs("(먼저 제외하지 않으면) 미리보기 중복 ${pre.conflicts().size}행")
            env.deleteBlock(mob, md("12/21"), CancelOption.ONLY).let { (c, ok) -> step("12/21 정규수업 블록 → 이 날만 삭제: ${c.callText()} → $ok") }
            val ex = addDated(env, "논리적사고와소프트웨어 기말고사", listOf(listOf("12/21", "09:00", "21:00", "명신관 103")), type = UsageType.EXAM_RENTAL, people = 40)
            yes("제외한 뒤 시험 대여는 사유 없이 저장", ex is FormOutcome.Saved && ex.reasonUsed == null, ex.kind())
            eq("12/21 시험만", "논리적사고와소프트웨어 기말고사 09:00–21:00", env.atText("명신관 103", md("12/21")))
        }
        Env.exampleCopy("S06").use { env ->
            eq("예시 DB 12/21 시험만", "논리적사고와소프트웨어 기말고사 09:00–21:00", env.atText("명신관 103", md("12/21")))
            eq("예시 DB 12/14 시험·수업·시험", "논리적사고와소프트웨어 중간/기말고사 09:00–11:00; 모바일로배우는영상제작 (001분반) 11:00–14:00; 논리적사고와소프트웨어 중간/기말고사 14:00–21:00", env.atText("명신관 103", md("12/14")))
        }
    }

    r.scenario("S07", "한 방의 반복 전체 중단", "A의 지난 사용까지 빠진다. B의 일정과 신청은 남고 기간이 다시 계산된다.") {
        Env.common("S07").use { env ->
            val u = common(env)
            val f = env.editForm(u); val i = f.addRule()
            f.setRule(i) { BookingByWeeklyPeriodicalRule(TUE_THU, "09:00", "10:30", listOf(env.room("B").id), null, md("9/8").input(), md("9/24").input()) }
            formSave("신청 수정: B 줄 추가(9/8~9/24 화·목)", f)
            val bRule = env.rules(u).single { it.classroomId == env.room("B").id }
            val (d, ok) = env.deleteBlock(u, md("9/10"), CancelOption.ALL, "A")
            step("A 블록(9/10) → 삭제 → ${d.options} 중 ‘이 반복 일정 전체 삭제’: ${d.callText()} → $ok (마지막 일정 경고=${d.lastWarning})")
            obs(env.describe(u))
            dates("A 0회(지난 사용 포함)", emptyList(), env.datesAt(u, "A"))
            eq("B 일정 그대로", bRule, env.rules(u).single())
            eq("신청 기간 재계산 9/8~9/24", "9/8(화)~9/24(목)", env.usage(u).let { "${it.startDate.s()}~${it.endDate.s()}" })
        }
    }

    r.scenario("S08", "단발 또는 마지막 일정 삭제", "영구 삭제. 남은 일정 줄이 없으면 신청과 연결된 기록도 삭제된다. 확인 전 경고를 확인한다.") {
        Env.common("S08a").use { env ->
            val u = addDated(env, "단발", listOf(listOf("9/22", "09:00", "10:30", "A"))).id()
            val d = CancelDriver(env, env.block(u, md("9/22")))
            obs("(단발) 선택지 ${d.options}, 기본 ${d.option}, 경고 ${d.lastWarning}")
            // 화면의 기본 선택은 CANCEL_USAGE(기록 보존)다. 이 시나리오의 기대값은 예전 드라이버의 기본값 ALL(영구 삭제) 기준이라 ALL을 명시한다.
            d.option = CancelOption.ALL
            val ok = d.confirm()
            step("(단발) ‘이 일정 삭제’ 확인: ${d.callText()} → $ok")
            yes("(단발) 경고 표시 후 신청 영구 삭제", d.lastWarning && env.db.findUsage(u) == null, "경고=${d.lastWarning}, 신청 남음=${env.db.findUsage(u) != null}")
        }
        Env.common("S08b").use { env ->
            val u = common(env)
            editSave("(기록) 9/8 하루만 B", env.edit(u, md("9/8")).set(room = env.room("B").id))
            val d = CancelDriver(env, env.block(u, md("9/10"))); d.option = CancelOption.ALL
            val ok = d.confirm()
            step("(유일한 반복) ‘이 반복 일정 전체 삭제’: ${d.callText()} → $ok, 경고=${d.lastWarning}")
            yes("(유일한 반복) 경고 후 신청·일정·예외 삭제", d.lastWarning && env.db.findUsage(u) == null && env.db.allOccupancies().isEmpty(), "경고=${d.lastWarning}, 신청 남음=${env.db.findUsage(u) != null}, 일정 ${env.db.allOccupancies().size}")
        }
        Env.common("S08c").use { env ->
            val u = common(env)
            val d = CancelDriver(env, env.block(u, md("9/1"))); d.option = CancelOption.FROM
            val ok = d.confirm()
            step("(첫날부터 이후 삭제) 9/1 블록 → ‘이 날부터 이후 일정 모두 삭제’: ${d.callText()} → $ok, 경고=${d.lastWarning}")
            yes("(첫날부터) 경고 후 신청 영구 삭제", d.lastWarning && env.db.findUsage(u) == null, "경고=${d.lastWarning}, 신청 남음=${env.db.findUsage(u) != null}")
        }
    }

    r.scenario("S09", "일반 사용 철회·정규수업 폐강 및 취소 해제", "전체 날짜가 시간표에서 빠진다. ‘취소된 사용 포함’ 또는 ‘폐강 포함’으로 기록을 본다. 취소·폐강 건은 수정·확정 버튼이 없고 취소·폐강 해제와 영구 삭제가 가능하다.") {
        Env.common("S09").use { env ->
            val u = common(env, pending = true)
            val (d, ok) = env.usageAction(u, CancelOption.CANCEL_USAGE)
            step("사용 목록 → 상세 → 취소·삭제 → ${d.options} 중 ‘${d.status} 처리’: ${d.callText()} → $ok")
            val g = common(env, type = UsageType.REGULAR_CLASS, room = "B", name = "정규 실습")
            val (d2, ok2) = env.usageAction(g, CancelOption.CANCEL_USAGE)
            step("수업 목록 → 상세 → 폐강·삭제 → ${d2.options} 중 ‘${d2.status} 처리’: ${d2.callText()} → $ok2")
            eq("시간표에서 빠짐", "0/0", "${env.count(u)}/${env.count(g)}")
            val lu = ListView(env, false); val lc = ListView(env, true)
            eq("기본 목록에서는 안 보임", "0/0", "${lu.rows().size}/${lc.rows().size}", CODE)
            eq("‘취소된 사용 포함’·‘폐강 포함’이면 보임(상태)", "취소됨/폐강", "${lu.rows(onlyCanceled = true).single().let { lu.status(it) }}/${lc.rows(onlyCanceled = true).single().let { lc.status(it) }}", CODE)
            eq("상세 버튼: 수정·확정 없음, 취소·폐강 해제와 영구 삭제", "[사용 취소 해제, 영구 삭제] / [폐강 해제, 영구 삭제]", "${peekButtons(env, u, false)} / ${peekButtons(env, g, false)}", CODE)
            eq("시간표에서 연 블록도 없음(취소된 신청은 블록이 없다)", 0, env.eff(u).size)
            yes("복원 기능 제공(OccupyService.restoreUsage)", serviceMethods.any { it.startsWith("restoreUsage") }, serviceMethods.filter { "cancel" in it.lowercase() || "restore" in it.lowercase() }.sorted())
        }
    }

    r.scenario("S10", "날짜를 바꿔 신청서 재제출", "#21 진리관 201 10/24 사용 취소 → #34 10/18 새 신청: 두 신청 ID가 남고 실제 점유는 10/18 한 번이다.") {
        Env.exampleBase("S10").use { env ->
            val a = addDated(env, "사회복지조사론", listOf(listOf("10/24", "10:00", "16:00", "진리관 201")), people = 5).id()
            env.usageAction(a, CancelOption.CANCEL_USAGE).let { (d, ok) -> step("#21 사용 취소: ${d.callText()} → $ok") }
            val b = addDated(env, "사회복지조사론", listOf(listOf("10/18", "10:00", "16:00", "진리관 201")), people = 5).id()
            eq("두 신청 ID 남음", "2건(취소 1)", "${env.db.allUsages().size}건(취소 ${env.db.allUsages().count { it.isCanceled }})")
            dates("진리관 201 실제 점유는 10/18 한 번", mds("10/18"), (env.eff(a) + env.eff(b)).map { it.date })
            yes("서로 다른 신청 ID", a != b, "${a.value} / ${b.value}")
        }
        Env.exampleCopy("S10").use { env ->
            val a = env.app(21); val b = env.app(34)
            eq("예시 DB #21 취소·#34 10/18", "#21 취소=true 0회 / #34 ${md("10/18").s()}", "#21 취소=${a.isCanceled} ${env.count(a.id)}회 / #34 ${env.eff(b.id).map { it.date }.s()}")
        }
    }

    r.scenario("S11", "대여불가 중 하루만 해제", "그날을 제외하도록 기간을 줄이거나 전후로 나눈다. 취소 기록은 남기지 않는다. 신청 전체를 없앨 때는 영구 삭제만 가능하다.") {
        Env.common("S11").use { env ->
            val days = setOf(THURSDAY, FRIDAY, SATURDAY, SUNDAY, MONDAY)
            val u = FormDriver.weekly(env, UsageType.BLOCK, "통제", 1, "미기재", md("11/19"), md("11/23"), days, "08:00", "22:00", listOf(env.room("A").id)).let { formSave("대여불가 11/19~11/23 목금토일월 A", it).id() }
            val (d, ok) = env.deleteBlock(u, md("11/21"), CancelOption.ONLY)
            step("11/21 블록 → 삭제 → 이 날만 삭제: ${d.callText()} → $ok")
            obs(env.describe(u))
            eq("전후로 나뉨", listOf("11/19(목)~11/20(금)", "11/22(일)~11/23(월)"), env.rules(u).map { "${it.startDate.s()}~${it.endDate.s()}" })
            eq("취소 기록 없음", 0, env.rules(u).sumOf { it.deltas.size })
            val (d2, ok2) = env.deleteBlock(u, md("11/19"), CancelOption.ONLY)
            step("첫날 11/19 이 날만 삭제: ${d2.callText()} → $ok2")
            eq("첫날 삭제는 기간을 줄임", listOf("11/20(금)~11/20(금)", "11/22(일)~11/23(월)"), env.rules(u).map { "${it.startDate.s()}~${it.endDate.s()}" })
            val c = CancelDriver(env, com.example.pclectmng.occupy.ui.PeekTarget(u))
            eq("신청 전체 처리 선택지는 영구 삭제만", listOf("데이터베이스에서 영구 삭제"), c.options, CODE)
            val ok3 = c.confirm()
            step("상세 → 영구 삭제 → 확인: ${c.callText()} → $ok3")
            eq("신청 삭제됨", null, env.db.findUsage(u))
        }
    }

    r.scenario("S12", "활성 신청 여러 건 취소·폐강", "선택한 모든 신청에 적용된다. 한 달만 조회했어도 다른 달의 시간표에서도 빠진다.") {
        Env.common("S12").use { env ->
            val a = addWeekly(env, "가을 실습1", "A", "9/1", "10/29", TUE_THU, "09:00", "10:30").id()
            val b = addWeekly(env, "가을 실습2", "B", "9/7", "10/26", setOf(MONDAY), "13:00", "14:00").id()
            val sep = ListView(env, false, LocalDate(2026, 9, 1))
            val ids = sep.rows().map { it.usage.id }
            val bulk = BulkCancelDriver(env, ids)
            obs("9월 월별 목록에서 체크 ${ids.size}건 → 선택한 신청 처리: 선택지 ${if (bulk.cancelOptionShown) bulk.status else "영구 삭제만"}")
            val ok = bulk.confirm()
            step("‘${bulk.status}’ 확인: cancelUsage × ${ids.size} → $ok")
            eq("두 건 모두 취소", "true/true", "${env.usage(a).isCanceled}/${env.usage(b).isCanceled}")
            eq("10월 시간표에서도 빠짐", 0, env.db.effectiveOccupanciesBetween(md("10/1"), md("10/31")).size)
        }
    }

    r.scenario("S13", "대여불가 또는 이미 처리한 건이 선택에 포함됨", "주의. 선택 목록 전체에 영구 삭제만 가능하다. 활성 건의 기록을 남기려면 닫고 대상을 다시 선택한다.") {
        Env.common("S13").use { env ->
            val act = common(env)
            val blk = addDated(env, "통제", listOf(listOf("9/9", "08:00", "22:00", "B")), type = UsageType.BLOCK).id()
            val bulk = BulkCancelDriver(env, listOf(act, blk))
            eq("사용 취소 선택지 없음(영구 삭제만)", "cancelOptionShown=false, delete=true", "cancelOptionShown=${bulk.cancelOptionShown}, delete=${bulk.delete}", CODE)
            val ok = bulk.confirm()
            step("활성 1건 + 대여불가 1건 선택 → 선택한 신청 처리 → 영구 삭제 확인: deleteUsage × 2 → $ok")
            eq("활성 건도 영구 삭제됨", "null/null", "${env.db.findUsage(act)}/${env.db.findUsage(blk)}")
        }
        Env.common("S13b").use { env ->
            val act = common(env)
            val done = common(env, room = "B", name = "이미 취소")
            env.usageAction(done, CancelOption.CANCEL_USAGE)
            val bulk = BulkCancelDriver(env, listOf(act, done))
            eq("(이미 취소한 건 포함) 영구 삭제만", false, bulk.cancelOptionShown, CODE)
        }
    }

    r.scenario("S14", "중복 오입력 신청을 완전히 제거", "일정·일시 변경·중복 사유 연결까지 사라진다. ‘취소된 사용만 보기’에서도 보이지 않고 앱에서 복구할 수 없다.") {
        Env.common("S14").use { env ->
            val u = common(env)
            val z = addWeekly(env, "상대", "A", "9/1", "9/17", TUE_THU, "10:00", "11:00", reason = "합반").id()
            editSave("9/8 하루만 09:00–10:00", env.edit(u, md("9/8")).set(end = "10:00"))
            obs("삭제 전: ${env.describe(u)} · 무시 ${env.db.suppressDuplicateOccupancies().size}쌍")
            val uRules = env.rules(u).map { it.id }.toSet()
            val c = CancelDriver(env, com.example.pclectmng.occupy.ui.PeekTarget(u)); c.option = CancelOption.DELETE_USAGE
            val ok = c.confirm()
            step("블록 ⋯ → 신청 전체 처리 → 데이터베이스에서 영구 삭제 → 확인: ${c.callText()} → $ok")
            eq("신청 없음", null, env.db.findUsage(u))
            eq("일정·예외 없음", 0, env.db.allOccupancies().count { it.usageId == u || it.id in uRules })
            eq("중복 무시 연결 없음", 0, env.db.suppressDuplicateOccupancies().size)
            eq("사용 목록에도 ‘취소된 사용만 보기’에도 없음", listOf(z), (ListView(env, false).rows() + ListView(env, false).rows(onlyCanceled = true)).map { it.usage.id }, CODE)
            yes("복구 기능 없음(OccupyService 에 되살리는 메서드 없음)", serviceMethods.none { "undelete" in it.lowercase() || "recover" in it.lowercase() }, serviceMethods.filter { "delete" in it.lowercase() }.sorted())
        }
    }

    r.scenario("S15", "하루씩 전부 휴강 처리", "규칙이 남아 학기별 목록에는 0회로 보일 수 있다. 해당 월에 사용이 없으면 월별 목록에는 나오지 않는다. 신청 전체 취소와 구분한다.") {
        Env.common("S15").use { env ->
            val u = addWeekly(env, "두 번 실습", "A", "9/1", "9/8", setOf(TUESDAY), "09:00", "10:30").id()
            for (d in listOf("9/1", "9/8")) {
                val c = CancelDriver(env, env.block(u, md(d)))
                obs("$d 블록 삭제 선택지 ${c.options}")
                c.option = CancelOption.ONLY
                val ok = c.confirm()
                step("$d 블록 → 이 날만 삭제: ${c.callText()} → $ok")
            }
            val sem = ListView(env, false)
            eq("규칙 남음·실제 0회", "일정 1줄·0회", "일정 ${env.rules(u).size}줄·${env.count(u)}회")
            eq("학기별 목록에 0회 행", "1건 · 0회", sem.footer(sem.rows()).substringBefore("   "), CODE)
            eq("9월 월별 목록에는 없음", null, ListView(env, false, LocalDate(2026, 9, 1)).row(u), CODE)
            eq("신청 취소 상태 아님", false, env.usage(u).isCanceled)
        }
    }
}

@Suppress("unused")
private val keepS = listOf<Any>(SuppressDuplicateOccupancyDTO::class, ExceptionType.CANCEL, Kind.Regular, WEDNESDAY, hm("09:00"))
