plugins {
    alias(libs.plugins.files.android.library)
    alias(libs.plugins.files.hilt)
}

android {
    namespace = "com.cyberav3s.core.database"
    sourceSets.getByName("androidTest").assets.srcDir("$projectDir/schemas")
}

ksp { arg("room.schemaLocation", "$projectDir/schemas") }

dependencies {
    api(projects.core.model)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
}
