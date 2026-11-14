plugins {
    alias(libs.plugins.files.android.library)
    alias(libs.plugins.files.hilt)
}

android { namespace = "com.cyberav3s.core.media" }

dependencies {
    api(projects.core.model)
    implementation(projects.core.common)
    implementation(projects.core.datastore)
    api(libs.androidx.media3.exoplayer)
    api(libs.androidx.media3.session)
    implementation(libs.media3.ffmpeg.decoder)
    implementation(libs.androidx.core.ktx)
}
