plugins { alias(libs.plugins.files.android.library) }

android { namespace = "com.cyberav3s.core.docs" }

dependencies {
    api(projects.core.model)
    implementation(libs.pdfbox.android)
}
