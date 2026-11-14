plugins { alias(libs.plugins.files.android.feature) }

android { namespace = "com.cyberav3s.feature.search.impl" }

dependencies {
    api(projects.feature.search.api)
}
