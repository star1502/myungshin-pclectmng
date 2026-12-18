package com.example.pclectmng.occupy.scenario

import com.example.pclectmng.occupy.db.EditScope
import com.example.pclectmng.occupy.db.ScheduleChange
import com.example.pclectmng.occupy.db.entity.ExceptionType
import com.example.pclectmng.occupy.db.entity.RoomUsageId
import com.example.pclectmng.occupy.db.entity.UsageType
import com.example.pclectmng.occupy.domain.RuleDraft
import com.example.pclectmng.occupy.format.hm
import com.example.pclectmng.occupy.service.SaveResult
import com.example.pclectmng.occupy.ui.common.input
import kotlinx.datetime.DayOfWeek.FRIDAY
import kotlinx.datetime.DayOfWeek.MONDAY
import kotlinx.datetime.DayOfWeek.SATURDAY
import kotlinx.datetime.DayOfWeek.WEDNESDAY
import kotlinx.datetime.LocalDate

/** 4. 시간·날짜 변경 T01–T16 */
fun timeScenarios(r: MutableList<Sc>) {
    fun Env.times(u: RoomUsageId): List<String> = eff(u).map { "${it.date.s()} ${roomName(it.classroomId)} ${it.startTime.hm()}–${it.endTime.hm()}" }
    fun Env.on(u: RoomUsageId, d: String) = eff(u, md(d), md(d)).map { "${roomName(it.classroomId)} ${it.startTime.hm()}–${it.endTime.hm()}" }

    r.scenario("T01", "하루만 시작을 앞당김", "시작만 30분 빨라지고 나머지 5회는 09:00 시작이다.") {
        Env.common("T01").use { env ->
            val u = common(env)
            editSave("9/8 하루만 08:30–10:30, 사유 ‘보강 준비’", env.edit(u, md("9/8")).set(start = "08:30", note = "보강 준비"))
            obs(env.describe(u))
            eq("9/8 08:30–10:30", listOf("A 08:30–10:30"), env.on(u, "9/8"))
            eq("나머지 5회 09:00 시작", 5, env.eff(u).count { it.date != md("9/8") && it.startTime == hm("09:00") })
        }
    }

    r.scenario("T02", "하루만 늦게 끝나거나 단축", "해당 일자만 연장·단축된다. 뒤 수업과 겹치면 C06을 따른다.") {
        Env.common("T02a").use { env ->
            val u = common(env)
            editSave("9/8 종료만 11:00", env.edit(u, md("9/8")).set(end = "11:00"))
            eq("연장: 9/8 만 09:00–11:00", listOf("A 09:00–11:00"), env.on(u, "9/8"))
            eq("다른 날 10:30 종료", 5, env.eff(u).count { it.endTime == hm("10:30") })
        }
        Env.common("T02b").use { env ->
            val u = common(env)
            editSave("9/8 종료만 10:00", env.edit(u, md("9/8")).set(end = "10:00"))
            eq("단축: 9/8 만 09:00–10:00", listOf("A 09:00–10:00"), env.on(u, "9/8"))
        }
        Env.common("T02c").use { env ->
            val u = common(env)
            addDated(env, "뒤 수업", listOf(listOf("9/8", "10:30", "12:00", "A")))
            val out = editSave("뒤 수업(10:30–12:00)이 있을 때 9/8 종료 11:00", env.edit(u, md("9/8")).set(end = "11:00"))
            yes("뒤 수업과 겹치면 차단(C06 과 같은 Conflicted)", out is EditOutcome.Conflicted, out.kind())
            eq("9/8 원래 시간 유지", listOf("A 09:00–10:30"), env.on(u, "9/8"))
        }
    }

    r.scenario("T03", "하루만 시간대 전체 변경", "변경 중에는 오전이 비고 오후만 점유한다. 복원하면 변경 표시와 사유가 사라진다.") {
        Env.common("T03").use { env ->
            val u = common(env)
            editSave("9/8 하루만 14:00–15:30, 사유 ‘행사’", env.edit(u, md("9/8")).set(start = "14:00", end = "15:30", note = "행사"))
            val during = env.at("A", md("9/8")).map { "${it.startTime.hm()}–${it.endTime.hm()}" }
            editSave("9/8 다시 열어 09:00–10:30 으로", env.edit(u, md("9/8")).set(start = "09:00", end = "10:30"))
            eq("변경 중 A 9/8 은 오후만", listOf("14:00–15:30"), during)
            eq("복원 후 9/8 09:00–10:30", listOf("A 09:00–10:30"), env.on(u, "9/8"))
            eq("변경 표시·사유 없음", 0, env.rule(u).deltas.size)
        }
    }

    r.scenario("T04", "한 번만 장소와 시간을 모두 변경", "차단. 두 번 나누어 같은 날짜를 수정해도 변경 두 종류가 누적되지 않는다. 대체 일정은 T05로 처리한다.") {
        Env.common("T04").use { env ->
            val u = common(env)
            val d = env.edit(u, md("9/8")).set(room = env.room("B").id, start = "14:00", end = "15:30")
            val o1 = editSave("9/8 하루만 B 14:00–15:30", d)
            eq("대화상자에서 차단(issue)", "하루만 변경할 때는 강의실과 시간 중 하나만 변경할 수 있습니다.", d.issue, CODE)
            eq("변경 확인 꺼짐", "Disabled", o1.kind().substringBefore("("))
            val direct = runCatching { env.db.transaction { saveScheduleEdit(d.occ, EditScope.Only(md("9/8")), hm("14:00"), hm("15:30"), env.room("B").id) } }
            step("(서비스 직접) saveScheduleEdit(Only 9/8, 14:00–15:30, room=B) → ${direct.exceptionOrNull()?.message ?: direct.getOrNull()}")
            yes("서비스도 거부(IllegalArgumentException)", direct.exceptionOrNull() is IllegalArgumentException, direct.exceptionOrNull()?.message)
            editSave("나누어 수정 1: 9/8 하루만 B", env.edit(u, md("9/8")).set(room = env.room("B").id))
            val d2 = env.edit(u, md("9/8"), "B")
            obs("B 블록 다시 열기: 초기 강의실 ${env.roomName(d2.roomId)} 시간 ${d2.start}–${d2.end}")
            val o2 = editSave("나누어 수정 2: (B 그대로) 시간 14:00–15:30", d2.set(start = "14:00", end = "15:30"))
            eq("두 번째도 차단(방·시간 두 종류)", "Disabled", o2.kind().substringBefore("("))
            obs(env.describe(u))
            eq("누적되지 않음: 9/8 은 B 09:00–10:30 하나의 변경", listOf("B 09:00–10:30"), env.on(u, "9/8"))
            eq("날짜별 변경 1개(강의실만)", listOf("B/null/null"), env.rule(u).deltas.map { "${env.roomName(it.newClassroomId)}/${it.newStartTime}/${it.newEndTime}" })
        }
    }

    r.scenario("T05", "휴강 후 다른 날 보강 또는 하루만 방·시간 동시 변경", "기존 시간대 1회가 빠지고 보강 1회가 생긴다. 두 번째 저장 실패 시 휴강은 이미 반영된 상태다.") {
        fun Sc.makeup(env: Env, u: RoomUsageId): FormOutcome {
            val f = env.editForm(u)
            val i = f.addRule()
            f.setRule(i) { RuleDraft(setOf(SATURDAY), "13:00", "14:30", listOf(env.room("B").id), null, md("9/12").input(), md("9/12").input()) }
            return formSave("신청 수정 → 하루짜리 줄 추가 9/12(토) 13:00–14:30 B", f)
        }
        Env.common("T05").use { env ->
            val u = common(env)
            env.deleteBlock(u, md("9/8"), 0).let { (d, ok) -> step("반복 블록 9/8 → 삭제 → 이 날만 삭제: ${d.callText()} → $ok") }
            makeup(env, u)
            obs(env.describe(u))
            yes("9/8 빠짐", env.eff(u, md("9/8"), md("9/8")).isEmpty(), env.on(u, "9/8"))
            eq("보강 9/12 B 13:00–14:30", listOf("B 13:00–14:30"), env.on(u, "9/12"))
            eq("총 6회(5+1)", 6, env.count(u))
        }
        Env.common("T05f").use { env ->
            val u = common(env)
            env.deleteBlock(u, md("9/8"), 0).let { (d, ok) -> step("(실패 재현) 9/8 이 날만 삭제: ${d.callText()} → $ok") }
            addDated(env, "보강일 선점", listOf(listOf("9/12", "13:00", "15:00", "B")))
            val out = makeup(env, u)
            yes("(실패 재현) 두 번째 저장은 중복 경고로 저장 안 됨", out is FormOutcome.WarnShown, out.kind())
            yes("휴강은 이미 반영됨", env.eff(u, md("9/8"), md("9/8")).isEmpty() && env.count(u) == 5, "9/8=${env.on(u, "9/8")}, ${env.count(u)}회")
        }
    }

    r.scenario("T06", "이미 옮긴 날에 시간 변경으로 대체", "B 이동 대신 A에서의 시간 변경 하나만 남는다. 반대 순서라면 시간을 원래 값으로 되돌리고 방을 바꾼다.") {
        Env.common("T06").use { env ->
            val u = common(env)
            editSave("M01: 9/8 하루만 B", env.edit(u, md("9/8")).set(room = env.room("B").id, note = "PC 점검"))
            editSave("B 의 9/8 → A 로 돌리고 14:00–15:30", env.edit(u, md("9/8"), "B").set(room = env.room("A").id, start = "14:00", end = "15:30"))
            obs(env.describe(u))
            eq("9/8 은 A 14:00–15:30", listOf("A 14:00–15:30"), env.on(u, "9/8"))
            eq("변경 하나(시간만)", listOf("null/14:00/15:30"), env.rule(u).deltas.map { "${it.newClassroomId}/${it.newStartTime}/${it.newEndTime}" })
        }
        Env.common("T06b").use { env ->
            val u = common(env)
            editSave("(반대 순서) 9/8 하루만 14:00–15:30", env.edit(u, md("9/8")).set(start = "14:00", end = "15:30"))
            editSave("9/8 다시 열어 시간 09:00–10:30 으로 되돌리고 B", env.edit(u, md("9/8")).set(start = "09:00", end = "10:30", room = env.room("B").id))
            eq("(반대 순서) 9/8 은 B 09:00–10:30", listOf("B 09:00–10:30"), env.on(u, "9/8"))
            eq("(반대 순서) 변경 하나(강의실만)", listOf("B/null/null"), env.rule(u).deltas.map { "${env.roomName(it.newClassroomId)}/${it.newStartTime}/${it.newEndTime}" })
        }
    }

    r.scenario("T07", "기준일부터 시간과 강의실 동시 변경", "앞 2회는 A 오전, 화·목 뒤 4회는 B 오후다. 시간만 바꾸면 A가 유지된다.") {
        Env.common("T07").use { env ->
            val u = common(env)
            editSave("9/8 블록 → 지정한 날부터 9/8 → B 13:00–14:30", env.edit(u, md("9/8")).set(scope = 1, effective = md("9/8"), room = env.room("B").id, start = "13:00", end = "14:30"))
            eq("앞 2회 A 오전, 뒤 4회 B 오후",
                listOf("9/1(화) A 09:00–10:30", "9/3(목) A 09:00–10:30", "9/8(화) B 13:00–14:30", "9/10(목) B 13:00–14:30", "9/15(화) B 13:00–14:30", "9/17(목) B 13:00–14:30"), env.times(u))
        }
        Env.common("T07b").use { env ->
            val u = common(env)
            editSave("(시간만) 9/8부터 13:00–14:30", env.edit(u, md("9/8")).set(scope = 1, effective = md("9/8"), start = "13:00", end = "14:30"))
            dates("(시간만) A 유지", mds("9/1", "9/3", "9/8", "9/10", "9/15", "9/17"), env.datesAt(u, "A"))
        }
    }

    r.scenario("T08", "특정 기간에만 수업 연장", "#73 명신관 103 월·수 12:00–13:15를 11/25·30, 12/2·7·9·14 각각 하루만 11:00–14:00: 6회만 일시 변경. 11/23과 12/16은 원래 시간이다. 새 대여 신청 6건이 생기지 않는다.") {
        val days = listOf("11/25", "11/30", "12/2", "12/7", "12/9", "12/14")
        Env.exampleBase("T08").use { env ->
            val f = FormDriver.weekly(env, UsageType.REGULAR_CLASS, "모바일로배우는영상제작 (001분반)", 30, "한정환", md("9/1"), md("12/21"), setOf(MONDAY, WEDNESDAY), "12:00", "13:15", listOf(env.room("명신관 103").id))
            val u = formSave("정규수업 월·수 12:00–13:15 명신관 103 9/1~12/21", f).id()
            days.forEach { d -> editSave("$d 하루만 11:00–14:00", env.edit(u, md(d)).set(start = "11:00", end = "14:00")) }
            eq("일시 변경 6개", 6, env.rule(u).deltas.count { it.type == ExceptionType.MODIFY })
            eq("6회만 11:00–14:00", days.map { md(it).s() }, env.eff(u).filter { it.startTime == hm("11:00") }.map { it.date.s() })
            eq("11/23·12/16 원래 시간", listOf("명신관 103 12:00–13:15", "명신관 103 12:00–13:15"), env.on(u, "11/23") + env.on(u, "12/16"))
            eq("새 신청 없음(1건)", 1, env.usageIds().size)
        }
        Env.exampleCopy("T08").use { env ->
            val mob = env.db.allUsages().single { it.usageName == "모바일로배우는영상제작 (001분반)" }
            obs("예시 DB: ${env.describe(mob.id)}")
            eq("예시 DB 일시 변경 날짜", days.map { md(it).s() }, mob.roomOccupancies.single().deltas.filter { it.type == ExceptionType.MODIFY }.map { it.startDate.s() })
            eq("예시 DB 11/23·12/16 원래 시간", listOf("명신관 103 12:00–13:15", "명신관 103 12:00–13:15"), env.on(mob.id, "11/23") + env.on(mob.id, "12/16"))
            eq("예시 DB 에 #73 별도 신청 없음", null, env.applicationUsages()[73])
        }
    }

    r.scenario("T09", "단발 시험 연장", "#48 진리관 201 10/20 10:30–12:00 → 09:30–14:00: 시험 1회 자체가 바뀐다. 날짜별 변경 표시가 남지 않는다.") {
        Env.exampleBase("T09").use { env ->
            val u = addDated(env, "행정행태론 중간고사", listOf(listOf("10/20", "10:30", "12:00", "진리관 201")), type = UsageType.EXAM_RENTAL).id()
            editSave("10/20 블록 → 수정 → 09:30–14:00 (단발: 범위 선택 없음 → 전체)", env.edit(u, md("10/20")).set(start = "09:30", end = "14:00"))
            obs(env.describe(u))
            eq("일정 자체 09:30–14:00", "09:30–14:00", env.rule(u).let { "${it.startTime.hm()}–${it.endTime.hm()}" })
            eq("날짜별 변경 없음", 0, env.rule(u).deltas.size)
        }
        Env.exampleCopy("T09").use { env ->
            val e = env.eff(env.app(48).id).single()
            eq("예시 DB #48 09:30–14:00·변경 표시 없음", "09:30–14:00 변경=false", "${e.startTime.hm()}–${e.endTime.hm()} 변경=${e.isModified}")
        }
    }

    fun Sc.t10setup(env: Env): RoomUsageId {
        val u = common(env)
        editSave("초기 상태: 9/8 하루만 B", env.edit(u, md("9/8")).set(room = env.room("B").id, note = "PC 점검"))
        env.deleteBlock(u, md("9/10"), 0).let { (d, ok) -> step("초기 상태: 9/10 이 날만 삭제(휴강): ${d.callText()} → $ok") }
        return u
    }

    r.scenario("T10", "전체 시간 변경, 일시 이동 유지", "9/8은 B에서 새 시간, 나머지 4회는 A에서 새 시간. 9/10 휴강은 유지된다.") {
        Env.common("T10").use { env ->
            val u = t10setup(env)
            val d = env.edit(u, md("9/15")).set(scope = 2, start = "11:00", end = "12:30")
            obs("9/15 블록의 전체 수정: ‘일시 변경된 일정도 새 값으로 통일’ 체크 상자 보임=${d.alignShown}, 체크 안 함")
            editSave("9/15 블록 → 반복 일정 전체 수정 → 11:00–12:30, 통일 해제", d)
            obs(env.describe(u))
            eq("9/8 B 11:00–12:30, 나머지 4회 A 11:00–12:30, 9/10 없음",
                listOf("9/1(화) A 11:00–12:30", "9/3(목) A 11:00–12:30", "9/8(화) B 11:00–12:30", "9/15(화) A 11:00–12:30", "9/17(목) A 11:00–12:30"), env.times(u))
        }
        Env.common("T10x").use { env ->
            val u = t10setup(env)
            val d = env.edit(u, md("9/8"), "B").set(scope = 2, start = "11:00", end = "12:30")
            obs("(참고) 이동한 9/8 블록(B)에서 열면 강의실 초기값=${env.roomName(d.roomId)}; 강의실을 손대지 않고 전체 수정하면 ${d.callText()}")
            editSave("(참고) 9/8(B) 블록 → 반복 일정 전체 수정 → 11:00–12:30, 강의실 칸 그대로", d)
            obs("(참고) 결과 ${env.times(u)}")
        }
        note("문서는 어느 블록에서 여는지 정하지 않아 변경이 없는 9/15 블록에서 열었다. 참고로 이동한 9/8(B) 블록에서 열면 강의실 칸이 B 로 채워져 있어 그대로 저장하면 반복 전체가 B 로 옮겨진다(observed 의 ‘참고’ 줄).")
    }

    r.scenario("T11", "전체 변경과 함께 일시 변경 정리", "9/8도 C로 통일되고 일시 변경 사유가 지워진다. 취소한 9/10은 살아나지 않아 5회다.") {
        Env.common("T11").use { env ->
            val u = t10setup(env)
            editSave("9/15 블록 → 반복 일정 전체 수정 → C 11:00–12:30, 통일 체크", env.edit(u, md("9/15")).set(scope = 2, room = env.room("C").id, start = "11:00", end = "12:30", align = true))
            obs(env.describe(u))
            eq("모두 C 11:00–12:30 (9/8 포함), 9/10 없음",
                listOf("9/1(화) C 11:00–12:30", "9/3(목) C 11:00–12:30", "9/8(화) C 11:00–12:30", "9/15(화) C 11:00–12:30", "9/17(목) C 11:00–12:30"), env.times(u))
            eq("남은 예외는 9/10 취소뿐(사유 없음)", listOf("CANCEL 9/10(목) null"), env.rule(u).deltas.map { "${it.type} ${it.startDate.s()} ${it.reason}" })
            eq("5회", 5, env.count(u))
        }
    }

    r.scenario("T12", "적용 시작일과 그 뒤에 각각 일시 변경이 있음", "시작일의 예외를 걷어 9/8은 A, 나중 예외는 유지해 9/15는 B. 두 날 모두 새 시간이다.") {
        Env.common("T12").use { env ->
            val u = common(env)
            editSave("9/8 하루만 B", env.edit(u, md("9/8")).set(room = env.room("B").id))
            editSave("9/15 하루만 B", env.edit(u, md("9/15")).set(room = env.room("B").id))
            editSave("9/8(B) 블록 → 지정한 날부터 9/8 → A 13:00–14:30", env.edit(u, md("9/8"), "B").set(scope = 1, effective = md("9/8"), room = env.room("A").id, start = "13:00", end = "14:30"))
            obs(env.describe(u))
            eq("9/8 A 새 시간, 9/15 B 새 시간",
                listOf("9/1(화) A 09:00–10:30", "9/3(목) A 09:00–10:30", "9/8(화) A 13:00–14:30", "9/10(목) A 13:00–14:30", "9/15(화) B 13:00–14:30", "9/17(목) A 13:00–14:30"), env.times(u))
        }
    }

    r.scenario("T13", "직접 입력한 적용 시작일이 휴강일", "주의. 지정일이 원래 사용일이면 그날의 취소도 제거되어 수업이 다시 생긴다. 휴강을 유지하려면 다음 사용일부터 적용한다.") {
        Env.common("T13").use { env ->
            val u = common(env)
            env.deleteBlock(u, md("9/8"), 0).let { (d, ok) -> step("9/8 이 날만 삭제: ${d.callText()} → $ok") }
            editSave("9/10 블록 → 지정한 날부터 → 적용 시작일 직접 입력 9/8 → 13:00–14:30", env.edit(u, md("9/10")).set(scope = 1, effective = md("9/8"), start = "13:00", end = "14:30"))
            eq("9/8 취소가 걷혀 수업이 다시 생김", listOf("A 13:00–14:30"), env.on(u, "9/8"))
        }
        Env.common("T13b").use { env ->
            val u = common(env)
            env.deleteBlock(u, md("9/8"), 0).let { (d, ok) -> step("(대조) 9/8 이 날만 삭제: ${d.callText()} → $ok") }
            editSave("(대조) 9/10 블록 → 지정한 날부터 9/10 → 13:00–14:30", env.edit(u, md("9/10")).set(scope = 1, effective = md("9/10"), start = "13:00", end = "14:30"))
            eq("(대조) 다음 사용일부터면 9/8 휴강 유지", emptyList<String>(), env.on(u, "9/8"))
        }
    }

    r.scenario("T14", "한쪽 시각만 바꾼 예외가 새 기본 시간과 맞지 않음", "차단. 9/8 시작이 종료보다 늦어져 저장되지 않는다.") {
        Env.common("T14").use { env ->
            val u = common(env)
            editSave("9/8 하루만 종료 10:00", env.edit(u, md("9/8")).set(end = "10:00"))
            val snap = env.snapshot()
            val out = editSave("9/15 블록 → 반복 일정 전체 수정 → 10:30–12:00, 일시 변경 유지(통일 체크 안 함)", env.edit(u, md("9/15")).set(scope = 2, start = "10:30", end = "12:00"))
            yes("저장 안 됨(오류)", out is EditOutcome.Error, out.kind())
            eq("DB 그대로", true, env.snapshot() == snap)
        }
        note("차단은 트리거 trg_occupancy_time_update(schema.sql:255-264)의 RAISE 이며 화면은 AppState.friendly 의 기본 문구로 오류 창을 띄운다(observed 의 Error 문구).")
    }

    r.scenario("T15", "적용 시작일을 기간 밖으로 입력", "차단. 유효 범위는 일정 시작일～마지막 규칙상 사용일이다. 기간 안의 비수업일은 M06처럼 허용한다.") {
        Env.common("T15").use { env ->
            val u = common(env)
            val issues = listOf("8/31", "9/1", "9/9", "9/17", "9/18").associateWith { d -> env.edit(u, md("9/8")).set(scope = 1, effective = md(d), room = env.room("B").id).issue }
            obs("적용 시작일별 issue: $issues")
            eq("9/1 이전(8/31) 차단", "적용 시작일이 일정 기간을 벗어났습니다.", issues["8/31"], CODE)
            eq("마지막 사용일 다음 날(9/18) 차단", "적용 시작일이 일정 기간을 벗어났습니다.", issues["9/18"], CODE)
            eq("9/1·9/9·9/17 허용", listOf(null, null, null), listOf(issues["9/1"], issues["9/9"], issues["9/17"]), CODE)
            val o = editSave("8/31 로 변경 확인", env.edit(u, md("9/8")).set(scope = 1, effective = md("8/31"), room = env.room("B").id))
            eq("변경 확인 꺼짐", "Disabled", o.kind().substringBefore("("))
        }
        note("issue 식은 EditDialogs.kt:81 (from !in occ.startDate..dates.last()). 서비스 직접 호출은 화면 경로가 아니라 하지 않았다.")
    }

    r.scenario("T16", "일부 기간이 이미 분리된 뒤 다시 전체 수정", "B 4회만 바뀐다. 앞서 분리된 A 2회까지 바꾸려면 신청 수정에서 두 줄을 고친다.") {
        Env.common("T16").use { env ->
            val u = common(env)
            editSave("M05: 9/8부터 B", env.edit(u, md("9/8")).set(scope = 1, effective = md("9/8"), room = env.room("B").id))
            editSave("B 의 9/10 블록 → 반복 일정 전체 수정 → 13:00–14:30", env.edit(u, md("9/10"), "B").set(scope = 2, start = "13:00", end = "14:30"))
            eq("B 4회만 새 시간, A 2회 그대로",
                listOf("9/1(화) A 09:00–10:30", "9/3(목) A 09:00–10:30", "9/8(화) B 13:00–14:30", "9/10(목) B 13:00–14:30", "9/15(화) B 13:00–14:30", "9/17(목) B 13:00–14:30"), env.times(u))
            val f = env.editForm(u)
            f.rules.indices.forEach { i -> f.setRule(i) { it.copy(start = "13:00", end = "14:30") } }
            formSave("신청 수정: 두 줄 모두 13:00–14:30", f)
            yes("신청 수정에서 두 줄을 고치면 A 2회도 바뀜", env.eff(u).all { it.startTime == hm("13:00") }, env.times(u))
        }
    }
}

@Suppress("unused")
private val keep = listOf<Any>(FRIDAY, ScheduleChange::class, SaveResult::class, LocalDate::class)
