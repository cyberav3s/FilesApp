plugins {
    alias(libs.plugins.files.android.library)
    alias(libs.plugins.files.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android { namespace = "com.cyberav3s.core.network" }

dependencies {
    api(projects.core.model)
    implementation(projects.core.common)
    implementation(projects.core.database)
    implementation(projects.core.security)
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.sshj)
    implementation(libs.bouncycastle.prov)
    implementation(libs.bouncycastle.pkix)
    implementation(libs.commons.net)
    implementation(libs.okhttp)

    testImplementation(libs.okhttp.mockwebserver)
}
