plugins { alias(libs.plugins.files.android.feature) }

android { namespace = "com.cyberav3s.feature.home.impl" }

dependencies {
    api(projects.feature.home.api)
    implementation(projects.core.cloud)
    implementation(libs.coil.compose)
}
