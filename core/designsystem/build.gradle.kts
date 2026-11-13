plugins {
    alias(libs.plugins.files.android.library.compose)
    alias(libs.plugins.files.android.screenshot)
}

android { namespace = "com.filesapp.core.designsystem" }

dependencies {
    implementation(libs.androidx.core.ktx)
    api(libs.haze)
}
