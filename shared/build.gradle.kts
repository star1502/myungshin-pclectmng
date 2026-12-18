import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    jvm {
        // 빌드는 JDK 27로 하지만 클래스 파일은 Java 25용으로 만든다.
        // 핫 리로드(hotRun)에서는 앱이 JetBrains Runtime 25로 실행되는데, 이 런타임에서는 27용 클래스가 읽히지 않는다.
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

// Kotlin과 Java의 대상 버전이 다르면 Kotlin Gradle 플러그인이 빌드를 멈추므로 Java 쪽도 맞춘다(Java 소스는 없음).
tasks.withType<JavaCompile>().configureEach {
    sourceCompatibility = "25"
    targetCompatibility = "25"
}
