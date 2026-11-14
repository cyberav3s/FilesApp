plugins { alias(libs.plugins.files.android.feature) }

android { namespace = "com.cyberav3s.feature.clean.impl" }

dependencies {
    api(projects.feature.clean.api)
}
