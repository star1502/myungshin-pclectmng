import java.util.zip.ZipFile
import javax.xml.parsers.DocumentBuilderFactory
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.w3c.dom.Element

// 로컬 MCP 서버: AI 앱에서 표준 입출력으로 실행한다. 보통은 desktopApp에 담겨 함께 배포된다. 쓰는 방법은 docs/mcp-server.md에 있다.
plugins {
    alias(libs.plugins.kotlinJvm)
    application
}

// shared의 클래스 파일이 Java 25용이므로 똑같이 맞춘다.
kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_25) }
}

tasks.withType<JavaCompile>().configureEach {
    sourceCompatibility = "25"
    targetCompatibility = "25"
}

dependencies {
    implementation(project(":shared"))
    implementation(libs.mcp.kotlin.sdk.server)

    testImplementation(libs.kotlin.test)
}

// shared의 화면(ui)에서만 쓰는 Compose는 싣지 않는다. 이름이 같은 jar가 두 그룹에 있어 설치본에 함께 담기지도 않는다.
configurations.runtimeClasspath {
    listOf("animation", "components", "foundation", "material", "material3", "runtime", "ui").forEach { exclude(group = "org.jetbrains.compose.$it") }
    listOf("lifecycle", "navigationevent", "savedstate").forEach { exclude(group = "org.jetbrains.androidx.$it"); exclude(group = "androidx.$it") }
    exclude(group = "androidx.compose.runtime")
    exclude(group = "org.jetbrains.skiko")
}

application {
    applicationName = "pclectmng-mcp"
    mainClass = "com.example.pclectmng.occupy.mcp.MainKt"
    // sqlite-jdbc의 네이티브 라이브러리(desktopApp과 같다). 화면은 띄우지 않는다.
    applicationDefaultJvmArgs = listOf("--enable-native-access=ALL-UNNAMED", "-Djava.awt.headless=true")
}

tasks.test { useJUnitPlatform() }

/**
 * 사용자 설명서(pptx)의 글자를 뽑아 서버에 내장된 설명서(user-guide.txt)를 새로 쓴다.
 * 빌드할 때는 실행되지 않는다. 설명서를 고친 뒤 직접 실행하고, 바뀐 user-guide.txt를 커밋한다.
 * 쪽마다 쪽 번호, 제목, 본문을 줄로 나누어 적고 쪽 사이는 폼 피드로 나눈다. 표지와 목차, 부 표지는 뺀다.
 */
abstract class UpdateUserGuide : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val slides: RegularFileProperty

    @get:OutputFile
    abstract val output: RegularFileProperty

    @TaskAction
    fun update() {
        val pages = ZipFile(slides.get().asFile).use { zip ->
            val parser = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            fun xml(name: String) = zip.getInputStream(zip.getEntry(name)).use { parser.newDocumentBuilder().parse(it).documentElement }
            val files = xml("ppt/_rels/presentation.xml.rels").all("Relationship").associate { it.getAttribute("Id") to it.getAttribute("Target") }
            // 파일 번호가 아니라 발표 순서가 쪽 번호다.
            xml("ppt/presentation.xml").all("sldId").map { xml("ppt/" + files.getValue(it.getAttribute("r:id"))).lines() }
        }
        val text = pages.withIndex().drop(2).filterNot { (_, lines) -> Regex("""\d부\..*""").matches(lines.first()) }
            .joinToString("\u000c") { (i, lines) -> "${i + 1}\n${lines.joinToString("\n")}" }
        output.get().asFile.writeText(text + "\n")
    }

    private fun Element.all(name: String) = getElementsByTagNameNS("*", name).let { found -> List(found.length) { found.item(it) as Element } }

    private fun Element.paragraphs() = all("p").filter { it.namespaceURI.endsWith("/drawingml/2006/main") }.map { p -> p.all("t").joinToString("") { it.textContent }.trim() }

    /** 문단마다 한 줄, 표는 행마다 한 줄. 번호만 있는 문단(쪽 번호, 그림 위의 번호)은 뺀다. */
    private fun Element.lines(): List<String> {
        val rows = all("tr").associateWith { row -> row.all("tc").joinToString(" | ") { cell -> cell.paragraphs().filter(String::isNotEmpty).joinToString(" ") } }
        val written = mutableSetOf<Element>()
        return all("p").filter { it.namespaceURI.endsWith("/drawingml/2006/main") }.mapNotNull { p ->
            val row = generateSequence(p.parentNode) { it.parentNode }.filterIsInstance<Element>().firstOrNull { it.localName == "tr" }
            if (row == null) p.all("t").joinToString("") { it.textContent }.trim() else if (written.add(row)) rows[row] else null
        }.filterNot { it.isEmpty() || Regex("""\d{1,2}""").matches(it) }
    }
}

val updateUserGuide = tasks.register<UpdateUserGuide>("updateUserGuide") {
    description = "docs의 사용자 설명서로 서버에 내장된 설명서를 새로 쓴다."
    slides = rootProject.layout.projectDirectory.file("docs/강의실 사용관리 사용자 설명서.pptx")
    output = layout.projectDirectory.file("src/main/resources/user-guide.txt")
    // 이름이 한글인 파일은 바뀐 것이 파일 감시에서 누락될 수 있어, 실행하면 늘 새로 쓴다.
    outputs.upToDateWhen { false }
}

tasks.processResources { mustRunAfter(updateUserGuide) }
