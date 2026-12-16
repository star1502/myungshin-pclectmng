import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

// 빌드·패키지 런타임은 JDK 27 이지만 클래스 파일은 Java 25 용으로 만든다.
// 핫 리로드(hotRun)가 앱을 JetBrains Runtime 25 로 띄워서, 27 용 클래스는 읽지 못한다.
kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_25) }
}

// Kotlin 과 Java 의 대상 버전이 다르면 Kotlin Gradle 플러그인이 빌드를 멈추므로 Java 쪽도 맞춘다 (Java 소스는 없음)
tasks.withType<JavaCompile>().configureEach {
    sourceCompatibility = "25"
    targetCompatibility = "25"
}

dependencies {
    implementation(project(":shared"))

    implementation(libs.compose.ui)
    implementation(libs.kotlinx.coroutinesSwing)

    implementation(libs.compose.uiToolingPreview)
}

compose.desktop {
    application {
        mainClass = "com.example.pclectmng.occupy.MainKt"

        // sqlite-jdbc 가 네이티브 라이브러리를 읽는다(System.load). JDK 24 부터 이 옵션이 없으면 경고가 찍히고,
        // 이후 버전에서는 막힌다고 예고되어 있다. run·hotRun·패키지 모두에 들어간다.
        jvmArgs += "--enable-native-access=ALL-UNNAMED"

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            // 실행 파일 이름이 된다 (Windows: pclectmng.exe)
            packageName = "pclectmng"
            packageVersion = "1.0.0"

            // 패키지에 넣을 JDK 모듈. ./gradlew :desktopApp:suggestRuntimeModules 가 추천한 목록.
            // java.sql 은 sqlite-jdbc, java.prefs 는 최근 파일 목록에 쓴다. 빠지면 run 에서는 되던 앱이 패키지에서만 죽는다.
            modules("java.instrument", "java.prefs", "java.sql", "jdk.unsupported")

            // 아이콘 원본은 icons/app.svg. 바꾼 뒤 scripts/make-icons.sh 로 아래 파일들을 다시 만든다.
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
