plugins {
    alias(libs.plugins.files.android.feature)
    alias(libs.plugins.files.android.screenshot)
}

android { namespace = "com.cyberav3s.feature.cloud.impl" }

dependencies {
    api(projects.feature.cloud.api)
    implementation(projects.core.cloud)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.credentials)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
}
