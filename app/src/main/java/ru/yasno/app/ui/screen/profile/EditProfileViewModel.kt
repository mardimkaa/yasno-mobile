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
import ru.yasno.app.auth.AuthUser
import ru.yasno.app.core.common.toReadableRepositoryError
import ru.yasno.app.data.upload.SmartImageUploader
import ru.yasno.app.data.upload.UploadScope
import ru.yasno.app.domain.profile.UpdateProfileCommand
import ru.yasno.app.domain.profile.UpdateProfileUseCase
import javax.inject.Inject

sealed interface EditProfileUiEffect {
    data class Saved(val message: String) : EditProfileUiEffect

    data class ShowMessage(val message: String) : EditProfileUiEffect
}

@HiltViewModel
class EditProfileViewModel
    @Inject
    constructor(
        private val authRepository: AuthRepository,
        private val updateProfileUseCase: UpdateProfileUseCase,
        private val imageUploader: SmartImageUploader? = null,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(EditProfileUiState())
        val uiState: StateFlow<EditProfileUiState> = _uiState.asStateFlow()

        private val _effects = MutableSharedFlow<EditProfileUiEffect>()
        val effects: SharedFlow<EditProfileUiEffect> = _effects.asSharedFlow()

        init {
            viewModelScope.launch {
                authRepository.authState.collect { authState ->
                    val user = authState.user
                    _uiState.update { state ->
                        state.copy(
                            user = user,
                            about = if (state.isDirty) state.about else user?.about.orEmpty(),
                            avatarUri = if (state.isDirty) state.avatarUri else user?.avatarUri.orEmpty(),
                        )
                    }
                }
            }
        }

        fun onAboutChange(value: String) {
            if (value.length <= ABOUT_MAX_LENGTH) {
                _uiState.update { it.copy(about = value, isDirty = true, error = null) }
            }
        }

        fun onAvatarSelected(localUri: String) {
            if (localUri.isBlank()) return
            val state = _uiState.value
            viewModelScope.launch {
                _uiState.update { it.copy(isUploadingAvatar = true, error = null) }
                runCatching {
                    requireNotNull(imageUploader) { "Загрузка изображений недоступна" }
                        .upload(localUri, UploadScope.ProfileAvatar)
                        .url
                }.onSuccess { avatarUrl ->
                    _uiState.update { it.copy(avatarUri = avatarUrl, isDirty = true) }
                    val current = _uiState.value
                    updateProfileUseCase(
                        UpdateProfileCommand(
                            about = current.about,
                            avatarUri = avatarUrl,
                        ),
                    ).onSuccess { updated ->
                        _uiState.update {
                            it.copy(
                                user = updated,
                                avatarUri = updated.avatarUri,
                                about = updated.about,
                                isDirty = false,
                                isUploadingAvatar = false,
                                error = null,
                            )
                        }
                        _effects.emit(EditProfileUiEffect.ShowMessage("Фото профиля сохранено"))
                    }.onFailure { error ->
                        val message = error.message ?: "Не удалось сохранить аватар"
                        _uiState.update { it.copy(isUploadingAvatar = false, error = message) }
                        _effects.emit(EditProfileUiEffect.ShowMessage(message))
                    }
                }.onFailure { error ->
                    val message = error.toReadableRepositoryError().message ?: "Не удалось загрузить аватар"
                    _uiState.update { it.copy(isUploadingAvatar = false, error = message) }
                    _effects.emit(EditProfileUiEffect.ShowMessage(message))
                }
            }
        }

        fun onSaveProfile() {
            val state = _uiState.value
            state.user ?: return
            viewModelScope.launch {
                _uiState.update { it.copy(isSaving = true, error = null) }
                updateProfileUseCase(
                    UpdateProfileCommand(
                        about = state.about,
                        avatarUri = state.avatarUri,
                    ),
                ).onSuccess {
                    _uiState.update { current ->
                        current.copy(
                            isSaving = false,
                            isDirty = false,
                            user = it,
                            about = it.about,
                            avatarUri = it.avatarUri,
                        )
                    }
                    _effects.emit(EditProfileUiEffect.Saved("Данные профиля сохранены"))
                }.onFailure { error ->
                    val message = error.message ?: "Ошибка сохранения"
                    _uiState.update { it.copy(isSaving = false, error = message) }
                    _effects.emit(EditProfileUiEffect.ShowMessage(message))
                }
            }
        }

        companion object {
            private const val ABOUT_MAX_LENGTH = 500
        }
    }

data class EditProfileUiState(
    val user: AuthUser? = null,
    val about: String = "",
    val avatarUri: String = "",
    val isDirty: Boolean = false,
    val isSaving: Boolean = false,
    val isUploadingAvatar: Boolean = false,
    val error: String? = null,
)
