plugins {
    alias(libs.plugins.files.android.library)
    alias(libs.plugins.files.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.cyberav3s.core.cloud"
    defaultConfig {
        resValue("string", "google_web_client_id", (findProperty("googleWebClientId") as String?) ?: "REPLACE_WITH_WEB_CLIENT_ID")
    }
    buildFeatures.resValues = true
}

dependencies {
    api(projects.core.model)
    implementation(projects.core.common)
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services)
    implementation(libs.googleid)
    implementation(libs.play.services.auth)
    implementation(libs.kotlinx.coroutines.play.services)

    testImplementation(libs.okhttp.mockwebserver)
}
