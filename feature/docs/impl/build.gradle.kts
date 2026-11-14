plugins { alias(libs.plugins.files.android.feature) }

android { namespace = "com.cyberav3s.feature.docs.impl" }

dependencies {
    api(projects.feature.docs.api)
    implementation(projects.core.common)
    implementation(projects.core.docs)
    implementation(libs.pdfbox.android)
}
