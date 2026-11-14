plugins {
    alias(libs.plugins.files.android.library)
    alias(libs.plugins.kotlin.serialization)
}

android { namespace = "com.cyberav3s.feature.storage.api" }

dependencies {
    api(projects.core.model)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.navigation.compose)
}
