package ru.yasno.api.routes

import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.config.MapApplicationConfig
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import ru.yasno.api.plugins.configureSecurity
import ru.yasno.api.plugins.configureSerialization
import ru.yasno.api.plugins.configureStatusPages
import ru.yasno.api.service.EmailService
import ru.yasno.api.service.PasswordResetService
import ru.yasno.api.service.PasswordResetTokenRecord
import ru.yasno.api.service.PasswordResetTokenStore
import ru.yasno.api.service.PasswordResetUser

class PasswordResetRoutesTest {

    @Test
    fun requestReset_returnsAccepted_forUnknownEmail() = testApplication {
        environment {
            config = testJwtConfig()
        }
        application {
            configureSerialization()
            configureStatusPages()
            configureSecurity()
            routing {
                authRoutes(passwordResetService = buildService())
            }
        }

        val response = client.post("/api/v1/auth/password/reset") {
            header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            setBody("""{"email":"missing@yasno.ru"}""")
        }

        assertEquals(HttpStatusCode.Accepted, response.status)
    }

    @Test
    fun validate_returnsGone_forExpiredToken() = testApplication {
        val tokenStore = InMemoryPasswordResetTokenStore()
        val now = Instant.parse("2026-04-13T12:00:00Z")
        tokenStore.save(
            userId = "user-1",
            tokenHash = PasswordResetService.hashTokenForTest("valid-reset-token-1234567890ABCDE"),
            expiresAt = now.minusSeconds(60),
            requestedIp = "127.0.0.1",
            requestedUserAgent = "JUnit",
        )

        environment {
            config = testJwtConfig()
        }
        application {
            configureSerialization()
            configureStatusPages()
            configureSecurity()
            routing {
                authRoutes(
                    passwordResetService = buildService(
                        tokenStore = tokenStore,
                        now = now,
                    ),
                )
            }
        }

        val response = client.get("/api/v1/auth/password/reset/validate?token=valid-reset-token-1234567890ABCDE")

        assertEquals(HttpStatusCode.Gone, response.status)
        assertTrue(response.bodyAsText().contains("expired"))
    }

    @Test
    fun confirm_returnsNoContent_forValidToken() = testApplication {
        val tokenStore = InMemoryPasswordResetTokenStore()
        val now = Instant.parse("2026-04-13T12:00:00Z")
        tokenStore.save(
            userId = "user-1",
            tokenHash = PasswordResetService.hashTokenForTest("valid-reset-token-1234567890ABCDE"),
            expiresAt = now.plusSeconds(300),
            requestedIp = "127.0.0.1",
            requestedUserAgent = "JUnit",
        )

        environment {
            config = testJwtConfig()
        }
        application {
            configureSerialization()
            configureStatusPages()
            configureSecurity()
            routing {
                authRoutes(
                    passwordResetService = buildService(
                        tokenStore = tokenStore,
                        now = now,
                    ),
                )
            }
        }

        val response = client.post("/api/v1/auth/password/reset/confirm") {
            header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            setBody(
                """
                {
                  "token":"valid-reset-token-1234567890ABCDE",
                  "new_password":"newPassword123"
                }
                """.trimIndent(),
            )
        }

        assertEquals(HttpStatusCode.NoContent, response.status)
    }

    private fun buildService(
        tokenStore: InMemoryPasswordResetTokenStore = InMemoryPasswordResetTokenStore(),
        now: Instant = Instant.parse("2026-04-13T12:00:00Z"),
    ): PasswordResetService =
        PasswordResetService(
            findUserByEmail = { email ->
                if (email == "student@yasno.ru") PasswordResetUser("user-1", email) else null
            },
            updatePasswordHash = { _, _ -> true },
            revokeAllRefreshTokens = { },
            tokenStore = tokenStore,
            emailService = object : EmailService {
                override fun sendPasswordResetEmail(recipientEmail: String, resetLink: String) = Unit
            },
            clock = Clock.fixed(now, ZoneOffset.UTC),
            resetBaseUrl = "https://yasno.ru",
            tokenGenerator = { "valid-reset-token-1234567890ABCDE" },
        )
}

private fun testJwtConfig() = MapApplicationConfig(
    "ktor.development" to "true",
    "jwt.secret" to "test-secret-key-at-least-32-characters",
    "jwt.issuer" to "yasno-test",
    "jwt.audience" to "yasno-test-audience",
    "jwt.realm" to "yasno-test-realm",
    "jwt.accessTokenExpireMs" to "3600000",
    "jwt.refreshTokenExpireMs" to "2592000000",
)

private class InMemoryPasswordResetTokenStore : PasswordResetTokenStore {
    private val tokens = mutableListOf<StoredResetToken>()

    override fun save(
        userId: String,
        tokenHash: String,
        expiresAt: Instant,
        requestedIp: String?,
        requestedUserAgent: String?,
    ) {
        tokens += StoredResetToken(
            id = "token-${tokens.size + 1}",
            userId = userId,
            tokenHash = tokenHash,
            expiresAt = expiresAt,
            consumedAt = null,
        )
    }

    override fun findByTokenHash(tokenHash: String): PasswordResetTokenRecord? =
        tokens.firstOrNull { it.tokenHash == tokenHash }?.toRecord()

    override fun invalidateActiveTokensForUser(userId: String, consumedAt: Instant) {
        tokens.replaceAll { token ->
            if (token.userId == userId && token.consumedAt == null) token.copy(consumedAt = consumedAt) else token
        }
    }
}

private data class StoredResetToken(
    val id: String,
    val userId: String,
    val tokenHash: String,
    val expiresAt: Instant,
    val consumedAt: Instant?,
) {
    fun toRecord(): PasswordResetTokenRecord = PasswordResetTokenRecord(
        id = id,
        userId = userId,
        expiresAt = expiresAt,
        consumedAt = consumedAt,
    )
}
