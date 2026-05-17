package ru.yasno.app.data.remote

import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import ru.yasno.app.auth.TokenStorage
import javax.inject.Inject
import javax.inject.Singleton

internal const val AUTHORIZATION_HEADER = "Authorization"

internal fun Request.withBearerToken(token: String): Request =
    newBuilder()
        .header(AUTHORIZATION_HEADER, "Bearer $token")
        .build()

@Singleton
class AuthHeaderInterceptor
    @Inject
    constructor(
        private val tokenStorage: TokenStorage,
    ) : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            val request = chain.request()
            if (!AuthRequestPolicy.requiresAuthorization(request.url.encodedPath)) {
                return chain.proceed(request)
            }
            if (request.header(AUTHORIZATION_HEADER) != null) {
                return chain.proceed(request)
            }

            val token = tokenStorage.getAccessToken()
            val authorizedRequest = if (token.isNullOrBlank()) request else request.withBearerToken(token)
            return chain.proceed(authorizedRequest)
        }
    }
