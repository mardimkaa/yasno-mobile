// =============================================================
// ЯСНО — app/build.gradle.kts
// =============================================================
// Source: architecture/ARCHITECTURE.md §2-§5, libs.versions.toml
//
// Signing secrets loaded from:
//   1. local.properties (local dev)   — NEVER committed to git
//   2. Environment variables (CI/CD)  — set via GitHub Secrets
// =============================================================

import java.io.File
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

// ── Load local.properties (secrets, never committed) ────────
val localProps =
    Properties().apply {
        val localFile = rootProject.file("local.properties")
        if (localFile.exists()) load(localFile.inputStream())
    }

fun secret(key: String): String = System.getenv(key) ?: localProps.getProperty(key, "")

fun buildConfigString(value: String): String = "\"${value.replace("\\", "\\\\").replace("\"", "\\\"")}\""

fun String.isLocalDebugApiBaseUrl(): Boolean {
    val value = lowercase()
    return value.startsWith("http://localhost") ||
        value.startsWith("http://127.") ||
        value.startsWith("http://10.0.2.2") ||
        Regex("^http://10\\.").containsMatchIn(value) ||
        Regex("^http://172\\.(1[6-9]|2\\d|3[0-1])\\.").containsMatchIn(value) ||
        Regex("^http://192\\.168\\.").containsMatchIn(value) ||
        value == "http://31.207.45.134/"
}

val configuredApiBaseUrl = secret("YASNO_API_BASE_URL").ifEmpty { "https://api.yasno.ru/" }
val publicApiBaseUrl =
    if (configuredApiBaseUrl.isLocalDebugApiBaseUrl()) {
        "https://api.yasno.ru/"
    } else {
        configuredApiBaseUrl
    }

data class SigningInput(
    val configName: String,
    val keystorePath: String,
    val storeFile: File?,
    val storePassword: String,
    val keyAlias: String,
    val keyPassword: String,
    val requiredValuesHint: String,
) {
    fun missingFields(): List<String> =
        buildList {
            if (keystorePath.isBlank()) add("keystore path")
            if (storePassword.isBlank()) add("keystore password")
            if (keyAlias.isBlank()) add("key alias")
            if (keyPassword.isBlank()) add("key password")
            if (keystorePath.isNotBlank() && (storeFile == null || !storeFile.exists())) {
                add("existing keystore file")
            }
        }

    fun validate() {
        val missing = missingFields()
        if (missing.isNotEmpty()) {
            throw GradleException(
                "Missing or invalid $configName signing configuration. " +
                    "Missing: ${missing.joinToString(", ")}. " +
                    "$requiredValuesHint " +
                    "Release-like artifacts must never fall back to debug signing.",
            )
        }
    }
}

fun resolveSigningStoreFile(keystorePath: String): File? =
    keystorePath
        .takeIf { it.isNotBlank() }
        ?.let { path ->
            file(path).takeIf { it.exists() } ?: rootProject.file(path)
        }

val releaseKeystorePath = secret("RELEASE_KEYSTORE_PATH").ifEmpty { secret("KEYSTORE_PATH") }
val releaseSigningInput =
    SigningInput(
        configName = "release",
        keystorePath = releaseKeystorePath,
        storeFile = resolveSigningStoreFile(releaseKeystorePath),
        storePassword = secret("RELEASE_KEYSTORE_PASSWORD").ifEmpty { secret("KEYSTORE_PASSWORD") },
        keyAlias = secret("RELEASE_KEY_ALIAS").ifEmpty { secret("KEY_ALIAS") },
        keyPassword = secret("RELEASE_KEY_PASSWORD").ifEmpty { secret("KEY_PASSWORD") },
        requiredValuesHint =
            "Set RELEASE_KEYSTORE_PATH, RELEASE_KEYSTORE_PASSWORD, " +
                "RELEASE_KEY_ALIAS, RELEASE_KEY_PASSWORD, or legacy KEYSTORE_PATH, " +
                "KEYSTORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD via environment variables or local.properties.",
    )

val stagingKeystorePath = secret("STAGING_KEYSTORE_PATH").ifEmpty { releaseSigningInput.keystorePath }
val stagingSigningInput =
    SigningInput(
        configName = "staging",
        keystorePath = stagingKeystorePath,
        storeFile = resolveSigningStoreFile(stagingKeystorePath),
        storePassword = secret("STAGING_KEYSTORE_PASSWORD").ifEmpty { releaseSigningInput.storePassword },
        keyAlias = secret("STAGING_KEY_ALIAS").ifEmpty { releaseSigningInput.keyAlias },
        keyPassword = secret("STAGING_KEY_PASSWORD").ifEmpty { releaseSigningInput.keyPassword },
        requiredValuesHint =
            "Set STAGING_KEYSTORE_PATH, STAGING_KEYSTORE_PASSWORD, " +
                "STAGING_KEY_ALIAS, STAGING_KEY_PASSWORD, or provide release signing values for " +
                "the staging fallback, via environment variables or local.properties.",
    )

android {
    namespace = "ru.yasno.app"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "ru.yasno.app"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 1
        versionName = "0.1.0"
        // Canonical remote host for daily development:
        // - Public named tunnel / domain: https://api.yasno.ru/
        // Local fallbacks remain available for isolated debugging:
        // - Emulator: http://10.0.2.2:8080/
        // - Physical device: http://<host-lan-ip>:8080/
        // - USB + adb reverse: http://127.0.0.1:8080/
        // - Temporary VPS HTTP recovery endpoint: http://31.207.45.134/
        // Staging/release never inherit these HTTP URLs; they fall back to https://api.yasno.ru/.
        val authRepositoryMode = secret("YASNO_AUTH_MODE").ifEmpty { "remote" }.lowercase()
        val sentryDsn = secret("SENTRY_DSN")
        val googleWebClientId = secret("GOOGLE_WEB_CLIENT_ID")
        val vkClientId = secret("VK_CLIENT_ID")
        val vkRedirectHost = secret("VK_REDIRECT_HOST").ifEmpty { "vk.ru" }
        val vkRedirectScheme =
            secret("VK_REDIRECT_SCHEME").ifEmpty {
                vkClientId.takeIf { it.isNotBlank() }?.let { "vk$it" }.orEmpty()
            }
        buildConfigField("String", "AUTH_REPOSITORY_MODE", "\"$authRepositoryMode\"")
        buildConfigField("String", "SENTRY_DSN", "\"$sentryDsn\"")
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", buildConfigString(googleWebClientId))
        buildConfigField("String", "VK_CLIENT_ID", buildConfigString(vkClientId))
        buildConfigField("String", "VK_REDIRECT_HOST", buildConfigString(vkRedirectHost))
        buildConfigField("String", "VK_REDIRECT_SCHEME", buildConfigString(vkRedirectScheme))
        manifestPlaceholders["VKIDClientID"] = vkClientId
        manifestPlaceholders["VKIDRedirectHost"] = vkRedirectHost
        manifestPlaceholders["VKIDRedirectScheme"] = vkRedirectScheme
        manifestPlaceholders["VKIDClientSecret"] = ""

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // CI placeholders: override via -PversionCode=123 -PversionName=1.0.0
        val ciVersionCode = project.findProperty("versionCode")?.toString()?.toIntOrNull()
        val ciVersionName = project.findProperty("versionName")?.toString()
        if (ciVersionCode != null) versionCode = ciVersionCode
        if (ciVersionName != null) versionName = ciVersionName

        // Room schema export for migration testing
        ksp {
            arg("room.schemaLocation", "$projectDir/schemas")
        }
    }

    // ── Signing config ──────────────────────────────────────────
    // Release-like variants are intentionally fail-fast:
    //   CI: RELEASE_KEYSTORE_PATH env var points to decoded .jks
    //   Local: KEYSTORE_PATH in local.properties (or env)
    //   Staging: STAGING_* may override release signing inputs
    //   No fallback to debug signing is allowed for staging/release.
    signingConfigs {
        create("release") {
            storeFile = releaseSigningInput.storeFile
            storePassword = releaseSigningInput.storePassword
            keyAlias = releaseSigningInput.keyAlias
            keyPassword = releaseSigningInput.keyPassword
        }

        create("staging") {
            storeFile = stagingSigningInput.storeFile
            storePassword = stagingSigningInput.storePassword
            keyAlias = stagingSigningInput.keyAlias
            keyPassword = stagingSigningInput.keyPassword
        }
    }

    buildTypes {
        debug {
            isDebuggable = true
            isMinifyEnabled = false
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"

            // Debug-only: allow LeakCanary, verbose logging
            buildConfigField("String", "API_BASE_URL", "\"$configuredApiBaseUrl\"")
            buildConfigField("Boolean", "ENABLE_LEAK_CANARY", "true")
        }

        create("staging") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".staging"
            versionNameSuffix = "-staging"
            // MUST override isDebuggable: initWith(debug) copies true,
            // but isShrinkResources requires isDebuggable=false
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.getByName("staging")

            buildConfigField("String", "API_BASE_URL", "\"$publicApiBaseUrl\"")
            buildConfigField("Boolean", "ENABLE_LEAK_CANARY", "false")
        }

        release {
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.getByName("release")

            buildConfigField("String", "API_BASE_URL", "\"$publicApiBaseUrl\"")
            buildConfigField("Boolean", "ENABLE_LEAK_CANARY", "false")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }

    kotlinOptions {
        jvmTarget = libs.versions.jvmTarget.get()
        freeCompilerArgs +=
            listOf(
                "-opt-in=kotlinx.coroutines.ExperimentalCoroutinesApi",
                "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            )
    }

    buildFeatures {
        compose = true
        buildConfig = true
        aidl = false
        shaders = false
        viewBinding = false
        dataBinding = false
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "/META-INF/INDEX.LIST"
            excludes += "/META-INF/LICENSE.md"
            excludes += "/META-INF/LICENSE-notice.md"
        }
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            isReturnDefaultValues = true
        }
    }
}

val releaseLikeSigningInputs = listOf(releaseSigningInput, stagingSigningInput)
val releaseLikeArtifactTasksByConfig =
    releaseLikeSigningInputs.associate { signingInput ->
        val variant = signingInput.configName.replaceFirstChar { it.uppercase() }
        signingInput.configName to setOf("assemble$variant", "bundle$variant")
    }
val releaseLikeArtifactTasks = releaseLikeArtifactTasksByConfig.values.flatten().toSet()

tasks.register("checkReleaseLikeSigning") {
    group = "verification"
    description = "Fails if staging/release signing is missing or would use debug signing."

    doLast {
        releaseLikeSigningInputs.forEach { signingInput ->
            if (signingInput.configName == "debug") {
                throw GradleException("Release-like artifact cannot use debug signing.")
            }
            signingInput.validate()
        }
    }
}

tasks.matching { it.name in releaseLikeArtifactTasks }.configureEach {
    dependsOn("checkReleaseLikeSigning")
}

gradle.taskGraph.whenReady {
    releaseLikeSigningInputs.forEach { signingInput ->
        val guardedTaskNames = releaseLikeArtifactTasksByConfig.getValue(signingInput.configName)
        val hasReleaseLikeArtifactTask =
            allTasks.any { task ->
                task.project == project && task.name in guardedTaskNames
            }
        if (hasReleaseLikeArtifactTask) {
            signingInput.validate()
        }
    }
}

dependencies {
    // ── Compose (BOM-managed) ───────────────────────────────
    val composeBom = platform(libs.compose.bom)
    implementation(composeBom)
    androidTestImplementation(composeBom)
    implementation(libs.bundles.compose)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)
    androidTestImplementation(libs.compose.ui.test.junit4)

    // ── AndroidX Core ───────────────────────────────────────
    implementation(libs.core.ktx)
    implementation(libs.exifinterface)
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    // ── Coroutines ──────────────────────────────────────────
    implementation(libs.coroutines.core)
    implementation(libs.coroutines.android)

    // ── Hilt DI ─────────────────────────────────────────────
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    // ── Networking ──────────────────────────────────────────
    implementation(libs.bundles.networking)

    // ── Room + SQLCipher ────────────────────────────────────
    implementation(libs.bundles.room)
    ksp(libs.room.compiler)
    implementation(libs.sqlcipher)

    // ── Encrypted Storage ───────────────────────────────────
    implementation(libs.security.crypto)
    implementation(libs.credentials)
    implementation(libs.credentials.play.services.auth)
    implementation(libs.googleid)
    implementation(libs.vkid)
    implementation(libs.datastore.proto)

    // ── Background Work ─────────────────────────────────────
    implementation(libs.work.runtime)
    implementation(libs.hilt.work)
    ksp(libs.hilt.work.compiler)

    // ── Logging + Crash Reporting ───────────────────────────
    implementation(libs.timber)
    implementation(libs.sentry.android)

    // ── Debug-only ──────────────────────────────────────────
    debugImplementation(libs.leakcanary)

    // ── Unit Tests ──────────────────────────────────────────
    testImplementation(libs.bundles.testing.unit)

    // ── Instrumented Tests ──────────────────────────────────
    androidTestImplementation(libs.bundles.testing.android)
    androidTestImplementation(libs.truth)
}
