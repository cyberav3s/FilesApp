plugins { alias(libs.plugins.files.android.feature) }

android { namespace = "com.filesapp.feature.image.impl" }

dependencies {
    api(projects.feature.image.api)
    implementation(projects.core.common)
    implementation(libs.androidx.exifinterface)
    implementation(libs.coil.compose)
}
