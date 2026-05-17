package ru.yasno.app.data.remote

import okhttp3.Authenticator
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import retrofit2.HttpException
import ru.yasno.app.auth.AuthEvent
import ru.yasno.app.auth.AuthStateHolder
import ru.yasno.app.auth.TokenStorage
import ru.yasno.app.data.local.PreferencesManager
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TokenRefreshAuthenticator
    @Inject
    constructor(
        private val refreshTokenApi: RefreshTokenApi,
        private val tokenStorage: TokenStorage,
        private val preferencesManager: PreferencesManager,
        private val authStateHolder: AuthStateHolder,
    ) : Authenticator {
        private val refreshLock = Any()

        override fun authenticate(
            route: Route?,
            response: Response,
        ): Request? {
            if (!AuthRequestPolicy.requiresAuthorization(response.request.url.encodedPath)) {
                return null
            }
            if (responseCount(response) >= 2) {
                clearSessionExpired()
                return null
            }

            val refreshToken =
                tokenStorage.getRefreshToken() ?: run {
                    clearSessionExpired()
                    return null
                }

            synchronized(refreshLock) {
                val latestAccessToken = tokenStorage.getAccessToken()
                val requestAccessToken =
                    response.request.header(AUTHORIZATION_HEADER)
                        ?.removePrefix("Bearer ")
                        ?.trim()

                if (!latestAccessToken.isNullOrBlank() && latestAccessToken != requestAccessToken) {
                    return response.request.withBearerToken(latestAccessToken)
                }

                val refreshResponse =
                    try {
                        refreshTokenApi.refresh(RefreshTokenRequest(refreshToken))
                            .execute()
                            .let { refreshCall ->
                                if (!refreshCall.isSuccessful) {
                                    throw HttpException(refreshCall)
                                }
                                refreshCall.body() ?: throw IOException("Token refresh returned empty body")
                            }
                    } catch (error: Throwable) {
                        return handleRefreshFailure(error)
                    }

                val newAccessToken = refreshResponse.accessToken
                val newRefreshToken = refreshResponse.refreshToken ?: refreshToken
                tokenStorage.saveAccessToken(newAccessToken)
                tokenStorage.saveRefreshToken(newRefreshToken)

                return response.request.withBearerToken(newAccessToken)
            }
        }

        private fun handleRefreshFailure(error: Throwable): Request? {
            return when {
                error is HttpException && (error.code() == 401 || error.code() == 403) -> {
                    clearSessionExpired()
                    null
                }
                error is IOException -> throw error
                error is HttpException && error.code() >= 500 ->
                    throw IOException("Token refresh failed with server error ${error.code()}", error)
                else -> throw IOException("Token refresh failed", error)
            }
        }

        private fun clearSessionExpired() {
            tokenStorage.clear()
            preferencesManager.clear()
            authStateHolder.clearAndEmit(AuthEvent.SessionExpired)
        }
    }

private fun responseCount(response: Response): Int {
    var count = 1
    var priorResponse = response.priorResponse
    while (priorResponse != null) {
        count++
        priorResponse = priorResponse.priorResponse
    }
    return count
}
