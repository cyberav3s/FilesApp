plugins {
    alias(libs.plugins.files.android.library)
    alias(libs.plugins.files.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android { namespace = "com.cyberav3s.core.security" }

dependencies {
    api(projects.core.model)
    implementation(projects.core.common)
    implementation(projects.core.database)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.kotlinx.serialization.json)
}
