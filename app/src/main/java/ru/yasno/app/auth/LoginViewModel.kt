package ru.yasno.app.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LoginViewModel
    @Inject
    constructor(
        private val authRepository: AuthRepository,
        private val authMessageResolver: AuthMessageResolver,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(LoginUiState())
        val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()
        private val _effects = MutableSharedFlow<LoginUiEffect>(extraBufferCapacity = 1)
        val effects: SharedFlow<LoginUiEffect> = _effects.asSharedFlow()

        fun onEmailChange(value: String) {
            _uiState.update { it.copy(email = value, emailError = null, errorMessage = null) }
        }

        fun onPasswordChange(value: String) {
            _uiState.update { it.copy(password = value, passwordError = null, errorMessage = null) }
        }

        fun onTogglePasswordVisibility() {
            _uiState.update { it.copy(passwordVisible = !it.passwordVisible) }
        }

        fun onLogin() {
            val state = _uiState.value
            if (state.isLoading || state.isGoogleLoading || state.isVkLoading) return

            val emailError = FormValidators.validateEmail(state.email)
            val passwordError = FormValidators.validateLoginPassword(state.password)

            if (emailError != null || passwordError != null) {
                _uiState.update { it.copy(emailError = emailError, passwordError = passwordError) }
                return
            }

            viewModelScope.launch {
                _uiState.update { it.copy(isLoading = true, errorMessage = null) }

                authRepository.login(state.email.trim(), state.password)
                    .onSuccess { user ->
                        _uiState.update { it.copy(isLoading = false) }
                        _effects.emit(
                            if (!user.profileCompleted) LoginUiEffect.NavigateToProfileSetup
                            else LoginUiEffect.NavigateToHome,
                        )
                    }
                    .onFailure { error ->
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                errorMessage = authMessageResolver.resolve(error),
                            )
                        }
                    }
            }
        }

        fun onGoogleSignInStarted() {
            val state = _uiState.value
            if (state.isLoading || state.isVkLoading) return
            _uiState.update { it.copy(isGoogleLoading = true, errorMessage = null) }
        }

        fun onGoogleSignInCancelled() {
            _uiState.update { it.copy(isGoogleLoading = false) }
        }

        fun onGoogleSignInFailed(message: String) {
            _uiState.update { it.copy(isGoogleLoading = false, errorMessage = message) }
        }

        fun onGoogleIdTokenReceived(idToken: String) {
            val token = idToken.trim()
            if (token.isBlank()) {
                onGoogleSignInFailed("Не удалось получить Google ID token")
                return
            }

            viewModelScope.launch {
                _uiState.update { it.copy(isGoogleLoading = true, errorMessage = null) }

                authRepository.loginWithGoogle(token)
                    .onSuccess { result ->
                        _uiState.update { it.copy(isGoogleLoading = false) }
                        _effects.emit(result.toNavigationEffect())
                    }
                    .onFailure { error ->
                        _uiState.update {
                            it.copy(
                                isGoogleLoading = false,
                                errorMessage = authMessageResolver.resolve(error),
                            )
                        }
                    }
            }
        }

        fun onVkSignIn() {
            val state = _uiState.value
            if (state.isLoading || state.isGoogleLoading || state.isVkLoading) return

            viewModelScope.launch {
                _uiState.update { it.copy(isVkLoading = true, errorMessage = null) }

                authRepository.loginWithVk()
                    .onSuccess { result ->
                        _uiState.update { it.copy(isVkLoading = false) }
                        _effects.emit(result.toNavigationEffect())
                    }
                    .onFailure { error ->
                        _uiState.update {
                            if (error is VkSignInCancelledException) {
                                it.copy(isVkLoading = false)
                            } else {
                                it.copy(
                                    isVkLoading = false,
                                    errorMessage = authMessageResolver.resolve(error),
                                )
                            }
                        }
                    }
            }
        }

        // Backend signals "first login from this OAuth identity" via OAuthLoginResult.isNewUser,
        // and any returning user whose profile is still incomplete also needs to finish setup.
        // Either condition routes through the profile-setup screen to collect ФИО + ВУЗ before
        // the user lands in the home feed.
        private fun OAuthLoginResult.toNavigationEffect(): LoginUiEffect =
            if (isNewUser || !user.profileCompleted) LoginUiEffect.NavigateToProfileSetup
            else LoginUiEffect.NavigateToHome

        fun clearError() {
            _uiState.update { it.copy(errorMessage = null) }
        }
    }

sealed interface LoginUiEffect {
    data object NavigateToHome : LoginUiEffect

    data object NavigateToProfileSetup : LoginUiEffect
}

data class LoginUiState(
    val email: String = "",
    val password: String = "",
    val passwordVisible: Boolean = false,
    val isLoading: Boolean = false,
    val isGoogleLoading: Boolean = false,
    val isVkLoading: Boolean = false,
    val errorMessage: String? = null,
    val emailError: String? = null,
    val passwordError: String? = null,
)
