plugins {
    alias(libs.plugins.files.android.feature)
    alias(libs.plugins.files.android.screenshot)
}

android { namespace = "com.filesapp.feature.contacts.impl" }

dependencies {
    api(projects.feature.contacts.api)
    implementation(projects.core.docs)
    implementation(libs.zxing.core)
    implementation(libs.androidx.core.ktx)
}
