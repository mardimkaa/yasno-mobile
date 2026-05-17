package ru.yasno.app.auth

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class ResetPasswordTokenState { VALIDATING, VALID, INVALID, EXPIRED }

@HiltViewModel
class ResetPasswordConfirmViewModel
    @Inject
    constructor(
        private val authRepository: AuthRepository,
        savedStateHandle: SavedStateHandle,
    ) : ViewModel() {
        private val token: String = savedStateHandle.get<String>("token").orEmpty()

        private val _uiState = MutableStateFlow(ResetPasswordConfirmUiState())
        val uiState: StateFlow<ResetPasswordConfirmUiState> = _uiState.asStateFlow()

        init {
            validateToken()
        }

        fun onNewPasswordChange(value: String) {
            _uiState.update {
                it.copy(
                    newPassword = value,
                    errorMessage = null,
                    passwordStrength = FormValidators.passwordStrength(value),
                )
            }
        }

        fun onConfirmPasswordChange(value: String) {
            _uiState.update { it.copy(confirmPassword = value, errorMessage = null) }
        }

        fun onToggleNewPasswordVisible() {
            _uiState.update { it.copy(newPasswordVisible = !it.newPasswordVisible) }
        }

        fun onToggleConfirmPasswordVisible() {
            _uiState.update { it.copy(confirmPasswordVisible = !it.confirmPasswordVisible) }
        }

        fun onSubmit() {
            val state = _uiState.value
            if (state.tokenState != ResetPasswordTokenState.VALID || state.isSubmitting || state.isCompleted) return

            val passwordError = FormValidators.validateRegistrationPassword(state.newPassword)
            if (passwordError != null) {
                _uiState.update { it.copy(errorMessage = passwordError) }
                return
            }

            val confirmError = FormValidators.validateConfirmPassword(state.newPassword, state.confirmPassword)
            if (confirmError != null) {
                _uiState.update { it.copy(errorMessage = confirmError) }
                return
            }

            viewModelScope.launch {
                _uiState.update { it.copy(isSubmitting = true, errorMessage = null) }
                authRepository.confirmPasswordReset(token, state.newPassword)
                    .onSuccess {
                        _uiState.update {
                            it.copy(
                                isSubmitting = false,
                                isCompleted = true,
                            )
                        }
                    }
                    .onFailure { error ->
                        _uiState.update {
                            it.copy(
                                isSubmitting = false,
                                tokenState =
                                    when (error) {
                                        is InvalidPasswordResetTokenException -> ResetPasswordTokenState.INVALID
                                        is ExpiredPasswordResetTokenException -> ResetPasswordTokenState.EXPIRED
                                        else -> it.tokenState
                                    },
                                errorMessage = error.message ?: "Не удалось обновить пароль",
                            )
                        }
                    }
            }
        }

        private fun validateToken() {
            if (token.isBlank()) {
                _uiState.update {
                    it.copy(
                        tokenState = ResetPasswordTokenState.INVALID,
                        errorMessage = InvalidPasswordResetTokenException().message,
                    )
                }
                return
            }

            viewModelScope.launch {
                _uiState.update {
                    it.copy(
                        tokenState = ResetPasswordTokenState.VALIDATING,
                        errorMessage = null,
                    )
                }
                authRepository.validatePasswordResetToken(token)
                    .onSuccess {
                        _uiState.update { it.copy(tokenState = ResetPasswordTokenState.VALID) }
                    }
                    .onFailure { error ->
                        _uiState.update {
                            it.copy(
                                tokenState =
                                    when (error) {
                                        is ExpiredPasswordResetTokenException -> ResetPasswordTokenState.EXPIRED
                                        else -> ResetPasswordTokenState.INVALID
                                    },
                                errorMessage = error.message ?: "Не удалось проверить ссылку",
                            )
                        }
                    }
            }
        }
    }

data class ResetPasswordConfirmUiState(
    val tokenState: ResetPasswordTokenState = ResetPasswordTokenState.VALIDATING,
    val newPassword: String = "",
    val confirmPassword: String = "",
    val newPasswordVisible: Boolean = false,
    val confirmPasswordVisible: Boolean = false,
    val passwordStrength: Float = 0f,
    val isSubmitting: Boolean = false,
    val isCompleted: Boolean = false,
    val errorMessage: String? = null,
)
