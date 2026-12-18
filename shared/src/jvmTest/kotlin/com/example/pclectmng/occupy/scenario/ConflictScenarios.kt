package com.example.pclectmng.occupy.scenario

import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.SuppressDuplicateOccupancyDTO
import com.example.pclectmng.occupy.db.entity.Campus
import com.example.pclectmng.occupy.db.entity.RoomOccupancyId
import com.example.pclectmng.occupy.db.entity.RoomUsageId
import com.example.pclectmng.occupy.db.entity.UsageType
import com.example.pclectmng.occupy.format.hm
import com.example.pclectmng.occupy.ui.PeekTarget
import com.example.pclectmng.occupy.ui.View
import com.example.pclectmng.occupy.ui.common.input
import kotlinx.datetime.DayOfWeek.THURSDAY

/** 5. 중복 탐지와 해소 C01–C18 */
fun conflictScenarios(r: MutableList<Sc>) {

    /** 공통 예제와 같은 시간에 겹치는 두 번째 신청을 사유로 저장한 뒤 무시를 풀어 ‘처리할 중복’에 남긴다 (예시 데이터 keepConflicts 와 같은 방법) */
    fun Sc.openPair(env: Env, start: String = "10:00", end: String = "11:00", room: String = "A"): Pair<RoomUsageId, RoomUsageId> {
        val x = common(env)
        val y = addWeekly(env, "겹치는 실습", room, "9/1", "9/17", TUE_THU, start, end, reason = "준비").id()
        env.db.overlapIgnores().forEach { env.db.unignoreOverlap(it.occupancyId1, it.occupancyId2) }
        step("준비: 무시를 풀어 두 신청의 중복을 ‘처리할 중복’에 남김 (unignoreOverlap)")
        return x to y
    }

    fun Env.pairOf(a: RoomUsageId, b: RoomUsageId): Pair<RoomOccupancyId, RoomOccupancyId> {
        val ia = rule(a).id; val ib = rule(b).id
        return minOf(ia, ib) to maxOf(ia, ib)
    }

    r.scenario("C01", "바로 이어 쓰는 시간", "16:00에 맞닿아 중복이 없다. 15:59에 다음 수업이 시작하면 중복이다.") {
        Env.exampleBase("C01").use { env ->
            val a = addWeekly(env, "AI ART 뇌건강지도사과정 기초", "창학 B113-B", "9/10", "11/19", setOf(THURSDAY), "14:00", "16:00", people = 30)
            val b = addWeekly(env, "AI ART 뇌건강지도사과정", "창학 B113-B", "9/10", "11/19", setOf(THURSDAY), "16:00", "21:00", people = 30)
            yes("16:00 에 맞닿아 중복 없음(사유 없이 저장)", a is FormOutcome.Saved && b is FormOutcome.Saved && b.reasonUsed == null, "${a.kind()} / ${b.kind()}")
            eq("중복 0행", 0, env.db.conflicts().size)
            val f = FormDriver.dated(env, UsageType.NON_REGULAR_CLASS, "15:59 시작", 10, "담당자", listOf(Triple(md("9/10"), "15:59" to "17:00", env.room("창학 B113-B").id)))
            obs("15:59 시작 미리보기: ${f.conflicts().joinToString { env.conflictText(it) }}")
            yes("15:59 에 시작하면 중복", f.conflicts().isNotEmpty(), "${f.conflicts().size}행")
        }
    }

    r.scenario("C02", "완전 일치·앞뒤 일부·포함", "모두 겹친다. 같은 시간이라도 다른 날짜나 다른 강의실이면 이 일정과 겹치지 않는다.") {
        Env.common("C02").use { env ->
            common(env)
            fun probe(date: String, s: String, e: String, room: String): Int {
                val f = FormDriver.dated(env, UsageType.NON_REGULAR_CLASS, "시도", 10, "담당자", listOf(Triple(md(date), s to e, env.room(room).id)))
                val n = f.conflicts().size
                val out = f.submit()
                step("$room $date $s–$e 등록 확인 → 미리보기 중복 ${n}행 → ${out.kind()}")
                return n
            }
            for ((s, e) in listOf("09:00" to "10:30", "08:30" to "09:15", "10:00" to "11:00", "09:15" to "10:00", "08:00" to "11:00")) {
                eq("A 9/8 $s–$e 겹침", 1, probe("9/8", s, e, "A"))
            }
            eq("다른 날짜(9/9) 같은 시간은 안 겹침", 0, probe("9/9", "09:00", "10:30", "A"))
            eq("다른 강의실(B) 같은 시간은 안 겹침", 0, probe("9/8", "09:00", "10:30", "B"))
        }
    }

    r.scenario("C03", "새로 입력한 줄끼리 겹침", "앞의 두 줄은 인접하나 추가 줄이 양쪽 모두와 겹쳐 ‘새 일정끼리’ 2회가 나온다.") {
        Env.common("C03").use { env ->
            val f = FormDriver.dated(env, UsageType.NON_REGULAR_CLASS, "세 교시", 10, "담당자",
                listOf(Triple(md("9/22"), "09:00" to "10:00", env.room("A").id), Triple(md("9/22"), "10:00" to "11:00", env.room("A").id), Triple(md("9/22"), "09:30" to "10:30", env.room("A").id)))
            val groups = f.conflictGroups()
            obs("미리보기 중복 ${f.conflicts().size}행; 묶음 ${groups.map { (k, v) -> "${k ?: "새 일정끼리"} ${v.size}회" }}")
            eq("‘새 일정끼리’ 2회 (BookingSheet.kt:363 제목 식)", listOf("새 일정끼리 2회 겹침"), groups.map { (k, v) -> if (k == null) "새 일정끼리 ${v.size}회 겹침" else "$k" }, CODE)
            eq("중복 2행(추가 줄 × 앞 두 줄)", 2, f.conflicts().size)
        }
    }

    r.scenario("C04", "반복 중 일부 날짜만 겹침", "#28과 #40의 백주년 504 수·목·금: 12/9·10·11·16·17·18 총 6회. 날짜별 실제 겹침과 같은 일정 쌍을 묶은 경고 수는 다를 수 있다.") {
        Env.exampleCopy("C04").use { env ->
            val a = env.app(28).id; val b = env.app(40).id
            val cs = env.db.conflicts().filter { setOf(it.usageId1, it.usageId2) == setOf(a, b) }
            obs(cs.joinToString { env.conflictText(it) })
            dates("겹치는 날짜 6회", mds("12/9", "12/10", "12/11", "12/16", "12/17", "12/18"), cs.map { it.date }.sorted())
            val pairs = cs.map { it.occupancyId1 to it.occupancyId2 }.distinct()
            obs("일정 쌍 ${pairs.size}개: $pairs")
            yes("일정 쌍 수(${pairs.size})는 날짜 수(6)와 다를 수 있다", pairs.size != 6, "${pairs.size}쌍 / 6일")
        }
    }

    r.scenario("C05", "신규 등록·신청 수정 중 중복 발견", "원래 신청은 저장 전까지 그대로다. 새 중복이 없어지면 사유 없이 저장할 수 있다.") {
        Env.common("C05").use { env ->
            common(env)
            val f = FormDriver.dated(env, UsageType.NON_REGULAR_CLASS, "새 신청", 10, "담당자", listOf(Triple(md("9/8"), "09:00" to "10:00", env.room("A").id)))
            val w = formSave("(신규) 등록 확인", f)
            yes("중복 창", w is FormOutcome.WarnShown, w.kind())
            step("중복 창에서 돌아가기 → 강의실을 B 로 변경")
            eq("돌아가면 저장 안 됨", 1, env.usageIds().size)
            f.setLine(md("9/8"), 0) { it.copy(room = env.room("B").id) }
            val ok = formSave("(신규) 다시 등록 확인", f)
            yes("사유 없이 저장", ok is FormOutcome.Saved && ok.reasonUsed == null, ok.kind())
        }
        Env.common("C05e").use { env ->
            val u = common(env)
            val other = addDated(env, "다른 신청", listOf(listOf("9/22", "09:00", "10:30", "A"))).id()
            val snap = env.snapshot()
            val f = env.editForm(u); f.setRule(0) { it.copy(to = md("9/24").input()) }
            val w = formSave("(수정) 종료일 9/24 로 연장 → 수정 확인", f)
            yes("중복 창", w is FormOutcome.WarnShown, w.kind())
            eq("돌아가면 원래 신청 그대로", true, env.snapshot() == snap)
            f.setRule(0) { it.copy(start = "11:00", end = "12:00") }
            val ok = formSave("(수정) 시간을 11:00–12:00 으로 바꿔 다시 수정 확인", f)
            yes("사유 없이 저장", ok is FormOutcome.Saved && ok.reasonUsed == null, ok.kind())
            obs(env.describe(u)); obs(env.describe(other))
        }
    }

    r.scenario("C06", "시간표에서 옮기거나 연장한 결과 새 중복", "차단. 날짜·상대 사용·시간이 표시된다. 이 창에서는 사유로 강행할 수 없다. A의 기존 사용은 남는다.") {
        Env.common("C06").use { env ->
            val u = common(env)
            addDated(env, "B 사용", listOf(listOf("9/8", "10:00", "11:00", "B")))
            val d = env.edit(u, md("9/8")).set(room = env.room("B").id)
            val out = editSave("A 9/8 → 하루만 B", d)
            val shown = (out as? EditOutcome.Conflicted)?.conflicts.orEmpty().map { item ->
                val other = if (item.occupancyId1 == d.occ.id || item.usageId1 == u) item.usageId2 else item.usageId1
                "${item.date.s()} · ${env.roomName(item.classroomId)} · ${env.db.findUsage(other)?.usageName} · ${item.startTime1.hm()}–${item.endTime1.hm()} / ${item.startTime2.hm()}–${item.endTime2.hm()}"
            }
            obs("대화상자 표시(EditDialogs.kt:142-148 식): $shown")
            yes("차단(Conflicted)", out is EditOutcome.Conflicted, out.kind())
            eq("날짜·상대 사용·시간 표시", listOf("9/8(화) · B · B 사용 · 09:00–10:30 / 10:00–11:00"), shown, CODE)
            yes("사유 입력 없이 다시 저장 불가(변경 확인 꺼짐, 대화상자에 사유 칸 없음)", !d.enabled, "enabled=${d.enabled}")
            dates("A 9/8 기존 사용 남음", mds("9/1", "9/3", "9/8", "9/10", "9/15", "9/17"), env.datesAt(u, "A"))
        }
    }

    r.scenario("C07", "합반·공동 시험으로 의도적으로 겹침", "공백만으로 저장할 수 없다. 사유 하나가 해당 저장에서 새로 겹치는 모든 일정 쌍에 기록된다.") {
        Env.common("C07").use { env ->
            common(env)
            addDated(env, "수요 실습", listOf(listOf("9/9", "09:00", "10:00", "A")))
            val f = FormDriver.dated(env, UsageType.NON_REGULAR_CLASS, "합반", 10, "담당자",
                listOf(Triple(md("9/8"), "09:30" to "10:00", env.room("A").id), Triple(md("9/9"), "09:30" to "10:00", env.room("A").id)))
            val blank = formSave("‘사유 입력 후 무시’ → 사유 공백(스페이스) → 무시하고 저장", f, reason = "   ")
            yes("공백 사유로 저장 안 됨", blank is FormOutcome.WarnShown && env.usageIds().size == 2, "${blank.kind()}, 신청 ${env.usageIds().size}건")
            val src = env.usage(env.usageIds().first())
            val direct = runCatching { env.db.createUsage(src.copy(id = RoomUsageId(0), roomOccupancies = src.roomOccupancies.map { it.copy(id = RoomOccupancyId(0), deltas = emptyList()) }, usingPrograms = emptyList()), "  ") }
            obs("(서비스) 공백 사유 createUsage → ${direct.exceptionOrNull()?.message}")
            val ok = formSave("사유 ‘합반 수업’ 선택 → 무시하고 저장", f, reason = "합반 수업")
            val ig = env.db.overlapIgnores()
            obs("무시 기록 ${ig.map { "${it.occupancyId1.value}-${it.occupancyId2.value} ${it.reason}" }}")
            yes("저장됨", ok is FormOutcome.Saved, ok.kind())
            eq("새로 겹친 두 쌍 모두 같은 사유", listOf("합반 수업", "합반 수업"), ig.map { it.reason })
        }
    }

    r.scenario("C08", "예약 또는 대여불가와 겹침", "둘 다 중복 대상이다. 양식에서 사유를 넣어 저장해도 원래 예약·대여불가가 풀리지 않는다.") {
        Env.common("C08").use { env ->
            val res = common(env, pending = true, name = "예약 실습")
            val blk = addDated(env, "통제", listOf(listOf("9/9", "08:00", "22:00", "A")), type = UsageType.BLOCK).id()
            val f1 = FormDriver.dated(env, UsageType.NON_REGULAR_CLASS, "일반 대여1", 10, "담당자", listOf(Triple(md("9/8"), "09:00" to "10:00", env.room("A").id)))
            val f2 = FormDriver.dated(env, UsageType.NON_REGULAR_CLASS, "일반 대여2", 10, "담당자", listOf(Triple(md("9/9"), "13:00" to "14:00", env.room("A").id)))
            eq("예약과 겹침(중복 대상)", 1, f1.conflicts().size)
            eq("대여불가와 겹침(중복 대상)", 1, f2.conflicts().size)
            formSave("예약 시간에 일반 대여 → 사유 ‘확인됨’ 저장", f1, reason = "확인됨")
            formSave("대여불가 시간에 일반 대여 → 사유 ‘확인됨’ 저장", f2, reason = "확인됨")
            yes("예약 유지(확정 전·6회)", env.usage(res).isPending && env.count(res) == 6, "pending=${env.usage(res).isPending}, ${env.count(res)}회")
            yes("대여불가 유지", env.usage(blk).usageType == UsageType.BLOCK && env.count(blk) == 1, "${env.usage(blk).usageType}, ${env.count(blk)}회")
        }
    }

    r.scenario("C09", "정상적으로 비워진 시간 재사용", "A는 비고 B는 겹친다. 휴강·취소로 비워진 시간은 재사용할 수 있다.") {
        Env.common("C09").use { env ->
            val u = common(env)
            editSave("M01: 9/8 하루만 B", env.edit(u, md("9/8")).set(room = env.room("B").id))
            fun probe(d: String, room: String) = FormDriver.dated(env, UsageType.NON_REGULAR_CLASS, "재사용", 10, "담당자", listOf(Triple(md(d), "09:00" to "10:30", env.room(room).id))).conflicts().size
            eq("A 9/8 비어 있음", 0, probe("9/8", "A"))
            eq("B 9/8 겹침", 1, probe("9/8", "B"))
            env.deleteBlock(u, md("9/10"), 0).let { (d, ok) -> step("9/10 이 날만 삭제(휴강): ${d.callText()} → $ok") }
            eq("휴강한 9/10 재사용 가능", 0, probe("9/10", "A"))
            env.usageAction(u, 0).let { (d, ok) -> step("신청 전체 사용 취소: ${d.callText()} → $ok") }
            eq("취소 후 9/15 재사용 가능", 0, probe("9/15", "A"))
        }
    }

    r.scenario("C10", "겹치는 날짜 중 하루만 다른 방으로 이동", "빈 방 중 정원·프로그램 충족 방이 먼저 나온다. 이동 후 목적지 주간 시간표와 상세가 열리고 다른 날짜의 겹침은 남는다.") {
        Env.common("C10").use { env ->
            env.db.insertClassroom(ClassroomDTO(campus = Campus.CAMPUS_1, name = "D", capacity = 10, programs = emptyList()))
            step("준비: 정원 10석 강의실 D 추가 (A·B·C 는 40석)")
            val (x, y) = openPair(env)
            val pair = env.pairOf(x, y)
            val all = env.db.conflicts().filter { it.occupancyId1 == pair.first && it.occupancyId2 == pair.second }.sortedBy { it.date }
            val idx = all.indexOfFirst { it.date == md("9/8") }
            val (first, sides) = env.openConflict(pair, idx)
            val ySide = sides.single { it.usage.id == y }
            obs("중복 → 처리할 중복 → 날짜 ${first.date.s()} 선택 → ‘겹치는 실습’ 쪽 후보 ${ySide.candidates.map { it.name + if (it in ySide.suitable) "(추천)" else "" }}")
            eq("추천(정원·프로그램 충족) 방이 먼저", listOf("B", "C", "D"), ySide.candidates.map { it.name }, CODE)
            eq("D 는 추천 아님(정원 10 < 20명)", false, env.room("D") in ySide.suitable, CODE)
            val res = env.applyConflictMove(ySide, first.date, env.room("B"), "분반 이동")
            step("이 날짜만 이동하는 사유 ‘분반 이동’, 대상 B → 적용: editOccupancy(#${ySide.rule.id.value}, Only ${first.date.s()}, classroom=B, reason) → ${res?.let { if (it.isEmpty()) "Saved" else "Conflicted" }}")
            // ConflictsScreen.kt:264-269 — 저장되면 목적지 주간 시간표와 상세를 연다
            if (res != null && res.isEmpty()) { env.state.day = first.date; env.state.go(View.Week, env.room("B").id); env.state.monthView = false; env.state.peekWhat = PeekTarget(y, ySide.rule.id, first.date) }
            eq("이동 후 화면: 주간 시간표·B·9/8 상세", "Week/B/9/8(화)/${y.value}", "${env.state.view}/${env.roomName(env.state.roomId)}/${env.state.day.s()}/${env.state.peekWhat?.usageId?.value}", CODE)
            eq("9/8 ‘겹치는 실습’은 B", listOf("B"), env.eff(y, md("9/8"), md("9/8")).map { env.roomName(it.classroomId) })
            dates("다른 날짜 겹침 남음", mds("9/1", "9/3", "9/10", "9/15", "9/17"), env.db.conflicts().map { it.date }.sorted())
        }
        note("이동 뒤 화면 상태는 ConflictsScreen.kt:264-269 의 대입을 그대로 실행한 값이다(컴포저블 안의 로컬 함수라 부를 수 없음).")
    }

    r.scenario("C11", "이동 사유 누락·적합한 강의실 부족", "사유와 대상이 모두 있어야 적용된다. 비추천 빈 방은 경고 후 선택 가능하다. 빈 방이 없으면 이동 선택이 없다.") {
        Env.common("C11").use { env ->
            env.db.insertClassroom(ClassroomDTO(campus = Campus.CAMPUS_1, name = "D", capacity = 10, programs = emptyList()))
            val (x, y) = openPair(env)
            val pair = env.pairOf(x, y)
            val (first, sides) = env.openConflict(pair, 0)
            val side = sides.single { it.usage.id == y }
            eq("사유 공백이면 적용 꺼짐", null, env.applyConflictMove(side, first.date, env.room("B"), "  "), CODE)
            eq("대상 미선택이면 적용 꺼짐", null, env.applyConflictMove(side, first.date, null, "사유"), CODE)
            val warn = env.room("D") !in side.suitable
            check("비추천 빈 방(D) 선택 시 ‘정원 또는 필요한 프로그램을 확인하세요.’ 안내(ConflictsScreen.kt:292)", warn, "D 추천 여부=${!warn}", CODE)
            val res = env.applyConflictMove(side, first.date, env.room("D"), "임시 이동")
            eq("비추천 빈 방도 적용 가능", "Saved", if (res?.isEmpty() == true) "Saved" else "$res")
            eq("D 로 이동", listOf("D"), env.eff(y, first.date, first.date).map { env.roomName(it.classroomId) })
        }
        Env.common("C11z").use { env ->
            val (x, y) = openPair(env)
            listOf("B", "C").forEach { addDated(env, "$it 점유", listOf(listOf("9/1", "08:00", "12:00", it))) }
            val (_, sides) = env.openConflict(env.pairOf(x, y), 0)
            val side = sides.single { it.usage.id == y }
            eq("빈 방 0곳이면 이동 선택 없음(moveShown=false)", "빈 방 0곳, moveShown=false", "빈 방 ${side.free.size}곳, moveShown=${side.moveShown}", CODE)
        }
    }

    r.scenario("C12", "옮기려는 쪽이 정규수업·대여불가·시간 변경 건", "정규수업은 추가 확인한다. 대여불가 쪽에는 이동·날짜 삭제가 없다. 이미 시간이 바뀐 날은 시간 변경을 복원해야 이 경로로 옮길 수 있다.") {
        Env.common("C12").use { env ->
            val reg = common(env, type = UsageType.REGULAR_CLASS, name = "정규 실습")
            val blk = addDated(env, "통제", listOf(listOf("9/8", "08:00", "22:00", "A")), type = UsageType.BLOCK, reason = "준비").id()
            env.db.overlapIgnores().forEach { env.db.unignoreOverlap(it.occupancyId1, it.occupancyId2) }
            val pair = env.pairOf(reg, blk)
            val (first, sides) = env.openConflict(pair, 0)
            val regSide = sides.single { it.usage.id == reg }; val blkSide = sides.single { it.usage.id == blk }
            check("정규수업 쪽 ‘적용’은 확인 창(Sheet.Confirm ‘정규수업을 이동하시겠습니까?’)을 먼저 연다(ConflictsScreen.kt:283-288)", regSide.usage.usageType == UsageType.REGULAR_CLASS, "정규수업 쪽 유형 ${regSide.usage.usageType}", CODE)
            eq("대여불가 쪽에는 이동·날짜 삭제 없음(actionsShown)", false, blkSide.actionsShown, CODE)
            obs("${first.date.s()} 정규 쪽 후보 ${regSide.candidates.map { it.name }}")
        }
        Env.common("C12t").use { env ->
            val (x, y) = openPair(env, "10:00", "11:00")
            val prep = env.db.transaction { editOccupancy(env.rule(y).id, com.example.pclectmng.occupy.db.EditScope.Only(md("9/8")), com.example.pclectmng.occupy.db.ScheduleChange(startTime = hm("10:15"), endTime = hm("11:15")), overlapReason = "준비") }
            env.db.overlapIgnores().forEach { env.db.unignoreOverlap(it.occupancyId1, it.occupancyId2) }
            step("준비(서비스 직접): ‘겹치는 실습’ 9/8 하루만 10:15–11:15, 사유로 저장 후 무시 해제 → ${prep::class.simpleName} (화면의 하루만 수정은 겹친 채 시간을 바꾸면 사유 입력 없이 차단되므로)")
            val pair = env.pairOf(x, y)
            val list = env.db.conflicts().filter { it.occupancyId1 == pair.first && it.occupancyId2 == pair.second }.sortedBy { it.date }
            val (first, sides) = env.openConflict(pair, list.indexOfFirst { it.date == md("9/8") })
            val side = sides.single { it.usage.id == y }
            eq("시간이 바뀐 날(9/8)은 이동 대신 안내(changedTime)", true, side.changedTime, CODE)
            eq("적용 불가", null, env.applyConflictMove(side, first.date, env.room("B"), "사유"), CODE)
            obs("${first.date.s()} 실제 시간 ${side.start.hm()}–${side.end.hm()} / 규칙 ${side.rule.startTime.hm()}–${side.rule.endTime.hm()}")
            val restore = editSave("안내대로 시간 변경 복원: ‘겹치는 실습’ 9/8 블록 → 수정 → 10:00–11:00", env.edit(y, md("9/8")).set(start = "10:00", end = "11:00"))
            obs("복원 결과 ${restore.kind()}: ${(restore as? EditOutcome.Conflicted)?.conflicts?.joinToString { env.conflictText(it) }}")
            val list2 = env.db.conflicts().filter { it.occupancyId1 == pair.first && it.occupancyId2 == pair.second }.sortedBy { it.date }
            val moved = list2.indexOfFirst { it.date == md("9/8") }.takeIf { it >= 0 }?.let { i ->
                val (f2, s2) = env.openConflict(pair, i)
                env.applyConflictMove(s2.single { it.usage.id == y }, f2.date, env.room("B"), "사유")
            }
            yes("시간 변경을 복원하면 이 경로로 옮길 수 있다", restore is EditOutcome.Saved && moved?.isEmpty() == true, "복원 ${restore.kind()}, 이동 ${moved?.let { if (it.isEmpty()) "Saved" else "Conflicted" } ?: "적용 불가(changedTime 또는 대상 없음)"}")
        }
        note("정규수업 확인 창·대여불가 쪽 버튼 없음·시간 변경 안내는 ConflictsScreen.kt:247, 258, 274-290 의 조건을 옮겨 판정했다(코드 확인). ‘복원 후 이동’은 실제로 실행했다: 복원한 시간이 처리할 중복에 이미 올라 있는 상대와 여전히 겹쳐도 저장되고(SqliteConnector.restoreOccurrence), 이어서 그 날짜만 옮길 수 있다. 무시해 둔 상대와 겹치는 경우의 복원은 ScheduleEditTest 에서 확인한다.")
    }

    r.scenario("C13", "이미 저장된 겹침을 인정", "선택 날짜만이 아니라 두 일정의 겹침 전체가 무시된다. 시간표 양쪽은 남고 ‘무시한 중복’에서 사유를 볼 수 있다.") {
        for (via in listOf("중복 상세", "시간표 블록 상세")) {
            Env.common("C13").use { env ->
                val (x, y) = openPair(env)
                val pair = env.pairOf(x, y)
                env.state.error = null
                val ok = env.state.write("무시") {
                    // ConflictsScreen.kt:315-316 / Peek.kt:117-119 — 둘 다 같은 호출
                    ignoreOverlap(SuppressDuplicateOccupancyDTO.of(pair.first, pair.second, "합반 수업"))
                } != null
                step("[$via] 9/8 날짜를 고른 상태에서 사유 ‘합반 수업’ → 무시 확인: ignoreOverlap(${pair.first.value}, ${pair.second.value}) → $ok")
                eq("[$via] 겹침 전체(6일) 무시 → 처리할 중복 0", 0, env.db.conflicts().size)
                eq("[$via] 시간표 양쪽 남음", "6/6", "${env.count(x)}/${env.count(y)}")
                eq("[$via] 무시한 중복의 사유", listOf("합반 수업"), env.db.overlapIgnores().map { it.reason })
            }
        }
    }

    r.scenario("C14", "무시 사유 정정·무시 해제", "변경한 사유가 저장된다. 해제 시 지금도 겹치는 날짜만 처리할 중복에 다시 나온다.") {
        Env.common("C14").use { env ->
            val (x, y) = openPair(env)
            val pair = env.pairOf(x, y)
            env.state.write { ignoreOverlap(SuppressDuplicateOccupancyDTO.of(pair.first, pair.second, "합반")) }
            env.deleteBlock(y, md("9/8"), 0).let { (d, ok) -> step("겹치던 9/8 은 한쪽을 휴강: ${d.callText()} → $ok") }
            val ig = env.db.overlapIgnores().single()
            env.state.write("무시 사유 변경 완료") { ignoreOverlap(ig.copy(reason = "합반 수업 (학과 협의)")) }
            step("무시한 중복 → 사유 변경 확인 (ignoreOverlap upsert)")
            eq("변경한 사유 저장", listOf("합반 수업 (학과 협의)"), env.db.overlapIgnores().map { it.reason })
            env.state.write("중복 무시 해제 완료") { unignoreOverlap(ig.occupancyId1, ig.occupancyId2) }
            step("무시 풀기 → 확인 (unignoreOverlap)")
            dates("지금도 겹치는 날짜만 다시 나옴(9/8 제외)", mds("9/1", "9/3", "9/10", "9/15", "9/17"), env.db.conflicts().map { it.date }.sorted())
        }
    }

    r.scenario("C15", "무시한 건을 다시 편집", "기존과 똑같은 겹침만 남으면 재승인이 없다. 새 날짜·시간의 중복은 다시 검사한다. 변경 실패 시 이전 사유가 유지된다.") {
        Env.common("C15").use { env ->
            val x = common(env)
            val y = addWeekly(env, "겹치는 실습", "A", "9/1", "9/17", TUE_THU, "10:00", "11:00", reason = "합반").id()
            val f1 = env.editForm(y); f1.name = "겹치는 실습 (이름 수정)"
            val o1 = formSave("이름만 수정", f1)
            yes("이름만 수정은 재승인 없이 저장", o1 is FormOutcome.Saved && o1.reasonUsed == null, o1.kind())
            val f2 = env.editForm(y); f2.setRule(0) { it.copy(start = "09:45") }
            val o2 = formSave("같은 쌍의 겹치는 시간 변경(10:00→09:45 시작)", f2)
            yes("시간 변경은 다시 검사(중복 창)", o2 is FormOutcome.WarnShown, o2.kind())
            eq("실패(중복 창에서 돌아가기) 후 이전 사유 유지", listOf("합반"), env.db.overlapIgnores().map { it.reason })
            val f3 = env.editForm(y); f3.setRule(0) { it.copy(to = md("9/24").input()) }
            val o3 = formSave("같은 쌍의 날짜만 연장(종료 9/24; 상대 ‘실습’은 9/17 까지라 새 겹침 없음)", f3)
            yes("기존과 같은 겹침만 남으면 재승인 없이 저장", o3 is FormOutcome.Saved && o3.reasonUsed == null, o3.kind())
            obs(env.describe(x)); obs(env.describe(y))
        }
        Env.common("C15d").use { env ->
            common(env)
            addDated(env, "9/22 다른 사용", listOf(listOf("9/22", "10:00", "11:00", "A")))
            val y = addWeekly(env, "겹치는 실습", "A", "9/1", "9/17", TUE_THU, "10:00", "11:00", reason = "합반").id()
            val f = env.editForm(y); f.setRule(0) { it.copy(to = md("9/24").input()) }
            val o = formSave("(새 날짜 중복) 종료 9/24로 연장 — 9/22 에 다른 사용과 겹침", f)
            yes("새 날짜의 중복은 다시 검사", o is FormOutcome.WarnShown, o.kind())
            eq("이전 사유 유지", listOf("합반"), env.db.overlapIgnores().map { it.reason })
        }
    }

    r.scenario("C16", "일정 분리 후 기존 중복 무시 이력", "뒤쪽 새 일정에 무시 이력이 승계되지 않는다. 여전히 겹치면 새 중복으로 처리한다.") {
        Env.common("C16").use { env ->
            val x = common(env)
            val y = addWeekly(env, "겹치는 실습", "A", "9/1", "9/17", TUE_THU, "10:00", "11:00", reason = "합반").id()
            val out = editSave("‘실습’ 9/10 블록 → 지정한 날부터 9/10 → 09:00–10:45 (여전히 겹침)", env.edit(x, md("9/10")).set(scope = 1, effective = md("9/10"), end = "10:45"))
            obs("결과 ${out.kind()}: ${(out as? EditOutcome.Conflicted)?.conflicts?.joinToString { env.conflictText(it) + " (일정 ${it.occupancyId1.value}-${it.occupancyId2.value})" }}")
            obs("무시 기록 ${env.db.overlapIgnores().map { "${it.occupancyId1.value}-${it.occupancyId2.value}" }}, 원래 일정 #${env.rule(x).id.value}")
            yes("뒤쪽 새 일정의 겹침이 새 중복으로 보고됨(무시 승계 없음)", out is EditOutcome.Conflicted && out.conflicts.all { it.date >= md("9/10") }, out.kind())
            val r2 = env.db.transaction { editOccupancy(env.rule(x).id, com.example.pclectmng.occupy.db.EditScope.From(md("9/10")), com.example.pclectmng.occupy.db.ScheduleChange(startTime = hm("09:00"), endTime = hm("10:45")), overlapReason = "합반") }
            step("(서비스 직접, 사유 포함) editOccupancy(From 9/10, 09:00–10:45, overlapReason=‘합반’) → ${r2::class.simpleName}")
            val ig = env.db.overlapIgnores().map { "${it.occupancyId1.value}-${it.occupancyId2.value}" }
            obs("사유로 저장한 뒤 무시 기록 $ig, 일정 ${env.rules(x).map { "#${it.id.value} ${it.startDate.s()}~${it.endDate.s()}" }}")
            eq("새 일정 쌍은 새 무시 기록으로 따로 남음(기존 기록 1 + 새 기록 1)", 2, ig.size)
        }
        note("‘새 중복으로 처리’의 실제 모습: 화면의 ‘지정한 날부터 수정’에는 무시 사유 입력이 없어(EditDialogs.kt:95, overlapReason 미전달) 여전히 겹치는 분리는 Conflicted 로 저장 자체가 막힌다. 즉 처리할 중복 목록에 새로 올라가는 것이 아니라 대화상자에서 중복 목록이 표시되고 변경 확인이 꺼진다. 사유를 주는 경로(서비스 직접 호출)에서는 새 일정 쌍에 새 무시 기록이 따로 생겼다.")
    }

    r.scenario("C17", "정규수업과 일회성 행사 충돌", "#68 12/16 명신관 105 행사 13:30–21:00과 기초통계방법및연구 13:30–14:45: 겹침 75분. 사유를 적어 무시하는 경우에도 두 블록은 남는다.") {
        Env.exampleCopy("C17").use { env ->
            val ev = env.app(68).id
            val c = env.db.conflicts().filter { it.usageId1 == ev || it.usageId2 == ev }
            obs(c.joinToString { env.conflictText(it) })
            val one = c.single()
            val minutes = (minOf(one.endTime1, one.endTime2).toSecondOfDay() - maxOf(one.startTime1, one.startTime2).toSecondOfDay()) / 60
            eq("상대는 기초통계방법및연구", "기초통계방법및연구 (001분반)", env.db.findUsage(if (one.usageId1 == ev) one.usageId2 else one.usageId1)?.usageName)
            eq("겹침 75분 (ConflictsScreen.kt:212 식)", 75, minutes)
            env.state.write { ignoreOverlap(SuppressDuplicateOccupancyDTO.of(one.occupancyId1, one.occupancyId2, "행사 협의")) }
            step("중복 상세 → 사유 ‘행사 협의’ → 무시 확인")
            eq("무시 후에도 두 블록 남음", listOf("기초통계방법및연구 (001분반)", "첨단공학인의 밤"), env.at("명신관 105", md("12/16")).map { it.usageName }.filter { it in setOf("기초통계방법및연구 (001분반)", "첨단공학인의 밤") }.sorted())
        }
        note("‘한쪽을 이동하거나 실제로 취소한 날짜만 삭제한다’는 처리 지침이라 단언하지 않았다(이동·날짜 삭제 경로는 C10·S04 에서 실행).")
    }

    r.scenario("C18", "미리보기 후 다른 신청이 먼저 저장됨", "저장 시 다시 검사해 새 중복을 알린다. 새 신청이나 수정 내용은 전혀 반영되지 않는다.") {
        Env.common("C18").use { env ->
            val w1 = FormDriver.dated(env, UsageType.NON_REGULAR_CLASS, "창1 신청", 10, "담당자", listOf(Triple(md("9/22"), "09:00" to "10:30", env.room("A").id)))
            obs("창1 미리보기: 중복 ${w1.conflicts().size}행")
            Env.second(env).use { env2 ->
                val other = FormDriver.dated(env2, UsageType.NON_REGULAR_CLASS, "창2 신청", 10, "담당자", listOf(Triple(md("9/22"), "10:00" to "11:00", env2.room("A").id))).submit()
                step("창2(같은 파일을 연 두 번째 OccupyService)에서 A 9/22 10:00–11:00 저장 → ${other.kind()}")
            }
            obs("창1 미리보기(갱신 안 됨, BookingSheet.kt:157 remember 열쇠 불변): ${w1.conflicts().size}행")
            val out = formSave("창1에서 사유 없이 등록 확인", w1)
            yes("저장 시 다시 검사해 새 중복 알림", out is FormOutcome.SaveConflicted, out.kind())
            eq("창1 신청은 반영 안 됨", listOf("창2 신청"), env.db.allUsages().map { it.usageName })
        }
        Env.common("C18e").use { env ->
            val u = common(env)
            val w1 = env.editForm(u); w1.setRule(0) { it.copy(to = md("9/24").input()) }
            obs("창1 신청 수정 미리보기: 중복 ${w1.conflicts().size}행")
            val snap = env.snapshot()
            Env.second(env).use { env2 ->
                val other = FormDriver.dated(env2, UsageType.NON_REGULAR_CLASS, "창2 신청", 10, "담당자", listOf(Triple(md("9/22"), "10:00" to "11:00", env2.room("A").id))).submit()
                step("창2에서 A 9/22 10:00–11:00 저장 → ${other.kind()}")
            }
            val snap2 = env.snapshot()
            val out = formSave("창1 수정 확인(종료 9/24)", w1)
            yes("(수정) 새 중복 알림", out is FormOutcome.SaveConflicted, out.kind())
            eq("(수정) 창1 수정 내용 반영 안 됨", true, env.snapshot() == snap2 && snap2 != snap)
        }
    }
}
