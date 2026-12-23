package com.example.pclectmng.occupy.scenario

import com.example.pclectmng.occupy.ui.edit.CancelOption
import com.example.pclectmng.occupy.api.BookingByEachDate

import com.example.pclectmng.occupy.ui.common.input

import com.example.pclectmng.occupy.format.hm

import com.example.pclectmng.occupy.DTO.ProgramDTO
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.model.UsageType
import kotlinx.datetime.DayOfWeek.FRIDAY
import kotlinx.datetime.DayOfWeek.MONDAY
import kotlinx.datetime.DayOfWeek.THURSDAY
import kotlinx.datetime.DayOfWeek.TUESDAY
import kotlinx.datetime.DayOfWeek.WEDNESDAY
import kotlinx.datetime.LocalDate

/** 3. 신청 전체 수정 E01~E20 */
fun editScenarios(r: MutableList<Sc>) {
    val all6 = mds("9/1", "9/3", "9/8", "9/10", "9/15", "9/17")

    r.scenario("E01", "과목명·분반·담당자 오기", "같은 신청 ID와 신청일을 유지한다. 이름·사용자·부서 검색과 상세가 갱신되고 일정은 그대로다.") {
        Env.common("E01").use { env ->
            val u = common(env)
            val before = env.usage(u)
            val f = env.editForm(u)
            f.name = "실습 (02분반)"; f.user = "김교수"; f.dept = "컴퓨터과학과"; f.contact = "027100000"; f.memo = "신청서 연락처 오기 정정"
            formSave("신청 수정: 사용 이름·사용자·사용 부서·연락처 변경, 메모 추가", f)
            val after = env.usage(u)
            obs(env.describe(u)); obs("부서 ${after.department} 연락처 ${after.userContact} 메모 ${after.memo}")
            eq("신청 ID 유지", before.id, after.id)
            eq("신청일 유지", before.appliedOn, after.appliedOn)
            eq("상세 값 갱신", listOf("실습 (02분반)", "김교수", "컴퓨터과학과", "027100000", "신청서 연락처 오기 정정"), listOf(after.usageName, after.userName, after.department, after.userContact, after.memo))
            eq("일정 그대로", before.roomOccupancies, after.roomOccupancies)
            val list = ListView(env, false)
            eq("목록 검색(이름 ‘02분반’·사용자 ‘김교수’·부서 ‘컴퓨터과학과’)", listOf(1, 1, 1), listOf("02분반", "김교수", "컴퓨터과학과").map { list.rows(query = it).size }, CODE)
        }
    }

    r.scenario("E02", "선택 정보 삭제", "이전 값이 다시 나타나지 않는다. 사용 이름·사용자는 비울 수 없다.") {
        Env.common("E02").use { env ->
            val u = common(env, dept = "교학팀", contact = "7101234", memo = "옛 메모")
            val f = env.editForm(u)
            f.dept = ""; f.contact = ""; f.memo = ""
            formSave("신청 수정: 사용 부서·연락처·메모 비움", f)
            val after = env.usage(u)
            eq("부서·연락처·메모 null", listOf(null, null, null), listOf(after.department, after.userContact, after.memo))
            val reopened = env.editForm(u)
            eq("다시 열어도 빈칸", listOf("", "", ""), listOf(reopened.dept, reopened.contact, reopened.memo))
            val g = env.editForm(u).apply { name = "  " }
            val h = env.editForm(u).apply { user = "" }
            val og = g.submit(); val oh = h.submit()
            step("사용 이름 공백 → ${og.kind()}; 사용자 공백 → ${oh.kind()}")
            yes("사용 이름 비우면 차단", og is FormOutcome.Blocked && "사용 이름을 입력하세요." in og.problems, og.kind())
            yes("사용자 비우면 차단", oh is FormOutcome.Blocked && "사용자를 입력하세요." in oh.problems, oh.kind())
        }
    }

    r.scenario("E03", "인원 증감", "#11 41석 진리관 201: 40 → 50 → 41. 50명일 때만 정원 초과 경고. 인원 수정만으로 강의실이 바뀌지 않는다.") {
        Env.exampleBase("E03").use { env ->
            val u = addDated(env, "교직이수자 교직 적성 및 인성 검사", listOf(listOf("12/4", "15:00", "18:00", "진리관 201")), people = 40).id()
            val notes = mutableMapOf<Int, List<String>>()
            for (n in listOf(40, 50, 41)) {
                val f = env.editForm(u); f.typeHeadcount("$n")
                notes[n] = f.review().notes
                formSave("신청 수정: 인원 $n", f)
                obs("$n 명: 확인 사항 ${notes[n]}, 강의실 ${env.eff(u).map { env.roomName(it.classroomId) }}")
            }
            eq("40명 경고 없음", emptyList<String>(), notes[40])
            eq("50명 정원 초과 경고", listOf("사용 인원이 진리관 201 정원 (41)명을 초과합니다."), notes[50])
            eq("41명 경고 없음", emptyList<String>(), notes[41])
            eq("강의실 그대로", listOf("진리관 201"), env.eff(u).map { env.roomName(it.classroomId) })
            eq("최종 인원 41", 41, env.usage(u).headcount)
        }
    }

    r.scenario("E04", "프로그램 추가·교체·제거", "#54 진리관 201: 실제 설치 목록에 따라 미설치 경고가 바뀐다. 신청에서 제거해도 강의실의 설치 정보는 유지된다.") {
        Env.exampleBase("E04").use { env ->
            val p = env.db.programs().associateBy { it.name }
            val j201 = env.room("진리관 201")
            val installedBefore = env.db.classroomPrograms().filter { it.classroomId == j201.id }
            val f0 = FormDriver.dated(env, UsageType.NON_REGULAR_CLASS, "통계와 융합연구2", 7, "진김밥", mds("11/20", "11/27").map { Triple(it, "16:00" to "18:50", j201.id) })
            f0.required = setOf(p.getValue("SPSS 30").id, p.getValue("AMOS").id)
            val n1 = f0.review().notes
            val u = formSave("SPSS 30·AMOS 선택 → 선택 확인 → 등록", f0).id()
            val f1 = env.editForm(u); f1.required = setOf(p.getValue("SPSS 30").id, p.getValue("R").id)
            val n2 = f1.review().notes
            formSave("신청 수정: AMOS → R 교체", f1)
            val progs2 = env.usage(u).usingPrograms.map { it.name }
            val f2 = env.editForm(u); f2.required = emptySet()
            val n3 = f2.review().notes
            formSave("신청 수정: 프로그램 모두 제거", f2)
            obs("경고: SPSS+AMOS $n1 / SPSS+R $n2 / 없음 $n3")
            eq("AMOS 미설치 경고", listOf("진리관 201에는 AMOS가 설치되지 않았습니다."), n1)
            eq("R 미설치 경고", listOf("진리관 201에는 R이 설치되지 않았습니다."), n2)
            eq("프로그램 없음 → 경고 없음", emptyList<String>(), n3)
            eq("교체 저장 후 필요한 프로그램", listOf("R", "SPSS 30"), progs2.sorted())
            eq("제거 저장 후 필요한 프로그램", emptyList<String>(), env.usage(u).usingPrograms.map { it.name })
            eq("강의실 설치 정보 유지", installedBefore, env.db.classroomPrograms().filter { it.classroomId == j201.id })
        }
    }

    r.scenario("E05", "유형 오분류 정정", "앞의 두 유형은 사용 목록에서 필터가 바뀌고 정규수업으로 저장하면 수업 목록으로 이동한다. 기존 신청이 복제되지 않는다.") {
        Env.common("E05").use { env ->
            val u = common(env)
            val trail = mutableListOf<String>()
            fun where() = "${env.usage(u).usageType.label}: 사용 목록 ${ListView(env, false).rows().map { "${it.usage.id.value}/${it.kind.tag}" }} · 수업 목록 ${ListView(env, true).rows().map { "${it.usage.id.value}/${it.kind.tag}" }} · 신청 ${env.usageIds().size}건"
            trail += where()
            for (t in listOf(UsageType.EXAM_RENTAL, UsageType.REGULAR_CLASS, UsageType.EXAM_RENTAL, UsageType.NON_REGULAR_CLASS)) {
                val f = env.editForm(u); f.type = t
                formSave("신청 수정: 유형 → ${t.label}", f)
                trail += where()
            }
            trail.forEach { obs(it) }
            eq("정규 외 → 시험 대여 → 정규수업 → (반대) 시험 대여 → 정규 외 의 목록 위치",
                listOf("정규 외: 사용 목록 [1/정규 외] · 수업 목록 [] · 신청 1건", "시험 대여: 사용 목록 [1/시험 대여] · 수업 목록 [] · 신청 1건", "정규수업: 사용 목록 [] · 수업 목록 [1/정규수업] · 신청 1건",
                    "시험 대여: 사용 목록 [1/시험 대여] · 수업 목록 [] · 신청 1건", "정규 외: 사용 목록 [1/정규 외] · 수업 목록 [] · 신청 1건"), trail, CODE)
            eq("신청이 복제되지 않음", listOf(u), env.usageIds())
        }
    }

    r.scenario("E06", "학기 잘못 선택", "학기 선택만으로 기존 날짜가 바뀌지 않는다. 날짜가 고른 학기의 범위를 벗어나면 저장되지 않는다. 기간 적용 버튼은 수정 중인 모든 반복 줄의 기간을 맞춘다.") {
        Env.common("E06").use { env ->
            val other = env.db.insertSemester(SemesterDTO(name = "2027-1", regularStartDate = LocalDate(2027, 3, 2), regularEndDate = LocalDate(2027, 6, 21),
                seasonalStartDate = LocalDate(2027, 6, 22), seasonalEndDate = LocalDate(2027, 7, 13), vacationStartDate = LocalDate(2027, 7, 14), vacationEndDate = LocalDate(2027, 8, 31)))
            step("준비: 학기 ‘2027-1’ 추가")
            val u = common(env)
            val f = env.editForm(u)
            val before = f.review().occupancies.map { "${it.startDate}~${it.endDate}" }
            f.termId = other.id
            val afterSelect = f.review().occupancies.map { "${it.startDate}~${it.endDate}" }
            val out = formSave("신청 수정: 학기 → 2027-1", f)
            eq("학기 선택만으로 일정 날짜 그대로", before, afterSelect)
            yes("2026년 9월 날짜는 2027-1 학기의 범위 밖이라 저장 안 됨", out is FormOutcome.Blocked && out.problems.any { "2027-1 학기의 범위(" in it }, out.kind())
            eq("학기·날짜 그대로", "2026-2 / ${all6.s()}", "${env.db.semesters().first { it.id == env.usage(u).semesterId }.name} / ${env.eff(u).map { it.date }.s()}")

            val reg = FormDriver.weekly(env, UsageType.REGULAR_CLASS, "두 기간 정규", 20, "담당자", md("9/1"), md("10/31"), setOf(TUESDAY), "13:00", "14:00", listOf(env.room("B").id))
            val k = reg.addRule(); reg.setRule(k) { it.copy(days = setOf(THURSDAY), startDate = "13:00", endDate = "14:00") }
            val g = formSave("정규수업 등록(두 줄, 9/1~10/31)", reg).id()
            val e = env.editForm(g)
            e.setRule(1) { it.copy(sinceDate = md("11/1").input(), untilDate = md("12/17").input()) }
            val periodsBefore = e.review().occupancies.map { "${it.startDate.s()}~${it.endDate.s()}" }
            e.applyRegular()
            val periodsAfter = e.review().occupancies.map { "${it.startDate.s()}~${it.endDate.s()}" }
            step("정규수업 신청 수정: 줄2 기간을 11/1~12/17 로 바꾼 뒤 ‘정규학기 적용’ (BookingSheet.kt:274-278)")
            obs("적용 전 줄 기간 $periodsBefore → 적용 후 $periodsAfter")
            eq("정규학기 적용은 모든 반복 줄의 기간을 9/1~12/21 로 맞춘다", listOf("9/1(화)~12/21(월)", "9/1(화)~12/21(월)"), periodsAfter)
        }
    }

    r.scenario("E07", "사용 시작일 연기·앞당김", "#27·28 시작일 10/1 → 11/1: 10월 점유가 빠진다. 첫 사용일은 #27이 11/2, #28이 11/4다. 반대로 당길 때는 추가 구간의 중복도 확인.") {
        Env.exampleBase("E07").use { env ->
            val a = addWeekly(env, "청년취업사관학교 AI 핵심과정", "순헌관 217", "10/1", "2/25", setOf(MONDAY, WEDNESDAY, THURSDAY), "09:00", "18:00", people = 25).id()
            val b = addWeekly(env, "청년취업사관학교 대학특성화분야 과정", "백주년 504", "10/1", "2/25", setOf(WEDNESDAY, THURSDAY, FRIDAY), "09:00", "18:00", people = 25).id()
            for ((id, no) in listOf(a to 27, b to 28)) {
                val f = env.editForm(id); f.setRule(0) { it.copy(sinceDate = md("11/1").input()) }
                formSave("#$no 신청 수정: 시작일 11/1", f)
            }
            eq("10월 점유 없음", 0, env.eff(a).count { it.date < md("11/1") } + env.eff(b).count { it.date < md("11/1") })
            eq("#27 첫 사용일 11/2", md("11/2").s(), env.eff(a).first().date.s())
            eq("#28 첫 사용일 11/4", md("11/4").s(), env.eff(b).first().date.s())
        }
        Env.exampleCopy("E07").use { env ->
            val u = env.app(28).id
            val f = env.editForm(u); f.setRule(0) { it.copy(sinceDate = md("10/1").input()) }
            val cs = f.conflicts()
            val others = cs.flatMap { listOf(it.usageId1, it.usageId2) }.filter { it != u }.mapNotNull { env.db.findUsage(it)?.usageName }.toSet()
            step("(예시 DB 복사본) #28 신청 수정: 시작일 11/1 → 10/1 로 당김 → 미리보기(previewReplacement)")
            obs("추가 구간 중복 ${cs.size}행: 날짜 ${cs.map { it.date }.distinct().sorted().s()}, 상대 $others")
            yes("앞당기면 추가 구간(10월)의 중복이 미리보기에 나온다", cs.isNotEmpty() && cs.all { it.date < md("11/1") }, "${cs.size}행, 상대 $others")
        }
    }

    r.scenario("E08", "종료일 단축·연장", "각각 4회·8회. 잘린 기간의 일시 변경·휴강은 사라지며 다시 늘려도 자동 복구되지 않는다.") {
        Env.common("E08a").use { env ->
            val u = common(env)
            val f = env.editForm(u); f.setRule(0) { it.copy(untilDate = md("9/10").input()) }
            formSave("신청 수정: 종료일 9/10", f)
            eq("단축 4회", 4, env.count(u))
        }
        Env.common("E08b").use { env ->
            val u = common(env)
            val f = env.editForm(u); f.setRule(0) { it.copy(untilDate = md("9/24").input()) }
            formSave("신청 수정: 종료일 9/24", f)
            eq("연장 8회", 8, env.count(u))
        }
        Env.common("E08c").use { env ->
            val u = common(env)
            env.deleteBlock(u, md("9/15"), CancelOption.ONLY).let { (d, ok) -> step("9/15 블록 → 삭제 → 이 날만 삭제: ${d.callText()} → $ok") }
            editSave("9/17 하루만 B", env.edit(u, md("9/17")).set(room = env.room("B").id))
            obs("단축 전 ${env.describe(u)}")
            val f = env.editForm(u); f.setRule(0) { it.copy(untilDate = md("9/10").input()) }
            formSave("신청 수정: 종료일 9/10", f)
            obs("단축 후 ${env.describe(u)}")
            eq("단축하면 잘린 기간의 변경·휴강 삭제", 0, env.rules(u).sumOf { it.deltas.size })
            val g = env.editForm(u); g.setRule(0) { it.copy(untilDate = md("9/24").input()) }
            formSave("신청 수정: 다시 종료일 9/24", g)
            obs("재연장 후 ${env.describe(u)}")
            dates("다시 늘려도 복구 안 됨: 9/15·9/17 이 A 의 일반 일정", mds("9/1", "9/3", "9/8", "9/10", "9/15", "9/17", "9/22", "9/24"), env.datesAt(u, "A"))
            eq("날짜별 변경 0개", 0, env.rules(u).sumOf { it.deltas.size })
        }
    }

    r.scenario("E09", "한 신청에 기간이 다른 줄 추가", "신규 반복 등록은 공통 기간을 쓴다. 수정에서는 중간·기말처럼 서로 다른 기간도 한 신청에 둘 수 있다. 전체 기간은 가장 이른 시작일～가장 늦은 종료일이다.") {
        Env.common("E09").use { env ->
            val f = FormDriver.weekly(env, UsageType.EXAM_RENTAL, "중간·기말", 20, "담당자", md("10/19"), md("10/30"), setOf(MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY), "09:00", "12:00", listOf(env.room("A").id))
            f.addRule(); f.setRule(1) { it.copy(days = setOf(MONDAY), startDate = "13:00", endDate = "14:00") }
            check("신규 등록 양식의 줄에는 기간 칸이 없고(BookingSheet.kt:290 editing != null 일 때만) 양식 기간을 쓴다",
                f.rules.all { it.sinceDate == null && it.untilDate == null } && f.review().occupancies.all { it.startDate == md("10/19") && it.endDate == md("10/30") },
                f.review().occupancies.map { "${it.startDate.s()}~${it.endDate.s()}" }, CODE)
            val u = formSave("신규 매주 반복 등록 10/19~10/30 (두 줄)", f).id()
            val e = env.editForm(u)
            val i = e.addRule()
            e.setRule(i) { it.copy(days = setOf(MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY), startDate = "09:00", endDate = "12:00", sinceDate = md("12/7").input(), untilDate = md("12/18").input()) }
            formSave("신청 수정 → 일정 추가 → 줄 기간 12/7~12/18", e)
            val usage = env.usage(u)
            obs(env.describe(u))
            eq("줄마다 다른 기간", listOf("10/19(월)~10/30(금)", "10/19(월)~10/30(금)", "12/7(월)~12/18(금)"), usage.roomOccupancies.map { "${it.startDate.s()}~${it.endDate.s()}" })
            eq("신청 기간 = 가장 이른 시작~가장 늦은 종료", "10/19(월)~12/18(금)", "${usage.startDate.s()}~${usage.endDate.s()}")
        }
    }

    r.scenario("E10", "반복 요일 추가·제거·교체", "화·목 → 화·수·목 9회 또는 수만 3회. 없어진 요일에만 걸렸던 날짜별 변경도 제거된다.") {
        Env.common("E10a").use { env ->
            val u = common(env)
            val f = env.editForm(u); f.setRule(0) { it.copy(days = setOf(TUESDAY, WEDNESDAY, THURSDAY)) }
            formSave("신청 수정: 화·수·목", f)
            eq("화·수·목 9회", 9, env.count(u))
        }
        Env.common("E10b").use { env ->
            val u = common(env)
            val f = env.editForm(u); f.setRule(0) { it.copy(days = setOf(WEDNESDAY)) }
            formSave("신청 수정: 수만", f)
            eq("수만 3회", 3, env.count(u))
        }
        Env.common("E10c").use { env ->
            val u = common(env)
            editSave("9/8(화) 하루만 B", env.edit(u, md("9/8")).set(room = env.room("B").id))
            editSave("9/10(목) 하루만 C", env.edit(u, md("9/10")).set(room = env.room("C").id))
            val f = env.editForm(u); f.setRule(0) { it.copy(days = setOf(TUESDAY, WEDNESDAY)) }
            formSave("신청 수정: 화·목 → 화·수 (목 제거)", f)
            obs(env.describe(u))
            eq("목요일(9/10) 변경만 제거되고 화요일(9/8) 변경은 유지", listOf("9/8(화) B"), env.rule(u).deltas.map { "${it.startDate.s()} ${env.roomName(it.newClassroomId)}" })
        }
    }

    r.scenario("E11", "한 날짜를 다른 날로 변경", "새 날짜만 점유한다. 다른 줄 유지. 같은 날 여러 줄이면 달력에서 해제할 때 모두 빠지므로 한 줄만 옮길 땐 그 줄의 ‘빼기’를 쓴다.") {
        Env.common("E11").use { env ->
            val lines = listOf(listOf("9/22", "09:00", "10:30", "A"), listOf("9/24", "09:00", "10:30", "A"), listOf("9/24", "13:00", "14:00", "A"))
            val u = addDated(env, "날짜 지정 실습", lines).id()
            val probe = env.editForm(u); probe.pick(md("9/24"))
            check("같은 날 두 줄인 9/24 를 달력에서 해제하면 두 줄 모두 빠진다(BookingSheet.kt:299-301)", md("9/24") !in probe.perDate.keys, "남은 날짜 ${probe.perDate.keys.sorted().s()}", CODE)
            val probe2 = env.editForm(u); probe2.removeLine(md("9/24"), 1)
            check("‘빼기’는 그 줄만 뺀다(BookingSheet.kt:325)", probe2.perDate.getValue(md("9/24")).map { it.startDate } == listOf("09:00"), probe2.perDate.getValue(md("9/24")).map { "${it.startDate}–${it.endDate}" }, CODE)
            val f = env.editForm(u)
            f.pick(md("9/22"))
            f.defaults = BookingByEachDate("09:00", "10:30", env.room("B").id)
            f.pick(md("9/23"))
            formSave("신청 수정: 달력에서 9/22 해제 → 9/23 선택, 09:00–10:30 B", f)
            obs(env.describe(u))
            eq("새 날짜만 점유하고 다른 줄 유지", listOf("9/23(수) B 09:00", "9/24(목) A 09:00", "9/24(목) A 13:00"), env.eff(u).map { "${it.date.s()} ${env.roomName(it.classroomId)} ${it.startTime.hm()}" })
        }
    }

    r.scenario("E12", "한 날짜에 교시 추가·삭제", "#46의 오전·오후 중 오후만 빼거나 저녁 교시 추가: 수정한 시간대만 사라지거나 생긴다. 마지막 줄까지 빼면 다른 날짜도 없는 경우 저장할 수 없다.") {
        fun Sc.make(env: Env) = addDated(env, "약학실습4", listOf(listOf("11/26", "09:00", "13:00", "창학 B113-B"), listOf("11/26", "14:00", "18:00", "창학 B113-B")), people = 18).id()
        Env.exampleBase("E12a").use { env ->
            val u = make(env)
            val f = env.editForm(u); f.removeLine(md("11/26"), 1)
            formSave("신청 수정: 오후 줄 빼기", f)
            eq("오후만 사라짐", listOf("09:00–13:00"), env.eff(u).map { "${it.startTime.hm()}–${it.endTime.hm()}" })
        }
        Env.exampleBase("E12b").use { env ->
            val u = make(env)
            val f = env.editForm(u); f.addLine(md("11/26")); f.setLine(md("11/26"), 2) { it.copy(startDate = "19:00", endDate = "21:00", room = env.room("창학 B113-B").id) }
            formSave("신청 수정: 저녁 교시 19:00–21:00 추가", f)
            eq("저녁 교시만 생김", listOf("09:00–13:00", "14:00–18:00", "19:00–21:00"), env.eff(u).map { "${it.startTime.hm()}–${it.endTime.hm()}" })
        }
        Env.exampleBase("E12c").use { env ->
            val u = make(env)
            val f = env.editForm(u); f.removeLine(md("11/26"), 1); f.removeLine(md("11/26"), 0)
            val out = formSave("신청 수정: 두 줄 모두 빼기", f)
            yes("마지막 줄까지 빼면 저장 불가", out is FormOutcome.Blocked && "사용 날짜를 선택하세요." in out.problems, out.kind())
            eq("기존 두 줄 그대로", 2, env.count(u))
        }
    }

    r.scenario("E13", "반복을 지정 날짜로 전환", "반복이 자동으로 날짜 목록으로 펼쳐지지 않는다. 저장 후 새로 입력한 날짜만 남고 빠진 기존 줄의 예외도 삭제된다.") {
        Env.common("E13").use { env ->
            val u = common(env)
            editSave("준비: 9/8 하루만 08:30 시작", env.edit(u, md("9/8")).set(start = "08:30"))
            val oldRule = env.rule(u).id
            val f = env.editForm(u)
            f.mode = 1
            eq("날짜 지정으로 바꾸면 날짜 목록이 비어 있다(펼쳐지지 않음)", emptyList<LocalDate>(), f.perDate.keys.toList(), CODE)
            obs("전환 직후 입력 오류 ${f.problems()}")
            f.defaults = BookingByEachDate("09:00", "10:30", env.room("A").id)
            f.pick(md("9/1")); f.pick(md("9/3"))
            formSave("신청 수정: 날짜 지정 → 9/1·9/3 입력", f)
            obs(env.describe(u))
            dates("새로 입력한 날짜만 남음", mds("9/1", "9/3"), env.eff(u).map { it.date })
            val rest = env.db.allOccupancies()
            eq("빠진 기존 반복 줄(화·목 9/1~9/17)과 그 예외 삭제", "반복 줄 남음=false, 전체 예외 0개",
                "반복 줄 남음=${rest.any { it.startDate != it.endDate }}, 전체 예외 ${rest.sumOf { it.deltas.size }}개")
            obs("남은 일정 줄 id ${rest.map { it.id.value }} (원래 반복 줄 id ${oldRule.value}; SQLite 가 지운 행 번호를 다시 쓸 수 있어 id 로는 판정하지 않음)")
        }
    }

    r.scenario("E14", "지정 날짜를 매주 반복으로 전환", "같은 시간의 날짜들이 자동 병합되지 않는다. 중복 미리보기와 최종 횟수를 확인한다.") {
        Env.common("E14").use { env ->
            val u = addDated(env, "화요 실습", listOf("9/1", "9/8", "9/15").map { listOf(it, "09:00", "10:30", "A") }).id()
            val f = env.editForm(u)
            f.mode = 0
            obs("매주 반복 전환 직후 줄: " + f.rules.joinToString(" / ") { it.text(env) })
            eq("자동 병합 안 됨(줄 3개 유지)", 3, f.rules.size, CODE)
            f.setRule(0) { it.copy(untilDate = md("9/15").input()) }
            val mid = f.conflicts()
            obs("첫 줄을 9/1~9/15 로 늘린 상태의 중복 미리보기 ${mid.size}행 (${mid.map { it.date }.s()})")
            f.removeRule(2); f.removeRule(1)
            obs("하루짜리 줄 제거 후 ${f.summary()}")
            formSave("신청 수정: 첫 줄 9/1~9/15 화, 하루짜리 줄 제거", f)
            yes("중간 상태에서는 남은 하루짜리 줄과 겹쳐 미리보기에 중복이 보인다", mid.size == 2, "${mid.size}행")
            eq("최종 1줄·3회", "1·3", "${env.rules(u).size}·${env.count(u)}")
        }
    }

    r.scenario("E15", "같은 신청에 정규 반복과 보강 1회", "기존 6회와 보강 1회로 총 7회. 두 입력 방식을 오가며 각각 입력한 내역을 자동 합산하지 않는다.") {
        Env.common("E15").use { env ->
            val u = common(env)
            val f = env.editForm(u)
            val i = f.addRule()
            f.setRule(i) { it.copy(days = setOf(FRIDAY), startDate = "09:00", endDate = "10:30", sinceDate = md("9/18").input(), untilDate = md("9/18").input()) }
            formSave("신청 수정(반복) → 일정 추가 → 9/18~9/18 금 09:00–10:30 A", f)
            eq("총 7회", 7, env.count(u))
            val g = env.editForm(u)
            g.mode = 1; g.defaults = BookingByEachDate("13:00", "14:00", env.room("B").id); g.pick(md("9/25"))
            val datedCount = g.review().total
            g.mode = 0
            val weeklyCount = g.review().total
            step("다시 신청 수정: 날짜 지정에서 9/25 를 고른 뒤 매주 반복으로 돌아감")
            eq("매주 반복으로 돌아가면 날짜 지정 입력은 합산되지 않음(BookingForm.kt:92)", 7, weeklyCount)
            eq("날짜 지정 모드에서는 날짜 지정 입력만", 1, datedCount)
        }
    }

    r.scenario("E16", "일부 강의실만 교체하고 날짜별 변경 유지", "기존 줄이 B로 이어져 9/8은 C, 나머지는 B다. 기존 줄 자체를 지우고 새로 만들면 그 줄의 변경·무시 이력이 사라진다.") {
        Env.common("E16a").use { env ->
            val u = common(env)
            val orig = env.rule(u).id
            editSave("A 의 9/8 하루만 C", env.edit(u, md("9/8")).set(room = env.room("C").id))
            val f = env.editForm(u); f.removeRoom(0, env.room("A").id); f.addRoom(0, env.room("B").id)
            formSave("신청 수정: 기존 줄의 A 빼고 B 추가", f)
            obs(env.describe(u))
            dates("9/8 은 C", mds("9/8"), env.datesAt(u, "C"))
            dates("나머지는 B", mds("9/1", "9/3", "9/10", "9/15", "9/17"), env.datesAt(u, "B"))
            eq("기존 줄 ID 유지", orig, env.rule(u).id)
        }
        Env.common("E16b").use { env ->
            val u = common(env)
            editSave("A 의 9/8 하루만 C", env.edit(u, md("9/8")).set(room = env.room("C").id))
            val f = env.editForm(u)
            val i = f.addRule(); f.setRule(i) { it.copy(days = TUE_THU, startDate = "09:00", endDate = "10:30", rooms = listOf(env.room("B").id)) }
            f.removeRule(0)
            formSave("(대조) 신청 수정: 새 줄(B) 추가 후 기존 줄 빼기", f)
            obs(env.describe(u))
            dates("(대조) 9/8 변경이 사라져 B 6회", all6, env.datesAt(u, "B"))
            eq("(대조) 날짜별 변경 0개", 0, env.rules(u).sumOf { it.deltas.size })
        }
        note("‘무시 이력’ 소실은 이 시나리오에서 따로 만들지 않았다(규칙 삭제 시 suppress_duplicate_occupancy 의 ON DELETE CASCADE; S14 에서 실행).")
    }

    r.scenario("E17", "정규수업에서 일정 삭제 또는 방 교체", "정규수업 강의실 변경 확인이 뜬다. 돌아가면 저장되지 않는다. 원래 줄과 방을 유지한 채 방만 추가하면 이 확인은 뜨지 않는다.") {
        Env.common("E17").use { env ->
            val f0 = FormDriver.weekly(env, UsageType.REGULAR_CLASS, "정규 실습", 20, "담당자", md("9/1"), md("9/17"), setOf(TUESDAY), "09:00", "10:30", listOf(env.room("A").id))
            f0.addRule(); f0.setRule(1) { it.copy(days = setOf(THURSDAY), startDate = "09:00", endDate = "10:30") }
            val u = formSave("정규수업 등록: 화 A, 목 A 두 줄", f0).id()
            val snap = env.snapshot()
            val a = env.editForm(u); a.removeRule(1)
            val oa = formSave("(일정 삭제) 목 줄 빼기 → 수정 확인 → 확인 창에서 돌아가기", a, confirmMove = false)
            val b = env.editForm(u); b.removeRoom(0, env.room("A").id); b.addRoom(0, env.room("B").id)
            val ob = formSave("(방 교체) 화 줄 A→B → 수정 확인 → 돌아가기", b, confirmMove = false)
            eq("일정 빼면 변경 확인 창(movingClass)", true, a.movingClass)
            eq("방 교체 시 변경 확인 창(movingClass)", true, b.movingClass)
            yes("돌아가면 저장되지 않음", oa is FormOutcome.MoveDeclined && ob is FormOutcome.MoveDeclined && env.snapshot() == snap, "${oa.kind()}, ${ob.kind()}, DB 같음=${env.snapshot() == snap}")
            val c = env.editForm(u); c.addRoom(0, env.room("B").id)
            eq("원래 줄·방 유지하고 방만 추가하면 확인 없음", false, c.movingClass)
            val oc = formSave("(방 추가) 화 줄에 B 추가 → 수정 확인", c)
            eq("방 추가 저장", "Saved", oc.kind().substringBefore("("))
        }
        note("확인 창이 뜨는지는 BookingCheck.movingClass(BookingForm.kt:102-104, 실행)와 submit 흐름(BookingSheet.kt:224-228, 398-405)을 옮긴 운전자로 판단했다.")
    }

    r.scenario("E18", "예약·일반 사용을 대여불가로 변경", "기존 신청의 대여불가 전환을 차단하고 예약과 유형을 유지한다.") {
        Env.common("E18a").use { env ->
            val u = common(env, pending = true)
            val before = env.usage(u)
            val f = env.editForm(u); f.type = UsageType.BLOCK
            val result = formSave("예약을 대여불가로 변경 시도", f)
            yes("저장 차단", result is FormOutcome.Blocked, result.kind())
            eq("예약 정보 유지", before, env.usage(u))
        }
        Env.common("E18b").use { env ->
            val u = common(env)
            env.deleteBlock(u, md("9/8"), CancelOption.ONLY).let { (d, ok) -> step("9/8 블록 → 삭제 → 이 날만 삭제: ${d.callText()} → $ok") }
            val f = env.editForm(u); f.type = UsageType.BLOCK
            val out = formSave("(하루 취소 있음) 신청 수정: 유형 → 대여불가", f)
            yes("차단", out is FormOutcome.Blocked || out is FormOutcome.Error, out.kind())
            eq("유형 그대로", UsageType.NON_REGULAR_CLASS, env.usage(u).usageType)
        }
    }

    r.scenario("E19", "수정 없이 검토하거나 입력 중 철회", "입력 중 내용은 저장되지 않는다. 기존 일정·사용자·프로그램·날짜별 변경이 그대로다.") {
        Env.common("E19").use { env ->
            val spss = env.db.insertProgram(ProgramDTO(name = "SPSS"))
            val f0 = FormDriver.weekly(env, UsageType.NON_REGULAR_CLASS, "실습", 20, "담당자", md("9/1"), md("9/17"), TUE_THU, "09:00", "10:30", listOf(env.room("A").id))
            f0.required = setOf(spss.id)
            val u = formSave("공통 예제 + 필요한 프로그램 SPSS", f0).id()
            editSave("9/8 하루만 B", env.edit(u, md("9/8")).set(room = env.room("B").id, note = "점검"))
            val snap = env.snapshot()
            val f = env.editForm(u)
            f.name = "바뀐 이름"; f.user = "바뀐 사용자"; f.required = emptySet(); f.setRule(0) { it.copy(startDate = "13:00", endDate = "14:30") }
            val k = f.addRule(); f.setRule(k) { it.copy(days = setOf(FRIDAY), rooms = listOf(env.room("C").id)) }
            obs("미리보기: ${f.summary()}")
            step("기본 정보·일정 여러 개를 바꿔 미리보기(previewReplacement) 후 닫기 — register 를 부르지 않음")
            eq("DB 그대로(신청·일정·예외·프로그램·무시)", true, env.snapshot() == snap)
            val g = env.editForm(u)
            eq("다시 열면 원래 값", listOf("실습", "담당자", "[SPSS]", "1줄", "9/8 B 점검"),
                listOf(g.name, g.user, env.usage(u).usingPrograms.map { it.name }.toString(), "${g.rules.size}줄", env.rule(u).deltas.joinToString { "${it.startDate.s().substringBefore("(")} ${env.roomName(it.newClassroomId)} ${it.reason}" }))
        }
    }

    r.scenario("E20", "접수일·회신·협조사항과 예약 상태 구분", "신규 신청일은 앱 등록일이며 신청 수정으로 바뀌지 않는다. 메모나 원본의 ‘진행중·완료’ 값으로 예약 확정이나 메일 발송이 이뤄지지 않는다.") {
        Env.common("E20").use { env ->
            val u = common(env, pending = true, memo = "확정 메일 회신 요청 (완료)")
            val applied = env.usage(u).appliedOn
            eq("신규 신청일 = 앱 등록일(today)", env.today, applied)
            val f = env.editForm(u); f.memo = "확정 메일 회신 요청 (완료) · 원본 접수일 11/11 · 진행중"
            formSave("신청 수정: 메모에 원본 접수일·진행중 추가", f)
            eq("신청일 그대로", applied, env.usage(u).appliedOn)
            eq("메모의 ‘완료’로 예약이 확정되지 않음", true, env.usage(u).isPending)
            check("메일 발송 기능 없음", true, "jvmMain·commonMain·desktopApp 에서 mail/smtp/메일 검색 결과는 AboutScreen.kt:93 의 ‘이메일 주소 복사’ 토스트뿐", CODE)
        }
    }
}
