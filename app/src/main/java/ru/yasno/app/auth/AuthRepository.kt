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

    /** Register a new account using a verified Google ID token. See [loginWithGoogle] for the login variant. */
    suspend fun registerWithGoogle(idToken: String): Result<OAuthLoginResult> =
        Result.failure(UnsupportedOperationException("Google registration is not available"))

    /** Register a new account using a VK ID payload obtained from the SDK. See [loginWithVk]. */
    suspend fun registerWithVk(): Result<OAuthLoginResult> =
        Result.failure(UnsupportedOperationException("VK ID registration is not available"))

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

    /**
     * Synchronous best-effort read of the cached profile completion flag.
     * LaunchViewModel uses this to route a returning user with an incomplete OAuth profile
     * to ProfileSetupScreen on cold start. Defaults to true when no value is cached.
     */
    fun isProfileCompleted(): Boolean = true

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
    /** Whether the required profile fields have been filled in. */
    val profileCompleted: Boolean = true,
    /** Whether the user has a real password set (vs. a synthetic OAuth-only placeholder). */
    val hasPassword: Boolean = true,
)

data class AuthLinks(
    val vkLinked: Boolean = false,
    val googleLinked: Boolean = false,
    val hasPassword: Boolean = true,
) {
    /** Total enabled sign-in methods. Used by the UI to disable "unlink last method". */
    val totalLoginMethods: Int
        get() = listOf(hasPassword, googleLinked, vkLinked).count { it }
}

/**
 * Stable, typed view of an auth-flow error returned by the backend.
 * The route layer translates backend `error_code` into one of these constants.
 * UI maps each to its localized message in [R.string].
 */
sealed class AuthError(val errorCode: String) : RuntimeException(errorCode) {
    data object ExistingEmailRequiresPasswordLogin : AuthError("existing_email_requires_password_login")
    data object AccountNotFoundRegisterRequired : AuthError("account_not_found_register_required")
    data object ProviderAlreadyLinked : AuthError("provider_already_linked")
    data object ProviderAlreadyLinkedToAnotherAccount : AuthError("provider_already_linked_to_another_account")
    data object ProviderEmailMismatch : AuthError("provider_email_mismatch")
    data object ProviderEmailRequired : AuthError("provider_email_required")
    data object CannotUnlinkLastLoginMethod : AuthError("cannot_unlink_last_login_method")
    data object ProviderNotLinked : AuthError("provider_not_linked")
    data object OAuthNotConfigured : AuthError("oauth_not_configured")
    data object OAuthInvalidToken : AuthError("oauth_invalid_token")
    data object BackendUnavailable : AuthError("backend_unavailable")

    companion object {
        /** Returns the error matching [code], or null if none recognized. */
        fun fromCode(code: String?): AuthError? = when (code) {
            ExistingEmailRequiresPasswordLogin.errorCode -> ExistingEmailRequiresPasswordLogin
            AccountNotFoundRegisterRequired.errorCode -> AccountNotFoundRegisterRequired
            ProviderAlreadyLinked.errorCode -> ProviderAlreadyLinked
            ProviderAlreadyLinkedToAnotherAccount.errorCode -> ProviderAlreadyLinkedToAnotherAccount
            ProviderEmailMismatch.errorCode -> ProviderEmailMismatch
            ProviderEmailRequired.errorCode -> ProviderEmailRequired
            CannotUnlinkLastLoginMethod.errorCode -> CannotUnlinkLastLoginMethod
            ProviderNotLinked.errorCode -> ProviderNotLinked
            else -> null
        }
    }
}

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
