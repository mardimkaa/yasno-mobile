package ru.yasno.app.ui.screen.auth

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
import ru.yasno.app.auth.UserProfileUpdate
import ru.yasno.app.domain.university.LoadUniversitiesUseCase
import ru.yasno.app.domain.university.University
import javax.inject.Inject

/**
 * Forced post-OAuth onboarding step: backend just created a user from a Google/VK identity
 * and the client needs ФИО + ВУЗ before letting them into the app.
 *
 * The screen is reachable only via [LoginUiEffect.NavigateToProfileSetup] — once committed,
 * it pops itself and replaces the back stack with HOME (handled in YasnoNavHost).
 */
@HiltViewModel
class ProfileSetupViewModel
    @Inject
    constructor(
        private val authRepository: AuthRepository,
        private val loadUniversitiesUseCase: LoadUniversitiesUseCase,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(ProfileSetupUiState())
        val uiState: StateFlow<ProfileSetupUiState> = _uiState.asStateFlow()

        private val _effects = MutableSharedFlow<ProfileSetupUiEffect>(extraBufferCapacity = 1)
        val effects: SharedFlow<ProfileSetupUiEffect> = _effects.asSharedFlow()

        init {
            // Prefill what the OAuth provider already gave us (firstName/lastName came from
            // Google/VK profile via /auth/google or /auth/vk). User can still edit them.
            authRepository.authState.value.user?.let { user ->
                _uiState.update {
                    it.copy(
                        firstName = user.firstName,
                        lastName = user.lastName,
                        middleName = user.middleName.orEmpty(),
                    )
                }
            }
            loadUniversities()
        }

        fun loadUniversities() {
            viewModelScope.launch {
                _uiState.update { it.copy(isLoadingUniversities = true, universitiesError = null) }
                loadUniversitiesUseCase().fold(
                    onSuccess = { universities ->
                        _uiState.update {
                            it.copy(
                                universities = universities,
                                isLoadingUniversities = false,
                                universitiesError = null,
                            )
                        }
                    },
                    onFailure = { error ->
                        _uiState.update {
                            it.copy(
                                isLoadingUniversities = false,
                                universitiesError = error.message ?: "Не удалось загрузить ВУЗы",
                            )
                        }
                    },
                )
            }
        }

        fun onLastNameChange(value: String) {
            _uiState.update { it.copy(lastName = value, lastNameError = null, errorMessage = null) }
        }

        fun onFirstNameChange(value: String) {
            _uiState.update { it.copy(firstName = value, firstNameError = null, errorMessage = null) }
        }

        fun onMiddleNameChange(value: String) {
            _uiState.update { it.copy(middleName = value, errorMessage = null) }
        }

        fun onUniversitySelected(university: University) {
            _uiState.update {
                it.copy(
                    selectedUniversityId = university.id,
                    selectedUniversityName = university.shortName.ifBlank { university.name },
                    universityError = null,
                    errorMessage = null,
                )
            }
        }

        fun onSubmit() {
            val state = _uiState.value
            if (state.isSaving) return

            val firstNameError = state.firstName.trim().validateName("Введите имя")
            val lastNameError = state.lastName.trim().validateName("Введите фамилию")
            val universityError =
                if (state.selectedUniversityId.isBlank()) "Выберите ВУЗ" else null

            if (firstNameError != null || lastNameError != null || universityError != null) {
                _uiState.update {
                    it.copy(
                        firstNameError = firstNameError,
                        lastNameError = lastNameError,
                        universityError = universityError,
                    )
                }
                return
            }

            viewModelScope.launch {
                _uiState.update { it.copy(isSaving = true, errorMessage = null) }
                authRepository
                    .updateProfile(
                        UserProfileUpdate(
                            firstName = state.firstName.trim(),
                            lastName = state.lastName.trim(),
                            middleName = state.middleName.trim().takeIf { it.isNotBlank() },
                            universityId = state.selectedUniversityId,
                            // Pass through what's already on the user so we don't accidentally clear it.
                            about = authRepository.authState.value.user?.about.orEmpty(),
                            avatarUri = authRepository.authState.value.user?.avatarUri.orEmpty(),
                        ),
                    )
                    .onSuccess {
                        _uiState.update { it.copy(isSaving = false) }
                        _effects.emit(ProfileSetupUiEffect.NavigateToHome)
                    }
                    .onFailure { error ->
                        _uiState.update {
                            it.copy(
                                isSaving = false,
                                errorMessage = error.message ?: "Не удалось сохранить профиль",
                            )
                        }
                    }
            }
        }

        private fun String.validateName(blankMessage: String): String? =
            when {
                isBlank() -> blankMessage
                length < 2 -> "Минимум 2 символа"
                length > 60 -> "Максимум 60 символов"
                else -> null
            }
    }

data class ProfileSetupUiState(
    val firstName: String = "",
    val lastName: String = "",
    val middleName: String = "",
    val universities: List<University> = emptyList(),
    val selectedUniversityId: String = "",
    val selectedUniversityName: String = "",
    val isLoadingUniversities: Boolean = false,
    val universitiesError: String? = null,
    val firstNameError: String? = null,
    val lastNameError: String? = null,
    val universityError: String? = null,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
)

sealed interface ProfileSetupUiEffect {
    data object NavigateToHome : ProfileSetupUiEffect
}
