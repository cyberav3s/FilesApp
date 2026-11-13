plugins {
    alias(libs.plugins.files.android.library)
    alias(libs.plugins.files.hilt)
}

android { namespace = "com.filesapp.core.datastore" }

dependencies {
    api(projects.core.model)
    api(libs.androidx.datastore.preferences)
}
