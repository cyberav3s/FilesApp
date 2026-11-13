plugins {
    alias(libs.plugins.files.android.library)
    alias(libs.plugins.kotlin.serialization)
}

android { namespace = "com.filesapp.feature.safe.api" }

dependencies {
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.navigation.compose)
}
