package ru.yasno.api.auth

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class JwtConfigTest {

    @Test
    fun validateJwtSecret_rejectsMissingSecretInProductionMode() {
        assertFailsWith<IllegalStateException> {
            JwtConfig.validateJwtSecret(null, isDevelopmentMode = false)
        }
    }

    @Test
    fun validateJwtSecret_rejectsBlankSecret() {
        assertFailsWith<IllegalStateException> {
            JwtConfig.validateJwtSecret("   ", isDevelopmentMode = false)
        }
    }

    @Test
    fun validateJwtSecret_rejectsLegacyDevSecretOutsideDevelopmentMode() {
        assertFailsWith<IllegalStateException> {
            JwtConfig.validateJwtSecret(
                "dev-secret-key-at-least-32-chars-long!!",
                isDevelopmentMode = false,
            )
        }
    }

    @Test
    fun validateJwtSecret_rejectsProductionPlaceholderSecret() {
        assertFailsWith<IllegalStateException> {
            JwtConfig.validateJwtSecret(
                "change-me-in-production-min-32-chars!!",
                isDevelopmentMode = false,
            )
        }
    }

    @Test
    fun validateJwtSecret_rejectsShortSecret() {
        assertFailsWith<IllegalStateException> {
            JwtConfig.validateJwtSecret("too-short", isDevelopmentMode = false)
        }
    }

    @Test
    fun validateJwtSecret_acceptsStrongNonDefaultSecret() {
        val secret = "strong-production-jwt-secret-32chars!!"

        assertEquals(secret, JwtConfig.validateJwtSecret(secret, isDevelopmentMode = false))
    }

    @Test
    fun validateJwtSecret_acceptsExplicitDevOnlySecretInDevelopmentMode() {
        assertEquals(
            JwtConfig.LOCAL_DEV_JWT_SECRET,
            JwtConfig.validateJwtSecret(
                JwtConfig.LOCAL_DEV_JWT_SECRET,
                isDevelopmentMode = true,
            ),
        )
    }

    @Test
    fun resolveSecret_rejectsConfigFallbackOutsideDevelopmentMode() {
        assertFailsWith<IllegalStateException> {
            JwtConfig.resolveSecret(
                envSecret = null,
                configSecret = "strong-config-secret-still-not-env-32!!",
                isDevelopmentMode = false,
            )
        }
    }

    @Test
    fun resolveSecret_acceptsConfigFallbackInDevelopmentMode() {
        assertEquals(
            JwtConfig.LOCAL_DEV_JWT_SECRET,
            JwtConfig.resolveSecret(
                envSecret = null,
                configSecret = JwtConfig.LOCAL_DEV_JWT_SECRET,
                isDevelopmentMode = true,
            ),
        )
    }
}
