package ru.yasno.api.auth

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.ktor.server.application.*
import java.util.*

class JwtConfig(environment: ApplicationEnvironment) {
    val secret: String = resolveSecret(environment)
    val issuer: String = environment.config.property("jwt.issuer").getString()
    val audience: String = environment.config.property("jwt.audience").getString()
    val realm: String = environment.config.property("jwt.realm").getString()
    private val accessExpireMs: Long = environment.config.property("jwt.accessTokenExpireMs").getString().toLong()
    private val refreshExpireMs: Long = environment.config.property("jwt.refreshTokenExpireMs").getString().toLong()

    private val algorithm = Algorithm.HMAC256(secret)

    val verifier = JWT.require(algorithm)
        .withIssuer(issuer)
        .withAudience(audience)
        .build()

    fun generateAccessToken(userId: String, role: String): String = JWT.create()
        .withIssuer(issuer)
        .withAudience(audience)
        .withSubject(userId)
        .withClaim("type", "access")
        .withClaim("role", role)
        .withExpiresAt(Date(System.currentTimeMillis() + accessExpireMs))
        .sign(algorithm)

    fun generateRefreshToken(userId: String): String = JWT.create()
        .withIssuer(issuer)
        .withAudience(audience)
        .withSubject(userId)
        .withJWTId(UUID.randomUUID().toString())
        .withClaim("type", "refresh")
        .withExpiresAt(Date(System.currentTimeMillis() + refreshExpireMs))
        .sign(algorithm)

    fun getExpiresInSeconds(): Long = accessExpireMs / 1000

    companion object {
        internal const val MIN_SECRET_LENGTH = 32
        internal const val LOCAL_DEV_JWT_SECRET = "local-dev-jwt-secret-min-32-chars-only!!"
        private const val ERROR_MESSAGE = "JWT_SECRET must be set to a non-default value of at least 32 characters"

        private val devOnlySecrets = setOf(
            "dev-secret-key-at-least-32-chars-long!!",
            LOCAL_DEV_JWT_SECRET,
        )

        private val alwaysRejectedSecrets = setOf(
            "change-me-in-production-min-32-chars!!",
        )

        internal fun resolveSecret(
            environment: ApplicationEnvironment,
            envSecret: String? = System.getenv("JWT_SECRET"),
        ): String = resolveSecret(
            envSecret = envSecret,
            configSecret = environment.config.propertyOrNull("jwt.secret")?.getString(),
            isDevelopmentMode = isDevelopmentMode(environment),
        )

        internal fun resolveSecret(
            envSecret: String?,
            configSecret: String?,
            isDevelopmentMode: Boolean,
        ): String {
            if (envSecret != null) {
                return validateJwtSecret(envSecret, isDevelopmentMode)
            }

            if (!isDevelopmentMode) {
                throw IllegalStateException(ERROR_MESSAGE)
            }

            return validateJwtSecret(configSecret, isDevelopmentMode = true)
        }

        internal fun validateJwtSecret(secret: String?, isDevelopmentMode: Boolean): String {
            val normalized = secret?.trim()
            if (normalized.isNullOrEmpty()) {
                throw IllegalStateException(ERROR_MESSAGE)
            }
            if (normalized.length < MIN_SECRET_LENGTH) {
                throw IllegalStateException(ERROR_MESSAGE)
            }
            if (normalized in alwaysRejectedSecrets) {
                throw IllegalStateException(ERROR_MESSAGE)
            }
            if (!isDevelopmentMode && normalized in devOnlySecrets) {
                throw IllegalStateException(ERROR_MESSAGE)
            }
            return normalized
        }

        internal fun isDevelopmentMode(environment: ApplicationEnvironment): Boolean =
            isTruthy(System.getProperty("io.ktor.development")) ||
                isTruthy(environment.config.propertyOrNull("ktor.development")?.getString())

        private fun isTruthy(value: String?): Boolean =
            value.equals("true", ignoreCase = true) || value == "1"
    }
}
