plugins {
    alias(libs.plugins.files.android.feature)
    alias(libs.plugins.files.android.screenshot)
}

android { namespace = "com.cyberav3s.feature.nearby.impl" }

dependencies {
    api(projects.feature.nearby.api)
    implementation(libs.play.services.nearby)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
}
