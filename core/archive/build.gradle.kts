plugins { alias(libs.plugins.files.jvm.library) }

dependencies {
    api(projects.core.model)
    implementation(libs.zip4j)
    implementation(libs.commons.compress)
    implementation(libs.xz)
    implementation(libs.junrar)
    testImplementation(libs.junit)
}
