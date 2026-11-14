plugins {
    alias(libs.plugins.files.android.feature)
    alias(libs.plugins.files.android.screenshot)
}

android { namespace = "com.cyberav3s.feature.apk.impl" }

dependencies {
    api(projects.feature.apk.api)
    implementation(libs.androidx.core.ktx)
}
