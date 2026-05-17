package app.yasno.core.data.repository

import app.yasno.core.network.interceptor.TokenRefresher
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Firebase-backed implementation of [TokenRefresher].
 *
 * Called synchronously from OkHttp's Authenticator on a background thread.
 * Uses [runBlocking] because OkHttp Authenticator API is synchronous.
 */
@Singleton
class FirebaseTokenRefresher @Inject constructor(
    private val firebaseAuth: FirebaseAuth,
) : TokenRefresher {

    override fun refreshTokenBlocking(): String? = try {
        runBlocking {
            firebaseAuth.currentUser
                ?.getIdToken(true)
                ?.await()
                ?.token
        }
    } catch (e: Exception) {
        Timber.e(e, "Failed to refresh Firebase ID token")
        null
    }
}
