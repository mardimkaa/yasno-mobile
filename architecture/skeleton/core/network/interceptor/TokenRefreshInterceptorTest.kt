package app.yasno.core.network.interceptor

import app.yasno.core.data.repository.TokenStorage
import com.google.common.truth.Truth.assertThat
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Unit tests for [TokenRefreshInterceptor] + [AuthInterceptor].
 *
 * Uses OkHttp MockWebServer to simulate real HTTP 401 flows
 * without any Android dependencies.
 */
class TokenRefreshInterceptorTest {

    private lateinit var server: MockWebServer
    private lateinit var tokenStorage: FakeTokenStorage
    private lateinit var tokenRefresher: FakeTokenRefresher
    private lateinit var client: OkHttpClient

    @Before
    fun setup() {
        server = MockWebServer()
        server.start()

        tokenStorage = FakeTokenStorage()
        tokenRefresher = FakeTokenRefresher()

        val authInterceptor = AuthInterceptor(tokenStorage)
        val refreshInterceptor = TokenRefreshInterceptor(tokenStorage, tokenRefresher)

        client = OkHttpClient.Builder()
            .addInterceptor(authInterceptor)
            .authenticator(refreshInterceptor)
            .build()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    // ── Happy path: token refresh succeeds on 401 ─────────────

    @Test
    fun `401 triggers token refresh and retries request successfully`() {
        tokenStorage.token = "expired-token"
        tokenRefresher.nextToken = "fresh-token"

        // First response: 401 (token expired)
        server.enqueue(MockResponse().setResponseCode(401))
        // Second response: 200 (retry with new token)
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"ok":true}"""))

        val response = client.newCall(request()).execute()

        assertThat(response.code).isEqualTo(200)
        assertThat(tokenStorage.token).isEqualTo("fresh-token")
        assertThat(tokenRefresher.refreshCallCount).isEqualTo(1)

        // Verify the retried request has the new token
        val retried = server.takeRequest() // first (expired)
        val retriedSecond = server.takeRequest() // retry (fresh)
        assertThat(retried.getHeader("Authorization")).isEqualTo("Bearer expired-token")
        assertThat(retriedSecond.getHeader("Authorization")).isEqualTo("Bearer fresh-token")
    }

    // ── Refresh returns null → no retry, session expired ──────

    @Test
    fun `401 with null refresh token clears storage and returns 401`() {
        tokenStorage.token = "expired-token"
        tokenRefresher.nextToken = null

        server.enqueue(MockResponse().setResponseCode(401))

        val response = client.newCall(request()).execute()

        assertThat(response.code).isEqualTo(401)
        assertThat(tokenStorage.token).isNull()
        assertThat(tokenRefresher.refreshCallCount).isEqualTo(1)
    }

    // ── Refresh throws exception → clear storage, return 401 ──

    @Test
    fun `401 with refresh exception clears storage and returns 401`() {
        tokenStorage.token = "expired-token"
        tokenRefresher.exception = RuntimeException("Network error during refresh")

        server.enqueue(MockResponse().setResponseCode(401))

        val response = client.newCall(request()).execute()

        assertThat(response.code).isEqualTo(401)
        assertThat(tokenStorage.token).isNull()
    }

    // ── Double 401: refreshed token also rejected → give up ───

    @Test
    fun `double 401 after refresh does not retry infinitely`() {
        tokenStorage.token = "expired-token"
        tokenRefresher.nextToken = "also-expired-token"

        // First 401 → refresh → retry
        server.enqueue(MockResponse().setResponseCode(401))
        // Second 401 → give up (responseCount >= 2)
        server.enqueue(MockResponse().setResponseCode(401))

        val response = client.newCall(request()).execute()

        assertThat(response.code).isEqualTo(401)
        // Only refreshed once — second 401 returns null from authenticate()
        assertThat(tokenRefresher.refreshCallCount).isEqualTo(1)
    }

    // ── No token → no Authorization header ────────────────────

    @Test
    fun `request without token sends no Authorization header`() {
        tokenStorage.token = null

        server.enqueue(MockResponse().setResponseCode(200))

        client.newCall(request()).execute()

        val recorded = server.takeRequest()
        assertThat(recorded.getHeader("Authorization")).isNull()
    }

    // ── Auth endpoints skip token injection ───────────────────

    @Test
    fun `auth endpoint skips token injection`() {
        tokenStorage.token = "valid-token"

        server.enqueue(MockResponse().setResponseCode(200))

        val authRequest = Request.Builder()
            .url(server.url("/api/v1/auth/login"))
            .build()

        client.newCall(authRequest).execute()

        val recorded = server.takeRequest()
        assertThat(recorded.getHeader("Authorization")).isNull()
    }

    // ── Concurrent 401s: only one refresh, others reuse ───────

    @Test
    fun `concurrent 401s trigger only one refresh call`() {
        tokenStorage.token = "expired-token"
        tokenRefresher.nextToken = "fresh-token"
        // Simulate slow refresh to increase contention window
        tokenRefresher.delayMs = 200

        val threadCount = 5
        val latch = CountDownLatch(threadCount)
        val responseCodes = CopyOnWriteArrayList<Int>()
        val executor = Executors.newFixedThreadPool(threadCount)

        // Enqueue enough responses: 5 x (401 + 200 retry)
        repeat(threadCount) {
            server.enqueue(MockResponse().setResponseCode(401))
            server.enqueue(MockResponse().setResponseCode(200).setBody("""{"ok":true}"""))
        }

        repeat(threadCount) {
            executor.submit {
                try {
                    val response = client.newCall(request()).execute()
                    responseCodes.add(response.code)
                } finally {
                    latch.countDown()
                }
            }
        }

        latch.await(10, TimeUnit.SECONDS)
        executor.shutdown()

        // All requests should succeed after token refresh
        assertThat(responseCodes).hasSize(threadCount)
        assertThat(responseCodes).containsNoneOf(401)

        // The refresh should have been called exactly once —
        // other threads should have detected the token was already updated
        assertThat(tokenRefresher.refreshCallCount).isEqualTo(1)
    }

    // ── Helpers ───────────────────────────────────────────────

    private fun request(): Request =
        Request.Builder()
            .url(server.url("/api/v1/events"))
            .build()
}

// ── Test doubles ──────────────────────────────────────────────

private class FakeTokenStorage : TokenStorage {
    @Volatile
    var token: String? = null

    override fun saveAccessToken(token: String) {
        this.token = token
    }

    override fun getAccessToken(): String? = token

    override fun clear() {
        token = null
    }
}

private class FakeTokenRefresher : TokenRefresher {
    @Volatile
    var nextToken: String? = "refreshed-token"

    @Volatile
    var exception: Exception? = null

    @Volatile
    var delayMs: Long = 0

    @Volatile
    var refreshCallCount = 0
        private set

    override fun refreshTokenBlocking(): String? {
        refreshCallCount++
        if (delayMs > 0) Thread.sleep(delayMs)
        exception?.let { throw it }
        return nextToken
    }
}
