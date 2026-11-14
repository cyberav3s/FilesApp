plugins { `kotlin-dsl` }

group = "com.cyberav3s.buildlogic"

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    compileOnly(libs.android.gradlePlugin)
    compileOnly(libs.kotlin.gradlePlugin)
    compileOnly(libs.compose.gradlePlugin)
    compileOnly(libs.ksp.gradlePlugin)
}

gradlePlugin {
    plugins {
        register("androidApplication") { id = "files.android.application"; implementationClass = "AndroidApplicationConventionPlugin" }
        register("androidLibrary") { id = "files.android.library"; implementationClass = "AndroidLibraryConventionPlugin" }
        register("androidLibraryCompose") { id = "files.android.library.compose"; implementationClass = "AndroidLibraryComposeConventionPlugin" }
        register("androidFeature") { id = "files.android.feature"; implementationClass = "AndroidFeatureConventionPlugin" }
        register("hilt") { id = "files.hilt"; implementationClass = "HiltConventionPlugin" }
        register("androidScreenshot") { id = "files.android.screenshot"; implementationClass = "AndroidScreenshotConventionPlugin" }
        register("jvmLibrary") { id = "files.jvm.library"; implementationClass = "JvmLibraryConventionPlugin" }
    }
}
