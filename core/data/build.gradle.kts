plugins {
    alias(libs.plugins.files.android.library)
    alias(libs.plugins.files.hilt)
}

android { namespace = "com.cyberav3s.core.data" }

dependencies {
    api(projects.core.model)
    implementation(projects.core.common)
    implementation(projects.core.database)
    implementation(projects.core.datastore)
    implementation(projects.core.archive)
    implementation(libs.androidx.core.ktx)
    implementation(libs.sevenzipjbinding.android)
    implementation(libs.zstd.jni) { artifact { type = "aar" } }
}
