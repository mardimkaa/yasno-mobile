package ru.yasno.api.config

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import io.ktor.server.application.*
import org.jetbrains.exposed.sql.Database
import org.flywaydb.core.Flyway
import ru.yasno.api.repository.EventResponsibilityRepository

fun Application.configureDatabaseAndMigrate() {
    val dbUrl = System.getenv("DATABASE_URL")
        ?: environment.config.property("database.url").getString()
    val dbUser = System.getenv("DATABASE_USER")
        ?: environment.config.property("database.user").getString()
    val dbPassword = resolveDatabasePassword(environment)
    val baselineOnMigrate = parseDatabaseBaselineOnMigrate(System.getenv("DATABASE_BASELINE_ON_MIGRATE"))
    val maxPoolSize = environment.config.property("database.maxPoolSize").getString().toInt()

    runFlywayMigrations(dbUrl, dbUser, dbPassword, baselineOnMigrate)

    val hikariConfig = HikariConfig().apply {
        jdbcUrl = dbUrl
        username = dbUser
        password = dbPassword
        driverClassName = "org.postgresql.Driver"
        maximumPoolSize = maxPoolSize
        isAutoCommit = false
        transactionIsolation = "TRANSACTION_REPEATABLE_READ"
        validate()
    }

    val dataSource = HikariDataSource(hikariConfig)
    Database.connect(dataSource)

    EventResponsibilityRepository.ensurePrimaryResponsibilities()

    log.info("Database connection initialized")
}

private const val DATABASE_PASSWORD_ERROR =
    "DATABASE_PASSWORD must be set to a non-default value for production-like startup"

private val devOnlyDatabasePasswords = setOf(
    "yasno_secret",
    "yasno_local_dev_password",
)

internal fun resolveDatabasePassword(
    environment: ApplicationEnvironment,
    envPassword: String? = System.getenv("DATABASE_PASSWORD"),
): String = resolveDatabasePassword(
    envPassword = envPassword,
    configPassword = environment.config.propertyOrNull("database.password")?.getString(),
    isDevelopmentMode = isDevelopmentMode(environment),
)

internal fun resolveDatabasePassword(
    envPassword: String?,
    configPassword: String?,
    isDevelopmentMode: Boolean,
): String {
    if (envPassword != null) {
        return validateDatabasePassword(envPassword, isDevelopmentMode)
    }

    if (!isDevelopmentMode) {
        throw IllegalStateException(DATABASE_PASSWORD_ERROR)
    }

    return validateDatabasePassword(configPassword, isDevelopmentMode = true)
}

internal fun validateDatabasePassword(password: String?, isDevelopmentMode: Boolean): String {
    val normalized = password?.trim()
    if (normalized.isNullOrEmpty()) {
        throw IllegalStateException(DATABASE_PASSWORD_ERROR)
    }
    if (!isDevelopmentMode && normalized in devOnlyDatabasePasswords) {
        throw IllegalStateException(DATABASE_PASSWORD_ERROR)
    }
    return normalized
}

private fun isDevelopmentMode(environment: ApplicationEnvironment): Boolean =
    isTruthy(System.getProperty("io.ktor.development")) ||
        isTruthy(environment.config.propertyOrNull("ktor.development")?.getString())

private fun isTruthy(value: String?): Boolean =
    value.equals("true", ignoreCase = true) || value == "1"

internal fun parseDatabaseBaselineOnMigrate(value: String?): Boolean {
    return when (value?.trim()?.lowercase()) {
        null, "", "false", "0", "no", "off" -> false
        "true", "1", "yes", "on" -> true
        else -> throw IllegalStateException(
            "DATABASE_BASELINE_ON_MIGRATE must be one of: true, false, 1, 0, yes, no, on, off",
        )
    }
}

internal fun runFlywayMigrations(
    dbUrl: String,
    dbUser: String,
    dbPassword: String,
    baselineOnMigrate: Boolean,
) {
    Flyway.configure()
        .dataSource(dbUrl, dbUser, dbPassword)
        .locations("classpath:db/migration")
        .baselineOnMigrate(baselineOnMigrate)
        .baselineVersion("1")
        .validateOnMigrate(true)
        .outOfOrder(false)
        .cleanDisabled(true)
        .load()
        .migrate()
}
