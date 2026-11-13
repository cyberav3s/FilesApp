plugins { alias(libs.plugins.files.android.feature) }

android { namespace = "com.filesapp.feature.trash.impl" }

dependencies {
    api(projects.feature.trash.api)
}
