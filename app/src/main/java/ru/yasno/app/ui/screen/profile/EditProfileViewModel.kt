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
import ru.yasno.app.data.events.MediaDraftStore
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
        private val localMediaDraftStore: MediaDraftStore,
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
            viewModelScope.launch {
                localMediaDraftStore.deleteIfManaged(_uiState.value.avatarUri)
                val stagedUri =
                    localMediaDraftStore
                        .stageForLocalUse(localUri = localUri, tempDirName = "profile_drafts")
                        .getOrElse { error ->
                            val message = error.message ?: "Не удалось подготовить аватар"
                            _uiState.update { it.copy(error = message) }
                            _effects.emit(EditProfileUiEffect.ShowMessage(message))
                            return@launch
                        }
                _uiState.update {
                    it.copy(
                        avatarUri = stagedUri,
                        isDirty = true,
                        error = null,
                    )
                }
            }
        }

        fun onSaveProfile() {
            val state = _uiState.value
            state.user ?: return
            viewModelScope.launch {
                _uiState.update { it.copy(isSaving = true, error = null) }
                val avatarForSave =
                    if (state.avatarUri.isLocalImageReference()) {
                        _uiState.update { it.copy(isUploadingAvatar = true) }
                        runCatching {
                            requireNotNull(imageUploader) { "Загрузка изображений недоступна" }
                                .upload(state.avatarUri, UploadScope.ProfileAvatar)
                                .url
                        }.getOrElse { error ->
                            val message = error.toReadableRepositoryError().message ?: "Не удалось загрузить аватар"
                            _uiState.update {
                                it.copy(
                                    isSaving = false,
                                    isUploadingAvatar = false,
                                    error = message,
                                )
                            }
                            _effects.emit(EditProfileUiEffect.ShowMessage(message))
                            return@launch
                        }
                    } else {
                        state.avatarUri
                    }

                updateProfileUseCase(
                    UpdateProfileCommand(
                        about = state.about,
                        avatarUri = avatarForSave,
                    ),
                ).onSuccess {
                    localMediaDraftStore.deleteIfManaged(state.avatarUri)
                    _uiState.update { current ->
                        current.copy(
                            isSaving = false,
                            isUploadingAvatar = false,
                            isDirty = false,
                            user = it,
                            about = it.about,
                            avatarUri = it.avatarUri,
                        )
                    }
                    _effects.emit(EditProfileUiEffect.Saved("Данные профиля сохранены"))
                }.onFailure { error ->
                    val message = error.message ?: "Ошибка сохранения"
                    _uiState.update { it.copy(isSaving = false, isUploadingAvatar = false, error = message) }
                    _effects.emit(EditProfileUiEffect.ShowMessage(message))
                }
            }
        }

        override fun onCleared() {
            localMediaDraftStore.deleteIfManaged(_uiState.value.avatarUri)
            super.onCleared()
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

private fun String.isLocalImageReference(): Boolean = startsWith("content:", ignoreCase = true) || startsWith("file:", ignoreCase = true)
