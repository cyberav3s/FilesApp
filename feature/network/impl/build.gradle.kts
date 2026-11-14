plugins {
    alias(libs.plugins.files.android.feature)
    alias(libs.plugins.files.android.screenshot)
}

android { namespace = "com.cyberav3s.feature.network.impl" }

dependencies {
    api(projects.feature.network.api)
    implementation(projects.core.network)
    implementation(libs.androidx.activity.compose)
}
