plugins { alias(libs.plugins.files.android.feature) }

android { namespace = "com.cyberav3s.feature.code.impl" }

dependencies {
    api(projects.feature.code.api)
    implementation(projects.core.common)
    implementation(projects.core.docs)
}
