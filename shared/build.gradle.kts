import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    jvm {
        // 빌드는 JDK 27 로 하지만 클래스 파일은 Java 25 용으로 만든다.
        // 핫 리로드(hotRun)가 앱을 JetBrains Runtime 25 로 띄워서, 27 용 클래스는 읽지 못한다.
        compilerOptions { jvmTarget.set(JvmTarget.JVM_25) }
    }
    sourceSets {
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.ui)
            implementation(libs.compose.components.resources)
            implementation(libs.compose.uiToolingPreview)
            implementation(libs.androidx.lifecycle.viewmodelCompose)
            implementation(libs.androidx.lifecycle.runtimeCompose)
            api(libs.kotlinx.datetime)
        }
        jvmMain.dependencies {
            implementation(libs.sqlite.jdbc)
            implementation(libs.pdfbox)
            implementation(libs.poi.ooxml)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}

// Kotlin 과 Java 의 대상 버전이 다르면 Kotlin Gradle 플러그인이 빌드를 멈추므로 Java 쪽도 맞춘다 (Java 소스는 없음)
tasks.withType<JavaCompile>().configureEach {
    sourceCompatibility = "25"
    targetCompatibility = "25"
}
