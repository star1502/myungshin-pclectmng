import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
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
