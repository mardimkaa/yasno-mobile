// =============================================================
// ЯСНО — settings.gradle.kts
// =============================================================
// Source: architecture/ARCHITECTURE.md §3 (14-module structure)
// =============================================================

pluginManagement {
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
        maven(url = "https://artifactory-external.vkpartner.ru/artifactory/vkid-sdk-android/")
        maven(url = "https://artifactory-external.vkpartner.ru/artifactory/maven/")
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven {
            url = uri("https://artifactory-external.vkpartner.ru/artifactory/vkid-sdk-android/")
        }
        maven {
            url = uri("https://artifactory-external.vkpartner.ru/artifactory/maven/")
        }
        maven {
            url = uri("https://artifactory-external.vkpartner.ru/artifactory/vk-id-captcha/android/")
        }
    }
}

rootProject.name = "yasno-android"

// --- App module ---
include(":app")

// --- Feature modules (ARCHITECTURE.md §3) ---
// Uncomment as each feature module is scaffolded:
// include(":feature:auth")
// include(":feature:home")
// include(":feature:events")
// include(":feature:profile")
// include(":feature:sno")
// include(":feature:admin")
// include(":feature:notifications")

// --- Core modules ---
// include(":core:domain")
// include(":core:data")
// include(":core:network")
// include(":core:database")
// include(":core:datastore")
// include(":core:worker")
// include(":core:common")
// include(":core:ui")
