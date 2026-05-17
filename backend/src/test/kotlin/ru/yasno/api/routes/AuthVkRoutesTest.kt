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
import ru.yasno.api.service.PasswordResetService
import ru.yasno.api.service.PasswordResetTokenRecord
import ru.yasno.api.service.PasswordResetTokenStore
import ru.yasno.api.service.VerifiedVkAccount
import ru.yasno.api.service.VkAuthService
import ru.yasno.api.service.VkAuthUserRecord
import ru.yasno.api.service.VkAuthUserStore
import ru.yasno.api.service.VkAuthorizationCode
import ru.yasno.api.service.VkIdentityVerifier

class AuthVkRoutesTest {

    @Test
    fun vkAuth_returnsAuthResponse_forValidVkAuthData() = testApplication {
        var savedRefreshToken: VkSavedRefreshToken? = null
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
                    vkAuthService = VkAuthService(
                        verifier = FixedVkVerifier(
                            VerifiedVkAccount(
                                subject = "vk-1",
                                email = "student@yasno.ru",
                            ),
                        ),
                        userStore = SingleVkUserStore(),
                    ),
                    saveRefreshToken = { userId, token, expiresAt ->
                        savedRefreshToken = VkSavedRefreshToken(userId, token, expiresAt)
                    },
                )
            }
        }

        val response = client.post("/api/v1/auth/vk") {
            header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            setBody("""{"code":"vk-code","device_id":"vk-device","code_verifier":"vk-code-verifier"}""")
        }

        assertEquals(HttpStatusCode.OK, response.status)
        val body = response.bodyAsText()
        assertTrue(body.contains("student@yasno.ru"))
        assertTrue(body.contains("access_token"))
        assertTrue(body.contains("refresh_token"))
        assertEquals("user-1", assertNotNull(savedRefreshToken).userId)
    }

    @Test
    fun vkAuth_returnsBadRequest_forBlankCode() = testApplication {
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
                    vkAuthService = VkAuthService(
                        verifier = FixedVkVerifier(null),
                        userStore = SingleVkUserStore(),
                    ),
                )
            }
        }

        val response = client.post("/api/v1/auth/vk") {
            header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            setBody("""{"code":" ","device_id":"vk-device","code_verifier":"vk-code-verifier"}""")
        }

        assertEquals(HttpStatusCode.BadRequest, response.status)
    }

    @Test
    fun vkAuth_returnsUnauthorized_forInvalidVkAuthData() = testApplication {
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
                    vkAuthService = VkAuthService(
                        verifier = FixedVkVerifier(null),
                        userStore = SingleVkUserStore(),
                    ),
                )
            }
        }

        val response = client.post("/api/v1/auth/vk") {
            header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            setBody("""{"code":"bad-code","device_id":"vk-device","code_verifier":"vk-code-verifier"}""")
        }

        assertEquals(HttpStatusCode.Unauthorized, response.status)
    }

    @Test
    fun vkAuth_returnsForbidden_forInactiveUser() = testApplication {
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
                    vkAuthService = VkAuthService(
                        verifier = FixedVkVerifier(
                            VerifiedVkAccount(
                                subject = "vk-1",
                                email = "student@yasno.ru",
                            ),
                        ),
                        userStore = SingleVkUserStore(isActive = false),
                    ),
                )
            }
        }

        val response = client.post("/api/v1/auth/vk") {
            header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            setBody("""{"code":"vk-code","device_id":"vk-device","code_verifier":"vk-code-verifier"}""")
        }

        assertEquals(HttpStatusCode.Forbidden, response.status)
    }

    @Test
    fun vkAuth_returnsConflict_forExistingEmailWithoutVkLink() = testApplication {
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
                    vkAuthService = VkAuthService(
                        verifier = FixedVkVerifier(
                            VerifiedVkAccount(
                                subject = "vk-other",
                                email = "student@yasno.ru",
                            ),
                        ),
                        userStore = SingleVkUserStore(vkSub = null),
                    ),
                )
            }
        }

        val response = client.post("/api/v1/auth/vk") {
            header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            setBody("""{"code":"vk-code","device_id":"vk-device","code_verifier":"vk-code-verifier"}""")
        }

        assertEquals(HttpStatusCode.Conflict, response.status)
    }

    @Test
    fun vkAuth_returnsServiceUnavailable_whenVkConfigIsMissing() = testApplication {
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
                    vkAuthService = VkAuthService(
                        verifier = null,
                        userStore = SingleVkUserStore(),
                    ),
                )
            }
        }

        val response = client.post("/api/v1/auth/vk") {
            header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            setBody("""{"code":"vk-code","device_id":"vk-device","code_verifier":"vk-code-verifier"}""")
        }

        assertEquals(HttpStatusCode.ServiceUnavailable, response.status)
    }
}

private data class VkSavedRefreshToken(
    val userId: String,
    val token: String,
    val expiresAt: Instant,
)

private class FixedVkVerifier(
    private val account: VerifiedVkAccount?,
) : VkIdentityVerifier {
    override suspend fun verify(authorizationCode: VkAuthorizationCode): VerifiedVkAccount? = account
}

private class SingleVkUserStore(
    private val isActive: Boolean = true,
    private val vkSub: String? = "vk-1",
) : VkAuthUserStore {
    private val record = VkAuthUserRecord(
        user = UserDto(
            id = "user-1",
            email = "student@yasno.ru",
            firstName = "Student",
            lastName = "VK",
            role = "student",
            isActive = isActive,
        ),
        vkSub = vkSub,
    )

    override fun findByVkSub(vkSub: String): VkAuthUserRecord? =
        record.takeIf { it.vkSub == vkSub }

    override fun findByUserId(userId: String): VkAuthUserRecord? =
        record.takeIf { it.user.id == userId }

    override fun findByEmail(email: String): VkAuthUserRecord? =
        record.takeIf { it.user.email == email }

    override fun linkVkSub(userId: String, vkSub: String): VkAuthUserRecord? =
        record.takeIf { it.user.id == userId }
            ?.copy(vkSub = vkSub)

    override fun createVkUser(account: VerifiedVkAccount): VkAuthUserRecord = record
}

private fun noopPasswordResetService(): PasswordResetService =
    PasswordResetService(
        findUserByEmail = { null },
        updatePasswordHash = { _, _ -> false },
        revokeAllRefreshTokens = { },
        tokenStore = VkNoopPasswordResetTokenStore,
        emailService = object : EmailService {
            override fun sendPasswordResetEmail(recipientEmail: String, resetLink: String) = Unit
        },
    )

private object VkNoopPasswordResetTokenStore : PasswordResetTokenStore {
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
