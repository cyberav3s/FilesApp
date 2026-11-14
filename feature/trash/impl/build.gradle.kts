plugins { alias(libs.plugins.files.android.feature) }

android { namespace = "com.cyberav3s.feature.trash.impl" }

dependencies {
    api(projects.feature.trash.api)
}
