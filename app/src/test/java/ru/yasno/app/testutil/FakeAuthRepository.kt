package ru.yasno.app.testutil

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import ru.yasno.app.auth.AuthEvent
import ru.yasno.app.auth.AuthLinks
import ru.yasno.app.auth.AuthRepository
import ru.yasno.app.auth.AuthState
import ru.yasno.app.auth.AuthUser
import ru.yasno.app.auth.UserProfileUpdate

class FakeAuthRepository(
    initialUser: AuthUser? = DEFAULT_USER,
    private val authLinksResult: Result<AuthLinks> = Result.success(AuthLinks()),
    private val linkVkResult: Result<AuthLinks> = Result.success(AuthLinks(vkLinked = true)),
    private val linkGoogleResult: Result<AuthLinks> = Result.success(AuthLinks(googleLinked = true)),
    private val unlinkVkResult: Result<AuthLinks> = Result.success(AuthLinks(vkLinked = false)),
    private val unlinkGoogleResult: Result<AuthLinks> = Result.success(AuthLinks(googleLinked = false)),
    private val updateProfileResult: ((UserProfileUpdate) -> Result<AuthUser>)? = null,
) : AuthRepository {
    private val _authState =
        MutableStateFlow(
            if (initialUser != null) AuthState(isAuthenticated = true, user = initialUser) else AuthState(),
        )
    private val _authEvents = MutableSharedFlow<AuthEvent>(extraBufferCapacity = 1)

    override val authState: StateFlow<AuthState> = _authState
    override val authEvents: SharedFlow<AuthEvent> = _authEvents.asSharedFlow()

    val updateProfileCalls = mutableListOf<UserProfileUpdate>()

    fun setAuthenticatedUser(user: AuthUser?) {
        _authState.value =
            if (user != null) {
                AuthState(isAuthenticated = true, user = user)
            } else {
                AuthState()
            }
    }

    override suspend fun login(
        email: String,
        password: String,
    ): Result<AuthUser> = Result.failure(UnsupportedOperationException("FakeAuthRepository.login is not used in these tests"))

    override suspend fun register(
        email: String,
        password: String,
        firstName: String,
        lastName: String,
        middleName: String?,
    ): Result<AuthUser> = Result.failure(UnsupportedOperationException("FakeAuthRepository.register is not used in these tests"))

    override suspend fun logout() {
        _authState.value = AuthState()
        _authEvents.tryEmit(AuthEvent.ExplicitLogout)
    }

    override fun isLoggedIn(): Boolean = _authState.value.isAuthenticated

    override suspend fun getAuthLinks(): Result<AuthLinks> = authLinksResult

    override suspend fun linkVk(): Result<AuthLinks> = linkVkResult

    override suspend fun linkGoogle(idToken: String): Result<AuthLinks> = linkGoogleResult

    override suspend fun unlinkVk(): Result<AuthLinks> = unlinkVkResult

    override suspend fun unlinkGoogle(): Result<AuthLinks> = unlinkGoogleResult

    override suspend fun updateProfile(profile: UserProfileUpdate): Result<AuthUser> {
        updateProfileCalls += profile
        return updateProfileResult?.invoke(profile)
            ?: Result.failure(UnsupportedOperationException("FakeAuthRepository.updateProfile is not used in these tests"))
    }

    override suspend fun refreshCurrentUser(): Result<AuthUser> =
        _authState.value.user?.let { Result.success(it) }
            ?: Result.failure(IllegalStateException("Пользователь не авторизован"))

    override suspend fun changePassword(
        currentPassword: String,
        newPassword: String,
    ): Result<Unit> = Result.failure(UnsupportedOperationException("FakeAuthRepository.changePassword is not used in these tests"))

    override suspend fun requestPasswordReset(email: String): Result<Unit> =
        Result.failure(UnsupportedOperationException("FakeAuthRepository.requestPasswordReset is not used in these tests"))

    override suspend fun validatePasswordResetToken(token: String): Result<Unit> =
        Result.failure(UnsupportedOperationException("FakeAuthRepository.validatePasswordResetToken is not used in these tests"))

    override suspend fun confirmPasswordReset(
        token: String,
        newPassword: String,
    ): Result<Unit> = Result.failure(UnsupportedOperationException("FakeAuthRepository.confirmPasswordReset is not used in these tests"))

    companion object {
        val DEFAULT_USER =
            AuthUser(
                id = "user-1",
                email = "user@example.com",
                firstName = "Ivan",
                lastName = "Petrov",
            )
    }
}
