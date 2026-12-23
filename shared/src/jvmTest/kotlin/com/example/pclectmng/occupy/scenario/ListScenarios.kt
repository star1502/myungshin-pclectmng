package com.example.pclectmng.occupy.scenario



import com.example.pclectmng.occupy.ui.edit.CancelOption
import com.example.pclectmng.occupy.api.EditRange
import com.example.pclectmng.occupy.DTO.ProgramDTO
import com.example.pclectmng.occupy.model.UsageType
import com.example.pclectmng.occupy.format.hm
import com.example.pclectmng.occupy.model.Kind
import com.example.pclectmng.occupy.export.cellText
import com.example.pclectmng.occupy.export.writeUsageWorkbook
import com.example.pclectmng.occupy.ui.week.loadMonth
import kotlinx.datetime.DayOfWeek.FRIDAY
import kotlinx.datetime.DayOfWeek.THURSDAY
import kotlinx.datetime.DayOfWeek.TUESDAY
import kotlinx.datetime.DayOfWeek.WEDNESDAY
import kotlinx.datetime.LocalDate
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.nio.file.Files

/** 8. 저장 후 목록·시간표에서 확인 L01~L10 */
fun listScenarios(r: MutableList<Sc>) {

    r.scenario("L01", "저장 직후 보이지 않는 신청", "현재 유형에 맞는 한 행을 찾는다. 메모 속 신청서 번호·연락처·프로그램은 목록 검색 대상이 아니다.") {
        Env.common("L01").use { env ->
            val spss = env.db.insertProgram(ProgramDTO(name = "SPSS"))
            val f = FormDriver.weekly(env, UsageType.EXAM_RENTAL, "데이터베이스설계 중간고사", 20, "박지현", md("9/1"), md("9/17"), TUE_THU, "09:00", "10:30", listOf(env.room("A").id))
            f.dept = "컴퓨터과학전공"; f.contact = "7101234"; f.memo = "신청서 #99"; f.required = setOf(spss.id)
            val u = formSave("시험 대여 등록(부서·연락처·메모·프로그램 포함)", f).id()
            val classes = ListView(env, true)
            val list = ListView(env, false)
            eq("수업 목록에는 없음, 사용 목록에 있음(유형에 맞는 목록)", "0/1", "${classes.rows().size}/${list.rows().size}", CODE)
            eq("10월 월별 조회에는 없음, 9월에는 있음", "0/1", "${ListView(env, false, LocalDate(2026, 10, 1)).rows().size}/${ListView(env, false, LocalDate(2026, 9, 1)).rows().size}", CODE)
            eq("다른 유형 필터(정규 외)면 안 보이다가 필터 지우기로 보임", "0/1", "${list.rows(kinds = setOf(Kind.NonRegular)).size}/${list.rows().size}", CODE)
            val found = listOf("데이터베이스", "박지현", "컴퓨터과학", "A").associateWith { q -> list.rows(query = q).map { it.usage.id } == listOf(u) }
            val notFound = listOf("#99", "7101234", "SPSS").associateWith { q -> list.rows(query = q).isEmpty() }
            obs("검색됨 $found / 검색 안 됨 $notFound")
            yes("이름·사용자·부서·강의실로 검색", found.values.all { it }, found, CODE)
            yes("메모 속 신청서 번호·연락처·프로그램은 검색 안 됨", notFound.values.all { it }, notFound, CODE)
        }
    }

    r.scenario("L02", "일시 이동 검색", "양쪽 이름으로 같은 신청을 찾을 수 있다. 실제 9/8 점유는 B만이다. 시간만 바꾼 건도 이 필터에 포함된다.") {
        Env.common("L02").use { env ->
            val u = common(env)
            editSave("M01: 9/8 하루만 B", env.edit(u, md("9/8")).set(room = env.room("B").id, note = "PC 점검"))
            val t = common(env, room = "C", name = "시간 변경 실습")
            editSave("다른 신청 9/10 하루만 10:00–11:30 (시간만)", env.edit(t, md("9/10")).set(start = "10:00", end = "11:30"))
            val list = ListView(env, false)
            val a = list.rows(onlyMoved = true, query = "A").map { it.usage.id }
            val b = list.rows(onlyMoved = true, query = "B").map { it.usage.id }
            obs("일시 변경만 + ‘A’ → $a, + ‘B’ → $b, 일시 변경만 전체 ${list.rows(onlyMoved = true).map { it.usage.usageName }}")
            yes("원래 방(A)·이동한 방(B) 이름으로 모두 찾음", a == listOf(u) && b == listOf(u), "A→$a, B→$b", CODE)
            eq("실제 9/8 점유는 B 만", listOf("B"), env.eff(u, md("9/8"), md("9/8")).map { env.roomName(it.classroomId) })
            yes("시간만 바꾼 건도 ‘일시 변경만’에 포함", list.rows(onlyMoved = true).any { it.usage.id == t }, list.rows(onlyMoved = true).map { it.usage.usageName }, CODE)
        }
    }

    r.scenario("L03", "영구 이전·기간 분리·휴강 구분", "다른 일시 변경이 없다면 세 경우 모두 ‘일시 변경만’에서 제외된다. 기간이 나뉜 일정은 상세에서 각 구간을 확인한다.") {
        val res = mutableMapOf<String, Int>()
        Env.common("L03a").use { env ->
            val u = common(env)
            editSave("M05: 9/8부터 B", env.edit(u, md("9/8")).set(scope = EditRange.FROM, effective = md("9/8"), room = env.room("B").id))
            res["M05"] = ListView(env, false).rows(onlyMoved = true).size
            obs("M05 후 상세의 ‘반복’ 줄(Peek.kt:166-172): " + env.rules(u).joinToString(" / ") { "${env.roomName(it.classroomId)} ${it.startDate.s()}~${it.endDate.s()}" })
        }
        Env.common("L03b").use { env ->
            val u = common(env)
            editSave("M08: 전체 B", env.edit(u, md("9/10")).set(scope = EditRange.ALL, room = env.room("B").id))
            res["M08"] = ListView(env, false).rows(onlyMoved = true).size
        }
        Env.common("L03c").use { env ->
            val u = common(env)
            env.deleteBlock(u, md("9/8"), CancelOption.ONLY).let { (d, ok) -> step("S04: ${d.callText()} → $ok") }
            res["S04"] = ListView(env, false).rows(onlyMoved = true).size
        }
        eq("세 경우 모두 ‘일시 변경만’ 0건", mapOf("M05" to 0, "M08" to 0, "S04" to 0), res, CODE)
    }

    r.scenario("L04", "학기별과 월별 집계", "#37 학기별 1건·24회, 10월 6회, 11월 해당 행 없음, 12월 18회.") {
        Env.exampleCopy("L04").use { env ->
            val u = env.app(37).id
            val v = mapOf(
                "학기별" to ListView(env, false).row(u)?.count,
                "10월" to ListView(env, false, LocalDate(2026, 10, 1)).row(u)?.count,
                "11월" to ListView(env, false, LocalDate(2026, 11, 1)).row(u)?.count,
                "12월" to ListView(env, false, LocalDate(2026, 12, 1)).row(u)?.count,
            )
            eq("#37 학기별 24·10월 6·11월 없음·12월 18", mapOf("학기별" to 24, "10월" to 6, "11월" to null, "12월" to 18), v, CODE)
        }
    }

    r.scenario("L05", "횟수가 다른 이유", "양식은 기본 일정 횟수를 센다. 공통 예제 휴강 1회면 양식 6회, 목록·실제 사용 5회다.") {
        Env.common("L05").use { env ->
            val u = common(env)
            env.deleteBlock(u, md("9/8"), CancelOption.ONLY).let { (d, ok) -> step("9/8 이 날만 삭제: ${d.callText()} → $ok") }
            val form = env.editForm(u).review().total
            val list = ListView(env, false).row(u)?.count
            eq("신청 수정 ‘저장 전 확인’ 6회 (BookingCheck.total = 규칙 날짜 수)", 6, form)
            eq("목록 하단 5회", 5, list, CODE)
            eq("시간표 실제 사용 5회", 5, env.count(u))
        }
    }

    r.scenario("L06", "취소된 신청 기록", "취소 기록은 목록에 취소선으로 표시된다. 포함 조회의 횟수에 원 일정이 집계되어도 시간표는 점유하지 않는다.") {
        Env.exampleCopy("L06").use { env ->
            val u = env.app(21).id
            val list = ListView(env, false)
            val row = list.rows(onlyCanceled = true, query = "사회복지조사론").firstOrNull { it.usage.id == u }
            obs("‘취소된 사용 포함’ + ‘사회복지조사론’: ${list.rows(onlyCanceled = true, query = "사회복지조사론").map { "${it.usage.usageName}(${it.usage.id.value}) ${it.count}회 ${list.status(it)}" }}")
            yes("취소된 #21 행이 보이고 상태 ‘취소됨’", row != null && list.status(row) == "취소됨" && row.usage.isCanceled, row?.let { list.status(it) })
            yes("이름은 취소선(ListRowItem.kt:52)", row?.usage?.isCanceled == true, "isCanceled=${row?.usage?.isCanceled}", CODE)
            eq("포함 조회 횟수에 원 일정 1회 집계", 1, row?.count, CODE)
            eq("진리관 201 10/24 시간표는 비어 있음", "비어 있음", env.atText("진리관 201", md("10/24")))
        }
    }

    r.scenario("L07", "중복 필터와 경고 수", "목록의 ‘중복 N’은 무시하지 않은 서로 다른 일정 쌍 수다. 한 쌍이 6일 겹쳐도 그 쌍은 1건으로 센다.") {
        Env.common("L07").use { env ->
            val x = common(env)
            val y = addWeekly(env, "겹치는 실습", "A", "9/1", "9/17", TUE_THU, "10:00", "11:00", reason = "준비").id()
            env.db.suppressDuplicateOccupancies().forEach { env.db.unsuppressDuplicate(it.occupancyId1, it.occupancyId2) }
            val z = addDated(env, "무시한 상대", listOf(listOf("9/8", "09:30", "10:00", "A")), reason = "합반").id()
            val list = ListView(env, false)
            obs("중복 행 ${env.db.conflicts().size}, 상태: ${list.rows().map { "${it.usage.usageName} ${list.status(it)}" }}")
            eq("‘실습’ 상태 ‘중복 1’ (6일 겹친 한 쌍, 무시한 쌍 제외)", "중복 1", list.status(list.row(x)!!))
            eq("‘중복 있는 것만’", setOf(x, y), list.rows(onlyConflicts = true).map { it.usage.id }.toSet(), CODE)
            eq("겹친 날짜 수 6", 6, env.db.conflicts().count { setOf(it.usageId1, it.usageId2) == setOf(x, y) })
            obs("무시한 상대 ${env.describe(z)}")
        }
    }

    r.scenario("L08", "선택 뒤 필터 변경", "필터·검색으로 보이지 않게 된 행은 체크가 풀려 일괄 확정·처리 대상에서 빠진다. Excel 저장도 보이는 선택 행만 내보낸다.") {
        Env.common("L08").use { env ->
            val a = common(env, name = "alpha")
            val b = common(env, room = "B", name = "beta", pending = true)
            val list = ListView(env, false)
            val visible = list.rows(query = "alpha")
            val sel = list.selection(setOf(a, b), visible)
            obs("두 건 체크 후 ‘alpha’ 검색: 보이는 행 ${visible.map { it.usage.usageName }}, 필터 밖 ${sel.outside.size}건, 처리 대상 ${sel.selectedRows.map { it.usage.usageName }}, 확정 대상 ${sel.confirmable.map { it.usage.usageName }}, 내보낼 행 ${sel.visibleChecked.map { it.usage.usageName }}")
            eq("일괄 처리 대상은 보이는 alpha만(필터 밖 beta는 체크 해제)", listOf("alpha"), sel.selectedRows.map { it.usage.usageName })
            eq("일괄 확정 대상 없음(확정 전 예약 beta는 필터 밖)", emptyList<String>(), sel.confirmable.map { it.usage.usageName })
            val file = Files.createTempFile(Example.tempDir, "L08-", ".xlsx")
            writeUsageWorkbook(file, sel.visibleChecked.map { it.usage }, env.rooms(), env.db.semesters(), null, env.holidays())
            step("선택 막대 ‘내보내기’: writeUsageWorkbook(선택한 행 중 보이는 것)")
            val names = XSSFWorkbook(file.toFile()).use { book -> val s = book.getSheetAt(0); (4..s.lastRowNum).map { s.getRow(it).getCell(5).stringCellValue } }
            eq("Excel 은 보이는 선택 행만", listOf("alpha"), names)
            val bulk = BulkCancelDriver(env, sel.selectedRows.map { it.usage.id })
            bulk.confirm()
            step("선택한 신청 처리(1건) → 사용 취소")
            eq("보이는 alpha만 취소되고 필터 밖 beta는 그대로", "true/false", "${env.usage(a).isCanceled}/${env.usage(b).isCanceled}")
        }
    }

    r.scenario("L09", "이동·변경 사유 증빙", "월별 내보내기는 해당 월의 날짜만 나온다. 일시 변경은 실제 방·시각·사유, 하루 휴강은 행 제외, ‘취소된 사용만 보기’로 내보내면 취소 상태를 확인한다.") {
        Env.common("L09").use { env ->
            val u = addWeekly(env, "실습", "A", "9/1", "10/8", TUE_THU, "09:00", "10:30").id()
            editSave("9/8 하루만 B, 사유 ‘PC 점검’", env.edit(u, md("9/8")).set(room = env.room("B").id, note = "PC 점검"))
            env.deleteBlock(u, md("9/10"), CancelOption.ONLY).let { (d, ok) -> step("9/10 이 날만 삭제: ${d.callText()} → $ok") }
            val z = addDated(env, "취소된 행사", listOf(listOf("9/22", "13:00", "15:00", "C"))).id()
            env.usageAction(z, CancelOption.CANCEL_USAGE).let { (d, ok) -> step("‘취소된 행사’ 사용 취소: ${d.callText()} → $ok") }
            val month = LocalDate(2026, 9, 1)
            val list = ListView(env, false, month)
            // 목록은 취소되지 않은 사용과 ‘취소된 사용만 보기’로 나뉘므로 내보내기도 두 번 한다.
            fun export(onlyCanceled: Boolean): List<List<String>> {
                val rows = list.rows(onlyCanceled = onlyCanceled)
                val file = Files.createTempFile(Example.tempDir, "L09-", ".xlsx")
                writeUsageWorkbook(file, rows.map { it.usage }, env.rooms(), env.db.semesters(), month, env.holidays())
                step("9월 월별 목록${if (onlyCanceled) " + 취소된 사용만 보기" else ""} → 내보내기: writeUsageWorkbook(${rows.size}건, month=2026-09)")
                return XSSFWorkbook(file.toFile()).use { book ->
                    val head = book.getSheetAt(1).getRow(0).map { cellText(it) }
                    obs("날짜별 일정 머리: $head; 신청 목록 A열: ${(4..book.getSheetAt(0).lastRowNum).map { cellText(book.getSheetAt(0).getRow(it).getCell(0)) }}")
                    book.getSheetAt(1).drop(1).map { row -> (0..8).map { cellText(row.getCell(it)) } }
                }
            }
            val canceled = export(onlyCanceled = true)
            val sched = export(onlyCanceled = false) + canceled
            sched.forEach { obs(it.joinToString(" | ")) }
            yes("9월 날짜만", sched.all { it[2].startsWith("2026-09-") }, sched.map { it[2] }.distinct())
            eq("9/8 행: 실제 방 B·시각·‘일시적으로 변경됨’·사유", listOf("B", "09:00", "10:30", "일시적으로 변경됨", "PC 점검"), sched.single { it[2] == "2026-09-08" }.let { listOf(it[6], it[4], it[5], it[7], it[8]) })
            yes("하루 휴강 9/10 행 없음", sched.none { it[2] == "2026-09-10" }, sched.map { it[2] })
            eq("‘취소된 사용만 보기’로 내보내면 취소 상태", listOf("취소"), canceled.filter { it[1] == "취소된 행사" }.map { it[7] })
        }
        note("문서 조작의 ‘신청 ID로 대조’: 두 시트를 잇는 열은 1부터 매긴 ‘번호’(신청서 목록 A열·날짜별 일정 ‘번호’ 열)이며 DB 신청 ID 열은 없다(UsageWorkbook.kt:71-74, 145, 201). 번호로는 대조할 수 있다.")
    }

    r.scenario("L10", "정규수업·대여불가 위치 검증", "확정 정규수업은 강의실 월 보기에서 제외되고, 대여불가는 포함된다. 목록의 ‘월별’과 다르므로 주간표로 확인한다.") {
        Env.common("L10").use { env ->
            addWeekly(env, "확정 정규", "A", "9/1", "9/17", setOf(TUESDAY), "09:00", "10:30", type = UsageType.REGULAR_CLASS)
            addWeekly(env, "예약 정규", "A", "9/1", "9/17", setOf(WEDNESDAY), "09:00", "10:30", type = UsageType.REGULAR_CLASS, pending = true)
            addDated(env, "대여불가", listOf(listOf("9/11", "08:00", "22:00", "A")), type = UsageType.BLOCK)
            addWeekly(env, "정규 외 대여", "A", "9/1", "9/17", setOf(THURSDAY), "13:00", "14:00")
            val month = loadMonth(env.state.api, env.room("A"), md("9/1"))
            val inMonth = month.items.map { it.usageName }.distinct().sorted()
            step("강의실 A 월 보기: loadMonth(appState.api, A, 9/1) (MonthView.kt:105-113)")
            eq("월 보기에는 정규수업을 뺀 사용(확정 정규 제외, 대여불가 포함, 예약 정규는 ‘확정 전 예약’으로 포함)", listOf("대여불가", "예약 정규", "정규 외 대여"), inMonth)
            val week = env.db.effectiveOccupancies(env.room("A").id, md("9/7"), md("9/13")).map { it.usageName }.distinct().sorted()
            eq("주간표(9/7~9/13)에는 모두", listOf("대여불가", "예약 정규", "정규 외 대여", "확정 정규"), week)
            val monthlyList = (ListView(env, true, md("9/1")).rows() + ListView(env, false, md("9/1")).rows()).map { it.usage.usageName }.sorted()
            eq("목록 월별(수업 목록+사용 목록)에는 모두", listOf("대여불가", "예약 정규", "정규 외 대여", "확정 정규"), monthlyList, CODE)
        }
    }
}

@Suppress("unused")
private val keepL = listOf<Any>(FRIDAY, hm("09:00"))
