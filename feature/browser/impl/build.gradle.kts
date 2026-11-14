plugins { alias(libs.plugins.files.android.feature) }

android { namespace = "com.cyberav3s.feature.browser.impl" }

dependencies {
    api(projects.feature.browser.api)
    implementation(projects.core.docs)
    implementation(projects.core.archive)
    implementation(projects.core.cloud)
    implementation(projects.core.network)
}
