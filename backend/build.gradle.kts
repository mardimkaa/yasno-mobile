import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.ktor)
    alias(libs.plugins.kotlin.serialization)
}

group = "ru.yasno"
version = "0.1.0"

val isDevelopment: Boolean = project.ext.has("development")

application {
    mainClass.set("ru.yasno.api.ApplicationKt")

    applicationDefaultJvmArgs = listOf("-Dio.ktor.development=$isDevelopment")
}

// Pass dev environment variables when running locally via `./gradlew run -Pdevelopment`
tasks.named<JavaExec>("run") {
    fun env(key: String, developmentDefault: String): String? =
        System.getenv(key) ?: developmentDefault.takeIf { isDevelopment }

    val runEnvironment = buildMap {
        env("DATABASE_URL", "jdbc:postgresql://localhost:5432/yasno")?.let { put("DATABASE_URL", it) }
        env("DATABASE_USER", "yasno")?.let { put("DATABASE_USER", it) }
        env("DATABASE_PASSWORD", "yasno_local_dev_password")?.let { put("DATABASE_PASSWORD", it) }
        env("DATABASE_BASELINE_ON_MIGRATE", "false")?.let { put("DATABASE_BASELINE_ON_MIGRATE", it) }
        env("JWT_SECRET", "local-dev-jwt-secret-min-32-chars-only!!")?.let { put("JWT_SECRET", it) }
        env("MAIL_DELIVERY_MODE", "logging")?.let { put("MAIL_DELIVERY_MODE", it) }
        env("PUBLIC_API_HOST", "api.yasno.ru")?.let { put("PUBLIC_API_HOST", it) }
        env("RESET_PASSWORD_BASE_URL", "https://api.yasno.ru")?.let { put("RESET_PASSWORD_BASE_URL", it) }
        env("CORS_ALLOWED_HOSTS", "api.yasno.ru")?.let { put("CORS_ALLOWED_HOSTS", it) }
        env("PORT", "8080")?.let { put("PORT", it) }
    }
    environment(runEnvironment)
}

tasks.withType<ShadowJar>().configureEach {
    mergeServiceFiles()
}

dependencies {
    // ── Ktor Server ──────────────────────────────────────────
    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.netty)
    implementation(libs.ktor.server.content.negotiation)
    implementation(libs.ktor.server.auth)
    implementation(libs.ktor.server.auth.jwt)
    implementation(libs.ktor.server.status.pages)
    implementation(libs.ktor.server.cors)
    implementation(libs.ktor.server.call.logging)
    implementation(libs.ktor.server.config.yaml)
    implementation(libs.ktor.server.websockets)
    implementation(libs.ktor.server.conditional.headers)

    // ── Serialization ────────────────────────────────────────
    implementation(libs.ktor.serialization.json)

    // ── Database (Exposed + PostgreSQL) ──────────────────────
    implementation(libs.exposed.core)
    implementation(libs.exposed.dao)
    implementation(libs.exposed.jdbc)
    implementation(libs.exposed.java.time)
    implementation(libs.flyway.core)
    implementation(libs.flyway.database.postgresql)
    implementation(libs.postgresql)
    implementation(libs.hikari)

    // ── Security ─────────────────────────────────────────────
    implementation(libs.bcrypt)
    implementation(libs.google.api.client)
    implementation(libs.google.http.client.gson)
    implementation("com.sun.mail:jakarta.mail:2.0.1")

    // ── Logging ──────────────────────────────────────────────
    implementation(libs.logback)

    // ── Testing ──────────────────────────────────────────────
    testImplementation(libs.ktor.server.test.host)
    testImplementation(libs.kotlin.test.junit)
}
