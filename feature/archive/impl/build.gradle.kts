plugins { alias(libs.plugins.files.android.feature) }

android { namespace = "com.cyberav3s.feature.archive.impl" }

dependencies {
    api(projects.feature.archive.api)
    implementation(projects.core.common)
    implementation(projects.core.archive)
}
