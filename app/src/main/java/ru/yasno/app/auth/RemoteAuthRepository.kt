package ru.yasno.app.auth

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import retrofit2.HttpException
import ru.yasno.app.BuildConfig
import ru.yasno.app.data.local.PreferencesManager
import ru.yasno.app.data.remote.ChangePasswordRequest
import ru.yasno.app.data.remote.GoogleAuthRequest
import ru.yasno.app.data.remote.LoginRequest
import ru.yasno.app.data.remote.PasswordResetConfirmRequest
import ru.yasno.app.data.remote.PasswordResetRequest
import ru.yasno.app.data.remote.RegisterRequest
import ru.yasno.app.data.remote.ServerAssetUrlResolver
import ru.yasno.app.data.remote.UpdateProfileRequest
import ru.yasno.app.data.remote.VkAuthRequest
import ru.yasno.app.data.remote.YasnoApi
import ru.yasno.app.data.remote.toAuthUser
import timber.log.Timber
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RemoteAuthRepository
    @Inject
    constructor(
        private val api: YasnoApi,
        private val tokenStorage: TokenStorage,
        private val preferencesManager: PreferencesManager,
        private val authStateHolder: AuthStateHolder,
        private val vkIdAuthDataSource: VkIdAuthDataSource,
        private val pkceGenerator: PkceGenerator,
    ) : AuthRepository {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val assetUrlResolver = ServerAssetUrlResolver()
        override val authState: StateFlow<AuthState> = authStateHolder.authState
        override val authEvents: SharedFlow<AuthEvent> = authStateHolder.authEvents

        init {
            scope.launch {
                restoreSession()
            }
        }

        override suspend fun login(
            email: String,
            password: String,
        ): Result<AuthUser> =
            runCatching {
                val response = api.login(LoginRequest(email = email.trim(), password = password))
                persistTokens(response.accessToken, response.refreshToken)
                val user = response.user.toAuthUser().also(authStateHolder::setAuthenticated)
                tokenStorage.saveProfileCompleted(user.profileCompleted)
                user
            }.mapBackendErrors()

        override fun isProfileCompleted(): Boolean = tokenStorage.isProfileCompleted()

        override suspend fun loginWithGoogle(idToken: String): Result<OAuthLoginResult> =
            googleAuthCall(idToken, OAUTH_MODE_LOGIN)

        override suspend fun registerWithGoogle(idToken: String): Result<OAuthLoginResult> =
            googleAuthCall(idToken, OAUTH_MODE_REGISTER)

        override suspend fun loginWithVk(): Result<OAuthLoginResult> = vkAuthCall(OAUTH_MODE_LOGIN)

        override suspend fun registerWithVk(): Result<OAuthLoginResult> = vkAuthCall(OAUTH_MODE_REGISTER)

        private suspend fun googleAuthCall(idToken: String, mode: String): Result<OAuthLoginResult> =
            runCatching {
                val response = api.loginWithGoogle(
                    GoogleAuthRequest(idToken = idToken.trim(), mode = mode),
                )
                persistTokens(response.accessToken, response.refreshToken)
                val user = response.user.toAuthUser().also(authStateHolder::setAuthenticated)
                tokenStorage.saveProfileCompleted(user.profileCompleted)
                OAuthLoginResult(user = user, isNewUser = response.isNewUser)
            }.mapGoogleAuthErrors()

        private suspend fun vkAuthCall(mode: String): Result<OAuthLoginResult> =
            runCatching {
                val pkce = pkceGenerator.generate()
                val authCode = vkIdAuthDataSource.authorize(pkce.codeChallenge)
                val response =
                    api.loginWithVk(
                        VkAuthRequest(
                            code = authCode.code.trim(),
                            deviceId = authCode.deviceId.trim(),
                            codeVerifier = pkce.codeVerifier,
                            mode = mode,
                        ),
                    )
                persistTokens(response.accessToken, response.refreshToken)
                val user = response.user.toAuthUser().also(authStateHolder::setAuthenticated)
                tokenStorage.saveProfileCompleted(user.profileCompleted)
                OAuthLoginResult(user = user, isNewUser = response.isNewUser)
            }.mapVkAuthErrors()

        override suspend fun getAuthLinks(): Result<AuthLinks> =
            runCatching {
                api.getAuthLinks().toAuthLinks()
            }.mapBackendErrors()

        override suspend fun linkVk(): Result<AuthLinks> =
            runCatching {
                val pkce = pkceGenerator.generate()
                val authCode = vkIdAuthDataSource.authorize(pkce.codeChallenge)
                api.linkVk(
                    VkAuthRequest(
                        code = authCode.code.trim(),
                        deviceId = authCode.deviceId.trim(),
                        codeVerifier = pkce.codeVerifier,
                    ),
                ).toAuthLinks()
            }.mapVkLinkErrors()

        override suspend fun linkGoogle(idToken: String): Result<AuthLinks> =
            runCatching {
                api.linkGoogle(GoogleAuthRequest(idToken = idToken.trim())).toAuthLinks()
            }.mapGoogleLinkErrors()

        override suspend fun unlinkVk(): Result<AuthLinks> =
            runCatching {
                api.unlinkAuthProvider(provider = "vk").toAuthLinks()
            }.mapUnlinkErrors()

        override suspend fun unlinkGoogle(): Result<AuthLinks> =
            runCatching {
                api.unlinkAuthProvider(provider = "google").toAuthLinks()
            }.mapUnlinkErrors()

        override suspend fun register(
            email: String,
            password: String,
            firstName: String,
            lastName: String,
            middleName: String?,
        ): Result<AuthUser> =
            runCatching {
                val response =
                    api.register(
                        RegisterRequest(
                            email = email.trim(),
                            password = password,
                            firstName = firstName.trim(),
                            lastName = lastName.trim(),
                            middleName = middleName?.trim()?.ifBlank { null },
                        ),
                    )
                persistTokens(response.accessToken, response.refreshToken)
                val user = response.user.toAuthUser().also(authStateHolder::setAuthenticated)
                tokenStorage.saveProfileCompleted(user.profileCompleted)
                user
            }.mapBackendErrors()

        override suspend fun logout() {
            runCatching { api.logout() }
            clearLocalSession(AuthEvent.ExplicitLogout)
        }

        override fun isLoggedIn(): Boolean = tokenStorage.getAccessToken() != null || authState.value.isAuthenticated

        override suspend fun updateProfile(profile: UserProfileUpdate): Result<AuthUser> {
            val currentUser =
                authState.value.user
                    ?: return Result.failure(IllegalStateException("Пользователь не авторизован"))

            return runCatching {
                val updated =
                    api.updateUser(
                        userId = currentUser.id,
                        body =
                            UpdateProfileRequest(
                                firstName = profile.firstName?.trim()?.takeIf { it.isNotBlank() },
                                lastName = profile.lastName?.trim()?.takeIf { it.isNotBlank() },
                                middleName = profile.middleName?.trim()?.takeIf { it.isNotBlank() },
                                universityId = profile.universityId?.trim()?.takeIf { it.isNotBlank() },
                                profileDescription = profile.about.takeIf { it.isNotBlank() },
                                profileImageUrl =
                                    profile.avatarUri
                                        .takeIf { it.isNotBlank() }
                                        ?.let(assetUrlResolver::toPortableUploadReference),
                            ),
                    )
                val authUser = updated.toAuthUser().also(authStateHolder::setAuthenticated)
                tokenStorage.saveProfileCompleted(authUser.profileCompleted)
                authUser
            }.mapBackendErrors()
        }

        override suspend fun refreshCurrentUser(): Result<AuthUser> =
            runCatching {
                api.getCurrentUser()
                    .toAuthUser()
                    .also { user ->
                        authStateHolder.setAuthenticated(user)
                        tokenStorage.saveProfileCompleted(user.profileCompleted)
                    }
            }.mapBackendErrors()

        override suspend fun changePassword(
            currentPassword: String,
            newPassword: String,
        ): Result<Unit> =
            runCatching {
                api.changePassword(
                    ChangePasswordRequest(
                        currentPassword = currentPassword,
                        newPassword = newPassword,
                    ),
                )
            }.mapBackendErrors()

        override suspend fun requestPasswordReset(email: String): Result<Unit> =
            runCatching {
                api.resetPassword(PasswordResetRequest(email = email.trim()))
            }.mapBackendErrors()

        override suspend fun validatePasswordResetToken(token: String): Result<Unit> =
            runCatching {
                api.validatePasswordResetToken(token.trim())
            }.mapPasswordResetErrors()

        override suspend fun confirmPasswordReset(
            token: String,
            newPassword: String,
        ): Result<Unit> =
            runCatching {
                api.confirmPasswordReset(
                    PasswordResetConfirmRequest(
                        token = token.trim(),
                        newPassword = newPassword,
                    ),
                )
            }.mapPasswordResetErrors()

        private suspend fun restoreSession() {
            if (tokenStorage.getAccessToken() == null) return

            runCatching { api.getCurrentUser().toAuthUser() }
                .onSuccess { user ->
                    authStateHolder.setAuthenticated(user)
                    tokenStorage.saveProfileCompleted(user.profileCompleted)
                }
                .onFailure { error ->
                    if (error.isTransientSessionFailure()) return
                    if (tokenStorage.getAccessToken() == null && tokenStorage.getRefreshToken() == null) {
                        return
                    }
                    if (error.isAuthFailure()) {
                        clearLocalSession(AuthEvent.SessionExpired)
                    }
                }
        }

        private fun persistTokens(
            accessToken: String,
            refreshToken: String,
        ) {
            tokenStorage.saveAccessToken(accessToken)
            tokenStorage.saveRefreshToken(refreshToken)
        }

        private fun clearLocalSession(event: AuthEvent? = null) {
            tokenStorage.clear()
            preferencesManager.clear()
            if (event != null) {
                authStateHolder.clearAndEmit(event)
            } else {
                authStateHolder.clear()
            }
        }

        private fun Throwable.isAuthFailure(): Boolean = this is HttpException && (code() == 401 || code() == 403)

        private fun Throwable.isTransientSessionFailure(): Boolean = this is IOException || (this is HttpException && code() >= 500)
    }

private const val OAUTH_MODE_LOGIN = "login"
private const val OAUTH_MODE_REGISTER = "register"

private fun <T> Result<T>.mapBackendErrors(): Result<T> =
    fold(
        onSuccess = { Result.success(it) },
        onFailure = { error ->
            error.logAuthTransportFailure()
            Result.failure(
                when (error) {
                    is HttpException -> error.toBackendAuthError() ?: IllegalStateException(error.toUiReadableMessage())
                    is IOException -> AuthError.BackendUnavailable
                    else -> error
                },
            )
        },
    )

private fun <T> Result<T>.mapGoogleAuthErrors(): Result<T> =
    fold(
        onSuccess = { Result.success(it) },
        onFailure = { error ->
            error.logAuthTransportFailure()
            Result.failure(
                when (error) {
                    is HttpException -> error.toBackendAuthError() ?: IllegalStateException(error.toGoogleAuthUiMessage())
                    is IOException -> AuthError.BackendUnavailable
                    else -> error
                },
            )
        },
    )

private fun <T> Result<T>.mapVkAuthErrors(): Result<T> =
    fold(
        onSuccess = { Result.success(it) },
        onFailure = { error ->
            error.logAuthTransportFailure()
            Result.failure(
                when (error) {
                    is VkSignInCancelledException -> error
                    is VkIdAuthException -> IllegalStateException("Не удалось выполнить вход через VK ID")
                    is HttpException -> error.toBackendAuthError() ?: IllegalStateException(error.toVkAuthUiMessage())
                    is IOException -> AuthError.BackendUnavailable
                    else -> error
                },
            )
        },
    )

private fun <T> Result<T>.mapVkLinkErrors(): Result<T> =
    fold(
        onSuccess = { Result.success(it) },
        onFailure = { error ->
            error.logAuthTransportFailure()
            Result.failure(
                when (error) {
                    is VkSignInCancelledException -> error
                    is VkIdAuthException -> IllegalStateException("Не удалось выполнить привязку VK ID")
                    is HttpException -> error.toBackendAuthError() ?: IllegalStateException(error.toVkLinkUiMessage())
                    is IOException -> AuthError.BackendUnavailable
                    else -> error
                },
            )
        },
    )

private fun <T> Result<T>.mapGoogleLinkErrors(): Result<T> =
    fold(
        onSuccess = { Result.success(it) },
        onFailure = { error ->
            error.logAuthTransportFailure()
            Result.failure(
                when (error) {
                    is HttpException -> error.toBackendAuthError() ?: IllegalStateException(error.toGoogleLinkUiMessage())
                    is IOException -> AuthError.BackendUnavailable
                    else -> error
                },
            )
        },
    )

private fun <T> Result<T>.mapUnlinkErrors(): Result<T> =
    fold(
        onSuccess = { Result.success(it) },
        onFailure = { error ->
            error.logAuthTransportFailure()
            Result.failure(
                when (error) {
                    is HttpException -> error.toBackendAuthError() ?: IllegalStateException(error.toUnlinkUiMessage())
                    is IOException -> AuthError.BackendUnavailable
                    else -> error
                },
            )
        },
    )

/**
 * Extracts the structured `error_code` field from a backend 4xx body, if any.
 * The body shape is {"error": "<message>", "error_code": "<snake_case>"} — see backend
 * [ru.yasno.api.plugins.ErrorResponse]. Returns the typed [AuthError] or null when
 * the field is missing/unrecognized (caller falls back to a generic HTTP message).
 */
private fun HttpException.toBackendAuthError(): AuthError? {
    val raw = try {
        response()?.errorBody()?.string()?.takeIf { it.isNotBlank() }
    } catch (_: Throwable) {
        null
    } ?: return null
    val code = try {
        JSONObject(raw).optString("error_code", "").takeIf { it.isNotBlank() }
    } catch (_: Throwable) {
        null
    }
    return AuthError.fromCode(code)
}

private fun <T> Result<T>.mapPasswordResetErrors(): Result<T> =
    fold(
        onSuccess = { Result.success(it) },
        onFailure = { error ->
            error.logAuthTransportFailure()
            Result.failure(
                when (error) {
                    is HttpException ->
                        when (error.code()) {
                            400 -> InvalidPasswordResetTokenException()
                            410 -> ExpiredPasswordResetTokenException()
                            else -> IllegalStateException(error.toUiReadableMessage())
                        }
                    is IOException -> IllegalStateException("Не удалось связаться с сервером")
                    else -> error
                },
            )
        },
    )

private fun Throwable.logAuthTransportFailure() {
    if (!BuildConfig.DEBUG) return

    when (this) {
        is IOException ->
            Timber.w(
                this,
                "Network call to %s failed. Check YASNO_API_BASE_URL for emulator/device host mapping.",
                BuildConfig.API_BASE_URL,
            )
        is HttpException ->
            Timber.w(
                this,
                "HTTP %s from %s",
                code(),
                BuildConfig.API_BASE_URL,
            )
    }
}

private fun HttpException.toUiReadableMessage(): String = "Ошибка ${code()}: ${code().toUiReadableReason()}"

private fun HttpException.toGoogleAuthUiMessage(): String =
    when (code()) {
        400 -> "Не удалось получить Google ID token"
        401 -> "Не удалось подтвердить Google аккаунт"
        403 -> "Аккаунт отключен"
        409 ->
            "Не удалось привязать Google аккаунт. " +
                "Войдите по email и паролю или выберите другой Google аккаунт"
        503 -> "Вход через Google временно недоступен"
        else -> toUiReadableMessage()
    }

private fun HttpException.toVkAuthUiMessage(): String =
    when (code()) {
        400, 401 -> "Не удалось выполнить вход через VK ID"
        403 -> "Аккаунт отключен"
        409 -> "VK ID уже связан с другим аккаунтом или email занят. Войдите по email и паролю"
        503 -> "Вход через VK ID временно недоступен"
        else -> toUiReadableMessage()
    }

private fun HttpException.toVkLinkUiMessage(): String =
    when (code()) {
        400, 401 -> "Не удалось выполнить привязку VK ID"
        403 -> "Аккаунт отключен"
        409 -> "VK ID уже связан с другим аккаунтом или email не совпадает"
        503 -> "Привязка VK ID временно недоступна"
        else -> toUiReadableMessage()
    }

private fun HttpException.toGoogleLinkUiMessage(): String =
    when (code()) {
        400 -> "Не удалось получить Google ID token"
        401 -> "Не удалось подтвердить Google аккаунт"
        403 -> "Аккаунт отключен"
        409 -> "Этот Google аккаунт уже привязан к другому пользователю"
        503 -> "Привязка Google временно недоступна"
        else -> toUiReadableMessage()
    }

private fun HttpException.toUnlinkUiMessage(): String =
    when (code()) {
        // Backend should refuse unlinking if the user has no other login method.
        400, 409 -> "Нельзя отвязать единственный способ входа. Сначала установите пароль или привяжите другой аккаунт."
        403 -> "Недостаточно прав для отвязки"
        404 -> "Способ входа уже отвязан"
        503 -> "Сервис временно недоступен"
        else -> toUiReadableMessage()
    }

private fun ru.yasno.app.data.remote.AuthLinksResponse.toAuthLinks(): AuthLinks =
    AuthLinks(vkLinked = vkLinked, googleLinked = googleLinked, hasPassword = hasPassword)

private fun Int.toUiReadableReason(): String =
    when (this) {
        400 -> "некорректные данные запроса"
        401 -> "неверный email или пароль"
        403 -> "недостаточно прав"
        404 -> "ресурс не найден"
        409 -> "такой пользователь уже существует"
        500 -> "внутренняя ошибка сервера"
        502 -> "шлюз не получил ответ от сервера"
        503 -> "сервер временно недоступен"
        504 -> "сервер не ответил вовремя"
        520 -> "публичный шлюз вернул неизвестную ошибку"
        521 -> "публичный шлюз не может подключиться к серверу"
        522 -> "публичный шлюз не дождался ответа сервера"
        523 -> "публичный шлюз не находит origin-сервер"
        524 -> "публичный шлюз дождался подключения, но сервер не ответил вовремя"
        530 -> "публичный канал сервера недоступен"
        else -> "непредвиденная ошибка сервера"
    }

private fun HttpException.toReadableMessage(): String =
    when (code()) {
        400 -> "Некорректные данные запроса"
        401 -> "Неверный email или пароль"
        403 -> "Недостаточно прав"
        404 -> "Ресурс не найден"
        409 -> "Такой пользователь уже существует"
        else -> "Ошибка сервера (${code()})"
    }
