package ru.yasno.app.data.remote

import app.cash.turbine.test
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
import retrofit2.HttpException
import ru.yasno.app.auth.AuthEvent
import ru.yasno.app.auth.AuthStateHolder
import ru.yasno.app.data.local.PreferencesManager
import ru.yasno.app.testutil.TestApiFactory
import ru.yasno.app.testutil.TestTokenStorage
import ru.yasno.app.testutil.enqueueJsonFixture

class AuthTransportContractTest {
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
    fun getCurrentUser_refreshesExpiredToken_andRetries() =
        runTest {
            val tokenStorage =
                TestTokenStorage(
                    accessToken = "expired-access",
                    refreshToken = "stale-refresh",
                )
            val authStateHolder = AuthStateHolder()
            val api =
                TestApiFactory.createApi(
                    baseUrl = mockWebServer.url("/"),
                    tokenStorage = tokenStorage,
                    preferencesManager = preferencesManager,
                    authStateHolder = authStateHolder,
                )

            mockWebServer.enqueueJsonFixture("fixtures/data/unauthorized.json", code = 401)
            mockWebServer.enqueueJsonFixture("fixtures/auth/refresh_success.json")
            mockWebServer.enqueueJsonFixture("fixtures/auth/current_user.json")

            val user = api.getCurrentUser()

            assertThat(user.id).isEqualTo("user-1")
            assertThat(tokenStorage.getAccessToken()).isEqualTo("access-token-refreshed")
            assertThat(tokenStorage.getRefreshToken()).isEqualTo("refresh-token-refreshed")

            val firstRequest = mockWebServer.takeRequest()
            assertThat(firstRequest.requestUrl?.encodedPath).isEqualTo("/api/v1/users/me")
            assertThat(firstRequest.getHeader("Authorization")).isEqualTo("Bearer expired-access")

            val refreshRequest = mockWebServer.takeRequest()
            assertThat(refreshRequest.requestUrl?.encodedPath).isEqualTo("/api/v1/auth/refresh")
            assertThat(refreshRequest.getHeader("Authorization")).isNull()

            val retriedRequest = mockWebServer.takeRequest()
            assertThat(retriedRequest.requestUrl?.encodedPath).isEqualTo("/api/v1/users/me")
            assertThat(retriedRequest.getHeader("Authorization")).isEqualTo("Bearer access-token-refreshed")
        }

    @Test
    fun getCurrentUser_clearsSession_andEmitsExpiredEvent_whenRefreshIsRejected() =
        runTest {
            val tokenStorage =
                TestTokenStorage(
                    accessToken = "expired-access",
                    refreshToken = "stale-refresh",
                )
            val authStateHolder = AuthStateHolder()
            val api =
                TestApiFactory.createApi(
                    baseUrl = mockWebServer.url("/"),
                    tokenStorage = tokenStorage,
                    preferencesManager = preferencesManager,
                    authStateHolder = authStateHolder,
                )

            mockWebServer.enqueueJsonFixture("fixtures/data/unauthorized.json", code = 401)
            mockWebServer.enqueueJsonFixture("fixtures/data/unauthorized.json", code = 401)

            authStateHolder.authEvents.test {
                val failure = runCatching { api.getCurrentUser() }

                assertThat(failure.exceptionOrNull()).isInstanceOf(HttpException::class.java)
                assertThat(tokenStorage.getAccessToken()).isNull()
                assertThat(tokenStorage.getRefreshToken()).isNull()
                assertThat(awaitItem()).isEqualTo(AuthEvent.SessionExpired)
                verify { preferencesManager.clear() }
                cancelAndIgnoreRemainingEvents()
            }

            val firstRequest = mockWebServer.takeRequest()
            assertThat(firstRequest.requestUrl?.encodedPath).isEqualTo("/api/v1/users/me")

            val refreshRequest = mockWebServer.takeRequest()
            assertThat(refreshRequest.requestUrl?.encodedPath).isEqualTo("/api/v1/auth/refresh")
            assertThat(refreshRequest.getHeader("Authorization")).isNull()
        }

    @Test
    fun loginWithGoogle_doesNotAttachAuthorizationHeader() =
        runTest {
            val tokenStorage = TestTokenStorage(accessToken = "existing-access")
            val authStateHolder = AuthStateHolder()
            val api =
                TestApiFactory.createApi(
                    baseUrl = mockWebServer.url("/"),
                    tokenStorage = tokenStorage,
                    preferencesManager = preferencesManager,
                    authStateHolder = authStateHolder,
                )

            mockWebServer.enqueueJsonFixture("fixtures/auth/login_success.json")

            api.loginWithGoogle(GoogleAuthRequest(idToken = "google-id-token-1"))

            val request = mockWebServer.takeRequest()
            assertThat(request.method).isEqualTo("POST")
            assertThat(request.requestUrl?.encodedPath).isEqualTo("/api/v1/auth/google")
            assertThat(request.getHeader("Authorization")).isNull()
        }

    @Test
    fun loginWithVk_doesNotAttachAuthorizationHeader() =
        runTest {
            val tokenStorage = TestTokenStorage(accessToken = "existing-access")
            val authStateHolder = AuthStateHolder()
            val api =
                TestApiFactory.createApi(
                    baseUrl = mockWebServer.url("/"),
                    tokenStorage = tokenStorage,
                    preferencesManager = preferencesManager,
                    authStateHolder = authStateHolder,
                )

            mockWebServer.enqueueJsonFixture("fixtures/auth/login_success.json")

            api.loginWithVk(
                VkAuthRequest(
                    code = "vk-code-1",
                    deviceId = "vk-device-1",
                    codeVerifier = "vk-code-verifier-1",
                ),
            )

            val request = mockWebServer.takeRequest()
            assertThat(request.method).isEqualTo("POST")
            assertThat(request.requestUrl?.encodedPath).isEqualTo("/api/v1/auth/vk")
            assertThat(request.getHeader("Authorization")).isNull()
        }

    @Test
    fun linkVk_attachesAuthorizationHeader() =
        runTest {
            val tokenStorage = TestTokenStorage(accessToken = "existing-access")
            val authStateHolder = AuthStateHolder()
            val api =
                TestApiFactory.createApi(
                    baseUrl = mockWebServer.url("/"),
                    tokenStorage = tokenStorage,
                    preferencesManager = preferencesManager,
                    authStateHolder = authStateHolder,
                )

            mockWebServer.enqueueAuthLinksResponse(vkLinked = true)

            val response =
                api.linkVk(
                    VkAuthRequest(
                        code = "vk-code-1",
                        deviceId = "vk-device-1",
                        codeVerifier = "vk-code-verifier-1",
                    ),
                )

            assertThat(response.vkLinked).isTrue()

            val request = mockWebServer.takeRequest()
            assertThat(request.method).isEqualTo("POST")
            assertThat(request.requestUrl?.encodedPath).isEqualTo("/api/v1/users/me/auth-links/vk")
            assertThat(request.getHeader("Authorization")).isEqualTo("Bearer existing-access")
        }

    @Test
    fun linkVk_refreshesExpiredToken_andRetries() =
        runTest {
            val tokenStorage =
                TestTokenStorage(
                    accessToken = "expired-access",
                    refreshToken = "stale-refresh",
                )
            val authStateHolder = AuthStateHolder()
            val api =
                TestApiFactory.createApi(
                    baseUrl = mockWebServer.url("/"),
                    tokenStorage = tokenStorage,
                    preferencesManager = preferencesManager,
                    authStateHolder = authStateHolder,
                )

            mockWebServer.enqueueJsonFixture("fixtures/data/unauthorized.json", code = 401)
            mockWebServer.enqueueJsonFixture("fixtures/auth/refresh_success.json")
            mockWebServer.enqueueAuthLinksResponse(vkLinked = true)

            val response =
                api.linkVk(
                    VkAuthRequest(
                        code = "vk-code-1",
                        deviceId = "vk-device-1",
                        codeVerifier = "vk-code-verifier-1",
                    ),
                )

            assertThat(response.vkLinked).isTrue()
            assertThat(tokenStorage.getAccessToken()).isEqualTo("access-token-refreshed")
            assertThat(tokenStorage.getRefreshToken()).isEqualTo("refresh-token-refreshed")

            val firstRequest = mockWebServer.takeRequest()
            assertThat(firstRequest.requestUrl?.encodedPath).isEqualTo("/api/v1/users/me/auth-links/vk")
            assertThat(firstRequest.getHeader("Authorization")).isEqualTo("Bearer expired-access")

            val refreshRequest = mockWebServer.takeRequest()
            assertThat(refreshRequest.requestUrl?.encodedPath).isEqualTo("/api/v1/auth/refresh")
            assertThat(refreshRequest.getHeader("Authorization")).isNull()

            val retriedRequest = mockWebServer.takeRequest()
            assertThat(retriedRequest.requestUrl?.encodedPath).isEqualTo("/api/v1/users/me/auth-links/vk")
            assertThat(retriedRequest.getHeader("Authorization")).isEqualTo("Bearer access-token-refreshed")
        }
}

private fun MockWebServer.enqueueAuthLinksResponse(vkLinked: Boolean) {
    enqueue(
        MockResponse()
            .setResponseCode(200)
            .setHeader("Content-Type", "application/json")
            .setBody("""{"vk_linked":$vkLinked}"""),
    )
}
