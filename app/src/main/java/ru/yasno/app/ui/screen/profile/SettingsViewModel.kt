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
import ru.yasno.app.domain.settings.SettingsRepository
import javax.inject.Inject

enum class ThemeMode { SYSTEM, LIGHT, DARK }

sealed interface SettingsUiEffect {
    data object LoggedOut : SettingsUiEffect
}

@HiltViewModel
class SettingsViewModel
    @Inject
    constructor(
        private val authRepository: AuthRepository,
        private val settingsRepository: SettingsRepository,
    ) : ViewModel() {
        private val _uiState =
            MutableStateFlow(
                SettingsUiState(
                    pushNotifications = settingsRepository.pushNotificationsEnabled,
                    emailNotifications = settingsRepository.emailNotificationsEnabled,
                    themeMode = ThemeMode.entries.getOrElse(settingsRepository.themeMode) { ThemeMode.SYSTEM },
                ),
            )
        val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

        private val _effects = MutableSharedFlow<SettingsUiEffect>()
        val effects: SharedFlow<SettingsUiEffect> = _effects.asSharedFlow()

        init {
            viewModelScope.launch {
                settingsRepository.observeThemeMode().collect { themeMode ->
                    _uiState.update {
                        it.copy(themeMode = ThemeMode.entries.getOrElse(themeMode) { ThemeMode.SYSTEM })
                    }
                }
            }
        }

        fun onPushNotificationsToggle(enabled: Boolean) {
            settingsRepository.pushNotificationsEnabled = enabled
            _uiState.update { it.copy(pushNotifications = enabled) }
        }

        fun onEmailNotificationsToggle(enabled: Boolean) {
            settingsRepository.emailNotificationsEnabled = enabled
            _uiState.update { it.copy(emailNotifications = enabled) }
        }

        fun onThemeModeChange(mode: ThemeMode) {
            settingsRepository.themeMode = mode.ordinal
        }

        fun clearMessages() {
            _uiState.update { it.copy(errorMessage = null, successMessage = null) }
        }

        fun onShowLogoutDialog() {
            _uiState.update { it.copy(showLogoutDialog = true) }
        }

        fun onDismissLogoutDialog() {
            _uiState.update { it.copy(showLogoutDialog = false) }
        }

        fun onConfirmLogout() {
            viewModelScope.launch {
                _uiState.update { it.copy(showLogoutDialog = false) }
                authRepository.logout()
                _effects.emit(SettingsUiEffect.LoggedOut)
            }
        }
    }

data class SettingsUiState(
    val pushNotifications: Boolean = true,
    val emailNotifications: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val errorMessage: String? = null,
    val successMessage: String? = null,
    val showLogoutDialog: Boolean = false,
)
