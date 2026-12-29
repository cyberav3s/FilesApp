plugins {
    alias(libs.plugins.files.android.library.compose)
    alias(libs.plugins.files.android.screenshot)
}

android { namespace = "com.cyberav3s.core.designsystem" }

dependencies {
    implementation(libs.androidx.core.ktx)
    api(libs.haze)
    api(libs.vitro)
}
