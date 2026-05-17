package app.yasno.core.network.di

import app.yasno.core.network.api.AuthApi
import app.yasno.core.network.api.EventsApi
import app.yasno.core.network.api.UserApi
import app.yasno.core.network.interceptor.AuthInterceptor
import app.yasno.core.network.interceptor.TokenRefreshInterceptor
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.CertificatePinner
import okhttp3.EventListener
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import timber.log.Timber
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Singleton
import javax.net.ssl.SSLPeerUnverifiedException

/**
 * Hilt module providing the full networking stack:
 *   OkHttpClient → Retrofit → {AuthApi, UserApi, EventsApi}
 *
 * Security layers:
 *  1. Certificate pinning (must match network_security_config.xml)
 *  2. AuthInterceptor (Bearer token injection, skips auth endpoints)
 *  3. TokenRefreshInterceptor (handles 401 → refresh → retry once)
 *  4. TLS-only (cleartext blocked by network_security_config.xml)
 *
 * Logging:
 *  - BODY level only when BuildConfig.DEBUG == true
 *  - Release builds get NONE to prevent token/PII leaks in logcat
 */
@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    // ── Configuration ─────────────────────────────────────────
    // TODO: Move to BuildConfig fields per build type:
    //   debug   → https://dev.api.yasno.ru/
    //   staging → https://staging.api.yasno.ru/
    //   release → https://api.yasno.ru/
    private const val BASE_URL = "https://api.yasno.ru/"

    private const val CONNECT_TIMEOUT_SECONDS = 15L
    private const val READ_TIMEOUT_SECONDS = 30L
    private const val WRITE_TIMEOUT_SECONDS = 30L

    // ── Certificate pins ──────────────────────────────────────
    // Must match network_security_config.xml <pin-set>.
    // Pin strategy: pin to intermediate CA SPKI hashes (not leaf certs)
    // so that leaf cert rotation does not break the app.
    //
    // To regenerate or verify:
    //   openssl s_client -connect api.yasno.ru:443 -showcerts 2>/dev/null | \
    //     openssl x509 -pubkey -noout | \
    //     openssl pkey -pubin -outform der | \
    //     openssl dgst -sha256 -binary | openssl enc -base64
    //
    // ISRG Root X1 (Let's Encrypt) — SPKI SHA-256
    private const val PIN_PRIMARY = "sha256/C5+lpZ7tcVwmwQIMcRtPbsQtWLABXhQzejna0wHFr8M="
    // GlobalSign Root R4 — SPKI SHA-256
    private const val PIN_BACKUP = "sha256/CLOmM1/OXvSPjw5UOYbAf9GKOxImEp9eDGDGLMEUFGA="

    @Provides
    @Singleton
    fun provideCertificatePinner(): CertificatePinner =
        CertificatePinner.Builder()
            .add("*.yasno.ru", PIN_PRIMARY)
            .add("*.yasno.ru", PIN_BACKUP)
            .build()

    @Provides
    @Singleton
    fun providePinningEventListener(): EventListener.Factory =
        EventListener.Factory {
            object : EventListener() {
                override fun callFailed(call: okhttp3.Call, ioe: IOException) {
                    if (ioe is SSLPeerUnverifiedException) {
                        // Log pin failure without leaking certificate details.
                        // In production, this would also report to Crashlytics.
                        Timber.e(
                            "TLS pin verification failed for %s. Connection blocked.",
                            call.request().url.host,
                        )
                    }
                }
            }
        }

    @Provides
    @Singleton
    fun provideLoggingInterceptor(): HttpLoggingInterceptor =
        HttpLoggingInterceptor { message ->
            Timber.tag("OkHttp").d(message)
        }.apply {
            // BuildConfig.DEBUG is a compile-time constant — R8 strips
            // the BODY branch entirely in release builds.
            level = if (ru.yasno.app.BuildConfig.DEBUG) {
                HttpLoggingInterceptor.Level.BODY
            } else {
                HttpLoggingInterceptor.Level.NONE
            }
            // Redact sensitive headers from debug logs
            redactHeader("Authorization")
            redactHeader("Cookie")
            redactHeader("Set-Cookie")
        }

    @Provides
    @Singleton
    fun provideOkHttpClient(
        authInterceptor: AuthInterceptor,
        tokenRefreshInterceptor: TokenRefreshInterceptor,
        certificatePinner: CertificatePinner,
        loggingInterceptor: HttpLoggingInterceptor,
        pinningEventListenerFactory: EventListener.Factory,
    ): OkHttpClient =
        OkHttpClient.Builder()
            // Timeouts
            .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            // Interceptors (order matters):
            // 1. Auth — injects Bearer token
            .addInterceptor(authInterceptor)
            // 2. Logging — last interceptor sees final request/response
            .addInterceptor(loggingInterceptor)
            // 401 handler — refresh token and retry once
            .authenticator(tokenRefreshInterceptor)
            // TLS pinning — double-layer defense with network_security_config.xml.
            // OkHttp throws SSLPeerUnverifiedException on pin mismatch → fail-closed.
            .certificatePinner(certificatePinner)
            // Monitor pinning failures for observability
            .eventListenerFactory(pinningEventListenerFactory)
            .build()

    @Provides
    @Singleton
    fun provideMoshi(): Moshi =
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()

    @Provides
    @Singleton
    fun provideRetrofit(
        okHttpClient: OkHttpClient,
        moshi: Moshi,
    ): Retrofit =
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()

    // ── API service providers ─────────────────────────────────

    @Provides
    @Singleton
    fun provideAuthApi(retrofit: Retrofit): AuthApi =
        retrofit.create(AuthApi::class.java)

    @Provides
    @Singleton
    fun provideUserApi(retrofit: Retrofit): UserApi =
        retrofit.create(UserApi::class.java)

    @Provides
    @Singleton
    fun provideEventsApi(retrofit: Retrofit): EventsApi =
        retrofit.create(EventsApi::class.java)
}
