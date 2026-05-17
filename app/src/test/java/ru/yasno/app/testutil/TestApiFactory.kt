package ru.yasno.app.testutil

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import ru.yasno.app.auth.AuthStateHolder
import ru.yasno.app.auth.TokenStorage
import ru.yasno.app.data.local.PreferencesManager
import ru.yasno.app.data.remote.AuthHeaderInterceptor
import ru.yasno.app.data.remote.RefreshTokenApi
import ru.yasno.app.data.remote.TokenRefreshAuthenticator
import ru.yasno.app.data.remote.YasnoApi

object TestApiFactory {
    fun createApi(
        baseUrl: HttpUrl,
        tokenStorage: TokenStorage,
    ): YasnoApi =
        createRetrofit(
            baseUrl = baseUrl,
            okHttpClient =
                OkHttpClient.Builder()
                    .addInterceptor(
                        Interceptor { chain ->
                            val token = tokenStorage.getAccessToken()
                            val request =
                                if (token != null) {
                                    chain.request().newBuilder()
                                        .header("Authorization", "Bearer $token")
                                        .build()
                                } else {
                                    chain.request()
                                }
                            chain.proceed(request)
                        },
                    )
                    .build(),
        ).create(YasnoApi::class.java)

    fun createApi(
        baseUrl: HttpUrl,
        tokenStorage: TokenStorage,
        preferencesManager: PreferencesManager,
        authStateHolder: AuthStateHolder = AuthStateHolder(),
    ): YasnoApi {
        val refreshTokenApi =
            createRetrofit(
                baseUrl = baseUrl,
                okHttpClient = OkHttpClient.Builder().build(),
            ).create(RefreshTokenApi::class.java)

        val okHttpClient =
            OkHttpClient.Builder()
                .addInterceptor(AuthHeaderInterceptor(tokenStorage))
                .authenticator(
                    TokenRefreshAuthenticator(
                        refreshTokenApi = refreshTokenApi,
                        tokenStorage = tokenStorage,
                        preferencesManager = preferencesManager,
                        authStateHolder = authStateHolder,
                    ),
                )
                .build()

        return createRetrofit(
            baseUrl = baseUrl,
            okHttpClient = okHttpClient,
        ).create(YasnoApi::class.java)
    }

    private fun createRetrofit(
        baseUrl: HttpUrl,
        okHttpClient: OkHttpClient,
    ): Retrofit {
        val moshi =
            Moshi.Builder()
                .addLast(KotlinJsonAdapterFactory())
                .build()

        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
    }
}
