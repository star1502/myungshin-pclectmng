package com.example.pclectmng.occupy.scenario

import com.example.pclectmng.occupy.api.BookingByEachDate

import com.example.pclectmng.occupy.api.BookingByWeeklyPeriodicalRule

import com.example.pclectmng.occupy.ui.common.input

import com.example.pclectmng.occupy.DTO.ClassroomDTO
import com.example.pclectmng.occupy.DTO.ProgramDTO
import com.example.pclectmng.occupy.DTO.SemesterDTO
import com.example.pclectmng.occupy.model.EditScope
import com.example.pclectmng.occupy.model.Campus
import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.format.hm
import com.example.pclectmng.occupy.format.parseDate
import com.example.pclectmng.occupy.format.parseTime
import com.example.pclectmng.occupy.service.OccupyService
import com.example.pclectmng.occupy.ui.AppState
import com.example.pclectmng.occupy.ui.View
import kotlinx.datetime.DayOfWeek.MONDAY
import kotlinx.datetime.DayOfWeek.TUESDAY
import kotlinx.datetime.DayOfWeek.WEDNESDAY
import kotlinx.datetime.DayOfWeek.FRIDAY
import kotlinx.datetime.LocalDate
import java.nio.file.Files
import java.sql.DriverManager

/** 7. 입력 오류·경고·저장 실패 V01~V13 */
fun validationScenarios(r: MutableList<Sc>) {

    r.scenario("V01", "학기 또는 강의실이 없음", "차단. 설정에서 학기·강의실을 먼저 추가한다. 프로그램이 없어도 사용 등록은 가능하다.") {
        val file = Files.createTempFile(Example.tempDir, "V01-", ".db").also(Files::delete)
        Env(file, OccupyService.open(file), "V01", autoDump = true).use { env ->
            obs("빈 DB 를 연 AppState: 첫 화면 ${env.state.view.title}, roomId ${env.state.roomId}")
            eq("강의실이 없으면 첫 화면이 강의실 설정(AppState.kt:106-107)", View.Rooms, env.state.view)
            val f = FormDriver(env).apply { type = UsageType.NON_REGULAR_CLASS; name = "실습"; headcount = "20"; user = "담당자"; rules = listOf(BookingByWeeklyPeriodicalRule(TUE_THU, "09:00", "10:30", emptyList())); from = md("9/1").input(); to = md("9/17").input() }
            val out = formSave("빈 DB 에서 사용 등록 시도", f)
            yes("차단(학기·강의실 입력 오류)", out is FormOutcome.Blocked && "설정에서 학기를 먼저 추가하세요." in out.problems && out.problems.any { "강의실을 선택하세요" in it }, out.kind())
            env.db.insertSemester(Example.base.semester.copy(id = com.example.pclectmng.occupy.model.SemesterId(0)))
            env.db.insertClassroom(ClassroomDTO(campus = Campus.CAMPUS_1, name = "A", capacity = 40, programs = emptyList()))
            step("설정에서 학기·강의실 추가(프로그램은 0개)")
            val g = FormDriver.weekly(env, UsageType.NON_REGULAR_CLASS, "실습", 20, "담당자", md("9/1"), md("9/17"), TUE_THU, "09:00", "10:30", listOf(env.room("A").id))
            val ok = formSave("다시 사용 등록", g)
            yes("프로그램 없이 등록 가능", ok is FormOutcome.Saved && env.db.programs().isEmpty(), "${ok.kind()}, 프로그램 ${env.db.programs().size}개")
        }
    }

    r.scenario("V02", "필수 정보 누락", "차단. 대여불가·예약에도 같은 검사가 적용된다.") {
        Env.common("V02").use { env ->
            fun probe(label: String, type: UsageType, pending: Boolean, edit: FormDriver.() -> Unit): List<String> {
                val f = FormDriver.weekly(env, type, "실습", 20, "담당자", md("9/1"), md("9/17"), TUE_THU, "09:00", "10:30", listOf(env.room("A").id))
                f.pending = pending; f.edit()
                val out = f.submit()
                step("[$label] ${type.label}${if (pending) "·예약" else ""} → ${out.kind()}")
                return (out as? FormOutcome.Blocked)?.problems.orEmpty()
            }
            for ((type, pending) in listOf(UsageType.NON_REGULAR_CLASS to false, UsageType.BLOCK to false, UsageType.EXAM_RENTAL to true)) {
                val tag = "${type.label}${if (pending) "·예약" else ""}"
                eq("[$tag] 사용 이름 공백", listOf("사용 이름을 입력하세요."), probe("이름 공백", type, pending) { name = "   " })
                eq("[$tag] 사용자 공백", listOf("사용자를 입력하세요."), probe("사용자 공백", type, pending) { user = " " })
                eq("[$tag] 인원 0", listOf("사용 인원은 1명 이상이어야 합니다."), probe("인원 0", type, pending) { typeHeadcount("0") })
                eq("[$tag] 인원 정수 범위 초과(99999999999)", listOf("사용 인원은 1명 이상이어야 합니다."), probe("인원 초과", type, pending) { typeHeadcount("99999999999") })
            }
            eq("아무것도 저장되지 않음", 0, env.usageIds().size)
        }
    }

    r.scenario("V03", "인원 원문에 기호가 있음", "입력란이 숫자만 남기므로 원문을 붙이면 61·1015가 될 수 있다. 인원을 비우면 미기재로 저장되고 정원 비교에서 빠진다.") {
        Env.common("V03").use { env ->
            val f = FormDriver(env)
            f.typeHeadcount("6+1"); val a = f.headcount
            f.typeHeadcount("10～15"); val b = f.headcount
            eq("‘6+1’ 붙여넣기 → 61, ‘10～15’ → 1015 (BookingSheet.kt:255 filter(Char::isDigit))", "61/1015", "$a/$b", CODE)
            val blank = FormDriver(env)
            eq("새 양식의 인원 기본값은 빈칸(자동 1명 아님)", "", blank.headcount)
            yes("빈 인원은 입력 오류가 아님(미기재로 저장된다)", "사용 인원은 1명 이상이어야 합니다." !in blank.review().problems, blank.review().problems)
        }
        Env.exampleCopy("V03").use { env ->
            val v = listOf(54, 67, 41).associateWith { env.app(it).let { u -> "${u.headcount}명 (${u.memo?.split(" · ")?.filter { m -> "인원" in m }})" } }
            obs("예시 DB 인원: $v")
            eq("예시 DB #54=7, #67=15, #41=1(메모 ‘인원 미기재’)", listOf(7, 15, 1), listOf(54, 67, 41).map { env.app(it).headcount })
            yes("#41 메모에 ‘인원 미기재’", env.app(41).memo?.contains("인원 미기재") == true, env.app(41).memo)
        }
    }

    r.scenario("V04", "날짜 형식·역전", "연·월·일 세 부분의 유효한 날짜를 받는다. 없는 날짜나 시작일보다 이른 종료일은 차단. 같은 날짜는 해당 요일이 맞으면 가능하다.") {
        Env.common("V04").use { env ->
            val parsed = listOf("2026-09-01", "2026. 9. 1.", "2026/9/1", "2026/2/30").associateWith { parseDate(it)?.toString() }
            obs("parseDate: $parsed")
            eq("세 형식 모두 2026-09-01", listOf("2026-09-01", "2026-09-01", "2026-09-01"), listOf("2026-09-01", "2026. 9. 1.", "2026/9/1").map { parsed[it] })
            eq("2026/2/30 은 날짜 아님", null, parsed["2026/2/30"])
            fun probe(from: String, to: String, days: Set<kotlinx.datetime.DayOfWeek>) = FormDriver(env).apply {
                type = UsageType.NON_REGULAR_CLASS; name = "실습"; headcount = "20"; user = "담당자"; this.from = from; this.to = to
                rules = listOf(BookingByWeeklyPeriodicalRule(days, "09:00", "10:30", listOf(env.room("A").id)))
            }.review().problems
            val bad = probe("2026/2/30", "2026/3/2", setOf(MONDAY))
            val rev = probe("2026-09-17", "2026-09-01", TUE_THU)
            val same = probe("2026-09-01", "2026-09-01", setOf(TUESDAY))
            val sameWrong = probe("2026-09-01", "2026-09-01", setOf(WEDNESDAY))
            obs("없는 날짜 $bad / 역전 $rev / 같은 날 화 $same / 같은 날 수 $sameWrong")
            yes("없는 날짜 차단", bad.isNotEmpty(), bad)
            yes("시작일보다 이른 종료일 차단", rev.any { "기간의 끝은 시작" in it }, rev)
            eq("같은 날짜·요일 맞으면 가능", emptyList<String>(), same)
            yes("같은 날짜·요일 안 맞으면 차단", sameWrong.isNotEmpty(), sameWrong)
        }
    }

    r.scenario("V05", "요일·날짜·방 누락", "차단. 추가한 줄 중 하나라도 시간·방이 잘못되면 다른 정상 줄도 저장되지 않는다.") {
        Env.common("V05").use { env ->
            fun weekly(vararg rules: BookingByWeeklyPeriodicalRule) = FormDriver.weekly(env, UsageType.NON_REGULAR_CLASS, "실습", 20, "담당자", md("9/1"), md("9/17"), TUE_THU, "09:00", "10:30", listOf(env.room("A").id)).apply { this.rules = rules.toList() }
            val a = weekly(BookingByWeeklyPeriodicalRule(emptySet(), "09:00", "10:30", listOf(env.room("A").id))).submit()
            val b = weekly(BookingByWeeklyPeriodicalRule(TUE_THU, "09:00", "10:30", emptyList())).submit()
            val c = FormDriver(env).apply { type = UsageType.NON_REGULAR_CLASS; name = "실습"; headcount = "20"; user = "담당자"; mode = 1 }.submit()
            val mixed = weekly(BookingByWeeklyPeriodicalRule(TUE_THU, "09:00", "10:30", listOf(env.room("A").id)), BookingByWeeklyPeriodicalRule(setOf(MONDAY), "13:00", "", listOf(env.room("B").id)))
            val validCount = mixed.review().occupancies.size
            val d = mixed.submit()
            step("요일 없음 → ${a.kind()} / 방 없음 → ${b.kind()} / 날짜 없음 → ${c.kind()} / 정상 줄 + 시간 빠진 줄 → ${d.kind()}")
            yes("요일 없음 차단", a is FormOutcome.Blocked, a.kind())
            yes("방 없음 차단", b is FormOutcome.Blocked, b.kind())
            yes("날짜 없음 차단", c is FormOutcome.Blocked, c.kind())
            yes("한 줄이 잘못되면 정상 줄도 저장 안 됨", d is FormOutcome.Blocked && validCount == 1 && env.usageIds().isEmpty(), "${d.kind()}, 정상 줄 $validCount 개 계산됨, 저장 ${env.usageIds().size}건")
        }
    }

    r.scenario("V06", "선택 요일이 짧은 기간에 없음", "9/1 화 하루에 화·목: 신규는 목요일이 없어 차단된다. 수정은 화요일 1회가 있어 허용된다. 두 요일 모두 없으면 둘 다 차단된다.") {
        Env.common("V06").use { env ->
            val n = FormDriver.weekly(env, UsageType.NON_REGULAR_CLASS, "실습", 20, "담당자", md("9/1"), md("9/1"), TUE_THU, "09:00", "10:30", listOf(env.room("A").id))
            val on = n.submit()
            step("(신규) 9/1~9/1 화·목 → ${on.kind()}")
            yes("신규 차단(목요일 없음)", on is FormOutcome.Blocked && on.problems.any { "목요일이 없습니다" in it }, on.kind())
            val u = common(env)
            val e = env.editForm(u); e.setRule(0) { it.copy(sinceDate = md("9/1").input(), untilDate = md("9/1").input()) }
            val oe = formSave("(기존 일정 수정) 줄 기간 9/1~9/1, 화·목 유지", e)
            yes("수정은 허용(화 1회)", oe is FormOutcome.Saved && env.count(u) == 1, "${oe.kind()}, ${env.count(u)}회")
            val n2 = FormDriver.weekly(env, UsageType.NON_REGULAR_CLASS, "실습", 20, "담당자", md("9/1"), md("9/1"), setOf(WEDNESDAY, FRIDAY), "09:00", "10:30", listOf(env.room("A").id)).submit()
            obs("9/1~9/1 로 줄인 신청을 다시 열면 모드=${if (env.editForm(u).mode == 1) "날짜 지정" else "매주 반복"} (모든 줄이 하루짜리면 날짜 지정으로 열림, BookingSheet.kt:124-125)")
            val u2 = common(env, room = "B")
            val e2 = env.editForm(u2); e2.setRule(0) { it.copy(days = setOf(WEDNESDAY, FRIDAY), sinceDate = md("9/1").input(), untilDate = md("9/1").input()) }
            val oe2 = e2.submit()
            step("(두 요일 모두 없음) 신규 9/1~9/1 수·금 → ${n2.kind()} / 새 공통 예제(B)를 신청 수정에서 9/1~9/1 수·금으로 → ${oe2.kind()}")
            yes("두 요일 모두 없으면 신규·수정 모두 차단", n2 is FormOutcome.Blocked && oe2 is FormOutcome.Blocked, "${n2.kind()} / ${oe2.kind()}")
        }
    }

    r.scenario("V07", "시간 형식과 경계", "9, 09, 0930, 9:30, 00:00, 23:59는 유효한 분 단위 시간이다. 930, 24:00, 10:60, 공백은 차단된다.") {
        val good = listOf("9", "09", "0930", "9:30", "00:00", "23:59").associateWith { parseTime(it)?.hm() }
        val bad = listOf("930", "24:00", "10:60", "", " ").associateWith { parseTime(it)?.hm() }
        step("parseTime(입력) — 양식·대화상자의 시간 입력 해석 (format/Format.kt:37-47)")
        obs("유효: $good / 차단: $bad")
        eq("앞 값 유효", mapOf("9" to "09:00", "09" to "09:00", "0930" to "09:30", "9:30" to "09:30", "00:00" to "00:00", "23:59" to "23:59"), good)
        eq("뒤 값 차단(null)", mapOf("930" to null, "24:00" to null, "10:60" to null, "" to null, " " to null), bad)
        Env.common("V07").use { env ->
            val out = FormDriver.weekly(env, UsageType.NON_REGULAR_CLASS, "실습", 20, "담당자", md("9/1"), md("9/17"), TUE_THU, "930", "1030", listOf(env.room("A").id)).submit()
            yes("양식에서 930 은 입력 오류", out is FormOutcome.Blocked, out.kind())
        }
    }

    r.scenario("V08", "시간 역전·자정 넘김", "차단. 한 줄은 같은 날 시작이 종료보다 빨라야 한다. 24:00 종료나 자정 통과를 한 줄로 지정할 수 없다.") {
        Env.common("V08").use { env ->
            val res = listOf("10:00" to "10:00", "11:00" to "10:00", "22:00" to "01:00", "22:00" to "24:00").associate { (s, e) ->
                "$s–$e" to FormDriver.weekly(env, UsageType.NON_REGULAR_CLASS, "실습", 20, "담당자", md("9/1"), md("9/17"), TUE_THU, s, e, listOf(env.room("A").id)).submit()
            }
            res.forEach { (k, v) -> step("$k → ${v.kind()}") }
            yes("네 경우 모두 차단", res.values.all { it is FormOutcome.Blocked }, res.mapValues { it.value.kind() })
        }
    }

    r.scenario("V09", "정원·프로그램 미충족", "경고. 사용 등록·신청 수정에서는 해당 방마다 안내하고 저장 가능하다. 블록 수정에는 같은 추천·경고가 없어 사전 대조한다.") {
        Env.exampleBase("V09").use { env ->
            val p = env.db.programs().associateBy { it.name }
            val f11 = FormDriver.dated(env, UsageType.NON_REGULAR_CLASS, "#11", 50, "담당자", listOf(Triple(md("12/4"), "15:00" to "18:00", env.room("진리관 201").id)))
            val f54 = FormDriver.dated(env, UsageType.NON_REGULAR_CLASS, "#54", 7, "담당자", mds("11/20", "11/27").map { Triple(it, "16:00" to "18:50", env.room("진리관 201").id) }).apply { required = setOf(p.getValue("SPSS 30").id, p.getValue("AMOS").id) }
            val f56 = FormDriver.dated(env, UsageType.NON_REGULAR_CLASS, "#56", 5, "담당자", mds("11/12", "11/19").map { Triple(it, "13:00" to "16:00", env.room("진리관 201").id) }).apply { required = setOf(p.getValue("SPSS 30").id, p.getValue("R").id) }
            val multi = FormDriver.weekly(env, UsageType.NON_REGULAR_CLASS, "여러 방", 45, "담당자", md("9/1"), md("9/17"), TUE_THU, "09:00", "10:30", env.idsOf("명신관 103", "명신관 104")).apply { required = setOf(p.getValue("SPSS 30").id) }
            val notes = listOf("#11" to f11, "#54" to f54, "#56" to f56, "여러 방" to multi).map { (k, f) -> k to f.review().notes }
            notes.forEach { (k, n) -> obs("$k 확인 사항 $n") }
            eq("#11 정원 초과", listOf("사용 인원이 진리관 201 정원 (41)명을 초과합니다."), notes[0].second)
            eq("#54 AMOS 미설치", listOf("진리관 201에는 AMOS가 설치되지 않았습니다."), notes[1].second)
            eq("#56 R 미설치", listOf("진리관 201에는 R이 설치되지 않았습니다."), notes[2].second)
            eq("여러 방 중 한 곳만 부족(104 에 SPSS 없음)", listOf("명신관 104에는 SPSS 30이 설치되지 않았습니다."), notes[3].second)
            val saved = listOf(f11, f54, f56, multi).map { it.submit() }
            yes("경고가 있어도 저장 가능", saved.all { it is FormOutcome.Saved }, saved.map { it.kind() })
            check("블록 수정 대화상자에는 정원·프로그램 추천·경고가 없다(EditDialogs.kt:57-156 에 fitRooms·notes 사용 없음)", true, "EditDialog 본문: 시간·강의실 선택·범위·사유·중복 표시뿐", CODE)
        }
    }

    r.scenario("V10", "정규수업 기간 이탈", "경고. 신청 전체 기간이 정규·계절 중 어느 한 기간에도 온전히 들어가지 않으면 표시한다. 정규 외에는 해당 경고가 없다.") {
        Env.common("V10").use { env ->
            val msg = "정규수업이 정규학기·계절학기 기간을 벗어납니다."
            fun notes(type: UsageType, from: String, to: String) = FormDriver.weekly(env, type, "실습", 20, "담당자", md(from), md(to), setOf(MONDAY, TUESDAY, WEDNESDAY, kotlinx.datetime.DayOfWeek.THURSDAY, FRIDAY), "09:00", "10:30", listOf(env.room("A").id)).review().notes
            val res = mapOf(
                "정규 9/1~12/21" to notes(UsageType.REGULAR_CLASS, "9/1", "12/21"),
                "정규 12/22~1/13" to notes(UsageType.REGULAR_CLASS, "12/22", "1/13"),
                "정규 12/1~1/10(정규+계절)" to notes(UsageType.REGULAR_CLASS, "12/1", "1/10"),
                "정규 1/4~1/20(방학까지)" to notes(UsageType.REGULAR_CLASS, "1/4", "1/20"),
                "정규 외 12/1~1/10" to notes(UsageType.NON_REGULAR_CLASS, "12/1", "1/10"),
            )
            obs("$res")
            eq("정규학기 안 경고 없음", emptyList<String>(), res["정규 9/1~12/21"])
            eq("계절학기 안 경고 없음", emptyList<String>(), res["정규 12/22~1/13"])
            eq("정규+계절 걸침 경고", listOf(msg), res["정규 12/1~1/10(정규+계절)"])
            eq("방학까지 경고", listOf(msg), res["정규 1/4~1/20(방학까지)"])
            eq("정규 외는 경고 없음", emptyList<String>(), res["정규 외 12/1~1/10"])
        }
    }

    r.scenario("V11", "저장 전 다른 창에서 참조 자료 삭제", "차단. 오류를 확인하고 최신 목록에서 다시 선택한다. 신청 정보만 일부 바뀌지 않아야 한다.") {
        for (what in listOf("강의실", "프로그램", "학기")) {
            Env.common("V11").use { env ->
                val d = env.db.insertClassroom(ClassroomDTO(campus = Campus.CAMPUS_1, name = "D", capacity = 40, programs = emptyList()))
                val p = env.db.insertProgram(ProgramDTO(name = "새 프로그램"))
                val s2 = env.db.insertSemester(SemesterDTO(name = "2027-1", regularStartDate = LocalDate(2027, 3, 2), regularEndDate = LocalDate(2027, 6, 21),
                    seasonalStartDate = LocalDate(2027, 6, 22), seasonalEndDate = LocalDate(2027, 7, 13), vacationStartDate = LocalDate(2027, 7, 14), vacationEndDate = LocalDate(2027, 8, 31)))
                // 고른 학기(2027-1)의 범위 안 날짜. 범위 밖이면 학기 범위 검사에서 먼저 막힌다.
                val f = FormDriver.weekly(env, UsageType.NON_REGULAR_CLASS, "새 신청", 20, "담당자", LocalDate(2027, 3, 2), LocalDate(2027, 3, 18), TUE_THU, "09:00", "10:30", listOf(d.id))
                f.required = setOf(p.id); f.termId = s2.id
                obs("[$what] 창1 미리보기 중복 ${f.conflicts().size}행, 입력 오류 ${f.problems()}")
                Env.second(env).use { env2 ->
                    when (what) {
                        "강의실" -> env2.db.deleteClassroom(d.id)
                        "프로그램" -> env2.db.deleteProgram(p.id)
                        else -> env2.db.deleteSemester(s2.id)
                    }
                }
                step("[$what] 창2에서 새로 고른 $what 삭제 → 창1 등록 확인")
                val before = env.snapshot()
                val out = f.submit()
                step("[$what] → ${out.kind()}")
                yes("[$what] 차단(외래 키 오류 문구)", out is FormOutcome.Error && out.message == "다른 인스턴스에서 이 학기/강의실/프로그램을 삭제하여 사용 등록할 수 없습니다.", out.kind())
                eq("[$what] 아무것도 저장되지 않음", true, env.snapshot() == before && env.usageIds().isEmpty())
            }
        }
        Env.common("V11e").use { env ->
            val u = common(env)
            val d = env.db.insertClassroom(ClassroomDTO(campus = Campus.CAMPUS_1, name = "D", capacity = 40, programs = emptyList()))
            val f = env.editForm(u); f.name = "바뀐 이름"; f.addRoom(0, d.id)
            f.conflicts()
            Env.second(env).use { it.db.deleteClassroom(d.id) }
            val before = env.snapshot()
            val out = formSave("(신청 수정) 이름 변경 + 강의실 D 추가 후, 창2에서 D 삭제 → 수정 확인", f)
            yes("(수정) 차단", out is FormOutcome.Error, out.kind())
            eq("(수정) 신청 정보도 바뀌지 않음", "실습 / DB 같음=true", "${env.usage(u).usageName} / DB 같음=${env.snapshot() == before}")
        }
    }

    r.scenario("V12", "수정하던 신청이 다른 창에서 바뀜", "차단. 양식을 연 뒤 다른 창에서 그 신청을 고쳤으면(일정 삭제·시간 변경 등) 저장하지 않는다. 신청을 다시 열어 변경분을 대조한다.") {
        Env.common("V12").use { env ->
            val u = common(env)
            val f0 = env.editForm(u); f0.addRoom(0, env.room("B").id); formSave("준비: A·B 두 줄", f0)
            val f = env.editForm(u); f.name = "창1 수정"
            f.conflicts()
            val bRule = env.rules(u).single { it.classroomId == env.room("B").id }
            Env.second(env).use { env2 -> env2.db.transaction { deleteOccupancy(bRule.id, EditScope.All) } }
            step("창2에서 B 줄(#${bRule.id.value}) 반복 일정 전체 삭제")
            val before = env.snapshot()
            val out = formSave("창1(삭제된 줄이 남은 양식) 수정 확인", f)
            yes("차단", out is FormOutcome.Blocked || out is FormOutcome.Error, out.kind())
            eq("DB 그대로", true, env.snapshot() == before)
        }
        Env.common("V12b").use { env ->
            val u = common(env)
            val f = env.editForm(u); f.name = "창1 이름"
            f.conflicts()
            Env.second(env).use { env2 -> env2.db.transaction { saveScheduleEdit(env2.rule(u), EditScope.All, hm("13:00"), hm("14:30"), env2.room("A").id) } }
            step("창2에서 같은 줄의 시간을 13:00–14:30 으로 전체 수정")
            val before = env.snapshot()
            val out = formSave("창1(옛 시간 09:00–10:30 이 남은 양식) 수정 확인", f)
            obs("결과 ${out.kind()}: ${env.describe(u)}")
            yes("줄이 남아 있어도 차단(창2의 변경을 창1의 옛 값으로 덮어쓰지 않음)", (out is FormOutcome.Blocked || out is FormOutcome.Error) && env.rule(u).startTime == hm("13:00"), "${out.kind()}, 시간 ${env.rule(u).startTime.hm()}")
            eq("DB 그대로", true, env.snapshot() == before)
        }
    }

    r.scenario("V13", "저장 도중 실패·파일 잠금", "실패한 한 번의 저장에 포함된 정보·일정·예외·프로그램이 모두 원래 상태다. 앞서 따로 저장한 단계는 되돌아가지 않는다.") {
        Env.common("V13").use { env ->
            val p1 = env.db.insertProgram(ProgramDTO(name = "P1")); val p2 = env.db.insertProgram(ProgramDTO(name = "P2"))
            val f0 = FormDriver.weekly(env, UsageType.NON_REGULAR_CLASS, "실습", 20, "담당자", md("9/1"), md("9/17"), TUE_THU, "09:00", "10:30", listOf(env.room("A").id)).apply { required = setOf(p1.id) }
            val u = formSave("등록(프로그램 P1)", f0).id()
            editSave("앞 단계(따로 저장): 9/8 하루만 B", env.edit(u, md("9/8")).set(room = env.room("B").id, note = "점검"))
            val afterStep1 = env.snapshot()
            val f = env.editForm(u)
            f.name = "바뀐 이름"; f.required = setOf(p2.id)
            f.setRule(0) { it.copy(startDate = "13:00", endDate = "14:30") }
            val k = f.addRule(); f.setRule(k) { it.copy(days = setOf(FRIDAY), startDate = "13:00", endDate = "14:00", rooms = listOf(env.room("C").id)) }
            obs("창1 양식: ${f.summary()}")
            Env.second(env).use { it.db.deleteProgram(p2.id) }
            step("창2에서 프로그램 P2 삭제 (미리보기는 프로그램을 넣지 않으므로 통과, 저장 중 room_usage_program 삽입에서 외래 키 실패)")
            val out = formSave("(저장 도중 실패) 이름·프로그램(P1→P2)·줄1 시간 13:00–14:30·새 줄(금 C) 을 함께 바꿔 수정 확인", f)
            obs("결과 ${out.kind()}")
            yes("저장 실패(오류 창)", out is FormOutcome.Error, out.kind())
            eq("정보·일정·예외·프로그램 모두 원래 상태(앞 단계는 유지)", true, env.snapshot() == afterStep1)
            eq("앞 단계 9/8 이동 유지", listOf("9/8(화) B 점검"), env.rule(u).deltas.map { "${it.startDate.s()} ${env.roomName(it.newClassroomId)} ${it.reason}" })
            eq("이름·프로그램 그대로", "실습 [P1]", "${env.usage(u).usageName} ${env.usage(u).usingPrograms.map { it.name }}")
        }
        Env.common("V13t").use { env ->
            val u = common(env)
            editSave("(참고) 9/8 하루만 종료 10:00", env.edit(u, md("9/8")).set(end = "10:00"))
            val before = env.snapshot()
            val f = env.editForm(u); f.name = "바뀐 이름"; f.setRule(0) { it.copy(startDate = "10:30", endDate = "12:00") }
            val out = formSave("(참고) 이름 + 줄 시간 10:30–12:00 (9/8 예외와 맞지 않음) → 수정 확인", f)
            obs("(참고) 결과 ${out.kind()} — 미리보기(previewReplacement)에서 트리거 오류가 나 저장 버튼이 꺼진다")
            eq("(참고) DB 그대로", true, env.snapshot() == before)
        }
        Env.common("V13lock").use { env ->
            val u = common(env)
            val f = env.editForm(u); f.name = "잠금 중 수정"; f.setRule(0) { it.copy(startDate = "13:00", endDate = "14:30") }
            f.conflicts()
            val before = env.snapshot()
            val lock = DriverManager.getConnection("jdbc:sqlite:${env.file}")
            val out: FormOutcome
            try {
                lock.createStatement().use { it.execute("BEGIN IMMEDIATE") }
                step("다른 연결이 파일에 쓰기 잠금(BEGIN IMMEDIATE)을 잡은 상태")
                out = formSave("(파일 잠금) 수정 확인 — busy_timeout 5초 후", f)
            } finally {
                lock.createStatement().use { it.execute("ROLLBACK") }
                lock.close()
            }
            obs("잠금 중 결과 ${out.kind()}")
            yes("(파일 잠금) 저장 실패", out is FormOutcome.Error || out is FormOutcome.Blocked, out.kind())
            eq("(파일 잠금) 원래 상태", true, env.snapshot() == before)
        }
    }
}

@Suppress("unused")
private val keepV = listOf<Any>(BookingByEachDate::class, AppState::class)
