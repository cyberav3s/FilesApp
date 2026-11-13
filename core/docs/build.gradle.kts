plugins { alias(libs.plugins.files.android.library) }

android { namespace = "com.filesapp.core.docs" }

dependencies {
    api(projects.core.model)
    implementation(libs.pdfbox.android)
}
