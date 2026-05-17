package app.yasno.core.network.interceptor

import app.yasno.core.data.repository.TokenStorage
import okhttp3.Interceptor
import okhttp3.Response
import javax.inject.Inject
import javax.inject.Singleton

/**
 * OkHttp application interceptor that attaches Bearer token
 * to every outgoing API request.
 *
 * Skips token injection for:
 *  - Auth endpoints (login/register/refresh) — no token needed
 *  - Requests with an explicit Authorization header already set
 */
@Singleton
class AuthInterceptor @Inject constructor(
    private val tokenStorage: TokenStorage,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()

        // Don't overwrite an explicitly-set Authorization header
        if (original.header("Authorization") != null) {
            return chain.proceed(original)
        }

        // Skip auth endpoints — they work without a token
        if (original.url.encodedPath.isAuthEndpoint()) {
            return chain.proceed(original)
        }

        val token = tokenStorage.getAccessToken()
            ?: return chain.proceed(original)

        val request = original.newBuilder()
            .header("Authorization", "Bearer $token")
            .build()

        return chain.proceed(request)
    }

    companion object {
        private val AUTH_PATHS = listOf(
            "/api/v1/auth/login",
            "/api/v1/auth/register",
            "/api/v1/auth/google",
            "/api/v1/auth/password/reset",
        )

        private fun String.isAuthEndpoint(): Boolean =
            AUTH_PATHS.any { this.endsWith(it) }
    }
}
