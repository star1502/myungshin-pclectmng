import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

// 빌드·패키지 런타임은 JDK 27이지만 클래스 파일은 Java 25용으로 만든다.
// 핫 리로드(hotRun)에서는 앱이 JetBrains Runtime 25로 실행되는데, 이 런타임에서는 27용 클래스가 읽히지 않는다.
kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_25) }
}

// Kotlin과 Java의 대상 버전이 다르면 Kotlin Gradle 플러그인이 빌드를 멈추므로 Java 쪽도 맞춘다(Java 소스는 없음).
tasks.withType<JavaCompile>().configureEach {
    sourceCompatibility = "25"
    targetCompatibility = "25"
}

dependencies {
    implementation(project(":shared"))
    implementation(project(":mcpServer"))

    implementation(libs.compose.ui)
    implementation(libs.kotlinx.coroutinesSwing)

    implementation(libs.compose.uiToolingPreview)
}

compose.desktop {
    application {
        mainClass = "com.example.pclectmng.occupy.MainKt"

        // sqlite-jdbc에서 네이티브 라이브러리를 불러온다(System.load). JDK 24부터 이 옵션이 없으면 경고가 찍히고,
        // 이후 버전에서는 막힌다고 예고되어 있다. run·hotRun·패키지 모두에 들어간다.
        jvmArgs += "--enable-native-access=ALL-UNNAMED"

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            // 실행 파일 이름이 된다(Windows: pclectmng.exe).
            packageName = "pclectmng"
            packageVersion = "1.0.0"

            // 패키지에 넣을 JDK 모듈. ./gradlew :desktopApp:suggestRuntimeModules로 얻은 추천 목록.
            // java.sql은 sqlite-jdbc, java.prefs는 최근 파일 목록에 쓴다. 빠지면 run에서는 되던 앱이 패키지에서만 오류로 종료된다.
            modules("java.instrument", "java.prefs", "java.sql", "jdk.unsupported")

            // 아이콘 원본은 icons/app.svg. 바꾼 뒤 scripts/make-icons.sh로 아래 파일들을 다시 만든다.
            windows {
                iconFile.set(project.file("icons/app.ico"))
            }
            macOS {
                iconFile.set(project.file("icons/app.icns"))
            }
            linux {
                iconFile.set(project.file("icons/app.png"))
            }
        }
    }
}
