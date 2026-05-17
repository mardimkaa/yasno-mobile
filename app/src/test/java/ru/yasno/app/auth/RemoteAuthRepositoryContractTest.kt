package ru.yasno.app.auth

import com.google.common.truth.Truth.assertThat
import io.mockk.Runs
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Before
import org.junit.Test
import ru.yasno.app.data.local.PreferencesManager
import ru.yasno.app.testutil.TestApiFactory
import ru.yasno.app.testutil.TestTokenStorage
import ru.yasno.app.testutil.awaitUntil
import ru.yasno.app.testutil.enqueueEmptyResponse
import ru.yasno.app.testutil.enqueueJsonFixture

class RemoteAuthRepositoryContractTest {
    private lateinit var mockWebServer: MockWebServer
    private lateinit var preferencesManager: PreferencesManager

    @Before
    fun setUp() {
        preferencesManager = mockk(relaxed = true)
        every { preferencesManager.clear() } just Runs
        mockWebServer = MockWebServer().apply { start() }
    }

    @After
    fun tearDown() {
        mockWebServer.shutdown()
    }

    @Test
    fun login_persistsTokens_andUpdatesAuthState() =
        runTest {
            val tokenStorage = TestTokenStorage()
            mockWebServer.enqueueJsonFixture("fixtures/auth/login_success.json")

            val repository = createRepository(tokenStorage)
            val user = repository.login("user@example.com", "password123").getOrThrow()

            assertThat(user.id).isEqualTo("user-1")
            assertThat(repository.authState.value.isAuthenticated).isTrue()
            assertThat(tokenStorage.getAccessToken()).isEqualTo("access-token-1")
            assertThat(tokenStorage.getRefreshToken()).isEqualTo("refresh-token-1")

            val request = mockWebServer.takeRequest()
            assertThat(request.method).isEqualTo("POST")
            assertThat(request.requestUrl?.encodedPath).isEqualTo("/api/v1/auth/login")
        }

    @Test
    fun register_persistsTokens_andUsesBackendContract() =
        runTest {
            val tokenStorage = TestTokenStorage()
            mockWebServer.enqueueJsonFixture("fixtures/auth/register_success.json")

            val repository = createRepository(tokenStorage)
            val user =
                repository.register(
                    email = "new@example.com",
                    password = "password123",
                    firstName = "Anna",
                    lastName = "Smirnova",
                    middleName = null,
                ).getOrThrow()

            assertThat(user.email).isEqualTo("new@example.com")
            assertThat(tokenStorage.getAccessToken()).isEqualTo("access-token-2")
            assertThat(tokenStorage.getRefreshToken()).isEqualTo("refresh-token-2")

            val request = mockWebServer.takeRequest()
            assertThat(request.requestUrl?.encodedPath).isEqualTo("/api/v1/auth/register")
        }

    @Test
    fun loginWithGoogle_persistsTokens_andUsesBackendContract() =
        runTest {
            val tokenStorage = TestTokenStorage()
            mockWebServer.enqueueJsonFixture("fixtures/auth/login_success.json")

            val repository = createRepository(tokenStorage)
            val result = repository.loginWithGoogle("google-id-token-1").getOrThrow()

            assertThat(result.user.id).isEqualTo("user-1")
            // login_success.json fixture doesn't carry is_new_user, so default false applies.
            assertThat(result.isNewUser).isFalse()
            assertThat(repository.authState.value.isAuthenticated).isTrue()
            assertThat(tokenStorage.getAccessToken()).isEqualTo("access-token-1")
            assertThat(tokenStorage.getRefreshToken()).isEqualTo("refresh-token-1")

            val request = mockWebServer.takeRequest()
            assertThat(request.method).isEqualTo("POST")
            assertThat(request.requestUrl?.encodedPath).isEqualTo("/api/v1/auth/google")
            assertThat(request.getHeader("Authorization")).isNull()
            assertThat(request.body.readUtf8()).contains("\"id_token\":\"google-id-token-1\"")
        }

    @Test
    fun loginWithGoogle_mapsConflictToGoogleSpecificMessage() =
        runTest {
            val tokenStorage = TestTokenStorage()
            mockWebServer.enqueueEmptyResponse(code = 409)

            val repository = createRepository(tokenStorage)
            val result = repository.loginWithGoogle("google-id-token-1")

            assertThat(result.isFailure).isTrue()
            assertThat(result.exceptionOrNull()?.message).isEqualTo(
                "Не удалось привязать Google аккаунт. " +
                    "Войдите по email и паролю или выберите другой Google аккаунт",
            )

            val request = mockWebServer.takeRequest()
            assertThat(request.requestUrl?.encodedPath).isEqualTo("/api/v1/auth/google")
            assertThat(request.getHeader("Authorization")).isNull()
        }

    @Test
    fun loginWithGoogle_mapsServiceUnavailableToGoogleSpecificMessage() =
        runTest {
            val tokenStorage = TestTokenStorage()
            mockWebServer.enqueueEmptyResponse(code = 503)

            val repository = createRepository(tokenStorage)
            val result = repository.loginWithGoogle("google-id-token-1")

            assertThat(result.isFailure).isTrue()
            assertThat(result.exceptionOrNull()?.message).isEqualTo("Вход через Google временно недоступен")
        }

    @Test
    fun loginWithVk_persistsTokens_andUsesBackendContract() =
        runTest {
            val tokenStorage = TestTokenStorage()
            mockWebServer.enqueueJsonFixture("fixtures/auth/login_success.json")

            val repository =
                createRepository(
                    tokenStorage = tokenStorage,
                    vkIdAuthDataSource =
                        FixedVkIdAuthDataSource(
                            VkAuthCode(
                                code = "vk-code-1",
                                deviceId = "vk-device-1",
                            ),
                        ),
                )
            val result = repository.loginWithVk().getOrThrow()

            assertThat(result.user.id).isEqualTo("user-1")
            // login_success.json fixture doesn't carry is_new_user, so default false applies.
            assertThat(result.isNewUser).isFalse()
            assertThat(repository.authState.value.isAuthenticated).isTrue()
            assertThat(tokenStorage.getAccessToken()).isEqualTo("access-token-1")
            assertThat(tokenStorage.getRefreshToken()).isEqualTo("refresh-token-1")

            val request = mockWebServer.takeRequest()
            val body = request.body.readUtf8()
            assertThat(request.method).isEqualTo("POST")
            assertThat(request.requestUrl?.encodedPath).isEqualTo("/api/v1/auth/vk")
            assertThat(request.getHeader("Authorization")).isNull()
            assertThat(body).contains("\"code\":\"vk-code-1\"")
            assertThat(body).contains("\"device_id\":\"vk-device-1\"")
            assertThat(body).contains("\"code_verifier\":\"test-code-verifier\"")
        }

    @Test
    fun loginWithVk_mapsConflictToVkSpecificMessage() =
        runTest {
            val tokenStorage = TestTokenStorage()
            mockWebServer.enqueueEmptyResponse(code = 409)

            val repository = createRepository(tokenStorage)
            val result = repository.loginWithVk()

            assertThat(result.isFailure).isTrue()
            assertThat(result.exceptionOrNull()?.message)
                .isEqualTo("VK ID уже связан с другим аккаунтом или email занят. Войдите по email и паролю")

            val request = mockWebServer.takeRequest()
            assertThat(request.requestUrl?.encodedPath).isEqualTo("/api/v1/auth/vk")
            assertThat(request.getHeader("Authorization")).isNull()
        }

    @Test
    fun loginWithVk_mapsServiceUnavailableToVkSpecificMessage() =
        runTest {
            val tokenStorage = TestTokenStorage()
            mockWebServer.enqueueEmptyResponse(code = 503)

            val repository = createRepository(tokenStorage)
            val result = repository.loginWithVk()

            assertThat(result.isFailure).isTrue()
            assertThat(result.exceptionOrNull()?.message).isEqualTo("Вход через VK ID временно недоступен")
        }

    @Test
    fun loginWithVk_mapsSdkFailureToVkSpecificMessage() =
        runTest {
            val tokenStorage = TestTokenStorage()
            val repository =
                createRepository(
                    tokenStorage = tokenStorage,
                    vkIdAuthDataSource =
                        FixedVkIdAuthDataSource(
                            Result.failure(VkIdAuthException()),
                        ),
                )

            val result = repository.loginWithVk()

            assertThat(result.isFailure).isTrue()
            assertThat(result.exceptionOrNull()?.message).isEqualTo("Не удалось выполнить вход через VK ID")
            assertThat(mockWebServer.requestCount).isEqualTo(0)
        }

    @Test
    fun getAuthLinks_usesBackendContract_withAuthHeader() =
        runTest {
            val tokenStorage = TestTokenStorage()
            mockWebServer.enqueueJsonFixture("fixtures/auth/login_success.json")
            val repository = createRepository(tokenStorage)
            repository.login("user@example.com", "password123").getOrThrow()
            mockWebServer.takeRequest()

            mockWebServer.enqueueAuthLinksResponse(vkLinked = true)

            val links = repository.getAuthLinks().getOrThrow()

            assertThat(links.vkLinked).isTrue()

            val request = mockWebServer.takeRequest()
            assertThat(request.method).isEqualTo("GET")
            assertThat(request.requestUrl?.encodedPath).isEqualTo("/api/v1/users/me/auth-links")
            assertThat(request.getHeader("Authorization")).isEqualTo("Bearer access-token-1")
        }

    @Test
    fun linkVk_usesBackendContract_withAuthHeader_andDoesNotReplaceTokens() =
        runTest {
            val tokenStorage = TestTokenStorage()
            mockWebServer.enqueueJsonFixture("fixtures/auth/login_success.json")
            val repository =
                createRepository(
                    tokenStorage = tokenStorage,
                    vkIdAuthDataSource =
                        FixedVkIdAuthDataSource(
                            VkAuthCode(
                                code = "vk-code-1",
                                deviceId = "vk-device-1",
                            ),
                        ),
                )
            repository.login("user@example.com", "password123").getOrThrow()
            mockWebServer.takeRequest()
            mockWebServer.enqueueAuthLinksResponse(vkLinked = true)

            val links = repository.linkVk().getOrThrow()

            assertThat(links.vkLinked).isTrue()
            assertThat(tokenStorage.getAccessToken()).isEqualTo("access-token-1")
            assertThat(tokenStorage.getRefreshToken()).isEqualTo("refresh-token-1")

            val request = mockWebServer.takeRequest()
            val body = request.body.readUtf8()
            assertThat(request.method).isEqualTo("POST")
            assertThat(request.requestUrl?.encodedPath).isEqualTo("/api/v1/users/me/auth-links/vk")
            assertThat(request.getHeader("Authorization")).isEqualTo("Bearer access-token-1")
            assertThat(body).contains("\"code\":\"vk-code-1\"")
            assertThat(body).contains("\"device_id\":\"vk-device-1\"")
            assertThat(body).contains("\"code_verifier\":\"test-code-verifier\"")
        }

    @Test
    fun linkVk_mapsConflictToVkLinkSpecificMessage() =
        runTest {
            val tokenStorage = TestTokenStorage()
            mockWebServer.enqueueJsonFixture("fixtures/auth/login_success.json")
            val repository = createRepository(tokenStorage)
            repository.login("user@example.com", "password123").getOrThrow()
            mockWebServer.takeRequest()
            mockWebServer.enqueueEmptyResponse(code = 409)

            val result = repository.linkVk()

            assertThat(result.isFailure).isTrue()
            assertThat(result.exceptionOrNull()?.message)
                .isEqualTo("VK ID уже связан с другим аккаунтом или email не совпадает")

            val request = mockWebServer.takeRequest()
            assertThat(request.requestUrl?.encodedPath).isEqualTo("/api/v1/users/me/auth-links/vk")
            assertThat(request.getHeader("Authorization")).isEqualTo("Bearer access-token-1")
        }

    @Test
    fun linkVk_mapsServiceUnavailableToVkLinkSpecificMessage() =
        runTest {
            val tokenStorage = TestTokenStorage()
            mockWebServer.enqueueJsonFixture("fixtures/auth/login_success.json")
            val repository = createRepository(tokenStorage)
            repository.login("user@example.com", "password123").getOrThrow()
            mockWebServer.takeRequest()
            mockWebServer.enqueueEmptyResponse(code = 503)

            val result = repository.linkVk()

            assertThat(result.isFailure).isTrue()
            assertThat(result.exceptionOrNull()?.message).isEqualTo("Привязка VK ID временно недоступна")
        }

    @Test
    fun linkVk_mapsSdkFailureToVkLinkSpecificMessage() =
        runTest {
            val tokenStorage = TestTokenStorage()
            val repository =
                createRepository(
                    tokenStorage = tokenStorage,
                    vkIdAuthDataSource =
                        FixedVkIdAuthDataSource(
                            Result.failure(VkIdAuthException()),
                        ),
                )

            val result = repository.linkVk()

            assertThat(result.isFailure).isTrue()
            assertThat(result.exceptionOrNull()?.message).isEqualTo("Не удалось выполнить привязку VK ID")
            assertThat(mockWebServer.requestCount).isEqualTo(0)
        }

    @Test
    fun restoreSession_refreshesExpiredToken_andLoadsCurrentUser() =
        runTest {
            val tokenStorage =
                TestTokenStorage(
                    accessToken = "expired-access",
                    refreshToken = "stale-refresh",
                )
            mockWebServer.enqueueJsonFixture("fixtures/data/unauthorized.json", code = 401)
            mockWebServer.enqueueJsonFixture("fixtures/auth/refresh_success.json")
            mockWebServer.enqueueJsonFixture("fixtures/auth/current_user.json")

            val repository = createRepository(tokenStorage)

            awaitUntil { repository.authState.value.isAuthenticated }

            assertThat(repository.authState.value.user?.id).isEqualTo("user-1")
            assertThat(tokenStorage.getAccessToken()).isEqualTo("access-token-refreshed")
            assertThat(tokenStorage.getRefreshToken()).isEqualTo("refresh-token-refreshed")

            val firstMeRequest = mockWebServer.takeRequest()
            assertThat(firstMeRequest.requestUrl?.encodedPath).isEqualTo("/api/v1/users/me")
            assertThat(firstMeRequest.getHeader("Authorization")).isEqualTo("Bearer expired-access")

            val refreshRequest = mockWebServer.takeRequest()
            assertThat(refreshRequest.requestUrl?.encodedPath).isEqualTo("/api/v1/auth/refresh")
            assertThat(refreshRequest.getHeader("Authorization")).isNull()

            val secondMeRequest = mockWebServer.takeRequest()
            assertThat(secondMeRequest.requestUrl?.encodedPath).isEqualTo("/api/v1/users/me")
            assertThat(secondMeRequest.getHeader("Authorization")).isEqualTo("Bearer access-token-refreshed")
        }

    @Test
    fun restoreSession_keepsTokens_onTransientRefreshFailure() =
        runTest {
            val tokenStorage =
                TestTokenStorage(
                    accessToken = "expired-access",
                    refreshToken = "stale-refresh",
                )
            mockWebServer.enqueueJsonFixture("fixtures/data/unauthorized.json", code = 401)
            mockWebServer.enqueueJsonFixture("fixtures/data/unauthorized.json", code = 500)

            val repository = createRepository(tokenStorage)

            awaitUntil { mockWebServer.requestCount >= 2 }

            assertThat(repository.authState.value.isAuthenticated).isFalse()
            assertThat(tokenStorage.getAccessToken()).isEqualTo("expired-access")
            assertThat(tokenStorage.getRefreshToken()).isEqualTo("stale-refresh")

            val firstMeRequest = mockWebServer.takeRequest()
            assertThat(firstMeRequest.requestUrl?.encodedPath).isEqualTo("/api/v1/users/me")

            val refreshRequest = mockWebServer.takeRequest()
            assertThat(refreshRequest.requestUrl?.encodedPath).isEqualTo("/api/v1/auth/refresh")
            assertThat(refreshRequest.getHeader("Authorization")).isNull()
        }

    @Test
    fun logout_callsBackend_andClearsLocalState() =
        runTest {
            val tokenStorage = TestTokenStorage()
            mockWebServer.enqueueJsonFixture("fixtures/auth/login_success.json")
            val repository = createRepository(tokenStorage)
            repository.login("user@example.com", "password123").getOrThrow()
            mockWebServer.takeRequest()

            mockWebServer.enqueueEmptyResponse()

            repository.logout()

            assertThat(repository.authState.value.isAuthenticated).isFalse()
            assertThat(tokenStorage.getAccessToken()).isNull()
            assertThat(tokenStorage.getRefreshToken()).isNull()
            verify { preferencesManager.clear() }

            val request = mockWebServer.takeRequest()
            assertThat(request.requestUrl?.encodedPath).isEqualTo("/api/v1/auth/logout")
        }

    @Test
    fun login_mapsUnauthorizedToReadableMessage() =
        runTest {
            val tokenStorage = TestTokenStorage()
            mockWebServer.enqueueJsonFixture("fixtures/data/unauthorized.json", code = 401)

            val repository = createRepository(tokenStorage)
            val result = repository.login("user@example.com", "wrong-password")

            assertThat(result.isFailure).isTrue()
            assertThat(result.exceptionOrNull()?.message).isEqualTo("Ошибка 401: неверный email или пароль")
        }

    @Test
    fun login_mapsBadGatewayToReadableMessage() =
        runTest {
            val tokenStorage = TestTokenStorage()
            mockWebServer.enqueueEmptyResponse(code = 502)

            val repository = createRepository(tokenStorage)
            val result = repository.login("user@example.com", "password123")

            assertThat(result.isFailure).isTrue()
            assertThat(result.exceptionOrNull()?.message).isEqualTo("Ошибка 502: шлюз не получил ответ от сервера")
        }

    @Test
    fun register_mapsCloudflare530ToReadableMessage() =
        runTest {
            val tokenStorage = TestTokenStorage()
            mockWebServer.enqueueEmptyResponse(code = 530)

            val repository = createRepository(tokenStorage)
            val result =
                repository.register(
                    email = "new@example.com",
                    password = "password123",
                    firstName = "Anna",
                    lastName = "Smirnova",
                    middleName = null,
                )

            assertThat(result.isFailure).isTrue()
            assertThat(result.exceptionOrNull()?.message).isEqualTo("Ошибка 530: публичный канал сервера недоступен")
        }

    @Test
    fun updateProfile_usesBackendResponseWithoutMergingLocalOnlyFields() =
        runTest {
            val tokenStorage = TestTokenStorage()
            mockWebServer.enqueueJsonFixture("fixtures/auth/login_success.json")
            val repository = createRepository(tokenStorage)
            repository.login("user@example.com", "password123").getOrThrow()
            mockWebServer.takeRequest()

            mockWebServer.enqueueJsonFixture("fixtures/auth/update_user_response.json")

            val result =
                repository.updateProfile(
                    UserProfileUpdate(
                        university = "local-university",
                        faculty = "CS",
                        specialty = "SE",
                        yearOfStudy = 3,
                        about = "Updated local profile",
                        avatarUri = "",
                    ),
                )

            val updated = result.getOrThrow()
            assertThat(updated.id).isEqualTo("user-1")
            assertThat(updated.university).isEqualTo("uni-backend")
            assertThat(updated.faculty).isEmpty()
            assertThat(updated.specialty).isEmpty()
            assertThat(updated.yearOfStudy).isEqualTo(0)
            assertThat(updated.about).isEqualTo("Updated backend profile")
            assertThat(updated.avatarUri).isEqualTo("https://example.com/avatar-new.png")

            val request = mockWebServer.takeRequest()
            assertThat(request.method).isEqualTo("PUT")
            assertThat(request.requestUrl?.encodedPath).isEqualTo("/api/v1/users/user-1")
            assertThat(request.body.readUtf8()).contains("\"profile_description\":\"Updated local profile\"")
        }

    @Test
    fun requestPasswordReset_usesBackendContract_withoutAuthHeader() =
        runTest {
            val tokenStorage = TestTokenStorage()
            mockWebServer.enqueueEmptyResponse()

            val repository = createRepository(tokenStorage)
            val result = repository.requestPasswordReset("user@example.com")

            assertThat(result.isSuccess).isTrue()

            val request = mockWebServer.takeRequest()
            assertThat(request.method).isEqualTo("POST")
            assertThat(request.requestUrl?.encodedPath).isEqualTo("/api/v1/auth/password/reset")
            assertThat(request.getHeader("Authorization")).isNull()
        }

    @Test
    fun validatePasswordResetToken_usesBackendContract_withoutAuthHeader() =
        runTest {
            val tokenStorage = TestTokenStorage()
            mockWebServer.enqueueEmptyResponse()

            val repository = createRepository(tokenStorage)
            val result = repository.validatePasswordResetToken("valid-reset-token-1234567890ABCDE")

            assertThat(result.isSuccess).isTrue()

            val request = mockWebServer.takeRequest()
            assertThat(request.method).isEqualTo("GET")
            assertThat(request.requestUrl?.encodedPath).isEqualTo("/api/v1/auth/password/reset/validate")
            assertThat(request.requestUrl?.queryParameter("token")).isEqualTo("valid-reset-token-1234567890ABCDE")
            assertThat(request.getHeader("Authorization")).isNull()
        }

    @Test
    fun confirmPasswordReset_usesBackendContract_withoutAuthHeader() =
        runTest {
            val tokenStorage = TestTokenStorage()
            mockWebServer.enqueueEmptyResponse(code = 204)

            val repository = createRepository(tokenStorage)
            val result = repository.confirmPasswordReset("valid-reset-token-1234567890ABCDE", "newPassword123")

            assertThat(result.isSuccess).isTrue()

            val request = mockWebServer.takeRequest()
            val body = request.body.readUtf8()
            assertThat(request.method).isEqualTo("POST")
            assertThat(request.requestUrl?.encodedPath).isEqualTo("/api/v1/auth/password/reset/confirm")
            assertThat(request.getHeader("Authorization")).isNull()
            assertThat(body).contains("\"token\":\"valid-reset-token-1234567890ABCDE\"")
            assertThat(body).contains("\"new_password\":\"newPassword123\"")
        }

    @Test
    fun validatePasswordResetToken_mapsBadRequestToInvalidLinkError() =
        runTest {
            val tokenStorage = TestTokenStorage()
            mockWebServer.enqueueEmptyResponse(code = 400)

            val repository = createRepository(tokenStorage)
            val result = repository.validatePasswordResetToken("bad-token")

            assertThat(result.isFailure).isTrue()
            assertThat(result.exceptionOrNull()).isInstanceOf(InvalidPasswordResetTokenException::class.java)
        }

    @Test
    fun confirmPasswordReset_mapsGoneToExpiredLinkError() =
        runTest {
            val tokenStorage = TestTokenStorage()
            mockWebServer.enqueueEmptyResponse(code = 410)

            val repository = createRepository(tokenStorage)
            val result = repository.confirmPasswordReset("valid-reset-token-1234567890ABCDE", "newPassword123")

            assertThat(result.isFailure).isTrue()
            assertThat(result.exceptionOrNull()).isInstanceOf(ExpiredPasswordResetTokenException::class.java)
        }

    private fun createRepository(
        tokenStorage: TestTokenStorage,
        vkIdAuthDataSource: VkIdAuthDataSource = FixedVkIdAuthDataSource(),
        pkceGenerator: PkceGenerator = FixedPkceGenerator(),
    ): RemoteAuthRepository {
        val authStateHolder = AuthStateHolder()
        return RemoteAuthRepository(
            api =
                TestApiFactory.createApi(
                    baseUrl = mockWebServer.url("/"),
                    tokenStorage = tokenStorage,
                    preferencesManager = preferencesManager,
                    authStateHolder = authStateHolder,
                ),
            tokenStorage = tokenStorage,
            preferencesManager = preferencesManager,
            authStateHolder = authStateHolder,
            vkIdAuthDataSource = vkIdAuthDataSource,
            pkceGenerator = pkceGenerator,
        )
    }
}

private class FixedVkIdAuthDataSource(
    private val result: Result<VkAuthCode> =
        Result.success(
            VkAuthCode(
                code = "vk-code",
                deviceId = "vk-device",
            ),
        ),
) : VkIdAuthDataSource {
    constructor(authCode: VkAuthCode) : this(Result.success(authCode))

    override suspend fun authorize(codeChallenge: String): VkAuthCode = result.getOrThrow()
}

private class FixedPkceGenerator : PkceGenerator {
    override fun generate(): PkcePair =
        PkcePair(
            codeVerifier = "test-code-verifier",
            codeChallenge = "test-code-challenge",
        )
}

private fun MockWebServer.enqueueAuthLinksResponse(vkLinked: Boolean) {
    enqueue(
        MockResponse()
            .setResponseCode(200)
            .setHeader("Content-Type", "application/json")
            .setBody("""{"vk_linked":$vkLinked}"""),
    )
}
