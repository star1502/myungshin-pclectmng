package com.example.pclectmng.occupy.scenario

import com.example.pclectmng.occupy.ui.find.FitState
import com.example.pclectmng.occupy.ui.find.judge
import com.example.pclectmng.occupy.api.EditRange
import com.example.pclectmng.occupy.api.BookingByWeeklyPeriodicalRule

import com.example.pclectmng.occupy.ui.common.input

import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.domain.fitRooms
import com.example.pclectmng.occupy.format.hm
import kotlinx.datetime.DayOfWeek.FRIDAY
import kotlinx.datetime.DayOfWeek.MONDAY
import kotlinx.datetime.DayOfWeek.THURSDAY
import kotlinx.datetime.DayOfWeek.TUESDAY
import kotlinx.datetime.DayOfWeek.WEDNESDAY
import kotlinx.datetime.LocalDate

/** 1. 강의실 이동과 재배정 M01~M24 */
fun moveScenarios(r: MutableList<Sc>) {
    val rest5 = mds("9/1", "9/3", "9/10", "9/15", "9/17")
    val all6 = mds("9/1", "9/3", "9/8", "9/10", "9/15", "9/17")

    r.scenario("M01", "9/8에만 A실 PC 고장", "9/8은 B만, 나머지 5회는 A만 쓴다. 총 6회로 유지되고 상세에 사유가 남는다.") {
        Env.common("M01").use { env ->
            val u = common(env)
            val out = editSave("9/8 블록 → 수정 → 하루만 수정 → B, 사유 ‘PC 점검’ → 변경 확인", env.edit(u, md("9/8")).set(room = env.room("B").id, note = "PC 점검"))
            obs("배치 ${env.placement(u)}"); obs(env.describe(u))
            eq("저장 결과", "Saved", out.kind())
            dates("9/8은 B만", mds("9/8"), env.datesAt(u, "B"))
            dates("나머지 5회는 A만", rest5, env.datesAt(u, "A"))
            eq("총 6회", 6, env.count(u))
            eq("날짜별 변경 사유(상세 Peek.kt:130-162 이 보여 주는 값)", listOf("PC 점검"), env.rules(u).flatMap { it.deltas }.map { it.reason })
        }
    }

    r.scenario("M02", "일시 이동한 날을 다시 이동", "9/8은 C 1회다. A와 B에 같은 수업이 남지 않고 새 사유만 보인다.") {
        Env.common("M02").use { env ->
            val u = common(env)
            editSave("M01: 9/8 하루만 B, 사유 ‘PC 점검’", env.edit(u, md("9/8")).set(room = env.room("B").id, note = "PC 점검"))
            val d = env.edit(u, md("9/8"), "B")
            obs("B의 9/8 블록을 열었을 때 대화상자 초기값: 강의실 ${env.roomName(d.roomId)}, 시간 ${d.start}–${d.end}, 사유 ‘${d.note}’, 범위 ${d.scope}")
            val out = editSave("B의 9/8 블록 → 수정 → C, 사유 ‘공사로 재이동’", d.set(room = env.room("C").id, note = "공사로 재이동"))
            obs("배치 ${env.placement(u)}"); obs(env.describe(u))
            eq("저장 결과", "Saved", out.kind())
            eq("9/8 사용 (모든 강의실)", listOf("C 09:00–10:30"), env.eff(u, md("9/8"), md("9/8")).map { "${env.roomName(it.classroomId)} ${it.startTime.hm()}–${it.endTime.hm()}" })
            yes("A·B에 9/8 수업 없음", env.at("A", md("9/8")).isEmpty() && env.at("B", md("9/8")).isEmpty(), "A ${env.atText("A", md("9/8"))} / B ${env.atText("B", md("9/8"))}")
            eq("남은 사유는 새 사유만", listOf("공사로 재이동"), env.rules(u).flatMap { it.deltas }.map { it.reason })
        }
    }

    r.scenario("M03", "공사가 취소되어 원위치", "해당 날짜의 일시 변경과 사유가 사라진다. A 6회, B 0회다.") {
        Env.common("M03").use { env ->
            val u = common(env)
            editSave("M01: 9/8 하루만 B, 사유 ‘PC 점검’", env.edit(u, md("9/8")).set(room = env.room("B").id, note = "PC 점검"))
            val d = env.edit(u, md("9/8"), "B").set(room = env.room("A").id, start = "09:00", end = "10:30")
            obs("변경 확인 버튼 enabled=${d.enabled} (값이 규칙과 같아도 그 날짜에 변경이 있으면 켜짐, EditDialogs.kt:116-117)")
            val out = editSave("B의 9/8 블록 → 수정 → A·09:00–10:30 으로 저장(saveScheduleEdit 은 하루만+규칙값이면 restoreOccurrence)", d)
            obs("배치 ${env.placement(u)}"); obs(env.describe(u))
            eq("저장 결과", "Saved", out.kind())
            eq("날짜별 변경·사유 없음", emptyList<Any>(), env.rules(u).flatMap { it.deltas })
            dates("A 6회", all6, env.datesAt(u, "A"))
            dates("B 0회", emptyList(), env.datesAt(u, "B"))
        }
    }

    r.scenario("M04", "복귀할 자리에 다른 신청이 들어옴", "차단. B의 기존 이동·사유와 A의 다른 신청을 모두 보존한다.") {
        Env.common("M04").use { env ->
            val u = common(env)
            editSave("M01: 9/8 하루만 B, 사유 ‘PC 점검’", env.edit(u, md("9/8")).set(room = env.room("B").id, note = "PC 점검"))
            val other = addDated(env, "타 신청", listOf(listOf("9/8", "09:30", "10:00", "A"))).id()
            val d = env.edit(u, md("9/8"), "B").set(room = env.room("A").id)
            val out = editSave("M03 시도: B의 9/8 → A·09:00–10:30", d)
            obs("결과 ${out.kind()}: " + ((out as? EditOutcome.Conflicted)?.conflicts?.joinToString { env.conflictText(it) } ?: ""))
            obs("재시도 버튼 enabled=${d.enabled} (지난 중복이 표시되면 꺼짐)")
            obs("배치 ${env.placement(u)}"); obs(env.describe(u)); obs("A 9/8: ${env.atText("A", md("9/8"))}")
            yes("차단(Conflicted, 사유로 강행하는 입력 없음)", out is EditOutcome.Conflicted, out.kind())
            yes("같은 값으로 다시 누를 수 없음(변경 확인 꺼짐)", !d.enabled, "enabled=${d.enabled}")
            dates("B의 9/8 이동 유지", mds("9/8"), env.datesAt(u, "B"))
            eq("B 이동 사유 유지", listOf("PC 점검"), env.rules(u).flatMap { it.deltas }.map { it.reason })
            dates("A의 다른 신청 9/8 유지", mds("9/8"), env.datesAt(other, "A"))
        }
    }

    r.scenario("M05", "9/8부터 계속 B로 이동", "A는 9/1·3, B는 9/8·10·15·17. 신청 1건에 일정 2개가 되고 일시 변경 표시는 생기지 않는다.") {
        Env.common("M05").use { env ->
            val u = common(env)
            val out = editSave("9/8 블록 → 지정한 날부터 수정 → 적용 시작일 9/8, B", env.edit(u, md("9/8")).set(scope = EditRange.FROM, effective = md("9/8"), room = env.room("B").id))
            obs("배치 ${env.placement(u)}"); obs(env.describe(u))
            eq("저장 결과", "Saved", out.kind())
            dates("A는 9/1·3", mds("9/1", "9/3"), env.datesAt(u, "A"))
            dates("B는 9/8·10·15·17", mds("9/8", "9/10", "9/15", "9/17"), env.datesAt(u, "B"))
            eq("신청 1건", 1, env.usageIds().size)
            eq("일정 2개", 2, env.rules(u).size)
            eq("일시 변경 표시 없음(날짜별 변경 0개)", 0, env.rules(u).sumOf { it.deltas.size })
        }
    }

    r.scenario("M06", "수업이 없는 수요일부터 이전", "A는 9/8까지 3회, B는 9/10부터 3회. 9/9에 수업이 생기지 않는다.") {
        Env.common("M06").use { env ->
            val u = common(env)
            val d = env.edit(u, md("9/8")).set(scope = EditRange.FROM, effective = md("9/9"), room = env.room("B").id)
            obs("적용 시작일 9/9 입력 시 issue=${d.issue}")
            val out = editSave("적용 시작일 9/9, B", d)
            obs("배치 ${env.placement(u)}"); obs(env.describe(u))
            eq("저장 결과", "Saved", out.kind())
            dates("A는 9/8까지 3회", mds("9/1", "9/3", "9/8"), env.datesAt(u, "A"))
            dates("B는 9/10부터 3회", mds("9/10", "9/15", "9/17"), env.datesAt(u, "B"))
            eq("9/9 사용 없음", 0, env.eff(u, md("9/9"), md("9/9")).size)
        }
    }

    r.scenario("M07", "첫날 또는 마지막 날부터 이전", "첫날이면 B 6회로 한 줄을 유지한다. 마지막 날이면 A 5회와 B 1회로 나뉜다.") {
        Env.common("M07a").use { env ->
            val u = common(env)
            editSave("(첫날) 9/1 블록 → 지정한 날부터 수정 → 9/1, B", env.edit(u, md("9/1")).set(scope = EditRange.FROM, effective = md("9/1"), room = env.room("B").id))
            obs("첫날: ${env.describe(u)}")
            dates("첫날: B 6회", all6, env.datesAt(u, "B"))
            eq("첫날: 한 줄 유지", 1, env.rules(u).size)
        }
        Env.common("M07b").use { env ->
            val u = common(env)
            editSave("(마지막 날) 9/17 블록 → 지정한 날부터 수정 → 9/17, B", env.edit(u, md("9/17")).set(scope = EditRange.FROM, effective = md("9/17"), room = env.room("B").id))
            obs("마지막 날: ${env.describe(u)}")
            dates("마지막 날: A 5회", mds("9/1", "9/3", "9/8", "9/10", "9/15"), env.datesAt(u, "A"))
            dates("마지막 날: B 1회", mds("9/17"), env.datesAt(u, "B"))
            eq("마지막 날: 두 줄로 나뉨", 2, env.rules(u).size)
        }
    }

    r.scenario("M08", "처음부터 잘못 배정", "과거 포함 B 6회, A 0회. 신청일과 신청 ID 유지.") {
        Env.common("M08").use { env ->
            val u = common(env)
            val before = env.usage(u)
            editSave("9/10 블록 → 수정 → 반복 일정 전체 수정 → B", env.edit(u, md("9/10")).set(scope = EditRange.ALL, room = env.room("B").id))
            val after = env.db.findUsage(u)
            obs(env.describe(u))
            dates("B 6회(과거 포함)", all6, env.datesAt(u, "B"))
            dates("A 0회", emptyList(), env.datesAt(u, "A"))
            eq("신청 ID 유지", before.id, after?.id)
            eq("신청일 유지", before.appliedOn, after?.appliedOn)
        }
    }

    r.scenario("M09", "단발 시험 장소 정정", "범위 선택 없이 해당 일정 자체가 바뀐다. 같은 신청의 다른 날짜·시간대는 유지된다.") {
        Env.common("M09").use { env ->
            val u = addDated(env, "중간고사", listOf(listOf("10/7", "13:00", "14:00", "A"), listOf("10/7", "18:00", "20:00", "A"), listOf("10/14", "18:00", "20:00", "A")), type = UsageType.EXAM_RENTAL).id()
            val d = env.edit(u, md("10/7"), start = "18:00")
            check("범위 선택지가 없다(단발: single=true → 하루만/지정한 날부터/전체 선택지 미표시, EditDialogs.kt:68, 127)", d.single && d.scope == EditRange.ALL, "single=${d.single}, scope=${d.scope}", CODE)
            val out = editSave("10/7 18:00 블록 → 수정 → B, 19:00–21:00", d.set(room = env.room("B").id, start = "19:00", end = "21:00"))
            obs(env.describe(u)); obs("배치 ${env.placement(u)}")
            eq("저장 결과", "Saved", out.kind())
            eq("10/7 18:00 일정 자체가 B 19:00–21:00 으로 (날짜별 변경 없음)",
                listOf("B 19:00–21:00 변경표시=false"),
                env.eff(u, md("10/7"), md("10/7")).filter { it.classroomId == env.room("B").id }.map { "B ${it.startTime.hm()}–${it.endTime.hm()} 변경표시=${it.isModified}" })
            eq("같은 날 다른 시간대 유지", listOf("A 13:00–14:00"), env.eff(u, md("10/7"), md("10/7")).filter { it.classroomId == env.room("A").id }.map { "A ${it.startTime.hm()}–${it.endTime.hm()}" })
            eq("다른 날짜 유지", listOf("A 18:00–20:00"), env.eff(u, md("10/14"), md("10/14")).map { "${env.roomName(it.classroomId)} ${it.startTime.hm()}–${it.endTime.hm()}" })
            eq("날짜별 변경 0개", 0, env.rules(u).sumOf { it.deltas.size })
        }
    }

    r.scenario("M10", "매주 목요일만 다른 방", "화 A 3회, 목 B 3회. 기존 줄에 B만 추가하면 화·목이 양쪽에 생기므로 요일도 분리한다.") {
        Env.common("M10").use { env ->
            val u = common(env)
            val f = env.editForm(u)
            f.setRule(0) { it.copy(days = setOf(TUESDAY)) }
            val i = f.addRule()
            f.setRule(i) { it.copy(days = setOf(THURSDAY), startDate = "09:00", endDate = "10:30") }
            f.removeRoom(i, env.room("A").id); f.addRoom(i, env.room("B").id)
            step("신청 수정: 줄1 ${f.rules[0].text(env)}, 줄2 ${f.rules[1].text(env)}")
            val out = formSave("수정 확인", f)
            obs(env.describe(u))
            eq("저장 결과", "Saved", out.kind().substringBefore("("))
            dates("화 A 3회", mds("9/1", "9/8", "9/15"), env.datesAt(u, "A"))
            dates("목 B 3회", mds("9/3", "9/10", "9/17"), env.datesAt(u, "B"))
        }
        Env.common("M10b").use { env ->
            val u = common(env)
            val f = env.editForm(u)
            f.addRoom(0, env.room("B").id)
            step("(대조) 신청 수정에서 기존 줄에 B만 추가: ${f.rules[0].text(env)}")
            formSave("수정 확인", f)
            obs("(대조) ${env.describe(u)}")
            dates("(대조) B만 추가하면 B에도 화·목 6회", all6, env.datesAt(u, "B"))
            dates("(대조) A에도 화·목 6회 남음", all6, env.datesAt(u, "A"))
        }
    }

    r.scenario("M11", "9/10부터 목요일만 다른 방", "9/3 목은 A, 9/10·17 목은 B. 화 3회 유지. 각 줄의 기존 변경·취소도 대조한다.") {
        Env.common("M11").use { env ->
            val u = common(env)
            val f = env.editForm(u)
            f.setRule(0) { it.copy(days = setOf(TUESDAY)) }
            val i = f.addRule()
            f.setRule(i) { it.copy(days = setOf(THURSDAY), startDate = "09:00", endDate = "10:30", sinceDate = md("9/1").input(), untilDate = md("9/9").input()) }
            val j = f.addRule()
            f.setRule(j) { it.copy(days = setOf(THURSDAY), startDate = "09:00", endDate = "10:30", sinceDate = md("9/10").input(), untilDate = md("9/17").input()) }
            f.removeRoom(j, env.room("A").id); f.addRoom(j, env.room("B").id)
            step("신청 수정: " + f.rules.joinToString(" / ") { it.text(env) })
            val out = formSave("수정 확인", f)
            obs(env.describe(u))
            eq("저장 결과", "Saved", out.kind().substringBefore("("))
            dates("A: 화 3회 + 9/3 목", mds("9/1", "9/3", "9/8", "9/15"), env.datesAt(u, "A"))
            dates("B: 9/10·17 목", mds("9/10", "9/17"), env.datesAt(u, "B"))
            note("‘각 줄의 기존 변경·취소도 대조한다’는 확인 지시라 이 예제(변경·취소 없음)에서는 단언하지 않았다. 변경이 있는 경우의 줄별 처리는 E10·E16 에서 실행했다.")
        }
    }

    r.scenario("M12", "9/8～9/10 공사 기간만 이동", "두 날짜만 B, 9/15부터 A로 복귀. 기간의 양 끝을 한 번에 고르는 일시 이동 메뉴는 없다.") {
        Env.common("M12").use { env ->
            val u = common(env)
            editSave("9/8 하루만 B", env.edit(u, md("9/8")).set(room = env.room("B").id, note = "공사"))
            editSave("9/10 하루만 B", env.edit(u, md("9/10")).set(room = env.room("B").id, note = "공사"))
            obs(env.describe(u))
            dates("두 날짜만 B", mds("9/8", "9/10"), env.datesAt(u, "B"))
            dates("나머지 A (9/15부터 복귀)", mds("9/1", "9/3", "9/15", "9/17"), env.datesAt(u, "A"))
            check("기간 일시 이동 메뉴 없음: 수정 범위는 하루만/지정한 날부터/전체 세 가지(EditDialogs.kt:89-93, 128-139), OccupyService 에 기간 예외 추가 메서드 없음(SqliteConnector.addException 은 화면에서 부르지 않음)",
                true, "EditScope = All | From | OnlyDate (SqliteConnector.kt:42-51)", CODE)
        }
    }

    r.scenario("M13", "한 달간 옮겼다가 원복", "앞·중간·뒤 세 구간으로 나뉜다. 두 번째 저장 실패 시 첫 이동은 남으므로 복귀일을 다시 확인한다.") {
        fun long(env: Env) = addWeekly(env, "장기 실습", "A", "9/1", "12/17", TUE_THU, "09:00", "10:30").id()
        Env.common("M13").use { env ->
            val u = long(env)
            editSave("10/6 블록 → 지정한 날부터 수정 → 10/6, B", env.edit(u, md("10/6")).set(scope = EditRange.FROM, effective = md("10/6"), room = env.room("B").id))
            editSave("이동한 줄(B)의 11/3 블록 → 지정한 날부터 수정 → 11/3, A", env.edit(u, md("11/3"), "B").set(scope = EditRange.FROM, effective = md("11/3"), room = env.room("A").id))
            obs(env.describe(u))
            val rs = env.rules(u).sortedBy { it.startDate }
            eq("세 구간(일정 3줄): A~10/5 · B 10/6~11/2 · A 11/3~",
                listOf("A 9/1(화)~10/5(월)", "B 10/6(화)~11/2(월)", "A 11/3(화)~12/17(목)"),
                rs.map { "${env.roomName(it.classroomId)} ${it.startDate.s()}~${it.endDate.s()}" })
            val b = env.datesAt(u, "B")
            yes("B 는 10/6~11/2 만", b.isNotEmpty() && b.all { it >= md("10/6") && it <= md("11/2") }, b.s())
        }
        Env.common("M13f").use { env ->
            val u = long(env)
            editSave("(실패 재현) 10/6부터 B", env.edit(u, md("10/6")).set(scope = EditRange.FROM, effective = md("10/6"), room = env.room("B").id))
            addDated(env, "복귀일 선점", listOf(listOf("11/5", "09:00", "10:00", "A")))
            val out = editSave("(실패 재현) B의 11/3 → 11/3부터 A", env.edit(u, md("11/3"), "B").set(scope = EditRange.FROM, effective = md("11/3"), room = env.room("A").id))
            obs("두 번째 저장 결과 ${out.kind()}; ${env.describe(u)}")
            yes("두 번째 저장 실패(Conflicted)", out is EditOutcome.Conflicted, out.kind())
            eq("첫 이동은 남음: A~10/5, B 10/6~12/17",
                listOf("A 9/1(화)~10/5(월)", "B 10/6(화)~12/17(목)"),
                env.rules(u).sortedBy { it.startDate }.map { "${env.roomName(it.classroomId)} ${it.startDate.s()}~${it.endDate.s()}" })
        }
    }

    r.scenario("M14", "분반 증가로 한 방 추가", "A 6회와 B 6회, 신청 1건·일정 2개·12회. 기존 날짜별 변경은 A만 잇는다.") {
        Env.common("M14").use { env ->
            val u = common(env)
            val f = env.editForm(u)
            f.addRoom(0, env.room("B").id)
            formSave("신청 수정: 기존 줄 강의실에 B 추가(${f.rules[0].text(env)})", f)
            obs(env.describe(u))
            dates("A 6회", all6, env.datesAt(u, "A"))
            dates("B 6회", all6, env.datesAt(u, "B"))
            eq("신청 1건·일정 2개·12회", "1건·2개·12회", "${env.usageIds().size}건·${env.rules(u).size}개·${env.count(u)}회")
        }
        Env.common("M14b").use { env ->
            val u = common(env)
            val orig = env.rule(u).id
            editSave("(날짜별 변경 승계 확인) 먼저 9/8 하루만 08:30–10:30", env.edit(u, md("9/8")).set(start = "08:30"))
            val f = env.editForm(u)
            f.addRoom(0, env.room("B").id)
            formSave("신청 수정: 기존 줄에 B 추가", f)
            obs(env.describe(u))
            val a = env.rules(u).single { it.classroomId == env.room("A").id }
            val b = env.rules(u).single { it.classroomId == env.room("B").id }
            eq("A 줄이 원래 일정 ID 를 잇는다", orig, a.id)
            eq("A 의 9/8 변경 유지", listOf("9/8(화) 08:30"), a.deltas.map { "${it.startDate.s()} ${it.newStartTime?.hm()}" })
            eq("B 줄에는 날짜별 변경 없음", 0, b.deltas.size)
            eq("B 의 9/8 은 기본 시간", listOf("09:00–10:30"), env.eff(u, md("9/8"), md("9/8")).filter { it.classroomId == b.classroomId }.map { "${it.startTime.hm()}–${it.endTime.hm()}" })
        }
    }

    r.scenario("M15", "동시에 쓰던 두 방 중 하나만 이전", "A 0회, B 6회, C 6회. B실 일정은 바뀌지 않는다.") {
        Env.common("M15").use { env ->
            val u = common(env)
            val f = env.editForm(u); f.addRoom(0, env.room("B").id); formSave("M14: 기존 줄에 B 추가", f)
            val bBefore = env.rules(u).single { it.classroomId == env.room("B").id }
            editSave("A 블록(9/8) → 반복 일정 전체 수정 → C", env.edit(u, md("9/8"), "A").set(scope = EditRange.ALL, room = env.room("C").id))
            obs(env.describe(u))
            dates("A 0회", emptyList(), env.datesAt(u, "A"))
            dates("B 6회", all6, env.datesAt(u, "B"))
            dates("C 6회", all6, env.datesAt(u, "C"))
            eq("B 일정 줄 그대로", bBefore, env.rules(u).single { it.classroomId == env.room("B").id })
        }
    }

    r.scenario("M16", "두 방을 한 방으로 축소", "B 6회가 빠지고 A 6회 유지. 두 줄을 모두 A로 바꾸면 같은 신청 안에서 중복된다.") {
        Env.common("M16").use { env ->
            val u = common(env)
            val f0 = env.editForm(u); f0.addRoom(0, env.room("B").id); formSave("M14: 기존 줄에 B 추가", f0)
            val f = env.editForm(u)
            val bi = f.rules.indexOfFirst { it.rooms == listOf(env.room("B").id) }
            f.removeRule(bi)
            obs("B 줄을 뺀 뒤 확인 사항(정원·프로그램): ${f.review().notes}")
            formSave("신청 수정: B 일정 빼기", f)
            obs(env.describe(u))
            dates("A 6회 유지", all6, env.datesAt(u, "A"))
            dates("B 0회", emptyList(), env.datesAt(u, "B"))
            note("‘A 정원과 설치 프로그램 점검’은 점검 지시다. 공통 예제(정원 40·20명·프로그램 없음)에서 양식의 확인 사항은 ${f.review().notes} 였다.")
        }
        Env.common("M16b").use { env ->
            val u = common(env)
            val f0 = env.editForm(u); f0.addRoom(0, env.room("B").id); formSave("(대조) M14 상태 만들기", f0)
            val f = env.editForm(u)
            val bi = f.rules.indexOfFirst { it.rooms == listOf(env.room("B").id) }
            f.removeRoom(bi, env.room("B").id); f.addRoom(bi, env.room("A").id)
            val groups = f.conflictGroups()
            obs("(대조) 두 줄 모두 A: 미리보기 중복 ${f.conflicts().size}행, 묶음 ${groups.map { (k, v) -> (k ?: "새 일정끼리") + " ${v.size}" }}")
            val out = f.submit()
            step("(대조) 두 줄을 모두 A로 바꾸고 수정 확인 → ${out.kind()}")
            yes("(대조) 두 줄 모두 A면 같은 신청 안에서 중복(경고 창)", out is FormOutcome.WarnShown && f.conflicts().size == 6, "${out.kind()}, 중복 ${f.conflicts().size}행")
        }
    }

    r.scenario("M17", "날짜별로 다른 강의실 또는 일부만 이동", "선택한 줄만 이동한다. 메모의 ‘9/3 변경’만으로 하루 이동이라 단정하지 않는다. (예시 배정은 네 줄 모두 창학 B112)") {
        Env.exampleBase("M17").use { env ->
            val u = addDated(env, "약학실습 4", listOf("9/3", "9/10", "10/8", "10/15").map { listOf(it, "09:00", "18:00", "창학 B112") }, people = 30, user = "맹고슴도치").id()
            val before = env.rules(u).associate { it.startDate to it.id }
            val f = env.editForm(u)
            obs("신청 수정 양식: 모드 ${if (f.mode == 1) "날짜 지정" else "매주 반복"}, 날짜 ${f.perDate.keys.sorted().s()}")
            f.setLine(md("9/3"), 0) { it.copy(room = env.room("창학 B113-A").id) }
            formSave("신청 수정 → 날짜 지정에서 9/3 줄만 창학 B113-A 로", f)
            obs(env.describe(u))
            dates("9/3 만 B113-A", mds("9/3"), env.datesAt(u, "창학 B113-A"))
            dates("나머지 세 줄은 B112", mds("9/10", "10/8", "10/15"), env.datesAt(u, "창학 B112"))
            eq("네 줄의 일정 ID 유지", before, env.rules(u).associate { it.startDate to it.id })
        }
        Env.exampleCopy("M17").use { env ->
            val u = env.app(18)
            obs("예시 DB #18: ${env.describe(u.id)} · 메모 ${u.memo}")
            eq("예시 DB #18 네 줄 모두 창학 B112", listOf("창학 B112"), u.roomOccupancies.map { env.roomName(it.classroomId) }.distinct())
            eq("예시 DB #18 4회", 4, env.count(u.id))
        }
        note("‘메모만으로 단정하지 않는다’는 업무 지침이라 단언하지 않았다.")
    }

    r.scenario("M18", "프로그램 때문에 캠퍼스 간 이동", "#17 명신관 104 → 프라임관 B204. 10/15～12/17 목 18:00–20:00 총 10회. SPSS 미설치 경고 해소와 11/19 입학시험 중복은 따로 확인한다.") {
        Env.exampleBase("M18").use { env ->
            val f0 = FormDriver.weekly(env, UsageType.NON_REGULAR_CLASS, "음악치료개별주제연구", 15, "고참새", md("10/15"), md("12/17"), setOf(THURSDAY), "18:00", "20:00", listOf(env.room("명신관 104").id))
            f0.required = setOf(env.db.programs().single { it.name == "SPSS 30" }.id)
            val notesAt104 = f0.review().notes
            val u = formSave("#17 원 요청대로 명신관 104 등록(SPSS 30)", f0).id()
            val f = env.editForm(u)
            f.removeRoom(0, env.room("명신관 104").id); f.addRoom(0, env.room("프라임관 B204").id)
            val notesAtB204 = f.review().notes
            formSave("신청 수정 → 명신관 104 빼고 프라임관 B204 선택, SPSS 30 유지", f)
            obs("104일 때 확인 사항 $notesAt104 / B204일 때 $notesAtB204"); obs(env.describe(u))
            dates("B204 목 18:00–20:00 10회", mds("10/15", "10/22", "10/29", "11/5", "11/12", "11/19", "11/26", "12/3", "12/10", "12/17"), env.datesAt(u, "프라임관 B204"))
            yes("모두 18:00–20:00", env.eff(u).all { it.startTime == hm("18:00") && it.endTime == hm("20:00") }, env.eff(u).map { "${it.startTime}-${it.endTime}" }.distinct())
            yes("104 에서는 SPSS 미설치 경고", notesAt104.any { "SPSS 30" in it && "명신관 104" in it }, notesAt104)
            yes("B204 에서 SPSS 경고 해소", notesAtB204.none { "SPSS" in it }, notesAtB204)
            eq("필요한 프로그램 SPSS 30 유지", listOf("SPSS 30"), env.usage(u).usingPrograms.map { it.name })
        }
        Env.exampleCopy("M18").use { env ->
            val u = env.app(17)
            val cs = env.db.conflicts().filter { it.usageId1 == u.id || it.usageId2 == u.id }
            obs("예시 DB #17 중복: ${cs.joinToString { env.conflictText(it) }}")
            yes("예시 DB #17 은 11/19 입학시험 대여불가와 중복(따로 확인 대상)", cs.any { it.date == md("11/19") }, cs.map { it.date.s() })
            eq("예시 DB #17 10회", 10, env.count(u.id))
        }
    }

    r.scenario("M19", "요청한 방을 배정 전에 변경", "#26 순헌관 217 요청. 10/28·11/2 모두 명신관 104만 점유한다. 배정 전 요청은 별도 예약으로 남기지 않는다.") {
        Env.exampleBase("M19").use { env ->
            val u = addDated(env, "신입생미래설계(001)", listOf(listOf("10/28", "12:00", "13:15", "명신관 104"), listOf("11/2", "12:00", "13:15", "명신관 104")), people = 37, memo = "순헌관 217 요청 → 명신관 104 배정").id()
            obs(env.describe(u))
            dates("명신관 104 만 10/28·11/2", mds("10/28", "11/2"), env.datesAt(u, "명신관 104"))
            dates("순헌관 217 점유 없음", emptyList(), env.datesAt(u, "순헌관 217"))
            eq("신청 1건뿐(별도 예약 없음)", 1, env.usageIds().size)
        }
        Env.exampleCopy("M19").use { env ->
            val u = env.app(26)
            obs("예시 DB #26: ${env.describe(u.id)}")
            eq("예시 DB #26 배치", "명신관 104: 10/28(수), 11/2(월)", env.eff(u.id).groupBy { env.roomName(it.classroomId) }.entries.joinToString { (k, v) -> "$k: ${v.map { it.date }.s()}" })
        }
    }

    r.scenario("M20", "두 신청의 동시간 강의실 맞교환", "마지막에 A·B에 각 1건, C에는 0건. 일괄 교환 기능이 없어 중간 실패 시 마지막 저장 위치부터 확인한다.") {
        for (variant in listOf("지정한 날부터 9/8", "하루만 9/8")) {
            Env.common("M20").use { env ->
                val x = common(env)
                val y = addWeekly(env, "실습2", "B", "9/1", "9/17", TUE_THU, "09:00", "10:30").id()
                fun scoped(d: EditDriver) = if (variant.startsWith("지정")) d.set(scope = EditRange.FROM, effective = md("9/8")) else d.set(scope = EditRange.ONLY)
                editSave("[$variant] 첫 신청 A→C", scoped(env.edit(x, md("9/8"), "A")).set(room = env.room("C").id))
                editSave("[$variant] 둘째 B→A", scoped(env.edit(y, md("9/8"), "B")).set(room = env.room("A").id))
                editSave("[$variant] 첫 신청 C→B", scoped(env.edit(x, md("9/8"), "C")).set(room = env.room("B").id))
                val days = if (variant.startsWith("지정")) mds("9/8", "9/10", "9/15", "9/17") else mds("9/8")
                val summary = days.map { d -> "${d.s()} A=${env.at("A", d).map { it.usageName }} B=${env.at("B", d).map { it.usageName }} C=${env.at("C", d).map { it.usageName }}" }
                obs("[$variant] ${summary.joinToString(" / ")}")
                yes("[$variant] 적용 날짜마다 A 에 둘째(실습2) 1건, B 에 첫 신청(실습) 1건, C 0건",
                    days.all { d -> env.at("A", d).map { it.usageName } == listOf("실습2") && env.at("B", d).map { it.usageName } == listOf("실습") && env.at("C", d).isEmpty() },
                    summary.joinToString(" / "))
            }
        }
        check("일괄 교환 기능 없음 (OccupyService 에 두 신청을 함께 바꾸는 메서드가 없고 화면도 한 일정씩 저장)", true, "OccupyService.kt 메서드 목록", CODE)
        note("‘같은 날짜 범위’를 ‘지정한 날부터 9/8’과 ‘하루만 9/8’ 두 가지로 해석해 각각 실행했다.")
    }

    r.scenario("M21", "정규수업 이동 승인을 보류", "거절하면 원래 배정 유지. 승인하면 중복 검사 통과 후 이동한다. 시간만 고치면 이동 확인은 뜨지 않는다.") {
        Env.common("M21").use { env ->
            val u = common(env, type = UsageType.REGULAR_CLASS, name = "정규 실습")
            val d = env.edit(u, md("9/8")).set(room = env.room("B").id)
            check("방을 바꾸면 ‘정규수업을 이동하시겠습니까?’ 확인 창 (movingClass, EditDialogs.kt:87, 111-114, 151)", d.movingClass, "movingClass=${d.movingClass}", CODE)
            val no = editSave("정규수업 9/8 블록 → B → 변경 확인 → 이동 확인 창에서 돌아가기", d, confirmMove = false)
            dates("돌아가면 원래 배정 유지(A 9/8)", all6, env.datesAt(u, "A"))
            eq("돌아가기 결과", "MoveDeclined(정규수업 이동 확인 창에서 돌아가기)", no.kind())
            val yesOut = editSave("다시 변경 확인 → 이동 확인", d, confirmMove = true)
            dates("승인하면 이동(B 9/8)", mds("9/8"), env.datesAt(u, "B"))
            eq("승인 저장 결과", "Saved", yesOut.kind())
            val t = env.edit(u, md("9/10")).set(start = "09:30", end = "11:00")
            check("시간만 고치면 이동 확인이 뜨지 않음", !t.movingClass, "movingClass=${t.movingClass}", CODE)
            editSave("시간만 변경 9/10 09:30–11:00", t)
            addDated(env, "B 선점", listOf(listOf("9/15", "09:00", "10:00", "B")))
            val c = editSave("(중복 검사) 9/15 → B, 이동 확인", env.edit(u, md("9/15")).set(room = env.room("B").id))
            yes("승인해도 중복이면 저장 안 됨(중복 검사)", c is EditOutcome.Conflicted && env.datesAt(u, "A").contains(md("9/15")), "${c.kind()}, A 날짜 ${env.datesAt(u, "A").s()}")
            obs(env.describe(u))
        }
    }

    r.scenario("M22", "원래 방이 좁거나 프로그램이 부족함", "모든 검색일에 비고 조건을 충족한 방을 확인한다. 신청 양식의 프로그램·정원 추천만으로 빈 시간까지 보장되지는 않는다.") {
        Env.exampleCopy("M22").use { env ->
            val days = mds("10/13", "10/20")
            val f = hm("13:00"); val t = hm("16:00")
            val people = 30
            val spss = env.db.programs().single { it.name == "SPSS 30" }
            val rooms = env.rooms()
            val shown = rooms.filter { it.campus == com.example.pclectmng.occupy.model.Campus.CAMPUS_2 }
            // ui/find/FindScreen.kt의 findRooms 조회와 FindState.kt의 judge
            val searched = days.sorted().flatMap { env.db.effectiveOccupanciesBetween(it, it) }
            val fits = fitRooms(shown, people, listOf(spss.id), searched, f..<t).associateBy { it.room.id }
            val free = shown.filter { r -> judge(fits[r.id]!!).state == FitState.Fits }
            step("빈 강의실 찾기 › 날짜로 찾기 → 검색 날짜 10/13 + 날짜 추가 10/20 → 13:00–16:00, 인원 30, 프로그램 SPSS 30, 2캠퍼스 → fitRooms(2캠 강의실, 30, [SPSS 30], 두 날의 실제 사용, 13:00..<16:00) → judge")
            obs("결과 빈 강의실: ${free.map { it.name }}; 제외 사유: " + shown.filter { it !in free }.joinToString { r -> val x = fits[r.id]!!; "${r.name}(" + listOfNotNull(x.busy.firstOrNull()?.let { "${it.date.s()} ${it.usageName} 사용 중" }, "정원 ${r.capacity}".takeIf { x.tooSmall }, "SPSS 없음".takeIf { x.missingPrograms.isNotEmpty() }).joinToString() + ")" })
            val verified = free.map { r ->
                r.name to (days.all { d -> env.at(r.name, d).none { it.startTime < t && f < it.endTime } } && r.capacity >= people && r.programs.any { it.id == spss.id })
            }
            obs("결과 방을 날짜별로 다시 조회한 검증: $verified")
            yes("결과 방은 모든 검색일에 비고 조건 충족", free.isNotEmpty() && verified.all { it.second }, verified)
            val recommended = fitRooms(rooms, people, setOf(spss.id)).filter { it.isSuitable }.map { it.room } // BookingSheet.kt:340
            val busyRecommended = recommended.filter { r -> days.any { d -> env.at(r.name, d).any { it.startTime < t && f < it.endTime } } }
            obs("신청 양식 추천(BookingSheet.kt:340, 시간 미고려): ${recommended.map { it.name }} 중 13:00–16:00에 사용 중인 방 ${busyRecommended.map { it.name }}")
            yes("양식 추천 방 중 검색 시간에 사용 중인 방이 있다(추천이 빈 시간을 보장하지 않음)", busyRecommended.isNotEmpty(), busyRecommended.map { it.name })
        }
        note("화면에서 ‘조건 맞음’을 가르는 판정(FindState.kt의 judge)을 fitRooms 결과에 그대로 적용했다. 검색 조건(10/13·10/20, 13:00–16:00, 30명, SPSS 30, 2캠퍼스)은 시험이 고른 값이다(처음 1캠퍼스로 골랐을 때는 다섯 방 모두 사용 중이라 결과가 비어 검증할 방이 없었다).")
    }

    r.scenario("M23", "시험 두 방 중 한 방만 일부 시간 사용", "10:00–11:00만 두 방을 동시에 쓴다. 나머지 시간에는 B112만 점유한다.") {
        Env.exampleBase("M23").use { env ->
            val u = addDated(env, "음악치료학과 기말고사", listOf(listOf("12/12", "09:00", "12:00", "창학 B112")), type = UsageType.EXAM_RENTAL, people = 21).id()
            val f = env.editForm(u)
            f.addLine(md("12/12")); f.setLine(md("12/12"), 1) { it.copy(startDate = "10:00", endDate = "11:00", room = env.room("창학 B113-A").id) }
            formSave("신청 수정 → 날짜 지정 12/12 줄 추가: 창학 B113-A 10:00–11:00", f)
            obs(env.describe(u))
            fun roomsAt(h: String) = env.eff(u, md("12/12"), md("12/12")).filter { it.startTime <= hm(h) && hm(h) < it.endTime }.map { env.roomName(it.classroomId) }.sorted()
            eq("10:30 에는 두 방", listOf("창학 B112", "창학 B113-A"), roomsAt("10:30"))
            eq("09:30 에는 B112 만", listOf("창학 B112"), roomsAt("09:30"))
            eq("11:30 에는 B112 만", listOf("창학 B112"), roomsAt("11:30"))
        }
        Env.exampleCopy("M23").use { env ->
            obs("예시 DB #51: ${env.describe(env.app(51).id)}")
            eq("예시 DB #51 12/12", listOf("창학 B112 09:00–12:00", "창학 B113-A 10:00–11:00"), env.eff(env.app(51).id).map { "${env.roomName(it.classroomId)} ${it.startTime.hm()}–${it.endTime.hm()}" })
        }
    }

    r.scenario("M24", "네 번 모두 같은 방을 요청했으나 기존 수업과 겹침", "명신관 104에서는 시스템보안·기초해킹실습과 겹친다. 미리보기만으로 방을 점유하지 않으며 최종 배정한 곳에만 저장된다.") {
        Env.exampleCopy("M24").use { env ->
            val old = env.app(18)
            env.db.deleteUsage(old.id)
            step("준비: 예시 DB 복사본에서 이미 배정된 #18(신청 ${old.id.value})을 지워 배정 전 상태로 만든다")
            val before = env.usageIds().size
            val f = FormDriver.dated(env, UsageType.NON_REGULAR_CLASS, "약학실습 4", 30, "맹고슴도치", mds("9/3", "9/10", "10/8", "10/15").map { Triple(it, "09:00" to "18:00", env.room("명신관 104").id) })
            val names = f.conflicts().flatMap { listOf(it.usageId1, it.usageId2) }.mapNotNull { env.db.findUsage(it)?.usageName }.toSet()
            step("사용 등록 → 날짜 지정 9/3·9/10·10/8·10/15 명신관 104 09:00–18:00 → 오른쪽 미리보기(previewUsageConflicts)")
            obs("미리보기 중복 ${f.conflicts().size}행, 상대 $names")
            eq("104 미리보기 상대는 시스템보안·기초해킹실습", setOf("시스템보안 (001분반)", "기초해킹실습 (001분반)"), names)
            eq("미리보기 후 신청 수 그대로", before, env.usageIds().size)
            f.perDate.keys.toList().forEach { d -> f.setLine(d, 0) { it.copy(room = env.room("창학 B112").id) } }
            val out = formSave("네 줄 모두 창학 B112 로 바꿔 등록 확인", f)
            val u = out.id()
            obs(env.describe(u))
            dates("최종 배정 B112 에만 저장", mds("9/3", "9/10", "10/8", "10/15"), env.datesAt(u, "창학 B112"))
            dates("명신관 104 점유 없음", emptyList(), env.datesAt(u, "명신관 104"))
        }
        note("예시 DB 복사본에는 #18 이 이미 B112 로 들어 있어, 배정 전 상황을 재현하려고 복사본에서 #18 을 먼저 지웠다(빈 테스트 DB 로는 104 의 기존 수업 중복을 재현할 수 없음).")
    }
}

/** 겨울 시간표 W01~W04. 예시 DB 복사본에 실제로 적용한다. */
fun winterScenarios(r: MutableList<Sc>) {
    val cut = md("12/21")
    fun Env.split(id: com.example.pclectmng.occupy.model.RoomUsageId) = eff(id).partition { it.date <= cut }.let { (a, b) -> a.size to b.size }

    fun Sc.w01(env: Env) {
        val u = env.app(27)
        val f = env.editForm(u.id)
        f.setRule(0) { it.copy(untilDate = md("12/21").input()) }
        val i = f.addRule()
        f.setRule(i) { BookingByWeeklyPeriodicalRule(setOf(MONDAY, TUESDAY, WEDNESDAY, THURSDAY), "09:00", "18:00", listOf(env.room("순헌관 217").id), null, md("12/22").input(), md("2/3").input()) }
        formSave("#27 신청 수정: " + f.rules.joinToString(" / ") { it.text(env) }, f)
    }

    fun Sc.w02(env: Env) {
        val u = env.app(28)
        val f = env.editForm(u.id)
        f.setRule(0) { it.copy(untilDate = md("12/21").input()) }
        val i = f.addRule()
        f.setRule(i) { BookingByWeeklyPeriodicalRule(setOf(MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY), "09:00", "18:00", listOf(env.room("명신관 104").id), null, md("12/22").input(), md("2/3").input()) }
        formSave("#28 신청 수정: " + f.rules.joinToString(" / ") { it.text(env) }, f)
    }

    fun Sc.w03(env: Env) {
        val u = env.app(29)
        val f = env.editForm(u.id)
        f.rules.indices.forEach { k -> f.setRule(k) { it.copy(untilDate = md("12/21").input()) } }
        val i = f.addRule()
        f.setRule(i) { BookingByWeeklyPeriodicalRule(setOf(MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY), "09:00", "18:00", listOf(env.room("명신관 105").id), null, md("12/22").input(), md("2/3").input()) }
        formSave("#29 신청 수정: " + f.rules.joinToString(" / ") { it.text(env) }, f)
    }

    r.scenario("W01", "#27 AI 핵심과정 겨울 배정", "같은 강의실에 화요일이 추가된다. 이전 22회 + 이후 26회 = 48회. 12/22 화요일을 확인한다.") {
        Env.exampleCopy("W01").use { env ->
            val u = env.app(27).id
            obs("변경 전 ${env.describe(u)} · 실제 ${env.count(u)}회")
            w01(env)
            obs("변경 후 ${env.describe(u)}")
            val (a, b) = env.split(u)
            eq("이전(~12/21) 22회", 22, a)
            eq("이후(12/22~) 26회", 26, b)
            eq("합계 48회", 48, env.count(u))
            eq("12/22(화) 순헌관 217", listOf("순헌관 217"), env.eff(u, md("12/22"), md("12/22")).map { env.roomName(it.classroomId) })
            yes("이후 구간은 모두 순헌관 217", env.eff(u).filter { it.date > cut }.all { env.roomName(it.classroomId) == "순헌관 217" }, env.eff(u).filter { it.date > cut }.map { env.roomName(it.classroomId) }.distinct())
            check("‘지정한 날부터 수정’에는 요일·종료일 입력이 없다(시작·종료 시간·강의실·범위·적용 시작일만, EditDialogs.kt:119-139)", true, "EditDialog 입력: start, end, roomId, scope, effective, align, note", CODE)
        }
    }

    r.scenario("W02", "#28 대학특성화 겨울 배정", "이전 21회 + 이후 32회 = 53회. 12/18은 504, 12/22·23은 104이며 12/23에 504가 남지 않는다.") {
        Env.exampleCopy("W02").use { env ->
            val u = env.app(28).id
            obs("변경 전 ${env.describe(u)} · 실제 ${env.count(u)}회")
            w02(env)
            obs("변경 후 ${env.describe(u)}")
            val (a, b) = env.split(u)
            eq("이전 21회", 21, a)
            eq("이후 32회", 32, b)
            eq("합계 53회", 53, env.count(u))
            eq("12/18 은 504", listOf("백주년 504"), env.eff(u, md("12/18"), md("12/18")).map { env.roomName(it.classroomId) })
            eq("12/22·23 은 104", listOf("12/22(화) 명신관 104", "12/23(수) 명신관 104"), env.eff(u, md("12/22"), md("12/23")).map { "${it.date.s()} ${env.roomName(it.classroomId)}" })
            yes("12/23 에 504 가 남지 않음", env.at("백주년 504", md("12/23")).none { it.usageId == u }, env.atText("백주년 504", md("12/23")))
        }
    }

    r.scenario("W03", "#29 AI 융합과정 겨울 배정", "이전 21회 + 이후 32회 = 53회. 12/22·23·24에 창학 두 방의 기존 점유가 사라지고 명신관 105만 남는다.") {
        Env.exampleCopy("W03").use { env ->
            val u = env.app(29).id
            obs("변경 전 ${env.describe(u)} · 실제 ${env.count(u)}회")
            w03(env)
            obs("변경 후 ${env.describe(u)}")
            val (a, b) = env.split(u)
            eq("이전 21회", 21, a)
            eq("이후 32회", 32, b)
            eq("합계 53회", 53, env.count(u))
            eq("12/22·23·24 는 명신관 105 만", listOf("12/22(화) 명신관 105", "12/23(수) 명신관 105", "12/24(목) 명신관 105"), env.eff(u, md("12/22"), md("12/24")).map { "${it.date.s()} ${env.roomName(it.classroomId)}" })
            yes("12/22~24 창학 B112·B113-A 에 #29 없음", mds("12/22", "12/23", "12/24").all { d -> listOf("창학 B112", "창학 B113-A").all { r -> env.at(r, d).none { it.usageId == u } } }, "창학 두 방 12/22~24: " + mds("12/22", "12/23", "12/24").joinToString { d -> "${d.s()} ${env.atText("창학 B112", d)} / ${env.atText("창학 B113-A", d)}" })
        }
    }

    r.scenario("W04", "2/4부터 원배정 복귀", "2/3까지 겨울 배정 유지. 2/4 목부터 원배정으로 돌아오고 각 과정은 해당 요일에만 열린다.") {
        Env.exampleCopy("W04").use { env ->
            w01(env); w02(env); w03(env)
            val outs = mutableListOf<String>()
            fun add(no: Int, vararg lines: BookingByWeeklyPeriodicalRule) {
                val f = env.editForm(env.app(no).id)
                lines.forEach { l -> val i = f.addRule(); f.setRule(i) { l } }
                outs += "#$no " + formSave("#$no 신청 수정: 2/4~2/25 원래 줄 추가 " + lines.joinToString(" / ") { it.text(env) }, f).kind()
            }
            val feb4 = md("2/4").input(); val feb25 = md("2/25").input()
            add(27, BookingByWeeklyPeriodicalRule(setOf(MONDAY, WEDNESDAY, THURSDAY), "09:00", "18:00", listOf(env.room("순헌관 217").id), null, feb4, feb25))
            add(28, BookingByWeeklyPeriodicalRule(setOf(WEDNESDAY, THURSDAY, FRIDAY), "09:00", "18:00", listOf(env.room("백주년 504").id), null, feb4, feb25))
            add(29, BookingByWeeklyPeriodicalRule(setOf(WEDNESDAY), "09:00", "18:00", listOf(env.room("창학 B112").id), null, feb4, feb25),
                BookingByWeeklyPeriodicalRule(setOf(TUESDAY, THURSDAY), "09:00", "18:00", listOf(env.room("창학 B113-A").id), null, feb4, feb25))
            val ids = mapOf(27 to env.app(27).id, 28 to env.app(28).id, 29 to env.app(29).id)
            fun where(no: Int, d: LocalDate) = env.eff(ids.getValue(no), d, d).map { env.roomName(it.classroomId) }
            val expected = mapOf(
                "2/3" to mapOf(27 to listOf("순헌관 217"), 28 to listOf("명신관 104"), 29 to listOf("명신관 105")),
                "2/4" to mapOf(27 to listOf("순헌관 217"), 28 to listOf("백주년 504"), 29 to listOf("창학 B113-A")),
                "2/5" to mapOf(27 to emptyList(), 28 to listOf("백주년 504"), 29 to emptyList()),
                "2/8" to mapOf(27 to listOf("순헌관 217"), 28 to emptyList(), 29 to emptyList()),
                "2/9" to mapOf(27 to emptyList(), 28 to emptyList(), 29 to listOf("창학 B113-A")),
                "2/10" to mapOf(27 to listOf("순헌관 217"), 28 to listOf("백주년 504"), 29 to listOf("창학 B112")),
            )
            expected.forEach { (day, m) ->
                eq("${md(day).s()} 배치 (#27/#28/#29)", m, m.keys.associateWith { where(it, md(day)) })
            }
            ids.forEach { (no, id) -> obs("#$no ${env.describe(id)} · 실제 ${env.count(id)}회 (2/4~ ${env.eff(id).count { it.date >= md("2/4") }}회)") }
            yes("2/4~2/25 줄 추가 저장이 모두 사유 없이 Saved", outs.all { "Saved(" in it && "무시 사유" !in it }, outs)
        }
        note("문서에 W04 의 횟수는 없다. 2/4~2/25 원래 요일·방 줄을 추가한 뒤의 배치를 대표 날짜(2/3·4·5·8·9·10)로 단언하고 횟수는 observed 에 적었다.")
    }
}
