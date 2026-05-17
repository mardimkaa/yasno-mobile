package app.yasno.feature.auth.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.yasno.core.common.UiText
import app.yasno.core.domain.usecase.LoginUseCase
import app.yasno.core.domain.usecase.LoginWithGoogleUseCase
import app.yasno.core.domain.usecase.RegisterUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val loginUseCase: LoginUseCase,
    private val registerUseCase: RegisterUseCase,
    private val loginWithGoogleUseCase: LoginWithGoogleUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    private val _events = Channel<AuthUiEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    // ── Field change handlers ────────────────────────────────

    fun onEmailChange(value: String) {
        _uiState.update { it.copy(email = value, emailError = null, errorMessage = null) }
    }

    fun onPasswordChange(value: String) {
        _uiState.update { it.copy(password = value, passwordError = null, errorMessage = null) }
    }

    fun onFirstNameChange(value: String) {
        _uiState.update { it.copy(firstName = value, firstNameError = null, errorMessage = null) }
    }

    fun onLastNameChange(value: String) {
        _uiState.update { it.copy(lastName = value, lastNameError = null, errorMessage = null) }
    }

    fun onMiddleNameChange(value: String) {
        _uiState.update { it.copy(middleName = value, middleNameError = null, errorMessage = null) }
    }

    // ── Actions ──────────────────────────────────────────────

    fun onLogin() {
        val state = _uiState.value
        val emailError = FormValidators.validateEmail(state.email)
        val passwordError = FormValidators.validatePassword(state.password)

        if (emailError != null || passwordError != null) {
            _uiState.update { it.copy(emailError = emailError, passwordError = passwordError) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }

            loginUseCase(state.email.trim(), state.password)
                .onSuccess {
                    _uiState.update { it.copy(isLoading = false) }
                    _events.send(AuthUiEvent.NavigateToHome)
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = UiText.literal(
                                error.message ?: "Неверный логин или пароль",
                            ),
                        )
                    }
                }
        }
    }

    fun onAdminLogin() {
        val state = _uiState.value
        val emailError = FormValidators.validateEmail(state.email)
        val passwordError = FormValidators.validatePassword(state.password)

        if (emailError != null || passwordError != null) {
            _uiState.update { it.copy(emailError = emailError, passwordError = passwordError) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }

            loginUseCase(state.email.trim(), state.password)
                .onSuccess {
                    _uiState.update { it.copy(isLoading = false) }
                    _events.send(AuthUiEvent.NavigateToHome)
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = UiText.literal(
                                error.message ?: "Ошибка входа администратора",
                            ),
                        )
                    }
                }
        }
    }

    fun onGoogleSignIn(idToken: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }

            loginWithGoogleUseCase(idToken)
                .onSuccess {
                    _uiState.update { it.copy(isLoading = false) }
                    _events.send(AuthUiEvent.NavigateToHome)
                }
                .onFailure { e ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = UiText.literal(
                                e.message ?: "Google sign-in failed",
                            ),
                        )
                    }
                }
        }
    }

    fun onRegister() {
        val state = _uiState.value
        val emailError = FormValidators.validateEmail(state.email)
        val passwordError = FormValidators.validateRegistrationPassword(state.password)
        val firstNameError = FormValidators.validateName(state.firstName, "имя")
        val lastNameError = FormValidators.validateName(state.lastName, "фамилию")
        val middleNameError = if (state.middleName.isNotBlank()) {
            FormValidators.validateName(state.middleName, "отчество")
        } else null

        if (listOfNotNull(emailError, passwordError, firstNameError, lastNameError, middleNameError).isNotEmpty()) {
            _uiState.update {
                it.copy(
                    emailError = emailError,
                    passwordError = passwordError,
                    firstNameError = firstNameError,
                    lastNameError = lastNameError,
                    middleNameError = middleNameError,
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }

            val middleName = state.middleName.trim().ifBlank { null }
            registerUseCase(
                state.email.trim(),
                state.password,
                state.firstName.trim(),
                state.lastName.trim(),
                middleName,
            )
                .onSuccess {
                    _uiState.update { it.copy(isLoading = false) }
                    _events.send(
                        AuthUiEvent.ShowSnackbar(
                            UiText.literal("Вы зарегистрированы. Подтвердите email."),
                        ),
                    )
                    _events.send(AuthUiEvent.NavigateToLogin)
                }
                .onFailure { e ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = UiText.literal(
                                e.message ?: "Ошибка регистрации",
                            ),
                        )
                    }
                }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }
}

data class AuthUiState(
    val email: String = "",
    val password: String = "",
    val firstName: String = "",
    val lastName: String = "",
    val middleName: String = "",
    val isLoading: Boolean = false,
    val errorMessage: UiText? = null,
    val emailError: String? = null,
    val passwordError: String? = null,
    val firstNameError: String? = null,
    val lastNameError: String? = null,
    val middleNameError: String? = null,
)

sealed interface AuthUiEvent {
    data object NavigateToHome : AuthUiEvent
    data object NavigateToLogin : AuthUiEvent
    data class ShowSnackbar(val message: UiText) : AuthUiEvent
}
