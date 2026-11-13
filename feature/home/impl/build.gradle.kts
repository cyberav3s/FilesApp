plugins { alias(libs.plugins.files.android.feature) }

android { namespace = "com.filesapp.feature.home.impl" }

dependencies {
    api(projects.feature.home.api)
    implementation(projects.core.cloud)
    implementation(libs.coil.compose)
}
