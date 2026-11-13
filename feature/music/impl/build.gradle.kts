plugins { alias(libs.plugins.files.android.feature) }

android { namespace = "com.filesapp.feature.music.impl" }

dependencies {
    api(projects.feature.music.api)
    implementation(projects.core.media)
    implementation(projects.core.common)
}
