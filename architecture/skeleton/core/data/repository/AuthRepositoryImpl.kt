package app.yasno.core.data.repository

import app.yasno.core.common.DispatcherProvider
import app.yasno.core.domain.model.AuthState
import app.yasno.core.domain.model.Role
import app.yasno.core.domain.model.User
import app.yasno.core.domain.repository.AuthRepository
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

// ============================================================
// AuthRepository — Firebase implementation
// Replaces: Дипл.docx §3.3 (callback-based auth in Activity),
//           §3.4 (admin login with separate Activity)
//
// Key fixes vs diploma:
//   - Structured concurrency (.await()) instead of callbacks
//   - Hilt-injected (testable with FakeAuthRepository)
//   - No password storage; delegate to Firebase Auth
//   - Custom Claims for role check instead of Cloud Function
//   - Token stored in EncryptedSharedPreferences
// ============================================================

@Singleton
class AuthRepositoryImpl @Inject constructor(
    private val firebaseAuth: FirebaseAuth,
    private val firestore: FirebaseFirestore,
    private val tokenStorage: TokenStorage,
    private val dispatchers: DispatcherProvider,
) : AuthRepository {

    private val _authState = MutableStateFlow(AuthState())
    override val authState: Flow<AuthState> = _authState

    init {
        // Listen to Firebase Auth state changes
        firebaseAuth.addAuthStateListener { auth ->
            val user = auth.currentUser
            _authState.update {
                it.copy(isAuthenticated = user != null)
            }
        }
    }

    override suspend fun login(
        email: String,
        password: String,
    ): Result<User> = withContext(dispatchers.io) {
        runCatching {
            val authResult = firebaseAuth
                .signInWithEmailAndPassword(email, password)
                .await()

            val firebaseUser = authResult.user
                ?: throw IllegalStateException("User null after login")

            val uid = firebaseUser.uid

            // Get user profile from Firestore
            val doc = firestore.collection("users")
                .document(uid)
                .get()
                .await()

            val user = mapDocumentToUser(uid, doc.data)

            // Get ID token with custom claims for role check
            val tokenResult = firebaseUser.getIdToken(false).await()
            tokenStorage.saveAccessToken(tokenResult.token ?: "")

            val isAdmin = tokenResult.claims["role"] == "leader"

            _authState.update {
                AuthState(
                    isAuthenticated = true,
                    user = user,
                    accessToken = tokenResult.token,
                    isAdmin = isAdmin,
                )
            }

            Timber.d("Login successful for uid=%s", uid)
            user
        }
    }

    override suspend fun loginWithGoogle(
        idToken: String,
    ): Result<User> = withContext(dispatchers.io) {
        runCatching {
            val credential = GoogleAuthProvider.getCredential(idToken, null)
            val authResult = firebaseAuth
                .signInWithCredential(credential)
                .await()

            val uid = authResult.user?.uid
                ?: throw IllegalStateException("UID null after Google sign-in")

            // Check if user doc exists; create if first login
            val docRef = firestore.collection("users").document(uid)
            val doc = docRef.get().await()

            if (!doc.exists()) {
                val newUser = hashMapOf(
                    "email" to (authResult.user?.email ?: ""),
                    "firstName" to (authResult.user?.displayName?.split(" ")?.firstOrNull() ?: ""),
                    "lastName" to (authResult.user?.displayName?.split(" ")?.lastOrNull() ?: ""),
                    "role" to "student",
                )
                docRef.set(newUser).await()
            }

            val data = docRef.get().await().data
            val user = mapDocumentToUser(uid, data)

            // Save token and update auth state (parity with login())
            val firebaseUser = authResult.user!!
            val tokenResult = firebaseUser.getIdToken(false).await()
            tokenStorage.saveAccessToken(tokenResult.token ?: "")

            val isAdmin = tokenResult.claims["role"] == "leader"

            _authState.update {
                AuthState(
                    isAuthenticated = true,
                    user = user,
                    accessToken = tokenResult.token,
                    isAdmin = isAdmin,
                )
            }

            Timber.d("Google login successful for uid=%s", uid)
            user
        }
    }

    override suspend fun register(
        email: String,
        password: String,
        firstName: String,
        lastName: String,
        middleName: String?,
    ): Result<User> = withContext(dispatchers.io) {
        runCatching {
            val authResult = firebaseAuth
                .createUserWithEmailAndPassword(email, password)
                .await()

            val uid = authResult.user?.uid
                ?: throw IllegalStateException("UID null after registration")

            // Send email verification
            authResult.user?.sendEmailVerification()?.await()

            val userDoc = mapOf(
                "email" to email,
                "firstName" to firstName,
                "lastName" to lastName,
                "middleName" to middleName,
                "role" to "student",
            )

            firestore.collection("users")
                .document(uid)
                .set(userDoc)
                .await()

            Timber.d("Registration successful, verification email sent")

            User(
                id = uid,
                email = email,
                firstName = firstName,
                lastName = lastName,
                middleName = middleName,
                role = Role.STUDENT,
            )
        }
    }

    override suspend fun logout() {
        tokenStorage.clear()
        firebaseAuth.signOut()
        _authState.update { AuthState() }
    }

    override suspend fun refreshToken(): Result<String> = withContext(dispatchers.io) {
        runCatching {
            val token = firebaseAuth.currentUser
                ?.getIdToken(true)
                ?.await()
                ?.token
                ?: throw IllegalStateException("No current user")
            tokenStorage.saveAccessToken(token)
            token
        }
    }

    override suspend fun changePassword(
        currentPassword: String,
        newPassword: String,
    ): Result<Unit> = withContext(dispatchers.io) {
        runCatching {
            val user = firebaseAuth.currentUser
                ?: throw IllegalStateException("Not authenticated")
            val email = user.email
                ?: throw IllegalStateException("No email linked to account")
            val credential = EmailAuthProvider
                .getCredential(email, currentPassword)
            user.reauthenticate(credential).await()
            user.updatePassword(newPassword).await()
        }
    }

    override suspend fun getCurrentUser(): User? = withContext(dispatchers.io) {
        val uid = firebaseAuth.currentUser?.uid ?: return@withContext null
        val doc = firestore.collection("users").document(uid).get().await()
        if (doc.exists()) mapDocumentToUser(uid, doc.data) else null
    }

    override suspend fun isAdmin(): Boolean = withContext(dispatchers.io) {
        val claims = firebaseAuth.currentUser
            ?.getIdToken(false)
            ?.await()
            ?.claims
        claims?.get("role") == "leader"
    }

    private fun mapDocumentToUser(uid: String, data: Map<String, Any>?): User {
        if (data == null) throw IllegalStateException("User document not found")
        return User(
            id = uid,
            email = data["email"] as? String ?: "",
            firstName = data["firstName"] as? String ?: "",
            lastName = data["lastName"] as? String ?: "",
            middleName = data["middleName"] as? String,
            role = when (data["role"] as? String) {
                "leader" -> Role.LEADER
                "member" -> Role.MEMBER
                else -> Role.STUDENT
            },
            profileDescription = data["profileDescription"] as? String,
            profileImageUrl = data["profileImageUrl"] as? String,
        )
    }
}

/**
 * Token storage backed by EncryptedSharedPreferences + Android Keystore.
 * Never stores passwords — only short-lived JWT access tokens.
 */
interface TokenStorage {
    fun saveAccessToken(token: String)
    fun getAccessToken(): String?
    fun clear()
}
