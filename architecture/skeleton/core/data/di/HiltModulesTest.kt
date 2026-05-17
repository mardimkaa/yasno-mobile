package app.yasno.core.data.di

import app.yasno.core.common.DefaultDispatcher
import app.yasno.core.common.DispatcherProvider
import app.yasno.core.common.IoDispatcher
import app.yasno.core.common.MainDispatcher
import app.yasno.core.data.repository.TokenStorage
import app.yasno.core.database.YasnoDatabase
import app.yasno.core.database.dao.AuditLogDao
import app.yasno.core.database.dao.EventApplicationDao
import app.yasno.core.database.dao.EventDao
import app.yasno.core.database.dao.NotificationDao
import app.yasno.core.database.dao.SnoDao
import app.yasno.core.database.dao.UserDao
import app.yasno.core.domain.repository.ApplicationRepository
import app.yasno.core.domain.repository.AuthRepository
import app.yasno.core.domain.repository.EventRepository
import app.yasno.core.domain.repository.SnoRepository
import app.yasno.core.domain.repository.UserRepository
import app.yasno.core.network.api.AuthApi
import app.yasno.core.network.api.EventsApi
import app.yasno.core.network.api.UserApi
import app.yasno.core.network.interceptor.AuthInterceptor
import app.yasno.core.network.interceptor.TokenRefresher
import app.yasno.core.network.interceptor.TokenRefreshInterceptor
import com.google.common.truth.Truth.assertThat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.squareup.moshi.Moshi
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.CoroutineDispatcher
import okhttp3.OkHttpClient
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import retrofit2.Retrofit
import javax.inject.Inject

/**
 * Hilt DI graph integration test.
 *
 * Validates that ALL modules resolve without cycles or missing bindings.
 * Run with: ./gradlew connectedAndroidTest (instrumented)
 * or with Robolectric (if configured).
 *
 * Setup:
 *   1. Add `testInstrumentationRunner = "app.yasno.HiltTestRunner"`
 *      to app/build.gradle.kts defaultConfig
 *   2. Create HiltTestRunner (see below)
 *   3. Run as androidTest
 */
@HiltAndroidTest
class HiltModulesTest {

    @get:Rule
    val hiltRule = HiltAndroidRule(this)

    // ── Firebase ──────────────────────────────────────────────
    @Inject lateinit var firebaseAuth: FirebaseAuth
    @Inject lateinit var firestore: FirebaseFirestore

    // ── Network ───────────────────────────────────────────────
    @Inject lateinit var okHttpClient: OkHttpClient
    @Inject lateinit var retrofit: Retrofit
    @Inject lateinit var moshi: Moshi
    @Inject lateinit var authApi: AuthApi
    @Inject lateinit var userApi: UserApi
    @Inject lateinit var eventsApi: EventsApi
    @Inject lateinit var authInterceptor: AuthInterceptor
    @Inject lateinit var tokenRefreshInterceptor: TokenRefreshInterceptor

    // ── Database ──────────────────────────────────────────────
    @Inject lateinit var database: YasnoDatabase
    @Inject lateinit var userDao: UserDao
    @Inject lateinit var eventDao: EventDao
    @Inject lateinit var snoDao: SnoDao
    @Inject lateinit var eventApplicationDao: EventApplicationDao
    @Inject lateinit var notificationDao: NotificationDao
    @Inject lateinit var auditLogDao: AuditLogDao

    // ── Repository ────────────────────────────────────────────
    @Inject lateinit var authRepository: AuthRepository
    @Inject lateinit var eventRepository: EventRepository
    @Inject lateinit var snoRepository: SnoRepository
    @Inject lateinit var applicationRepository: ApplicationRepository
    @Inject lateinit var userRepository: UserRepository
    @Inject lateinit var tokenStorage: TokenStorage
    @Inject lateinit var tokenRefresher: TokenRefresher

    // ── Dispatchers ───────────────────────────────────────────
    @Inject lateinit var dispatcherProvider: DispatcherProvider
    @Inject @IoDispatcher lateinit var ioDispatcher: CoroutineDispatcher
    @Inject @MainDispatcher lateinit var mainDispatcher: CoroutineDispatcher
    @Inject @DefaultDispatcher lateinit var defaultDispatcher: CoroutineDispatcher

    @Before
    fun init() {
        hiltRule.inject()
    }

    // ── Smoke tests: every binding resolves ───────────────────

    @Test
    fun firebaseAuth_isInjected() {
        assertThat(firebaseAuth).isNotNull()
    }

    @Test
    fun firestore_isInjected() {
        assertThat(firestore).isNotNull()
    }

    @Test
    fun okHttpClient_isInjected() {
        assertThat(okHttpClient).isNotNull()
    }

    @Test
    fun okHttpClient_hasAuthInterceptor() {
        val interceptors = okHttpClient.interceptors
        assertThat(interceptors).isNotEmpty()
        assertThat(interceptors.any { it is AuthInterceptor }).isTrue()
    }

    @Test
    fun okHttpClient_hasCertificatePinner() {
        assertThat(okHttpClient.certificatePinner).isNotNull()
    }

    @Test
    fun okHttpClient_hasCorrectTimeouts() {
        assertThat(okHttpClient.connectTimeoutMillis).isEqualTo(15_000)
        assertThat(okHttpClient.readTimeoutMillis).isEqualTo(30_000)
        assertThat(okHttpClient.writeTimeoutMillis).isEqualTo(30_000)
    }

    @Test
    fun retrofit_isInjected() {
        assertThat(retrofit).isNotNull()
        assertThat(retrofit.baseUrl().toString()).contains("api.yasno.ru")
    }

    @Test
    fun moshi_isInjected() {
        assertThat(moshi).isNotNull()
    }

    @Test
    fun apiServices_areInjected() {
        assertThat(authApi).isNotNull()
        assertThat(userApi).isNotNull()
        assertThat(eventsApi).isNotNull()
    }

    @Test
    fun database_isInjected() {
        assertThat(database).isNotNull()
    }

    @Test
    fun daos_areInjected() {
        assertThat(userDao).isNotNull()
        assertThat(eventDao).isNotNull()
        assertThat(snoDao).isNotNull()
        assertThat(eventApplicationDao).isNotNull()
        assertThat(notificationDao).isNotNull()
        assertThat(auditLogDao).isNotNull()
    }

    @Test
    fun repositories_areInjected() {
        assertThat(authRepository).isNotNull()
        assertThat(eventRepository).isNotNull()
        assertThat(snoRepository).isNotNull()
        assertThat(applicationRepository).isNotNull()
        assertThat(userRepository).isNotNull()
    }

    @Test
    fun tokenStorage_isInjected() {
        assertThat(tokenStorage).isNotNull()
    }

    @Test
    fun tokenRefresher_isInjected() {
        assertThat(tokenRefresher).isNotNull()
    }

    @Test
    fun dispatchers_areInjected() {
        assertThat(dispatcherProvider).isNotNull()
        assertThat(ioDispatcher).isNotNull()
        assertThat(mainDispatcher).isNotNull()
        assertThat(defaultDispatcher).isNotNull()
    }
}

// ── HiltTestRunner ────────────────────────────────────────────
// Create this file at: app/src/androidTest/java/app/yasno/HiltTestRunner.kt
//
// class HiltTestRunner : AndroidJUnitRunner() {
//     override fun newApplication(
//         cl: ClassLoader?,
//         className: String?,
//         context: Context?,
//     ): Application = super.newApplication(cl, HiltTestApplication::class.java.name, context)
// }
