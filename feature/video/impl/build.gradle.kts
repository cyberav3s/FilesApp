plugins { alias(libs.plugins.files.android.feature) }

android { namespace = "com.cyberav3s.feature.video.impl" }

dependencies {
    api(projects.feature.video.api)
    implementation(projects.core.common)
    implementation(projects.core.media)
    implementation(libs.androidx.media3.ui)
}
