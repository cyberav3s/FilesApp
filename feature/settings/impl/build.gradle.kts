plugins {
    alias(libs.plugins.files.android.feature)
    alias(libs.plugins.files.android.screenshot)
}

android { namespace = "com.cyberav3s.feature.settings.impl" }

dependencies {
    api(projects.feature.settings.api)
    implementation(projects.core.cloud)
    implementation(libs.coil.compose)
}
