package app.yasno.core.network.interceptor

import app.yasno.core.data.repository.TokenStorage
import okhttp3.Authenticator
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * OkHttp Authenticator that handles 401 responses by refreshing
 * the access token and retrying the original request exactly once.
 *
 * Thread safety:
 *   Multiple parallel requests can hit 401 simultaneously.
 *   A `synchronized` block ensures only ONE thread performs the refresh;
 *   all others wait and then reuse the freshly-saved token.
 *
 * Uses [TokenRefresher] interface to decouple from Firebase/backend
 * implementation — keeps the network module independent.
 */
@Singleton
class TokenRefreshInterceptor @Inject constructor(
    private val tokenStorage: TokenStorage,
    private val tokenRefresher: TokenRefresher,
) : Authenticator {

    // Lock object for coordinating concurrent 401 handling
    private val refreshLock = Any()

    override fun authenticate(route: Route?, response: Response): Request? {
        // Give up after 1 refresh attempt to prevent infinite retry loops.
        // OkHttp chains priorResponse when retrying, so count >= 2 means
        // we already retried once and the new token was also rejected.
        if (responseCount(response) >= 2) {
            Timber.w("Token refresh failed after retry — session expired")
            return null
        }

        val failedToken = response.request.header("Authorization")
            ?.removePrefix("Bearer ")

        synchronized(refreshLock) {
            // Check if another thread already refreshed the token
            // while we were waiting on the lock.
            val currentToken = tokenStorage.getAccessToken()
            if (currentToken != null && currentToken != failedToken) {
                // Token was already refreshed by a concurrent thread — just retry
                Timber.d("Token already refreshed by another thread, retrying")
                return response.request.withBearerToken(currentToken)
            }

            // We are the first thread — perform the actual refresh
            return try {
                val newToken = tokenRefresher.refreshTokenBlocking()
                if (newToken != null) {
                    tokenStorage.saveAccessToken(newToken)
                    Timber.d("Token refreshed successfully")
                    response.request.withBearerToken(newToken)
                } else {
                    Timber.w("Token refresh returned null — forcing logout")
                    tokenStorage.clear()
                    null
                }
            } catch (e: Exception) {
                Timber.e(e, "Token refresh threw exception")
                tokenStorage.clear()
                null
            }
        }
    }

    private fun Request.withBearerToken(token: String): Request =
        newBuilder()
            .header("Authorization", "Bearer $token")
            .build()

    private fun responseCount(response: Response): Int {
        var count = 1
        var prior = response.priorResponse
        while (prior != null) {
            count++
            prior = prior.priorResponse
        }
        return count
    }
}

/**
 * Abstraction for token refresh — implemented in the data layer
 * (e.g. [app.yasno.core.data.repository.FirebaseTokenRefresher]).
 *
 * Keeps the network module independent of Firebase or any specific auth backend.
 */
interface TokenRefresher {
    /**
     * Synchronously refreshes the access token.
     * Called from OkHttp's Authenticator thread (background).
     * @return new token, or null if refresh failed / session expired.
     */
    fun refreshTokenBlocking(): String?
}
