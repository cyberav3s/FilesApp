plugins { alias(libs.plugins.files.android.feature) }

android { namespace = "com.filesapp.feature.clean.impl" }

dependencies {
    api(projects.feature.clean.api)
}
