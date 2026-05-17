package ru.yasno.app.ui.screen.onboarding

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import ru.yasno.app.domain.settings.SettingsRepository
import javax.inject.Inject

@HiltViewModel
class OnboardingViewModel
    @Inject
    constructor(
        private val settingsRepository: SettingsRepository,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(OnboardingUiState())
        val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()

        fun onNextPage() {
            val current = _uiState.value.currentPage
            if (current < ONBOARDING_PAGES - 1) {
                _uiState.update { it.copy(currentPage = current + 1) }
            } else {
                completeOnboarding()
            }
        }

        fun onSkip() {
            completeOnboarding()
        }

        fun onPageSwiped(page: Int) {
            if (page in 0 until ONBOARDING_PAGES && page != _uiState.value.currentPage) {
                _uiState.update { it.copy(currentPage = page) }
            }
        }

        private fun completeOnboarding() {
            // Onboarding completion is already persisted through
            // SettingsRepository persists the onboarding flag.
            // Future improvement: migrate preference storage to DataStore.
            settingsRepository.isOnboardingCompleted = true
            _uiState.update { it.copy(completed = true) }
        }

        companion object {
            const val ONBOARDING_PAGES = 3
        }
    }

data class OnboardingUiState(
    val currentPage: Int = 0,
    val completed: Boolean = false,
)
