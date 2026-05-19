package ru.yasno.api.routes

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
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import ru.yasno.api.model.UserDto
import ru.yasno.api.plugins.configureSecurity
import ru.yasno.api.plugins.configureSerialization
import ru.yasno.api.plugins.configureStatusPages
import ru.yasno.api.service.EmailService
import ru.yasno.api.service.GoogleAuthService
import ru.yasno.api.service.GoogleAuthUserRecord
import ru.yasno.api.service.GoogleAuthUserStore
import ru.yasno.api.service.GoogleIdentityVerifier
import ru.yasno.api.service.PasswordResetService
import ru.yasno.api.service.PasswordResetTokenRecord
import ru.yasno.api.service.PasswordResetTokenStore
import ru.yasno.api.service.VerifiedGoogleAccount

class AuthGoogleRoutesTest {

    @Test
    fun googleAuth_returnsAuthResponse_forValidGoogleToken() = testApplication {
        var savedRefreshToken: SavedRefreshToken? = null
        environment {
            config = testJwtConfig()
        }
        application {
            configureSerialization()
            configureStatusPages()
            configureSecurity()
            routing {
                authRoutes(
                    passwordResetService = noopPasswordResetService(),
                    googleAuthService = GoogleAuthService(
                        verifier = FixedGoogleVerifier(
                            VerifiedGoogleAccount(
                                subject = "google-1",
                                email = "student@gmail.com",
                                emailVerified = true,
                            ),
                        ),
                        userStore = SingleGoogleUserStore(),
                    ),
                    saveRefreshToken = { userId, token, expiresAt ->
                        savedRefreshToken = SavedRefreshToken(userId, token, expiresAt)
                    },
                )
            }
        }

        val response = client.post("/api/v1/auth/google") {
            header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            setBody("""{"id_token":"valid-google-token"}""")
        }

        assertEquals(HttpStatusCode.OK, response.status)
        val body = response.bodyAsText()
        assertTrue(body.contains("student@gmail.com"))
        assertTrue(body.contains("access_token"))
        assertTrue(body.contains("refresh_token"))
        assertEquals("user-1", assertNotNull(savedRefreshToken).userId)
    }

    @Test
    fun googleAuth_returnsBadRequest_forBlankToken() = testApplication {
        environment {
            config = testJwtConfig()
        }
        application {
            configureSerialization()
            configureStatusPages()
            configureSecurity()
            routing {
                authRoutes(
                    passwordResetService = noopPasswordResetService(),
                    googleAuthService = GoogleAuthService(
                        verifier = FixedGoogleVerifier(null),
                        userStore = SingleGoogleUserStore(),
                    ),
                )
            }
        }

        val response = client.post("/api/v1/auth/google") {
            header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            setBody("""{"id_token":"   "}""")
        }

        assertEquals(HttpStatusCode.BadRequest, response.status)
    }

    @Test
    fun googleAuth_returnsUnauthorized_forInvalidGoogleToken() = testApplication {
        environment {
            config = testJwtConfig()
        }
        application {
            configureSerialization()
            configureStatusPages()
            configureSecurity()
            routing {
                authRoutes(
                    passwordResetService = noopPasswordResetService(),
                    googleAuthService = GoogleAuthService(
                        verifier = FixedGoogleVerifier(null),
                        userStore = SingleGoogleUserStore(),
                    ),
                )
            }
        }

        val response = client.post("/api/v1/auth/google") {
            header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            setBody("""{"id_token":"invalid-google-token"}""")
        }

        assertEquals(HttpStatusCode.Unauthorized, response.status)
    }

    @Test
    fun googleAuth_returnsForbidden_forInactiveUser() = testApplication {
        environment {
            config = testJwtConfig()
        }
        application {
            configureSerialization()
            configureStatusPages()
            configureSecurity()
            routing {
                authRoutes(
                    passwordResetService = noopPasswordResetService(),
                    googleAuthService = GoogleAuthService(
                        verifier = FixedGoogleVerifier(
                            VerifiedGoogleAccount(
                                subject = "google-1",
                                email = "student@gmail.com",
                                emailVerified = true,
                            ),
                        ),
                        userStore = SingleGoogleUserStore(isActive = false),
                    ),
                )
            }
        }

        val response = client.post("/api/v1/auth/google") {
            header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            setBody("""{"id_token":"valid-google-token"}""")
        }

        assertEquals(HttpStatusCode.Forbidden, response.status)
    }

    @Test
    fun googleAuth_returnsServiceUnavailable_whenGoogleClientIdsAreMissing() = testApplication {
        environment {
            config = testJwtConfig()
        }
        application {
            configureSerialization()
            configureStatusPages()
            configureSecurity()
            routing {
                authRoutes(
                    passwordResetService = noopPasswordResetService(),
                    googleAuthService = GoogleAuthService(
                        verifier = null,
                        userStore = SingleGoogleUserStore(),
                    ),
                )
            }
        }

        val response = client.post("/api/v1/auth/google") {
            header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            setBody("""{"id_token":"valid-google-token"}""")
        }

        assertEquals(HttpStatusCode.ServiceUnavailable, response.status)
    }
}

private data class SavedRefreshToken(
    val userId: String,
    val token: String,
    val expiresAt: Instant,
)

private class FixedGoogleVerifier(
    private val account: VerifiedGoogleAccount?,
) : GoogleIdentityVerifier {
    override suspend fun verify(idToken: String): VerifiedGoogleAccount? = account
}

private class SingleGoogleUserStore(
    private val isActive: Boolean = true,
) : GoogleAuthUserStore {
    private val record = GoogleAuthUserRecord(
        user = UserDto(
            id = "user-1",
            email = "student@gmail.com",
            firstName = "Student",
            lastName = "Google",
            role = "student",
            isActive = isActive,
        ),
        googleSub = "google-1",
    )

    override fun findByUserId(userId: String): GoogleAuthUserRecord? =
        record.takeIf { it.user.id == userId }

    override fun findByGoogleSub(googleSub: String): GoogleAuthUserRecord? =
        record.takeIf { it.googleSub == googleSub }

    override fun findByEmail(email: String): GoogleAuthUserRecord? =
        record.takeIf { it.user.email == email }

    override fun linkGoogleSub(userId: String, googleSub: String): GoogleAuthUserRecord? =
        record.takeIf { it.user.id == userId }

    override fun createGoogleUser(account: VerifiedGoogleAccount): GoogleAuthUserRecord = record
}

private fun noopPasswordResetService(): PasswordResetService =
    PasswordResetService(
        findUserByEmail = { null },
        updatePasswordHash = { _, _ -> false },
        revokeAllRefreshTokens = { },
        tokenStore = NoopPasswordResetTokenStore,
        emailService = object : EmailService {
            override fun sendPasswordResetEmail(recipientEmail: String, resetLink: String) = Unit
        },
    )

private object NoopPasswordResetTokenStore : PasswordResetTokenStore {
    override fun save(
        userId: String,
        tokenHash: String,
        expiresAt: Instant,
        requestedIp: String?,
        requestedUserAgent: String?,
    ) = Unit

    override fun findByTokenHash(tokenHash: String): PasswordResetTokenRecord? = null

    override fun invalidateActiveTokensForUser(userId: String, consumedAt: Instant) = Unit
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
