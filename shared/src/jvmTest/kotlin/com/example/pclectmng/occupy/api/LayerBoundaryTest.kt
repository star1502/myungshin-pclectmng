package com.example.pclectmng.occupy.api

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.extension
import kotlin.io.path.readLines
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 화면과 그 뒤를 [OccupyApi]에서 그대로 떼어 웹 서버와 클라이언트로 나눌 수 있게 지키는 경계.
 * 소스의 import와 [OccupyApi]의 모양을 보고, 경계를 넘는 코드가 들어오면 실패한다.
 *
 *  - 화면(ui)에서는 공유 계약(model·DTO·api)과 글자 다듬기(format)만 쓰고, 저장소·서비스·업무 규칙·문서 생성은 쓰지 않는다.
 *  - 공유 계약은 어느 쪽 구현에도 의존하지 않는다.
 *  - 업무 규칙(domain)은 화면에도 저장소에도 의존하지 않는다.
 *  - [OccupyApi]로는 값만 오간다: 함수, 파일 경로, 저장소의 타입은 오가지 않는다.
 */
class LayerBoundaryTest {
    private val root = "com.example.pclectmng.occupy"

    /** shared/src를 찾는다(시험의 작업 폴더는 shared다). */
    private val src: Path = generateSequence(Path.of(System.getProperty("user.dir")).toAbsolutePath()) { it.parent }
        .flatMap { sequenceOf(it.resolve("src"), it.resolve("shared/src")) }
        .first { Files.isDirectory(it.resolve("jvmMain/kotlin")) && Files.isDirectory(it.resolve("commonMain/kotlin")) }

    /** [sourceSet]의 occupy/[pkg] 아래 파일들이 import 한 occupy 하위 패키지(파일 → 패키지 이름들) */
    private fun importsOf(sourceSet: String, pkg: String): Map<String, Set<String>> {
        val dir = src.resolve("$sourceSet/kotlin/${root.replace('.', '/')}/$pkg")
        if (!Files.isDirectory(dir)) return emptyMap()
        return Files.walk(dir).use { paths ->
            paths.filter { it.extension == "kt" }.toList().associate { file ->
                dir.relativize(file).toString() to file.readLines()
                    .mapNotNull { Regex("""^import ${Regex.escape(root)}\.(\w+)""").find(it)?.groupValues?.get(1) }.toSet()
            }
        }
    }

    private fun assertOnly(sourceSet: String, pkg: String, allowed: Set<String>) {
        val files = importsOf(sourceSet, pkg)
        assertTrue(files.isNotEmpty(), "$sourceSet 의 $pkg 에서 소스를 찾지 못했다")
        val broken = files.mapValues { it.value - allowed }.filterValues { it.isNotEmpty() }
        assertEquals(emptyMap(), broken, "$pkg 는 ${allowed.sorted()} 만 쓸 수 있다")
    }

    @Test
    fun screensKnowOnlyTheSharedContract() = assertOnly("jvmMain", "ui", setOf("model", "DTO", "api", "format", "ui"))

    @Test
    fun screensDoNotTouchTheDatabaseDriver() {
        val dir = src.resolve("jvmMain/kotlin/${root.replace('.', '/')}/ui")
        val broken = Files.walk(dir).use { paths ->
            paths.filter { it.extension == "kt" }.toList().filter { file ->
                file.readLines().any { it.startsWith("import java.sql.") || it.startsWith("import org.sqlite.") }
            }.map { dir.relativize(it).toString() }
        }
        assertEquals(emptyList(), broken)
    }

    @Test
    fun sharedContractDependsOnNeitherSide() {
        assertOnly("commonMain", "model", setOf("model"))
        assertOnly("commonMain", "DTO", setOf("model", "DTO"))
        assertOnly("commonMain", "api", setOf("model", "DTO", "api"))
        assertOnly("commonMain", "format", setOf("format"))
    }

    @Test
    fun businessRulesKnowNeitherScreensNorStorage() = assertOnly("commonMain", "domain", setOf("model", "DTO", "api", "format", "domain"))

    @Test
    fun onlyValuesCrossTheApi() {
        val allowed = listOf("kotlin.", "kotlinx.datetime.", "java.util.", "java.lang.", "$root.model.", "$root.DTO.", "$root.api.")
        val broken = OccupyApi::class.java.declaredMethods.flatMap { method ->
            (method.parameterTypes.toList() + method.returnType).map { type -> generateSequence(type) { it.componentType }.last() }
                .filter { type -> !type.isPrimitive && allowed.none { type.name.startsWith(it) } || Function::class.java.isAssignableFrom(type) }
                .map { "${method.name}: ${it.name}" }
        }
        assertEquals(emptyList(), broken, "OccupyApi 로는 값만 오가야 한다")
    }
}
