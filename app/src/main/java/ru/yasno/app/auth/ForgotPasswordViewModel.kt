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
class ForgotPasswordViewModel
    @Inject
    constructor(
        private val authRepository: AuthRepository,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(ForgotPasswordUiState())
        val uiState: StateFlow<ForgotPasswordUiState> = _uiState.asStateFlow()

        fun onEmailChange(value: String) {
            _uiState.update { it.copy(email = value, emailError = null, errorMessage = null) }
        }

        fun onSubmit() {
            val state = _uiState.value
            val emailError = FormValidators.validateEmail(state.email)

            if (emailError != null) {
                _uiState.update { it.copy(emailError = emailError) }
                return
            }

            viewModelScope.launch {
                _uiState.update { it.copy(isLoading = true, errorMessage = null) }

                authRepository.requestPasswordReset(state.email.trim()).onSuccess {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            emailSent = true,
                        )
                    }
                }.onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = error.message ?: "Ошибка отправки письма",
                        )
                    }
                }
            }
        }

        fun consumeEmailSent() {
            _uiState.update { it.copy(emailSent = false) }
        }
    }

data class ForgotPasswordUiState(
    val email: String = "",
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val emailError: String? = null,
    val emailSent: Boolean = false,
)
