plugins {
    alias(libs.plugins.files.android.feature)
    alias(libs.plugins.files.android.screenshot)
}

android { namespace = "com.cyberav3s.feature.svg.impl" }

dependencies {
    api(projects.feature.svg.api)
    implementation(projects.core.docs)
    implementation(libs.androidsvg)
    implementation(libs.androidx.core.ktx)
}
