pluginManagement {
    includeBuild("build-logic")
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        maven("https://jitpack.io")
    }
}

rootProject.name = "Files"
enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

include(":app")

include(":core:model", ":core:common", ":core:designsystem", ":core:ui")
include(":core:database", ":core:datastore", ":core:data", ":core:media", ":core:docs", ":core:archive", ":core:security", ":core:network", ":core:cloud")

listOf("onboarding", "home", "browser", "search", "settings", "storage", "trash", "clean", "music", "video", "image", "docs", "code", "archive", "safe", "nearby", "network", "cloud", "svg", "contacts", "scanner", "apk").forEach {
    include(":feature:$it:api", ":feature:$it:impl")
}
