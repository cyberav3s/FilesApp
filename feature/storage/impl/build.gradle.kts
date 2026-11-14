plugins { alias(libs.plugins.files.android.feature) }

android { namespace = "com.cyberav3s.feature.storage.impl" }

dependencies {
    implementation(projects.core.network)
    implementation(projects.core.cloud)
    api(projects.feature.storage.api)
}
