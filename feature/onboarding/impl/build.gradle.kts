plugins { alias(libs.plugins.files.android.feature) }

android { namespace = "com.cyberav3s.feature.onboarding.impl" }

dependencies {
    api(projects.feature.onboarding.api)
}
