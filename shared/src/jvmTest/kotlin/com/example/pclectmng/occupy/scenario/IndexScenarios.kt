package com.example.pclectmng.occupy.scenario

import com.example.pclectmng.occupy.db.entity.UsageType
import com.example.pclectmng.occupy.seed.Semester2026_2
import com.example.pclectmng.occupy.service.OccupyService
import java.nio.file.Files

/** 9. 신청서별 찾아보기 79행의 ‘회’ 값 — null 은 표의 ‘—’(별도 신청 없음) */
val INDEX: List<Pair<Int, Int?>> = listOf(
    1 to 18, 2 to 11, 3 to 11, 4 to 4, 5 to 5, 6 to 17, 7 to 17, 8 to 10, 9 to 2, 10 to 2,
    11 to 1, 12 to 1, 13 to 2, 14 to 1, 15 to 3, 16 to 3, 17 to 10, 18 to 4, 19 to 2, 20 to 2,
    21 to 0, 22 to 6, 23 to 2, 24 to 2, 25 to 2, 26 to 2, 27 to 51, 28 to 50, 29 to 51, 30 to 1,
    31 to null, 32 to 4, 33 to 14, 34 to 1, 35 to 1, 36 to 1, 37 to 24, 38 to null, 39 to 17, 40 to 20,
    41 to 1, 42 to 2, 43 to 4, 44 to 4, 45 to 2, 46 to 2, 47 to 2, 48 to 1, 49 to 12, 50 to 3,
    51 to 2, 52 to 1, 53 to 1, 54 to 2, 55 to 1, 56 to 2, 57 to 3, 58 to null, 59 to 1, 60 to 1,
    61 to 1, 62 to 1, 63 to 1, 64 to 2, 65 to 1, 66 to 1, 67 to 1, 68 to 1, 69 to 2, 70 to 1,
    71 to 1, 72 to 10, 73 to null, 74 to 1, 75 to 1, 76 to 1, 77 to 1, 78 to 1, 79 to 1,
)

/** 신청서별 찾아보기 79행과 ‘대조 기준과 검증 범위’의 수치 */
fun indexScenarios(r: MutableList<Sc>) {
    Env.exampleCopy("index").use { env ->
        val apps = env.applicationUsages()
        for ((no, expected) in INDEX) {
            r.scenario("IDX-#$no", "신청서 #$no 의 ‘회’", if (expected == null) "— (별도 신청 없음)" else "${expected}회") {
                step("예시 DB 복사본에서 메모가 ‘신청서 #$no’ 로 시작하는 신청을 찾고, 실제 사용 뷰(v_effective_occupancy, 취소된 신청 제외)의 강의실별·날짜별 행 수를 센다")
                val us = apps[no].orEmpty()
                us.forEach { u -> obs(env.describe(u.id) + " · 실제 ${env.count(u.id)}회 · 배치 ${env.placement(u.id)}".take(1500)) }
                if (expected == null) {
                    eq("별도 신청 없음", 0, us.size)
                } else {
                    eq("신청 1건으로 대응", 1, us.size)
                    eq("회", expected, us.singleOrNull()?.let { env.count(it.id) })
                }
            }
        }

        val docSum = INDEX.sumOf { it.second ?: 0 }
        val dbSum = INDEX.sumOf { (no, _) -> apps[no].orEmpty().sumOf { env.count(it.id) } }
        r.scenario("TOT-451", "찾아보기 ‘회’의 합계", "각 신청의 점유 횟수를 합하면 451회다.") {
            eq("문서 표의 ‘회’ 합계", 451, docSum)
            eq("예시 DB 에서 센 합계", 451, dbSum)
        }

        r.scenario("TOT-79", "신청서 79건의 구성", "79건 = 별도 신청 75건 + 기존 수업 변경 1건(#73) + 보류 3건(#31·38·58). 별도 신청에는 취소 1건(#21)과 부분 반영 1건(#39)이 포함된다.") {
            eq("메모 ‘신청서 #N’ 별도 신청 75건", 75, apps.size)
            eq("별도 신청이 없는 번호", listOf(31, 38, 58, 73), (1..79).filter { it !in apps })
            eq("취소된 신청은 #21 하나", listOf(21), apps.filterValues { l -> l.any { it.isCanceled } }.keys.sorted())
            obs("#39 메모: ${apps[39]?.single()?.memo}")
            yes("#39 는 중간고사만 반영(부분 반영)", apps[39]?.single()?.memo?.contains("중간고사만") == true, apps[39]?.single()?.memo)
            val mob = env.db.allUsages().single { it.usageName == "모바일로배우는영상제작 (001분반)" }
            eq("#73 은 기존 정규수업의 날짜별 변경 6개", 6, mob.roomOccupancies.sumOf { o -> o.deltas.count { it.type.name == "MODIFY" } })
        }

        val all = ListView(env, false).all
        val byType = all.groupingBy { it.usage.usageType }.eachCount()
        r.scenario("TOT-87", "2026-2 사용 목록 건수", "사용 목록은 취소 포함 87건(정규 외 63, 시험 대여 16, 외부 대여 2, 대여불가 6), 기본 표시 86건.") {
            eq("취소 포함 87건", 87, all.size, CODE)
            eq("유형별", mapOf("정규 외" to 63, "시험 대여" to 16, "외부 대여" to 2, "대여불가" to 6), byType.mapKeys { it.key.label }.toSortedMap().let { m -> listOf("정규 외", "시험 대여", "외부 대여", "대여불가").associateWith { m[it] ?: 0 } }, CODE)
            eq("기본 표시 86건", 86, ListView(env, false).rows().size, CODE)
        }

        r.scenario("TOT-7+5", "신청서 밖의 사용", "신청서 75건 외에 시간표에서만 가져온 7건과 별도 대여불가 5건도 있다.") {
            val timetable = env.db.allUsages().filter { it.memo?.startsWith("신청서 없음") == true }
            val blocks = env.db.allUsages().filter { it.usageType == UsageType.BLOCK && it.memo?.startsWith("신청서 #") != true }
            obs("시간표 전용 ${timetable.map { it.usageName }} / 별도 대여불가 ${blocks.map { it.usageName }}")
            eq("시간표에서만 가져온 7건", 7, timetable.size)
            eq("별도 대여불가 5건", 5, blocks.size)
            eq("75 + 7 + 5 = 87", 87, apps.size + timetable.size + blocks.size)
        }

        val classes = ListView(env, true).all
        r.scenario("TOT-54", "수업 목록 건수", "수업 목록은 이 파일에서 54건, 테스트용 초기 데이터에서 53건이다.") {
            obs("예시 DB 정규수업: ${classes.size}건 — 시드에 없는 이름 ${classes.map { it.usage.usageName }.filter { n -> Semester2026_2.REGULAR.none { it.name == n } }}")
            eq("이 파일(data/2026-2-예시.db) 수업 목록 54건", 54, classes.size, CODE)
            val file = Files.createTempFile(Example.tempDir, "seed-", ".db").also(Files::delete)
            val seeded = OccupyService.open(file).use { db -> Semester2026_2.load(db); db.allUsages().count { it.usageType == UsageType.REGULAR_CLASS } }
            step("테스트용 초기 데이터: Semester2026_2.load(빈 DB) 후 정규수업 수")
            eq("테스트용 초기 데이터 53건", 53, seeded)
        }
    }
}
