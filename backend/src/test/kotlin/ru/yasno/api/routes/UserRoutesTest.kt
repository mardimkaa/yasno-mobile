package ru.yasno.api.routes

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.config.MapApplicationConfig
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import java.util.Date
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import ru.yasno.api.model.AuthLinksResponse
import ru.yasno.api.model.UserDto
import ru.yasno.api.plugins.configureSecurity
import ru.yasno.api.plugins.configureSerialization
import ru.yasno.api.plugins.configureStatusPages
import ru.yasno.api.service.AuthProvider
import ru.yasno.api.service.GoogleAuthService
import ru.yasno.api.service.GoogleAuthUserRecord
import ru.yasno.api.service.GoogleAuthUserStore
import ru.yasno.api.service.GoogleIdentityVerifier
import ru.yasno.api.service.VerifiedGoogleAccount
import ru.yasno.api.service.VerifiedVkAccount
import ru.yasno.api.service.VkAuthService
import ru.yasno.api.service.VkAuthUserRecord
import ru.yasno.api.service.VkAuthUserStore
import ru.yasno.api.service.VkAuthorizationCode
import ru.yasno.api.service.VkIdentityVerifier

class UserRoutesTest {

    @Test
    fun linkVk_requiresAuthentication() = testApplication {
        environment {
            config = userRoutesTestJwtConfig()
        }
        application {
            configureUserRoutesTestApp(buildVkAuthService())
        }

        val response = client.post("/api/v1/users/me/auth-links/vk") {
            header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            setBody("""{"code":"vk-code","device_id":"vk-device","code_verifier":"vk-code-verifier"}""")
        }

        assertEquals(HttpStatusCode.Unauthorized, response.status)
    }

    @Test
    fun linkVk_returnsAuthLinkResponse_forValidVkAuthData() = testApplication {
        val store = UserRoutesVkUserStore()
        val accessToken = userRoutesAccessToken("user-1")
        environment {
            config = userRoutesTestJwtConfig()
        }
        application {
            configureUserRoutesTestApp(
                buildVkAuthService(
                    verifier = UserRoutesVkVerifier(
                        VerifiedVkAccount(
                            subject = "vk-1",
                            email = "student@yasno.ru",
                        ),
                    ),
                    store = store,
                ),
            )
        }

        val response = client.post("/api/v1/users/me/auth-links/vk") {
            header(HttpHeaders.Authorization, "Bearer $accessToken")
            header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            setBody("""{"code":"vk-code","device_id":"vk-device","code_verifier":"vk-code-verifier"}""")
        }

        assertEquals(HttpStatusCode.OK, response.status)
        assertTrue(response.bodyAsText().contains(""""vk_linked":true"""))
        assertEquals("vk-1", store.currentRecord.vkSub)
    }

    @Test
    fun linkVk_returnsBadRequest_forBlankRequestField() = testApplication {
        val accessToken = userRoutesAccessToken("user-1")
        environment {
            config = userRoutesTestJwtConfig()
        }
        application {
            configureUserRoutesTestApp(buildVkAuthService())
        }

        val response = client.post("/api/v1/users/me/auth-links/vk") {
            header(HttpHeaders.Authorization, "Bearer $accessToken")
            header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            setBody("""{"code":" ","device_id":"vk-device","code_verifier":"vk-code-verifier"}""")
        }

        assertEquals(HttpStatusCode.BadRequest, response.status)
    }

    @Test
    fun linkVk_returnsUnauthorized_forInvalidVkAuthData() = testApplication {
        val accessToken = userRoutesAccessToken("user-1")
        environment {
            config = userRoutesTestJwtConfig()
        }
        application {
            configureUserRoutesTestApp(
                buildVkAuthService(verifier = UserRoutesVkVerifier(account = null)),
            )
        }

        val response = client.post("/api/v1/users/me/auth-links/vk") {
            header(HttpHeaders.Authorization, "Bearer $accessToken")
            header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            setBody("""{"code":"bad-code","device_id":"vk-device","code_verifier":"vk-code-verifier"}""")
        }

        assertEquals(HttpStatusCode.Unauthorized, response.status)
    }

    @Test
    fun linkVk_returnsForbidden_forInactiveCurrentUser() = testApplication {
        val accessToken = userRoutesAccessToken("user-1")
        environment {
            config = userRoutesTestJwtConfig()
        }
        application {
            configureUserRoutesTestApp(
                buildVkAuthService(
                    verifier = UserRoutesVkVerifier(
                        VerifiedVkAccount(subject = "vk-1", email = "student@yasno.ru"),
                    ),
                    store = UserRoutesVkUserStore(isActive = false),
                ),
            )
        }

        val response = client.post("/api/v1/users/me/auth-links/vk") {
            header(HttpHeaders.Authorization, "Bearer $accessToken")
            header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            setBody("""{"code":"vk-code","device_id":"vk-device","code_verifier":"vk-code-verifier"}""")
        }

        assertEquals(HttpStatusCode.Forbidden, response.status)
    }

    @Test
    fun linkVk_returnsConflict_forVkEmailMismatch() = testApplication {
        val accessToken = userRoutesAccessToken("user-1")
        environment {
            config = userRoutesTestJwtConfig()
        }
        application {
            configureUserRoutesTestApp(
                buildVkAuthService(
                    verifier = UserRoutesVkVerifier(
                        VerifiedVkAccount(subject = "vk-1", email = "other@yasno.ru"),
                    ),
                ),
            )
        }

        val response = client.post("/api/v1/users/me/auth-links/vk") {
            header(HttpHeaders.Authorization, "Bearer $accessToken")
            header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            setBody("""{"code":"vk-code","device_id":"vk-device","code_verifier":"vk-code-verifier"}""")
        }

        assertEquals(HttpStatusCode.Conflict, response.status)
    }

    @Test
    fun linkVk_returnsServiceUnavailable_whenVkConfigIsMissing() = testApplication {
        val accessToken = userRoutesAccessToken("user-1")
        environment {
            config = userRoutesTestJwtConfig()
        }
        application {
            configureUserRoutesTestApp(buildVkAuthService(verifier = null))
        }

        val response = client.post("/api/v1/users/me/auth-links/vk") {
            header(HttpHeaders.Authorization, "Bearer $accessToken")
            header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            setBody("""{"code":"vk-code","device_id":"vk-device","code_verifier":"vk-code-verifier"}""")
        }

        assertEquals(HttpStatusCode.ServiceUnavailable, response.status)
    }
}

private fun Application.configureUserRoutesTestApp(
    vkAuthService: VkAuthService,
    googleAuthService: GoogleAuthService = noopGoogleAuthService(),
    links: AuthLinksResponse = AuthLinksResponse(vkLinked = true, googleLinked = false, hasPassword = true),
) {
    configureSerialization()
    configureStatusPages()
    configureSecurity()
    routing {
        userRoutes(
            vkAuthService = vkAuthService,
            googleAuthService = googleAuthService,
            loadAuthLinks = { _ -> links },
            unlinkProvider = { _, _ -> },
        )
    }
}

private fun noopGoogleAuthService(): GoogleAuthService =
    GoogleAuthService(
        verifier = object : GoogleIdentityVerifier {
            override suspend fun verify(idToken: String): VerifiedGoogleAccount? = null
        },
        userStore = object : GoogleAuthUserStore {
            override fun findByUserId(userId: String): GoogleAuthUserRecord? = null
            override fun findByGoogleSub(googleSub: String): GoogleAuthUserRecord? = null
            override fun findByEmail(email: String): GoogleAuthUserRecord? = null
            override fun linkGoogleSub(userId: String, googleSub: String): GoogleAuthUserRecord? = null
            override fun createGoogleUser(account: VerifiedGoogleAccount): GoogleAuthUserRecord =
                error("not used in VK tests")
        },
    )

private fun buildVkAuthService(
    verifier: VkIdentityVerifier? = UserRoutesVkVerifier(
        VerifiedVkAccount(subject = "vk-1", email = "student@yasno.ru"),
    ),
    store: VkAuthUserStore = UserRoutesVkUserStore(),
): VkAuthService =
    VkAuthService(
        verifier = verifier,
        userStore = store,
    )

private class UserRoutesVkVerifier(
    private val account: VerifiedVkAccount?,
) : VkIdentityVerifier {
    override suspend fun verify(authorizationCode: VkAuthorizationCode): VerifiedVkAccount? = account
}

private class UserRoutesVkUserStore(
    private val isActive: Boolean = true,
    private val initialVkSub: String? = null,
    linkedRecord: VkAuthUserRecord? = null,
) : VkAuthUserStore {
    var currentRecord = userRoutesVkRecord(vkSub = initialVkSub, isActive = isActive)
        private set
    private val linkedRecord = linkedRecord

    override fun findByUserId(userId: String): VkAuthUserRecord? =
        currentRecord.takeIf { it.user.id == userId }

    override fun findByVkSub(vkSub: String): VkAuthUserRecord? =
        when {
            currentRecord.vkSub == vkSub -> currentRecord
            linkedRecord?.vkSub == vkSub -> linkedRecord
            else -> null
        }

    override fun findByEmail(email: String): VkAuthUserRecord? =
        currentRecord.takeIf { it.user.email == email }

    override fun linkVkSub(
        userId: String,
        vkSub: String,
    ): VkAuthUserRecord? {
        if (currentRecord.user.id != userId) return null
        currentRecord = currentRecord.copy(vkSub = vkSub)
        return currentRecord
    }

    override fun createVkUser(account: VerifiedVkAccount): VkAuthUserRecord = currentRecord
}

private fun userRoutesVkRecord(
    userId: String = "user-1",
    email: String = "student@yasno.ru",
    vkSub: String? = null,
    isActive: Boolean = true,
): VkAuthUserRecord =
    VkAuthUserRecord(
        user =
            UserDto(
                id = userId,
                email = email,
                firstName = "Student",
                lastName = "VK",
                role = "student",
                isActive = isActive,
            ),
        vkSub = vkSub,
    )

private fun userRoutesTestJwtConfig() = MapApplicationConfig(
    "ktor.development" to "true",
    "jwt.secret" to "test-secret-key-at-least-32-characters",
    "jwt.issuer" to "yasno-test",
    "jwt.audience" to "yasno-test-audience",
    "jwt.realm" to "yasno-test-realm",
    "jwt.accessTokenExpireMs" to "3600000",
    "jwt.refreshTokenExpireMs" to "2592000000",
)

private fun userRoutesAccessToken(
    userId: String,
    role: String = "student",
): String =
    JWT.create()
        .withIssuer(USER_ROUTES_JWT_ISSUER)
        .withAudience(USER_ROUTES_JWT_AUDIENCE)
        .withSubject(userId)
        .withClaim("type", "access")
        .withClaim("role", role)
        .withExpiresAt(Date(System.currentTimeMillis() + 3_600_000L))
        .sign(Algorithm.HMAC256(USER_ROUTES_JWT_SECRET))

private const val USER_ROUTES_JWT_SECRET = "test-secret-key-at-least-32-characters"
private const val USER_ROUTES_JWT_ISSUER = "yasno-test"
private const val USER_ROUTES_JWT_AUDIENCE = "yasno-test-audience"
