package ru.yasno.app.auth

import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Auth repository contract. Matches the skeleton's AuthRepository interface
 * (architecture/skeleton/core/domain/repository/Repositories.kt) so that
 * app-facing auth flow stays stable while the implementation talks to our backend.
 */
interface AuthRepository {
    val authState: StateFlow<AuthState>
    val authEvents: SharedFlow<AuthEvent>

    suspend fun login(
        email: String,
        password: String,
    ): Result<AuthUser>

    suspend fun loginWithGoogle(idToken: String): Result<OAuthLoginResult> =
        Result.failure(UnsupportedOperationException("Google auth is not available"))

    suspend fun loginWithVk(): Result<OAuthLoginResult> = Result.failure(UnsupportedOperationException("VK ID auth is not available"))

    suspend fun getAuthLinks(): Result<AuthLinks> = Result.failure(UnsupportedOperationException("Auth links are not available"))

    suspend fun linkVk(): Result<AuthLinks> = Result.failure(UnsupportedOperationException("VK ID linking is not available"))

    suspend fun linkGoogle(idToken: String): Result<AuthLinks> =
        Result.failure(UnsupportedOperationException("Google linking is not available"))

    suspend fun unlinkVk(): Result<AuthLinks> = Result.failure(UnsupportedOperationException("VK ID unlinking is not available"))

    suspend fun unlinkGoogle(): Result<AuthLinks> =
        Result.failure(UnsupportedOperationException("Google unlinking is not available"))

    suspend fun register(
        email: String,
        password: String,
        firstName: String,
        lastName: String,
        middleName: String?,
    ): Result<AuthUser>

    suspend fun logout()

    fun isLoggedIn(): Boolean

    suspend fun updateProfile(profile: UserProfileUpdate): Result<AuthUser>

    suspend fun refreshCurrentUser(): Result<AuthUser>

    suspend fun changePassword(
        currentPassword: String,
        newPassword: String,
    ): Result<Unit>

    suspend fun requestPasswordReset(email: String): Result<Unit>

    suspend fun validatePasswordResetToken(token: String): Result<Unit>

    suspend fun confirmPasswordReset(
        token: String,
        newPassword: String,
    ): Result<Unit>
}

sealed interface AuthEvent {
    data object ExplicitLogout : AuthEvent

    data object SessionExpired : AuthEvent
}

data class AuthUser(
    val id: String,
    val email: String,
    val firstName: String,
    val lastName: String,
    val middleName: String? = null,
    val university: String = "",
    val faculty: String = "",
    val specialty: String = "",
    val yearOfStudy: Int = 0,
    val about: String = "",
    val avatarUri: String = "",
)

data class AuthLinks(
    val vkLinked: Boolean = false,
    val googleLinked: Boolean = false,
)

/**
 * Result of an OAuth-based sign-in. [isNewUser] flags accounts that backend just created
 * from the provider identity, so the client can route them to a profile-setup screen.
 */
data class OAuthLoginResult(
    val user: AuthUser,
    val isNewUser: Boolean,
)

data class UserProfileUpdate(
    val firstName: String? = null,
    val lastName: String? = null,
    val middleName: String? = null,
    val universityId: String? = null,
    val university: String = "",
    val faculty: String = "",
    val specialty: String = "",
    val yearOfStudy: Int = 0,
    val about: String = "",
    val avatarUri: String = "",
)

data class AuthState(
    val isAuthenticated: Boolean = false,
    val user: AuthUser? = null,
) {
    override fun toString(): String = "AuthState(isAuthenticated=$isAuthenticated, userId=${user?.id})"
}
