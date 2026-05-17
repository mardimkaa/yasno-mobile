package ru.yasno.app.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class RegisterViewModel
    @Inject
    constructor(
        private val authRepository: AuthRepository,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(RegisterUiState())
        val uiState: StateFlow<RegisterUiState> = _uiState.asStateFlow()

        fun onLastNameChange(value: String) {
            _uiState.update { it.copy(lastName = value, lastNameError = null, errorMessage = null) }
        }

        fun onFirstNameChange(value: String) {
            _uiState.update { it.copy(firstName = value, firstNameError = null, errorMessage = null) }
        }

        fun onMiddleNameChange(value: String) {
            _uiState.update { it.copy(middleName = value, middleNameError = null, errorMessage = null) }
        }

        fun onEmailChange(value: String) {
            _uiState.update { it.copy(email = value, emailError = null, errorMessage = null) }
        }

        fun onPasswordChange(value: String) {
            _uiState.update {
                it.copy(
                    password = value,
                    passwordError = null,
                    confirmPasswordError = null,
                    errorMessage = null,
                    passwordStrength = FormValidators.passwordStrength(value),
                )
            }
        }

        fun onTogglePasswordVisibility() {
            _uiState.update { it.copy(passwordVisible = !it.passwordVisible) }
        }

        fun onConfirmPasswordChange(value: String) {
            _uiState.update { it.copy(confirmPassword = value, confirmPasswordError = null, errorMessage = null) }
        }

        fun onToggleConfirmPasswordVisibility() {
            _uiState.update { it.copy(confirmPasswordVisible = !it.confirmPasswordVisible) }
        }

        fun onTermsAcceptedChange(accepted: Boolean) {
            _uiState.update { it.copy(termsAccepted = accepted) }
        }

        fun onRegister() {
            val state = _uiState.value
            val lastNameError = FormValidators.validateName(state.lastName, "фамилию")
            val firstNameError = FormValidators.validateName(state.firstName, "имя")
            val middleNameError =
                if (state.middleName.isNotBlank()) {
                    FormValidators.validateName(state.middleName, "отчество")
                } else {
                    null
                }
            val emailError = FormValidators.validateEmail(state.email)
            val passwordError = FormValidators.validateRegistrationPassword(state.password)
            val confirmPasswordError = FormValidators.validateConfirmPassword(state.password, state.confirmPassword)

            if (lastNameError != null || firstNameError != null || middleNameError != null ||
                emailError != null || passwordError != null || confirmPasswordError != null
            ) {
                _uiState.update {
                    it.copy(
                        lastNameError = lastNameError,
                        firstNameError = firstNameError,
                        middleNameError = middleNameError,
                        emailError = emailError,
                        passwordError = passwordError,
                        confirmPasswordError = confirmPasswordError,
                    )
                }
                return
            }

            if (!state.termsAccepted) {
                _uiState.update { it.copy(errorMessage = "Необходимо принять условия использования") }
                return
            }

            viewModelScope.launch {
                _uiState.update { it.copy(isLoading = true, errorMessage = null) }

                authRepository.register(
                    email = state.email.trim(),
                    password = state.password,
                    firstName = state.firstName.trim(),
                    lastName = state.lastName.trim(),
                    middleName = state.middleName.trim().ifBlank { null },
                )
                    .onSuccess {
                        // Auto-login is handled by StubAuthRepository setting authState
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                registerSuccess = true,
                            )
                        }
                    }
                    .onFailure { error ->
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                errorMessage = error.message ?: "Ошибка регистрации",
                            )
                        }
                    }
            }
        }

        fun consumeRegisterSuccess() {
            _uiState.update { it.copy(registerSuccess = false) }
        }
    }

data class RegisterUiState(
    val lastName: String = "",
    val firstName: String = "",
    val middleName: String = "",
    val email: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val passwordVisible: Boolean = false,
    val confirmPasswordVisible: Boolean = false,
    val passwordStrength: Float = 0f,
    val termsAccepted: Boolean = false,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val lastNameError: String? = null,
    val firstNameError: String? = null,
    val middleNameError: String? = null,
    val emailError: String? = null,
    val passwordError: String? = null,
    val confirmPasswordError: String? = null,
    val registerSuccess: Boolean = false,
)
