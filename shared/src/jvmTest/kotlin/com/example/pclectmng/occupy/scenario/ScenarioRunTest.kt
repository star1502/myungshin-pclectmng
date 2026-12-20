package com.example.pclectmng.occupy.scenario

import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 기본 JVM 테스트에서도 업무 시나리오와 찾아보기·합계를 검사한다.
 * SCENARIO_RUN_DIR을 지정하면 실패한 경우에도 판정 전에 상세 보고서를 쓴다.
 *
 *   SCENARIO_RUN_DIR=$PWD/build/scenario-run ./gradlew :shared:jvmTest --tests '*scenario*' --rerun --console=plain
 */
class ScenarioRunTest {

    @Test
    fun runScenarios() {
        val out = System.getenv("SCENARIO_RUN_DIR")?.takeIf { it.isNotBlank() }?.let { Path.of(it).toAbsolutePath() }
        Example.tempDir = Files.createTempDirectory("pclectmng-scenario")
        try {
            if (out != null) {
                Files.createDirectories(out)
                Files.writeString(out.resolve("db-profile.txt"), profile())
            }
            val results = mutableListOf<Sc>()
            val groups: List<Pair<String, (MutableList<Sc>) -> Unit>> = listOf(
                "move" to ::moveScenarios,
                "winter" to ::winterScenarios,
                "register" to ::registerScenarios,
                "edit" to ::editScenarios,
                "time" to ::timeScenarios,
                "conflict" to ::conflictScenarios,
                "status" to ::statusScenarios,
                "validation" to ::validationScenarios,
                "list" to ::listScenarios,
                "index" to ::indexScenarios,
            )
            for ((name, run) in groups) {
                val before = results.size
                try {
                    run(results)
                } catch (e: Throwable) {
                    results += Sc("GROUP-$name", "그룹 실행 실패", "").also { it.error = "${e::class.simpleName}: ${e.message}" }
                }
                println("[scenario] $name: ${results.size - before}개")
            }
            if (out != null) writeResults(out, results)
            val failures = results.filter { it.verdict != "일치" }
            assertTrue(failures.isEmpty(), failures.joinToString("\n") { sc ->
                val details = sc.error ?: sc.checks.filter { it.pass != true }
                    .joinToString { "${it.claim} → ${it.actual}" }.ifEmpty { sc.notes.joinToString() }
                "[${sc.id}] ${sc.title} (${sc.verdict}) $details"
            })
            val (index, main) = results.map { it.id }.partition { it.startsWith("IDX") || it.startsWith("TOT") }
            assertEquals(147, main.distinct().size, "업무 시나리오 수")
            assertEquals(84, index.distinct().size, "신청서 79건과 합계 5건")
        } finally {
            Example.tempDir.toFile().deleteRecursively()
        }
    }

    private fun writeResults(out: Path, results: List<Sc>) {
        val json = buildString {
            append("{\n")
            append("  \"generatedBy\": \"shared/src/jvmTest/kotlin/com/example/pclectmng/occupy/scenario/ScenarioRunTest.kt\",\n")
            append("  \"exampleDb\": ${Json.str(Example.path.toString())},\n")
            append("  \"scenarios\": [\n")
            append(results.joinToString(",\n") { Json.scenario(it, "    ") })
            append("\n  ]\n}\n")
        }
        Files.writeString(out.resolve("results.json"), json)

        val main = results.filter { !it.id.startsWith("IDX") && !it.id.startsWith("TOT") }
        val summary = buildString {
            appendLine("시나리오 ${main.size}개 (찾아보기·합계 항목 ${results.size - main.size}개 별도)")
            appendLine("verdict: " + main.groupingBy { it.verdict }.eachCount())
            appendLine("level: " + main.groupingBy { it.level }.eachCount())
            appendLine("찾아보기·합계 verdict: " + (results - main.toSet()).groupingBy { it.verdict }.eachCount())
            appendLine("시험 실행 오류: " + results.filter { it.error != null }.map { it.id })
            appendLine()
            results.filter { it.verdict != "일치" }.forEach { sc ->
                appendLine("[${sc.id}] ${sc.verdict} / ${sc.level} — ${sc.title}")
                sc.checks.filter { it.pass != true }.forEach { appendLine("   ✗ ${it.claim} → ${it.actual} (${it.level})") }
                sc.notes.forEach { appendLine("   · $it") }
                sc.error?.let { appendLine("   ! $it") }
            }
        }
        Files.writeString(out.resolve("summary.txt"), summary)
    }

    /** 예시 DB 복사본의 모습(검증자가 대조할 때 쓰는 참고 자료) */
    private fun profile(): String = Env.exampleCopy("profile").use { env ->
        buildString {
            val b = Example.base
            appendLine("예시 DB: ${Example.path}")
            appendLine("학기: ${env.db.semesters()}")
            appendLine("강의실: " + env.rooms().joinToString { "${it.name}(${it.campus.label}, ${it.capacity}석, ${it.programs.map { p -> p.name }})" })
            appendLine("프로그램 ${b.programs.size}개")
            val all = env.db.allUsages()
            appendLine("사용 ${all.size}건 (취소 ${all.count { it.isCanceled }}), 유형별 ${all.groupingBy { it.usageType.label }.eachCount()}")
            appendLine()
            all.sortedBy { it.id.value }.forEach { u ->
                appendLine(env.describe(u.id) + " · 메모 ${u.memo} · 실제 ${env.count(u.id)}회")
            }
            appendLine()
            appendLine("처리할 중복 ${env.db.conflicts().size}행, 무시 ${env.db.suppressDuplicateOccupancies().size}쌍")
        }
    }
}
