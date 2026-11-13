plugins { alias(libs.plugins.files.android.feature) }

android { namespace = "com.filesapp.feature.onboarding.impl" }

dependencies {
    api(projects.feature.onboarding.api)
}
