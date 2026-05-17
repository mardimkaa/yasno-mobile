package ru.yasno.app.auth

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import ru.yasno.app.data.local.PreferencesManager
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Legacy in-memory implementation kept only for local experiments and previews.
 */
@Singleton
class StubAuthRepository
    @Inject
    constructor(
        private val tokenStorage: TokenStorage,
        private val preferencesManager: PreferencesManager,
        private val authStateHolder: AuthStateHolder,
    ) : AuthRepository {
        override val authState: StateFlow<AuthState> = authStateHolder.authState
        override val authEvents: SharedFlow<AuthEvent> = authStateHolder.authEvents

        // In-memory "database" of registered users (email → password+user)
        private val registeredUsers = mutableMapOf<String, Pair<String, AuthUser>>()

        init {
            // Restore session from persisted token on app startup.
            // In a real implementation this would validate the token against the backend.
            val savedToken = tokenStorage.getAccessToken()
            if (savedToken != null) {
                val userId = savedToken.removePrefix("stub_token_")
                val restoredUser =
                    registeredUsers.values
                        .firstOrNull { (_, user) -> user.id == userId }
                        ?.second
                        ?: AuthUser(
                            id = userId,
                            email = "restored@yasno.ru",
                            firstName = "Пользователь",
                            lastName = "ЯСНО",
                        )
                authStateHolder.setAuthenticated(restoredUser)
            }
        }

        override suspend fun login(
            email: String,
            password: String,
        ): Result<AuthUser> {
            // Simulate network latency
            delay(NETWORK_DELAY_MS)

            val entry =
                registeredUsers[email.lowercase().trim()]
                    ?: return Result.failure(
                        IllegalArgumentException("Пользователь с таким email не найден"),
                    )

            val (storedPassword, user) = entry
            if (storedPassword != password) {
                return Result.failure(
                    IllegalArgumentException("Неверный пароль"),
                )
            }

            tokenStorage.saveAccessToken("stub_token_${user.id}")
            authStateHolder.setAuthenticated(user)
            return Result.success(user)
        }

        override suspend fun loginWithGoogle(idToken: String): Result<OAuthLoginResult> {
            delay(NETWORK_DELAY_MS)

            if (idToken.isBlank()) {
                return Result.failure(IllegalArgumentException("Не удалось получить Google ID token"))
            }

            val normalizedEmail = "google.user@yasno.ru"
            val isNew = !registeredUsers.containsKey(normalizedEmail)
            val user =
                registeredUsers[normalizedEmail]?.second ?: AuthUser(
                    id = "google_user",
                    email = normalizedEmail,
                    firstName = "Google",
                    lastName = "User",
                ).also { registeredUsers[normalizedEmail] = "" to it }

            tokenStorage.saveAccessToken("stub_token_${user.id}")
            authStateHolder.setAuthenticated(user)
            return Result.success(OAuthLoginResult(user = user, isNewUser = isNew))
        }

        override suspend fun loginWithVk(): Result<OAuthLoginResult> {
            delay(NETWORK_DELAY_MS)

            val normalizedEmail = "vk.user@yasno.ru"
            val isNew = !registeredUsers.containsKey(normalizedEmail)
            val user =
                registeredUsers[normalizedEmail]?.second ?: AuthUser(
                    id = "vk_user",
                    email = normalizedEmail,
                    firstName = "VK",
                    lastName = "User",
                ).also { registeredUsers[normalizedEmail] = "" to it }

            tokenStorage.saveAccessToken("stub_token_${user.id}")
            authStateHolder.setAuthenticated(user)
            return Result.success(OAuthLoginResult(user = user, isNewUser = isNew))
        }

        // Track linked-providers state in-memory so the screen has something to render in stub mode.
        private var linksSnapshot = AuthLinks(vkLinked = false, googleLinked = false)

        override suspend fun getAuthLinks(): Result<AuthLinks> = Result.success(linksSnapshot)

        override suspend fun linkVk(): Result<AuthLinks> {
            delay(NETWORK_DELAY_MS)
            linksSnapshot = linksSnapshot.copy(vkLinked = true)
            return Result.success(linksSnapshot)
        }

        override suspend fun linkGoogle(idToken: String): Result<AuthLinks> {
            delay(NETWORK_DELAY_MS)
            if (idToken.isBlank()) {
                return Result.failure(IllegalArgumentException("Не удалось получить Google ID token"))
            }
            linksSnapshot = linksSnapshot.copy(googleLinked = true)
            return Result.success(linksSnapshot)
        }

        override suspend fun unlinkVk(): Result<AuthLinks> {
            delay(NETWORK_DELAY_MS)
            linksSnapshot = linksSnapshot.copy(vkLinked = false)
            return Result.success(linksSnapshot)
        }

        override suspend fun unlinkGoogle(): Result<AuthLinks> {
            delay(NETWORK_DELAY_MS)
            linksSnapshot = linksSnapshot.copy(googleLinked = false)
            return Result.success(linksSnapshot)
        }

        override suspend fun register(
            email: String,
            password: String,
            firstName: String,
            lastName: String,
            middleName: String?,
        ): Result<AuthUser> {
            delay(NETWORK_DELAY_MS)

            val normalizedEmail = email.lowercase().trim()

            if (registeredUsers.containsKey(normalizedEmail)) {
                return Result.failure(
                    IllegalArgumentException("Пользователь с таким email уже зарегистрирован"),
                )
            }

            val user =
                AuthUser(
                    id = "user_${registeredUsers.size + 1}",
                    email = normalizedEmail,
                    firstName = firstName.trim(),
                    lastName = lastName.trim(),
                    middleName = middleName?.trim()?.ifBlank { null },
                )

            registeredUsers[normalizedEmail] = password to user

            // Auto-login: set authenticated state immediately after registration
            tokenStorage.saveAccessToken("stub_token_${user.id}")
            authStateHolder.setAuthenticated(user)

            return Result.success(user)
        }

        override suspend fun logout() {
            tokenStorage.clear()
            preferencesManager.clear()
            authStateHolder.clearAndEmit(AuthEvent.ExplicitLogout)
        }

        override fun isLoggedIn(): Boolean = authState.value.isAuthenticated

        override suspend fun updateProfile(profile: UserProfileUpdate): Result<AuthUser> {
            delay(NETWORK_DELAY_MS)

            val currentUser =
                authState.value.user
                    ?: return Result.failure(IllegalStateException("Пользователь не авторизован"))

            val updatedUser =
                currentUser.copy(
                    firstName = profile.firstName?.trim()?.takeIf { it.isNotBlank() } ?: currentUser.firstName,
                    lastName = profile.lastName?.trim()?.takeIf { it.isNotBlank() } ?: currentUser.lastName,
                    middleName = profile.middleName?.trim()?.takeIf { it.isNotBlank() } ?: currentUser.middleName,
                    university = profile.universityId?.trim()?.takeIf { it.isNotBlank() } ?: currentUser.university,
                    about = profile.about,
                    avatarUri = profile.avatarUri,
                )

            // Update in-memory store
            val email = updatedUser.email
            registeredUsers[email]?.let { (password, _) ->
                registeredUsers[email] = password to updatedUser
            }

            authStateHolder.setAuthenticated(updatedUser)
            return Result.success(updatedUser)
        }

        override suspend fun refreshCurrentUser(): Result<AuthUser> {
            delay(NETWORK_DELAY_MS)
            return authState.value.user?.let { Result.success(it) }
                ?: Result.failure(IllegalStateException("Пользователь не авторизован"))
        }

        override suspend fun changePassword(
            currentPassword: String,
            newPassword: String,
        ): Result<Unit> {
            delay(NETWORK_DELAY_MS)

            val currentUser =
                authState.value.user
                    ?: return Result.failure(IllegalStateException("Пользователь не авторизован"))

            val entry =
                registeredUsers[currentUser.email]
                    ?: return Result.failure(IllegalStateException("Пользователь не найден"))

            val (storedPassword, user) = entry
            if (storedPassword != currentPassword) {
                return Result.failure(IllegalArgumentException("Неверный текущий пароль"))
            }

            registeredUsers[currentUser.email] = newPassword to user
            return Result.success(Unit)
        }

        override suspend fun requestPasswordReset(email: String): Result<Unit> {
            delay(NETWORK_DELAY_MS)
            return Result.success(Unit)
        }

        override suspend fun validatePasswordResetToken(token: String): Result<Unit> {
            delay(NETWORK_DELAY_MS)
            return if (token.isBlank()) {
                Result.failure(InvalidPasswordResetTokenException())
            } else {
                Result.success(Unit)
            }
        }

        override suspend fun confirmPasswordReset(
            token: String,
            newPassword: String,
        ): Result<Unit> {
            delay(NETWORK_DELAY_MS)
            if (token.isBlank()) return Result.failure(InvalidPasswordResetTokenException())
            if (newPassword.length < 8) {
                return Result.failure(IllegalArgumentException("Пароль должен быть не менее 8 символов"))
            }
            return Result.success(Unit)
        }

        companion object {
            private const val NETWORK_DELAY_MS = 800L
        }
    }
