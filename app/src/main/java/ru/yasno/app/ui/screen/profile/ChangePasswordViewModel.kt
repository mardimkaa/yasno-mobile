package ru.yasno.app.ui.screen.profile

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
import ru.yasno.app.auth.AuthRepository
import javax.inject.Inject

@HiltViewModel
class ChangePasswordViewModel
    @Inject
    constructor(
        private val authRepository: AuthRepository,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(ChangePasswordUiState())
        val uiState: StateFlow<ChangePasswordUiState> = _uiState.asStateFlow()

        private val _events = MutableSharedFlow<ChangePasswordEvent>()
        val events: SharedFlow<ChangePasswordEvent> = _events.asSharedFlow()

        fun onCurrentPasswordChange(value: String) {
            _uiState.update { it.copy(currentPassword = value, error = null) }
        }

        fun onNewPasswordChange(value: String) {
            _uiState.update {
                it.copy(
                    newPassword = value,
                    error = null,
                    passwordStrength = calculateStrength(value),
                )
            }
        }

        fun onConfirmPasswordChange(value: String) {
            _uiState.update { it.copy(confirmPassword = value, error = null) }
        }

        fun onToggleCurrentPasswordVisible() {
            _uiState.update { it.copy(currentPasswordVisible = !it.currentPasswordVisible) }
        }

        fun onToggleNewPasswordVisible() {
            _uiState.update { it.copy(newPasswordVisible = !it.newPasswordVisible) }
        }

        fun onToggleConfirmPasswordVisible() {
            _uiState.update { it.copy(confirmPasswordVisible = !it.confirmPasswordVisible) }
        }

        fun onActionMessageShown() {
            _uiState.update { it.copy(actionMessage = null) }
        }

        fun onSubmit() {
            val state = _uiState.value

            if (state.currentPassword.isBlank()) {
                _uiState.update { it.copy(error = "Введите текущий пароль") }
                return
            }
            if (state.newPassword.length < 8) {
                _uiState.update { it.copy(error = "Новый пароль должен быть не менее 8 символов") }
                return
            }
            if (state.newPassword != state.confirmPassword) {
                _uiState.update { it.copy(error = "Пароли не совпадают") }
                return
            }
            if (state.currentPassword == state.newPassword) {
                _uiState.update { it.copy(error = "Новый пароль должен отличаться от текущего") }
                return
            }

            viewModelScope.launch {
                _uiState.update { it.copy(isLoading = true, error = null) }
                authRepository.changePassword(state.currentPassword, state.newPassword)
                    .onSuccess {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                actionMessage = "Пароль успешно изменён",
                            )
                        }
                        _events.emit(ChangePasswordEvent.Success)
                    }
                    .onFailure { e ->
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                actionMessage = e.message ?: "Ошибка смены пароля",
                            )
                        }
                    }
            }
        }

        private fun calculateStrength(password: String): Float {
            if (password.isEmpty()) return 0f
            var score = 0f
            if (password.length >= 8) score += 0.25f
            if (password.length >= 12) score += 0.15f
            if (password.any { it.isDigit() }) score += 0.2f
            if (password.any { it.isUpperCase() }) score += 0.2f
            if (password.any { !it.isLetterOrDigit() }) score += 0.2f
            return score.coerceIn(0f, 1f)
        }
    }

data class ChangePasswordUiState(
    val currentPassword: String = "",
    val newPassword: String = "",
    val confirmPassword: String = "",
    val currentPasswordVisible: Boolean = false,
    val newPasswordVisible: Boolean = false,
    val confirmPasswordVisible: Boolean = false,
    val passwordStrength: Float = 0f,
    val isLoading: Boolean = false,
    val error: String? = null,
    val actionMessage: String? = null,
)

sealed class ChangePasswordEvent {
    data object Success : ChangePasswordEvent()
}
