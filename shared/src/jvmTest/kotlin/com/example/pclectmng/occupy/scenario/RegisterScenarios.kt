package com.example.pclectmng.occupy.scenario

import com.example.pclectmng.occupy.ui.edit.CancelOption
import com.example.pclectmng.occupy.api.BookingByEachDate

import com.example.pclectmng.occupy.api.BookingByWeeklyPeriodicalRule

import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.format.hm
import com.example.pclectmng.occupy.model.Kind
import com.example.pclectmng.occupy.model.kindOf
import kotlinx.datetime.DayOfWeek.FRIDAY
import kotlinx.datetime.DayOfWeek.MONDAY
import kotlinx.datetime.DayOfWeek.SATURDAY
import kotlinx.datetime.DayOfWeek.SUNDAY
import kotlinx.datetime.DayOfWeek.THURSDAY
import kotlinx.datetime.DayOfWeek.TUESDAY
import kotlinx.datetime.DayOfWeek.WEDNESDAY
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number
import kotlinx.datetime.plus

private val WEEKDAYS = setOf(MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY)

/** 2. 신규 등록 R01~R27 */
fun registerScenarios(r: MutableList<Sc>) {

    r.scenario("R01", "학기 전체 정규수업", "9/1～12/21에 일정 1개·32회. 수업 목록에 1건 표시한다.") {
        Env.common("R01").use { env ->
            val f = FormDriver(env)
            obs("사용 등록 기본 유형 ${f.type.label}, 매주 반복=${f.mode == 0}")
            f.name = "자료구조"; f.headcount = "30"; f.user = "김교수"
            f.applyRegular()
            f.rules = listOf(BookingByWeeklyPeriodicalRule(TUE_THU, "09:00", "10:30", listOf(env.room("A").id)))
            val u = formSave("정규수업 → 매주 반복 → 정규학기 적용(${f.from}~${f.to}) → 화·목 09:00–10:30, A → 32회 등록 확인", f).id()
            val usage = env.usage(u)
            obs(env.describe(u))
            eq("기간 9/1~12/21", "9/1(화)~12/21(월)", "${usage.startDate.s()}~${usage.endDate.s()}")
            eq("일정 1개", 1, usage.roomOccupancies.size)
            eq("32회", 32, env.count(u))
            eq("유형 기본값 정규수업", UsageType.REGULAR_CLASS, usage.usageType)
            val list = ListView(env, classes = true)
            eq("수업 목록(ListScreen 식)에 1건", listOf(u), list.rows().map { it.usage.id }, CODE)
            eq("사용 목록에는 없음", emptyList<Any>(), ListView(env, classes = false).rows().map { it.usage.id }, CODE)
        }
    }

    r.scenario("R02", "계절학기 정규수업", "12/22～1/13 중 해당 요일 10회. 1/14 이후 방학으로 이어지지 않는다.") {
        Env.common("R02").use { env ->
            val f = FormDriver(env)
            f.name = "계절 실습"; f.headcount = "30"; f.user = "김교수"
            f.applySeasonal()
            f.rules = listOf(BookingByWeeklyPeriodicalRule(setOf(MONDAY, WEDNESDAY, FRIDAY), "09:00", "10:30", listOf(env.room("A").id)))
            obs("확인 사항 ${f.review().notes}")
            val u = formSave("정규수업 → 계절학기 적용(${f.from}~${f.to}) → 월·수·금", f).id()
            val ds = env.eff(u).map { it.date }
            obs("날짜 ${ds.s()}")
            eq("10회", 10, ds.size)
            yes("12/22~1/13 안", ds.all { it >= md("12/22") && it <= md("1/13") }, "${ds.first().y()}~${ds.last().y()}")
            yes("1/14 이후 없음", ds.none { it >= md("1/14") }, ds.filter { it >= md("1/14") }.s())
        }
    }

    r.scenario("R03", "학기 중 일부 기간 주 1회", "#1 정규 외 9/2～12/30 수 13:00–18:00 창학 B113-A: 18회. 정규학기 종료일인 12/21 뒤에도 지정한 날까지 계속한다.") {
        Env.exampleBase("R03").use { env ->
            val u = addWeekly(env, "AI활용 비즈니스 마스터 클래스", "창학 B113-A", "9/2", "12/30", setOf(WEDNESDAY), "13:00", "18:00", people = 28).id()
            val ds = env.eff(u).map { it.date }
            obs(env.describe(u))
            eq("18회", 18, ds.size)
            dates("12/21 이후 사용(12/23·12/30)", mds("12/23", "12/30"), ds.filter { it > md("12/21") })
        }
    }

    r.scenario("R04", "요일마다 다른 시간", "신청 1건·일정 2개. 월요일과 금요일의 시간이 뒤섞이지 않는다.") {
        Env.exampleBase("R04").use { env ->
            val f = FormDriver(env)
            f.name = "화학정보학 (001분반)"; f.headcount = "30"; f.user = "담해바라기"
            f.applyRegular()
            val b112 = env.room("창학 B112").id
            f.rules = listOf(BookingByWeeklyPeriodicalRule(setOf(MONDAY), "09:00", "10:50", listOf(b112)))
            val i = f.addRule()
            f.setRule(i) { it.copy(days = setOf(FRIDAY), startDate = "13:00", endDate = "14:50") }
            val u = formSave("정규수업 매주 반복: 월 09:00–10:50 + 일정 추가 → 금 13:00–14:50, 창학 B112", f).id()
            obs(env.describe(u))
            eq("신청 1건·일정 2개", "1·2", "${env.usageIds().size}·${env.rules(u).size}")
            eq("월요일 시간", setOf("09:00–10:50"), env.eff(u).filter { it.dayOfWeek == MONDAY }.map { "${it.startTime.hm()}–${it.endTime.hm()}" }.toSet())
            eq("금요일 시간", setOf("13:00–14:50"), env.eff(u).filter { it.dayOfWeek == FRIDAY }.map { "${it.startTime.hm()}–${it.endTime.hm()}" }.toSet())
        }
    }

    r.scenario("R05", "요일마다 다른 방", "#29 매주 반복 수 창학 B112, 별도 줄에 화·목 B113-A, 11/1～2/25: 1건·2개·51회. 수요일만 B112에 나온다.") {
        Env.exampleBase("R05").use { env ->
            val f = FormDriver.weekly(env, UsageType.NON_REGULAR_CLASS, "청년취업사관학교 AI 융합과정", 25, "송연필", md("11/1"), md("2/25"), setOf(WEDNESDAY), "09:00", "18:00", listOf(env.room("창학 B112").id))
            val i = f.addRule()
            f.setRule(i) { it.copy(days = TUE_THU, startDate = "09:00", endDate = "18:00", rooms = listOf(env.room("창학 B113-A").id)) }
            val u = formSave("매주 반복 11/1~2/25: 수 창학 B112 / 일정 추가 화·목 창학 B113-A", f).id()
            obs(env.describe(u))
            eq("1건·2개·51회", "1·2·51", "${env.usageIds().size}·${env.rules(u).size}·${env.count(u)}")
            yes("B112 는 수요일만", env.eff(u).filter { env.roomName(it.classroomId) == "창학 B112" }.all { it.dayOfWeek == WEDNESDAY }, env.eff(u).filter { env.roomName(it.classroomId) == "창학 B112" }.map { it.dayOfWeek }.toSet())
            yes("수요일은 B112 만", env.eff(u).filter { it.dayOfWeek == WEDNESDAY }.all { env.roomName(it.classroomId) == "창학 B112" }, env.eff(u).filter { it.dayOfWeek == WEDNESDAY }.map { env.roomName(it.classroomId) }.toSet())
        }
    }

    r.scenario("R06", "매주 두 방 동시 사용", "#8 10/17～11/14 토 08:30–16:00 한 줄에 프라임관 B203·B204: 토요일 5일 × 2곳 = 10회. 저장 후 신청 수정에서는 강의실별 두 줄로 열린다.") {
        Env.exampleBase("R06").use { env ->
            val f = FormDriver.weekly(env, UsageType.NON_REGULAR_CLASS, "2026 서울 초/중등 영어교사 연수", 30, "진숟가락", md("10/17"), md("11/14"), setOf(SATURDAY), "08:30", "16:00", env.idsOf("프라임관 B203", "프라임관 B204"))
            val u = formSave("매주 반복 한 줄: 토 08:30–16:00, 강의실 B203·B204 함께 선택", f).id()
            obs(env.describe(u))
            eq("10회", 10, env.count(u))
            dates("B203 토요일 5일", mds("10/17", "10/24", "10/31", "11/7", "11/14"), env.datesAt(u, "프라임관 B203"))
            dates("B204 토요일 5일", mds("10/17", "10/24", "10/31", "11/7", "11/14"), env.datesAt(u, "프라임관 B204"))
            val e = env.editForm(u)
            eq("신청 수정 양식의 일정 줄 수(BookingSheet.kt:128-131 초기화)", 2, e.rules.size, CODE)
            obs("신청 수정 양식 줄: " + e.rules.joinToString(" / ") { it.text(env) })
        }
    }

    r.scenario("R07", "며칠 연속 진행하는 단기 특강", "#43 11/17～20 화수목금 17:00–21:00: 4회. 11/24～27의 #44는 별도 신청이다. 11/19·20 대여불가 중복도 확인한다.") {
        Env.exampleBase("R07").use { env ->
            val u = addWeekly(env, "AI 바이브코딩 입문과정", "명신관 103", "11/17", "11/20", setOf(TUESDAY, WEDNESDAY, THURSDAY, FRIDAY), "17:00", "21:00", people = 30).id()
            val u2 = addWeekly(env, "AI 바이브코딩 심화과정", "명신관 103", "11/24", "11/27", setOf(TUESDAY, WEDNESDAY, THURSDAY, FRIDAY), "17:00", "21:00", people = 30).id()
            dates("#43 4회", mds("11/17", "11/18", "11/19", "11/20"), env.eff(u).map { it.date })
            yes("#44 는 별도 신청", u != u2 && env.count(u2) == 4, "#43=${u.value}, #44=${u2.value}, #44 ${env.count(u2)}회")
        }
        Env.exampleCopy("R07").use { env ->
            val u = env.app(43).id
            val cs = env.db.conflicts().filter { it.usageId1 == u || it.usageId2 == u }
            obs("예시 DB #43 중복: ${cs.joinToString { env.conflictText(it) }}")
            dates("예시 DB #43 대여불가 중복 날짜", mds("11/19", "11/20"), cs.map { it.date }.distinct().sorted())
        }
    }

    r.scenario("R08", "토·일 또는 불규칙한 날짜", "#19 날짜 지정 11/14 토·12/29 화, 진리관 201 10:00–18:00: 중간 날짜 추가 없이 2회. #69처럼 격주 일요일도 해당 날짜만 고른다.") {
        Env.exampleBase("R08").use { env ->
            val u = addDated(env, "실무 AI TOOL 특강", listOf(listOf("11/14", "10:00", "18:00", "진리관 201"), listOf("12/29", "10:00", "18:00", "진리관 201")), people = 30).id()
            dates("#19 2회", mds("11/14", "12/29"), env.eff(u).map { it.date })
            val u2 = addDated(env, "국가고시 예비 모의고사", listOf(listOf("12/13", "08:30", "17:00", "창학 B113-A"), listOf("12/27", "08:30", "17:00", "창학 B113-A")), people = 10).id()
            dates("#69 격주 일요일 2회", mds("12/13", "12/27"), env.eff(u2).map { it.date })
        }
    }

    r.scenario("R09", "날짜마다 다른 시간", "#9 명신관 103, 8/31 10:00–12:00, 9/2 11:00–12:00: 1건·2개·2회. 월별 목록에서 8월과 9월에 각 1회다.") {
        Env.exampleBase("R09").use { env ->
            val u = addDated(env, "모바일로 배우는 영상제작 (리허설)", listOf(listOf("8/31", "10:00", "12:00", "명신관 103"), listOf("9/2", "11:00", "12:00", "명신관 103")), people = 2).id()
            obs(env.describe(u))
            eq("1건·2개·2회", "1·2·2", "${env.usageIds().size}·${env.rules(u).size}·${env.count(u)}")
            eq("8월 월별 목록 횟수", 1, ListView(env, false, LocalDate(2026, 8, 1)).row(u)?.count, CODE)
            eq("9월 월별 목록 횟수", 1, ListView(env, false, LocalDate(2026, 9, 1)).row(u)?.count, CODE)
        }
    }

    r.scenario("R10", "단일 시험·행사", "#36 시험 대여 → 날짜 지정 → 10/7 창학 B113-B 18:00–20:00: 사용 목록의 시험 대여 1건·1회. 시작일과 종료일 모두 10/7이다.") {
        Env.exampleBase("R10").use { env ->
            val u = addDated(env, "특수아동음악치료 중간고사", listOf(listOf("10/7", "18:00", "20:00", "창학 B113-B")), type = UsageType.EXAM_RENTAL).id()
            val usage = env.usage(u)
            eq("시작·종료일 10/7", "10/7(수)~10/7(수)", "${usage.startDate.s()}~${usage.endDate.s()}")
            eq("1회", 1, env.count(u))
            val rows = ListView(env, false).rows(kinds = setOf(Kind.Exam))
            eq("사용 목록 ‘시험 대여’ 필터에 1건", listOf(u), rows.map { it.usage.id }, CODE)
        }
    }

    r.scenario("R11", "점심시간을 비운 종일 실습", "#46 11/26 창학 B113-B 09:00–13:00 + 해당 날짜 일정 추가 14:00–18:00: 같은 날 2회. 13:00–14:00은 다른 사용을 등록할 수 있다.") {
        Env.exampleBase("R11").use { env ->
            val f = FormDriver.dated(env, UsageType.NON_REGULAR_CLASS, "약학실습4", 18, "민세탁기", listOf(Triple(md("11/26"), "09:00" to "13:00", env.room("창학 B113-B").id)))
            f.addLine(md("11/26")); f.setLine(md("11/26"), 1) { it.copy(startDate = "14:00", endDate = "18:00", room = env.room("창학 B113-B").id) }
            val u = formSave("날짜 지정 11/26 09:00–13:00 → ‘11월 26일 일정 추가’ → 14:00–18:00", f).id()
            eq("같은 날 2회", listOf("09:00–13:00", "14:00–18:00"), env.eff(u).map { "${it.startTime.hm()}–${it.endTime.hm()}" })
            val out = addDated(env, "점심 사용", listOf(listOf("11/26", "13:00", "14:00", "창학 B113-B")))
            yes("13:00–14:00 다른 사용 등록 가능(중복 없음)", out is FormOutcome.Saved && out.reasonUsed == null, out.kind())
        }
    }

    r.scenario("R12", "같은 날 같은 시각 분산 시험", "#45 신청 1건·2회. 서로 다른 방이라 중복은 없다. 각 방에 총 50명을 비교해 정원 경고가 두 곳 모두 뜬다.") {
        Env.exampleBase("R12").use { env ->
            val f = FormDriver.dated(env, UsageType.EXAM_RENTAL, "신흥안보와국제개발 중간고사", 50, "금포도",
                listOf(Triple(md("10/22"), "10:00" to "11:45", env.room("창학 B112").id), Triple(md("10/22"), "10:00" to "11:45", env.room("창학 B113-B").id)))
            f.memo = "방별 25명"
            val notes = f.review().notes
            obs("확인 사항: $notes / 중복 ${f.conflicts().size}행")
            val u = formSave("날짜 지정 10/22 두 줄(B112, B113-B) 10:00–11:45, 50명, 메모 ‘방별 25명’", f).id()
            eq("1건·2회", "1·2", "${env.usageIds().size}·${env.count(u)}")
            eq("중복 없음", 0, env.db.conflicts().size)
            eq("정원 경고 두 곳", listOf("사용 인원이 창학 B112 정원 (41)명을 초과합니다.", "사용 인원이 창학 B113-B 정원 (42)명을 초과합니다."), notes)
        }
    }

    r.scenario("R13", "같은 날 방과 시간대 모두 다름", "TOPCIT 세팅 10/6 명신관 103·105 12:00–13:00, 104 14:00–16:00: 3개·3회. 시간대별로 점유 강의실 수가 2곳에서 1곳으로 달라진다.") {
        Env.exampleBase("R13").use { env ->
            val u = addDated(env, "TOPCIT 세팅", listOf(listOf("10/6", "12:00", "13:00", "명신관 103"), listOf("10/6", "12:00", "13:00", "명신관 105"), listOf("10/6", "14:00", "16:00", "명신관 104")), type = UsageType.EXAM_RENTAL).id()
            fun at(h: String) = env.eff(u).filter { it.startTime <= hm(h) && hm(h) < it.endTime }.map { env.roomName(it.classroomId) }.sorted()
            eq("3개·3회", "3·3", "${env.rules(u).size}·${env.count(u)}")
            eq("12:30 점유 2곳", listOf("명신관 103", "명신관 105"), at("12:30"))
            eq("15:00 점유 1곳", listOf("명신관 104"), at("15:00"))
        }
    }

    r.scenario("R14", "여러 날짜에 같은 값 적용", "공통 값을 바꾸면 고른 날짜 모두가 바뀐다. 날짜별로 다르게 지정하면 그 뒤로는 줄마다 수정한다.") {
        Env.common("R14").use { env ->
            val f = FormDriver(env)
            f.type = UsageType.NON_REGULAR_CLASS; f.name = "공통 값 시험"; f.headcount = "20"; f.user = "담당자"; f.mode = 1
            f.defaults = BookingByEachDate("10:00", "12:00", env.room("A").id)
            f.pick(md("9/21")); f.pick(md("9/22"))
            f.defaults = BookingByEachDate("14:00", "16:00", env.room("B").id)
            f.pick(md("9/23"))
            fun lines() = f.perDate.toSortedMap().entries.joinToString(" / ") { (d, l) -> "${d.s()} " + l.joinToString { "${it.startDate}–${it.endDate} ${env.roomName(it.room)}" } }
            step("날짜 지정 → 공통 10:00–12:00 A → 9/21·9/22 선택 → 공통 14:00–16:00 B → 9/23 선택")
            eq("공통 값을 바꾸면 먼저 고른 날짜도 함께 바뀐다(BookingFormState.defaults)",
                "9/21(월) 14:00–16:00 B / 9/22(화) 14:00–16:00 B / 9/23(수) 14:00–16:00 B", lines(), CODE)
            f.addLine(md("9/21")); f.setLine(md("9/21"), 1) { it.copy(startDate = "10:00", endDate = "12:00", room = env.room("A").id) }
            step("‘날짜별로 다르게 지정’ → 9/21 일정 추가 → 그 줄을 10:00–12:00 A로 수정")
            obs("양식의 줄: ${lines()}")
            eq("날짜별로 다르게 지정한 뒤에는 고친 줄만 바뀐다",
                "9/21(월) 14:00–16:00 B, 10:00–12:00 A / 9/22(화) 14:00–16:00 B / 9/23(수) 14:00–16:00 B", lines(), CODE)
            val u = formSave("등록 확인", f).id()
            eq("저장된 4회", "9/21 A 10:00, 9/21 B 14:00, 9/22 B 14:00, 9/23 B 14:00",
                env.eff(u).joinToString { "${it.date.month.number}/${it.date.day} ${env.roomName(it.classroomId)} ${it.startTime.hm()}" })
        }
        note("‘기존 줄은 각각 수정한다’는 조작 안내라 단언하지 않았다.")
    }

    r.scenario("R15", "중간·기말 두 번만 같은 시험", "#42 10/21·12/9 13:00–14:50 창학 B113-B 날짜 지정: 시험 2회만 생성된다. 두 날짜 사이의 수요일은 비어 있다.") {
        Env.exampleBase("R15").use { env ->
            val u = addDated(env, "스포츠AI미래 중간/기말고사", listOf(listOf("10/21", "13:00", "14:50", "창학 B113-B"), listOf("12/9", "13:00", "14:50", "창학 B113-B")), type = UsageType.EXAM_RENTAL, people = 38).id()
            dates("2회만", mds("10/21", "12/9"), env.eff(u).map { it.date })
            val weds = generateSequence(md("10/28")) { it.plus(7, DateTimeUnit.DAY) }.takeWhile { it < md("12/9") }.toList()
            yes("사이 수요일(10/28~12/2) 비어 있음", weds.all { env.at("창학 B113-B", it).isEmpty() }, weds.s())
        }
    }

    r.scenario("R16", "서로 다른 시험 기간에 하루 여러 교시", "#37 명신관 103 중간 6회, 기말 18회로 총 24회. 시험 사이 공백과 정규수업 시간이 유지된다.") {
        val mid = listOf("10/22" to listOf("09:00-10:00", "17:00-21:00"), "10/23" to listOf("09:00-21:00"), "10/29" to listOf("09:00-10:00", "17:00-21:00"), "10/30" to listOf("09:00-21:00"))
        val fin = listOf(7, 14).flatMap { w ->
            listOf("12/$w" to listOf("09:00-11:00", "14:00-21:00"), "12/${w + 1}" to listOf("09:00-10:00", "17:00-21:00"), "12/${w + 2}" to listOf("09:00-11:00", "14:00-21:00"),
                "12/${w + 3}" to listOf("09:00-10:00", "17:00-21:00"), "12/${w + 4}" to listOf("09:00-21:00"))
        }
        Env.exampleBase("R16").use { env ->
            val lines = (mid + fin).flatMap { (d, ts) -> ts.map { t -> listOf(d, t.substringBefore("-"), t.substringAfter("-"), "명신관 103") } }
            val u = addDated(env, "논리적사고와소프트웨어 중간/기말고사", lines, type = UsageType.EXAM_RENTAL, people = 40).id()
            val e = env.eff(u)
            eq("중간 6회", 6, e.count { it.date.month.number == 10 })
            eq("기말 18회", 18, e.count { it.date.month.number == 12 })
            eq("총 24회", 24, e.size)
        }
        Env.exampleCopy("R16").use { env ->
            val u = env.app(37).id
            obs("예시 DB #37: ${env.describe(u)}")
            eq("예시 DB #37 24회", 24, env.count(u))
            eq("예시 DB #37 중복 없음", 0, env.db.conflicts().count { it.usageId1 == u || it.usageId2 == u })
            val day = env.atText("명신관 103", md("12/8"))
            obs("명신관 103 12/8(화): $day")
            eq("12/8 시험 사이 공백과 정규수업 유지",
                "논리적사고와소프트웨어 중간/기말고사 09:00–10:00; AI와융합비즈니스 (001분반) 10:30–11:45; 경영과학2 (001분반) 13:30–14:45; 경영과학2 (002분반) 15:00–16:15; 논리적사고와소프트웨어 중간/기말고사 17:00–21:00", day)
        }
        note("빈 테스트 DB 재현은 ‘정확한 날짜·교시를 날짜 지정으로 입력’하는 방법(24줄)을 썼다. E09 방식은 E09 에서 따로 실행했다.")
    }

    r.scenario("R17", "내부 부서 대관과 외부 대관", "각 유형 필터에서 해당 건이 보인다. ‘시험’이라는 단어만으로 유형이 자동 지정되지 않는다.") {
        Env.exampleBase("R17").use { env ->
            val a = addDated(env, "토픽 시험 단체 접수", listOf(listOf("9/1", "09:00", "11:00", "백주년 504"), listOf("9/15", "09:00", "11:00", "백주년 504")), people = 40).id()
            val b = addDated(env, "의료기기평가인증원 담당자교육", listOf(listOf("11/5", "13:00", "17:00", "창학 B112")), type = UsageType.EXTERNAL_RENTAL, people = 25).id()
            eq("#20 은 정규 외로 저장(이름에 ‘시험’이 있어도)", UsageType.NON_REGULAR_CLASS, env.usage(a).usageType)
            eq("#53 은 외부 대여로 저장", UsageType.EXTERNAL_RENTAL, env.usage(b).usageType)
            val list = ListView(env, false)
            eq("‘정규 외’ 필터", listOf(a), list.rows(kinds = setOf(Kind.NonRegular)).map { it.usage.id }, CODE)
            eq("‘외부 대여’ 필터", listOf(b), list.rows(kinds = setOf(Kind.External)).map { it.usage.id }, CODE)
            eq("‘시험 대여’ 필터에는 없음", emptyList<Any>(), list.rows(kinds = setOf(Kind.Exam)).map { it.usage.id }, CODE)
            check("유형은 선택 상자로만 바뀐다(BookingSheet.kt:249, 이름으로 유형을 정하는 코드 없음)", true, "type 상태는 MSSelect 의 콜백에서만 바뀜", CODE)
        }
    }

    r.scenario("R18", "여러 날 야간 외부 대관", "#57 외부 대여 12/1～3 화·수·목 17:00–22:00 명신관 103: 3회가 모두 표시되고 마지막 날 22:00에 끝난다.") {
        Env.exampleBase("R18").use { env ->
            val u = addWeekly(env, "한국부동산원 데이터아카데미", "명신관 103", "12/1", "12/3", setOf(TUESDAY, WEDNESDAY, THURSDAY), "17:00", "22:00", type = UsageType.EXTERNAL_RENTAL, people = 40).id()
            eq("3회 17:00–22:00", listOf("12/1(화) 17:00–22:00", "12/2(수) 17:00–22:00", "12/3(목) 17:00–22:00"), env.eff(u).map { "${it.date.s()} ${it.startTime.hm()}–${it.endTime.hm()}" })
        }
    }

    r.scenario("R19", "시험 준비로 여러 방 사용 금지", "#15 대여불가 10/10 명신관 103·104·105 각 07:00–13:00: 3곳·3회. 확정 전 예약 선택은 없고 사용 목록에서 대여불가로 조회된다.") {
        Env.exampleBase("R19").use { env ->
            val f = FormDriver.dated(env, UsageType.NON_REGULAR_CLASS, "제26회 TOPCIT 정기평가", 1, "현지우개",
                listOf("명신관 103", "명신관 104", "명신관 105").map { Triple(md("10/10"), "07:00" to "13:00", env.room(it).id) })
            f.pending = true
            f.type = UsageType.BLOCK
            f.dept = "SW중심대학사업단"
            val u = formSave("(확정 전 예약을 먼저 체크한 뒤) 유형을 대여불가로 바꾸고 날짜 지정 10/10 세 방 07:00–13:00, 기본 정보 입력", f).id()
            val usage = env.usage(u)
            eq("3곳·3회", "3·3", "${env.eff(u).map { it.classroomId }.distinct().size}·${env.count(u)}")
            eq("저장된 확정 전 예약 = false (isPending = pending && type != BLOCK)", false, usage.isPending)
            check("대여불가면 ‘확정 전 예약’ 체크 상자가 없다(BookingSheet.kt:251)", true, "if (type != UsageType.BLOCK) MSCheckbox(…)", CODE)
            eq("사용 목록 ‘대여불가’ 필터", listOf(u), ListView(env, false).rows(kinds = setOf(Kind.Block)).map { it.usage.id }, CODE)
        }
    }

    r.scenario("R20", "입학시험 기간 건물 일부만 통제", "5일 × 8곳 = 40회. 창학에는 생기지 않는다. 기존 사용을 자동 취소하지 않으므로 중복을 검토한다.") {
        Env.exampleBase("R20").use { env ->
            val existing = addDated(env, "기존 야간 특강", listOf(listOf("11/19", "18:00", "20:00", "명신관 103"))).id()
            val eight = env.rooms().filter { !it.name.startsWith("창학") }
            val f = FormDriver.weekly(env, UsageType.BLOCK, "전체시간 대여불가 (입학시험)", 1, "미기재", md("11/19"), md("11/23"), setOf(THURSDAY, FRIDAY, SATURDAY, SUNDAY, MONDAY), "08:00", "22:00", eight.map { it.id })
            val w = formSave("대여불가 매주 반복 11/19~11/23 목금토일월 08:00–22:00, 창학 3곳 제외 ${eight.size}곳 → 등록 확인(사유 없이)", f)
            obs("중복 경고: ${(w as? FormOutcome.WarnShown)?.conflicts?.joinToString { env.conflictText(it) }}")
            val u = formSave("경고 창에서 사유 ‘입학시험 통제’ 입력 → 무시하고 저장", f, reason = "입학시험 통제").id()
            eq("8곳", 8, eight.size)
            eq("40회", 40, env.count(u))
            yes("창학에는 없음", env.eff(u).none { env.roomName(it.classroomId).startsWith("창학") }, env.eff(u).map { env.roomName(it.classroomId) }.distinct())
            yes("기존 사용과의 중복을 저장 전에 경고", w is FormOutcome.WarnShown, w.kind())
            yes("기존 사용 자동 취소 없음(11/19 그대로)", !env.usage(existing).isCanceled && env.count(existing) == 1, "취소=${env.usage(existing).isCanceled}, ${env.count(existing)}회")
        }
    }

    r.scenario("R21", "다음 해 방학까지 이어지는 사용", "#72 정규 외 1/4～15 월～금 명신관 103 13:00–17:00, 연도 2027: 2026-2 소속으로 10회. 2027년 1월 월별 목록에서도 확인된다.") {
        Env.exampleBase("R21").use { env ->
            val f = FormDriver.weekly(env, UsageType.NON_REGULAR_CLASS, "자격취득단기특강_SQLD", 45, "강냄비", md("1/4"), md("1/15"), WEEKDAYS, "13:00", "17:00", listOf(env.room("명신관 103").id))
            obs("양식 기본 학기: ${f.semester?.name} (AppState.day=${env.state.day})")
            val u = formSave("매주 반복 2027. 1. 4.~2027. 1. 15. 월~금 13:00–17:00", f).id()
            eq("2026-2 소속", "2026-2", env.db.semesters().first { it.id == env.usage(u).semesterId }.name)
            eq("10회", 10, env.count(u))
            eq("2027년 1월 월별 목록 횟수", 10, ListView(env, false, LocalDate(2027, 1, 1)).row(u)?.count, CODE)
        }
        note("양식의 기본 학기는 semesterOf(학기들, AppState.day=오늘) 이다. 오늘(실행일)이 2026-2 기간이라 2026-2 가 골라졌다.")
    }

    r.scenario("R22", "동일 과목 여러 분반·신청자", "별도 신청 4건. #23·24의 같은 시간은 방이 달라 중복되지 않는다. 각 신청을 독립적으로 수정·취소할 수 있다.") {
        Env.exampleBase("R22").use { env ->
            val a = addDated(env, "신입생미래설계(004)", listOf(listOf("10/28", "16:30", "17:45", "명신관 104"), listOf("11/2", "16:30", "17:45", "명신관 104")), people = 41, user = "위오리").id()
            val b = addDated(env, "신입생미래설계(003)", listOf(listOf("10/28", "16:30", "17:45", "명신관 103"), listOf("11/2", "16:30", "17:45", "명신관 103")), people = 41, user = "송오징어").id()
            val c = addDated(env, "신입생미래설계(002)", listOf(listOf("10/27", "12:00", "13:15", "명신관 103"), listOf("10/29", "12:00", "13:15", "명신관 103")), people = 41, user = "용고양이").id()
            val d = addDated(env, "신입생미래설계(001)", listOf(listOf("10/28", "12:00", "13:15", "명신관 104"), listOf("11/2", "12:00", "13:15", "명신관 104")), people = 37, user = "조호랑이").id()
            eq("별도 신청 4건", 4, setOf(a, b, c, d).size)
            eq("중복 없음", 0, env.db.conflicts().size)
            val (cd, ok) = env.usageAction(b, CancelOption.CANCEL_USAGE)
            step("#24 목록 상세 → 취소·삭제 → ${cd.options} 중 ‘사용 취소 처리’ → ${cd.callText()} → $ok")
            val f = env.editForm(c); f.name = "신입생미래설계(002) 수정"
            formSave("#25 신청 수정: 사용 이름 변경", f)
            yes("#24 취소가 다른 신청에 영향 없음", env.count(a) == 2 && env.count(c) == 2 && env.count(d) == 2 && env.count(b) == 0, "#23 ${env.count(a)} #24 ${env.count(b)} #25 ${env.count(c)} #26 ${env.count(d)}")
            yes("#25 이름 수정이 다른 신청에 영향 없음", env.usage(d).usageName == "신입생미래설계(001)" && env.usage(a).usageName == "신입생미래설계(004)", "${env.usage(a).usageName}, ${env.usage(d).usageName}")
        }
    }

    r.scenario("R23", "확정 전 자리 확보", "확정 전 예약으로 표시되며 확정 전에도 시간표와 중복 검사에 포함된다.") {
        Env.common("R23").use { env ->
            val u = common(env, pending = true)
            val usage = env.usage(u)
            eq("저장된 확정 전 예약", true, usage.isPending)
            eq("표시 유형 ‘확정 전 예약’ (kindOf)", "확정 전 예약", kindOf(usage.usageType, usage.isPending).tag)
            eq("시간표(실제 사용 뷰)에 포함", 6, env.count(u))
            val f = FormDriver.dated(env, UsageType.NON_REGULAR_CLASS, "다른 사용", 10, "다른 사람", listOf(Triple(md("9/8"), "09:00" to "10:00", env.room("A").id)))
            yes("중복 검사에 포함(미리보기 중복)", f.conflicts().isNotEmpty(), f.conflicts().joinToString { env.conflictText(it) })
        }
    }

    r.scenario("R24", "날짜·장소 미정, 프로그램만 요청", "차단. 예약도 일정이 필요하다.") {
        Env.common("R24").use { env ->
            fun base() = FormDriver(env).apply { type = UsageType.NON_REGULAR_CLASS; name = "약학실습 4"; headcount = "30"; user = "맹고슴도치"; pending = true; mode = 1 }
            val a = base()
            val oa = a.submit()
            step("(날짜 미선택) 날짜 지정, 확정 전 예약 체크, 날짜 없음 → ${oa.kind()}")
            val b = base().apply { pick(md("9/22")); setLine(md("9/22"), 0) { BookingByEachDate("", "", env.room("A").id) } }
            val ob = b.submit()
            step("(시간 미기재) 9/22 선택, 시간 비움 → ${ob.kind()}")
            val c = base().apply { defaults = BookingByEachDate("10:00", "12:00", null); pick(md("9/22")) }
            val oc = c.submit()
            step("(강의실 미선택) 9/22 10:00–12:00, 강의실 없음 → ${oc.kind()}")
            yes("날짜 없음 차단", oa is FormOutcome.Blocked && "사용 날짜를 선택하세요." in oa.problems, oa.kind())
            yes("시간 없음 차단", ob is FormOutcome.Blocked, ob.kind())
            yes("강의실 없음 차단", oc is FormOutcome.Blocked, oc.kind())
            eq("아무것도 저장되지 않음", 0, env.usageIds().size)
        }
        note("‘단순 설치·점검 요청은 점유 시간과 구분한다’는 업무 지침이라 단언하지 않았다.")
    }

    r.scenario("R25", "교내 워크숍 하루 대여", "#30 정규 외 → 날짜 지정 → 10/1 명신관 104 14:30–16:30, 50명: 사용 목록에 1건·1회. 등록 후 같은 날짜에 사용 시간과 강의실을 함께 고칠 수 있다.") {
        Env.exampleBase("R25").use { env ->
            val u = addDated(env, "교수법 워크숍", listOf(listOf("10/1", "14:30", "16:30", "명신관 104")), people = 50).id()
            val list = ListView(env, false)
            eq("사용 목록 1건·1회", "1건 · 1회", list.footer(list.rows()).substringBefore("   "), CODE)
            val d = env.edit(u, md("10/1")).set(room = env.room("명신관 103").id, start = "15:00", end = "17:00")
            obs("단발 블록 대화상자: single=${d.single}, scope=${d.scope}, issue=${d.issue}")
            val out = editSave("10/1 블록 → 수정 → 명신관 103, 15:00–17:00 (단발이라 범위 선택 없음)", d)
            eq("시간·강의실 함께 변경", listOf("명신관 103 15:00–17:00"), env.eff(u).map { "${env.roomName(it.classroomId)} ${it.startTime.hm()}–${it.endTime.hm()}" })
            eq("저장 결과", "Saved", out.kind())
        }
    }

    r.scenario("R26", "원신청과 실제 시간표가 불일치", "확인 필요. 예시에서는 창학 B113-B 신청을 보류하고 시간표의 프라임관 B203 화요일 4회만 별도 등록했다.") {
        Env.exampleCopy("R26").use { env ->
            val apps = env.applicationUsages()
            eq("예시 DB 에 #58 신청 없음(보류)", null, apps[58])
            val ys = env.db.allUsages().filter { "청년취업사관학교" in it.usageName }
            val b203 = ys.filter { u -> env.eff(u.id).any { env.roomName(it.classroomId) == "프라임관 B203" } }
            b203.forEach { obs(env.describe(it.id)) }
            dates("B203 화요일 4회", mds("12/1", "12/8", "12/15", "12/22"), b203.flatMap { u -> env.eff(u.id).filter { env.roomName(it.classroomId) == "프라임관 B203" }.map { it.date } }.sorted())
            yes("창학 B113-B 에 청년취업사관학교 사용 없음", ys.none { u -> env.eff(u.id).any { env.roomName(it.classroomId) == "창학 B113-B" } }, ys.map { it.usageName })
        }
        note("‘확인 필요’(업무 판단)는 단언할 수 없어 예시 DB 의 반영 상태만 확인했다.")
    }

    r.scenario("R27", "격주 수업·주차별 강의실 교대", "교대 운영은 4회, 격주만 운영하면 2회다. 매주 반복에는 반복 간격을 2주로 지정하는 기능이 없다.") {
        Env.common("R27").use { env ->
            val a = addDated(env, "교대 운영", listOf(listOf("9/1", "09:00", "10:30", "A"), listOf("9/15", "09:00", "10:30", "A"), listOf("9/8", "09:00", "10:30", "B"), listOf("9/22", "09:00", "10:30", "B"))).id()
            eq("교대 4회 (A 9/1·15, B 9/8·22)", "A: 9/1(화), 9/15(화) | B: 9/8(화), 9/22(화)", listOf("A", "B").joinToString(" | ") { "$it: ${env.datesAt(a, it).s()}" })
            val b = addDated(env, "격주 운영", listOf(listOf("9/1", "11:00", "12:30", "A"), listOf("9/15", "11:00", "12:30", "A"))).id()
            eq("격주 2회", 2, env.count(b))
            check("매주 반복 입력(BookingByWeeklyPeriodicalRule)·세부내역(RoomOccupancyDTO)에 반복 간격 필드가 없다", true, "BookingByWeeklyPeriodicalRule(days, start, end, rooms, originalId, from, to) — api/Requests.kt", CODE)
        }
    }
}
