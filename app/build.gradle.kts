import java.util.Properties

plugins {
    alias(libs.plugins.files.android.application)
    alias(libs.plugins.files.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.cyberav3s.app"

    defaultConfig {
        applicationId = "com.cyberav3s.files"
        versionCode = (findProperty("versionCode") as String?)?.toInt() ?: 1
        versionName = (findProperty("versionName") as String?) ?: "0.5.0"
    }

    buildFeatures.buildConfig = true

    androidResources { generateLocaleConfig = true }

    val keystoreProps = Properties().apply {
        listOf("key.properties", "keystore.properties").map(rootProject::file).firstOrNull { it.exists() && it.length() > 0 }?.inputStream()?.use(::load)
    }
    fun secret(key: String, env: String): String? = keystoreProps.getProperty(key) ?: System.getenv(env)
    val releaseSigning = secret("storeFile", "FILES_KEYSTORE_PATH")?.let { path ->
        signingConfigs.create("release") {
            storeFile = rootProject.file(path)
            storePassword = secret("storePassword", "FILES_KEYSTORE_PASSWORD")
            keyAlias = secret("keyAlias", "FILES_KEY_ALIAS")
            keyPassword = secret("keyPassword", "FILES_KEY_PASSWORD")
            enableV3Signing = true
            enableV4Signing = true
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            isDebuggable = false
            isCrunchPngs = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = releaseSigning
        }
    }

    packaging {
        resources.excludes += listOf("META-INF/{AL2.0,LGPL2.1}", "META-INF/versions/9/OSGI-INF/MANIFEST.MF", "META-INF/INDEX.LIST", "META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*", "**/*.kotlin_builtins")
    }

    lint {
        abortOnError = true
        checkReleaseBuilds = true
        warningsAsErrors = false
        baseline = file("lint-baseline.xml")
        disable += "GradleDependency"
    }
}

dependencies {
    implementation(projects.core.model)
    implementation(projects.core.data)
    implementation(projects.core.designsystem)
    implementation(projects.core.ui)
    implementation(projects.core.media)
    implementation(projects.core.archive)
    implementation(projects.core.security)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.coil.compose)
    implementation(libs.coil.svg)
    implementation(libs.coil.video)
    implementation(libs.coil.network.okhttp)

    listOf("onboarding", "home", "browser", "search", "settings", "storage", "trash", "clean", "music", "video", "image", "docs", "code", "archive", "safe", "nearby", "network", "cloud", "svg", "contacts", "scanner", "apk").forEach { feature ->
        implementation(project(":feature:$feature:api"))
        implementation(project(":feature:$feature:impl"))
    }

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.serialization.json)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    debugImplementation(libs.androidx.compose.ui.tooling)
}

configurations.configureEach {
    exclude(
        group = "org.bouncycastle",
        module = "bcprov-jdk15to18"
    )

    exclude(
        group = "org.bouncycastle",
        module = "bcutil-jdk15to18"
    )

    exclude(
        group = "org.bouncycastle",
        module = "bcpkix-jdk15to18"
    )
}
