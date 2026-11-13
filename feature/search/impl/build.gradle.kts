plugins { alias(libs.plugins.files.android.feature) }

android { namespace = "com.filesapp.feature.search.impl" }

dependencies {
    api(projects.feature.search.api)
}
