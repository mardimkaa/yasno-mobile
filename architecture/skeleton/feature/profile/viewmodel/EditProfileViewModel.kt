package app.yasno.feature.profile.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.yasno.core.common.UiText
import app.yasno.core.domain.model.User
import app.yasno.core.domain.repository.AuthRepository
import app.yasno.core.domain.repository.UserRepository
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
class EditProfileViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val userRepository: UserRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(EditProfileUiState())
    val uiState: StateFlow<EditProfileUiState> = _uiState.asStateFlow()

    private val _events = Channel<EditProfileUiEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    private var originalUser: User? = null

    init {
        loadCurrentProfile()
    }

    fun onEvent(event: EditProfileFormEvent) {
        when (event) {
            is EditProfileFormEvent.FirstNameChanged -> {
                _uiState.update { it.copy(firstName = event.value, firstNameError = null) }
            }
            is EditProfileFormEvent.LastNameChanged -> {
                _uiState.update { it.copy(lastName = event.value, lastNameError = null) }
            }
            is EditProfileFormEvent.MiddleNameChanged -> {
                _uiState.update { it.copy(middleName = event.value, middleNameError = null) }
            }
            is EditProfileFormEvent.EmailChanged -> {
                _uiState.update { it.copy(email = event.value, emailError = null) }
            }
            is EditProfileFormEvent.DescriptionChanged -> {
                _uiState.update { it.copy(description = event.value, descriptionError = null) }
            }
            is EditProfileFormEvent.Save -> save()
        }
    }

    private fun loadCurrentProfile() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }

            try {
                val user = authRepository.getCurrentUser()
                if (user != null) {
                    originalUser = user
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            firstName = user.firstName,
                            lastName = user.lastName,
                            middleName = user.middleName ?: "",
                            email = user.email,
                            description = user.profileDescription ?: "",
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = UiText.literal("Профиль не найден"),
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = UiText.literal(
                            e.message ?: "Ошибка загрузки профиля",
                        ),
                    )
                }
            }
        }
    }

    private fun save() {
        val state = _uiState.value
        val user = originalUser ?: return

        val firstNameError = ProfileFormValidators.validateFirstName(state.firstName)
        val lastNameError = ProfileFormValidators.validateLastName(state.lastName)
        val middleNameError = ProfileFormValidators.validateMiddleName(state.middleName)
        val emailError = ProfileFormValidators.validateEmail(state.email)
        val descriptionError = ProfileFormValidators.validateDescription(state.description)

        val hasErrors = listOfNotNull(
            firstNameError, lastNameError, middleNameError, emailError, descriptionError,
        ).isNotEmpty()

        if (hasErrors) {
            _uiState.update {
                it.copy(
                    firstNameError = firstNameError,
                    lastNameError = lastNameError,
                    middleNameError = middleNameError,
                    emailError = emailError,
                    descriptionError = descriptionError,
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }

            val updatedUser = user.copy(
                firstName = state.firstName.trim(),
                lastName = state.lastName.trim(),
                middleName = state.middleName.trim().ifBlank { null },
                email = state.email.trim(),
                profileDescription = state.description.trim().ifBlank { null },
            )

            userRepository.updateProfile(updatedUser)
                .onSuccess {
                    _uiState.update { it.copy(isSaving = false) }
                    _events.send(EditProfileUiEvent.Saved)
                }
                .onFailure { e ->
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            errorMessage = UiText.literal(
                                e.message ?: "Ошибка сохранения профиля",
                            ),
                        )
                    }
                }
        }
    }
}

// ── State ────────────────────────────────────────────────────

data class EditProfileUiState(
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val firstName: String = "",
    val lastName: String = "",
    val middleName: String = "",
    val email: String = "",
    val description: String = "",
    val errorMessage: UiText? = null,
    val firstNameError: String? = null,
    val lastNameError: String? = null,
    val middleNameError: String? = null,
    val emailError: String? = null,
    val descriptionError: String? = null,
)

// ── Form events ──────────────────────────────────────────────

sealed interface EditProfileFormEvent {
    data class FirstNameChanged(val value: String) : EditProfileFormEvent
    data class LastNameChanged(val value: String) : EditProfileFormEvent
    data class MiddleNameChanged(val value: String) : EditProfileFormEvent
    data class EmailChanged(val value: String) : EditProfileFormEvent
    data class DescriptionChanged(val value: String) : EditProfileFormEvent
    data object Save : EditProfileFormEvent
}

// ── UI events (one-shot) ─────────────────────────────────────

sealed interface EditProfileUiEvent {
    data object Saved : EditProfileUiEvent
}
