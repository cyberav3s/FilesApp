plugins { alias(libs.plugins.files.android.library.compose) }

android { namespace = "com.cyberav3s.core.ui" }

dependencies {
    api(projects.core.model)
    api(projects.core.designsystem)
    implementation(libs.androidx.core.ktx)
    implementation(libs.coil.compose)
    implementation(libs.coil.video)
    implementation(libs.coil.svg)
    implementation(libs.androidx.exifinterface)
}
