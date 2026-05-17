// =============================================================
// ЯСНО — Root build.gradle.kts
// =============================================================
// Source: architecture/ARCHITECTURE.md, architecture/libs.versions.toml
// =============================================================

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.detekt)
    alias(libs.plugins.ktlint)
}

// ── detekt: root-level config (runs on all subprojects) ─────
detekt {
    buildUponDefaultConfig = true
    allRules = false
    config.setFrom(files("$rootDir/ci/detekt.yml"))
    parallel = true
}

// ── ktlint: root-level config ───────────────────────────────
ktlint {
    android.set(true)
    outputToConsole.set(true)
    ignoreFailures.set(false)
    filter {
        exclude("**/generated/**")
    }
}

// ── Shared config for all subprojects ───────────────────────
subprojects {
    apply(plugin = "io.gitlab.arturbosch.detekt")
    apply(plugin = "org.jlleitschuh.gradle.ktlint")
}
