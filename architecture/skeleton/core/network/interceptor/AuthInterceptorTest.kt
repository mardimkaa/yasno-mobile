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

/**
 * Unit tests for [AuthInterceptor] — verifies token injection
 * and endpoint skip logic.
 */
class AuthInterceptorTest {

    private lateinit var server: MockWebServer
    private lateinit var tokenStorage: InMemoryTokenStorage
    private lateinit var client: OkHttpClient

    @Before
    fun setup() {
        server = MockWebServer()
        server.start()

        tokenStorage = InMemoryTokenStorage()
        val authInterceptor = AuthInterceptor(tokenStorage)

        client = OkHttpClient.Builder()
            .addInterceptor(authInterceptor)
            .build()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `attaches Bearer token to regular requests`() {
        tokenStorage.token = "my-jwt-token"
        server.enqueue(MockResponse().setResponseCode(200))

        client.newCall(request("/api/v1/events")).execute()

        val recorded = server.takeRequest()
        assertThat(recorded.getHeader("Authorization"))
            .isEqualTo("Bearer my-jwt-token")
    }

    @Test
    fun `skips token for login endpoint`() {
        tokenStorage.token = "my-jwt-token"
        server.enqueue(MockResponse().setResponseCode(200))

        client.newCall(request("/api/v1/auth/login")).execute()

        val recorded = server.takeRequest()
        assertThat(recorded.getHeader("Authorization")).isNull()
    }

    @Test
    fun `skips token for register endpoint`() {
        tokenStorage.token = "my-jwt-token"
        server.enqueue(MockResponse().setResponseCode(200))

        client.newCall(request("/api/v1/auth/register")).execute()

        val recorded = server.takeRequest()
        assertThat(recorded.getHeader("Authorization")).isNull()
    }

    @Test
    fun `skips token for google auth endpoint`() {
        tokenStorage.token = "my-jwt-token"
        server.enqueue(MockResponse().setResponseCode(200))

        client.newCall(request("/api/v1/auth/google")).execute()

        val recorded = server.takeRequest()
        assertThat(recorded.getHeader("Authorization")).isNull()
    }

    @Test
    fun `skips token for password reset endpoint`() {
        tokenStorage.token = "my-jwt-token"
        server.enqueue(MockResponse().setResponseCode(200))

        client.newCall(request("/api/v1/auth/password/reset")).execute()

        val recorded = server.takeRequest()
        assertThat(recorded.getHeader("Authorization")).isNull()
    }

    @Test
    fun `no token stored sends request without Authorization header`() {
        tokenStorage.token = null
        server.enqueue(MockResponse().setResponseCode(200))

        client.newCall(request("/api/v1/events")).execute()

        val recorded = server.takeRequest()
        assertThat(recorded.getHeader("Authorization")).isNull()
    }

    @Test
    fun `does not overwrite explicit Authorization header`() {
        tokenStorage.token = "stored-token"
        server.enqueue(MockResponse().setResponseCode(200))

        val req = Request.Builder()
            .url(server.url("/api/v1/events"))
            .header("Authorization", "Bearer explicit-token")
            .build()

        client.newCall(req).execute()

        val recorded = server.takeRequest()
        assertThat(recorded.getHeader("Authorization"))
            .isEqualTo("Bearer explicit-token")
    }

    private fun request(path: String): Request =
        Request.Builder().url(server.url(path)).build()
}

private class InMemoryTokenStorage : TokenStorage {
    @Volatile var token: String? = null

    override fun saveAccessToken(token: String) { this.token = token }
    override fun getAccessToken(): String? = token
    override fun clear() { token = null }
}
