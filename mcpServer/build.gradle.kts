import org.jetbrains.kotlin.gradle.dsl.JvmTarget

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
