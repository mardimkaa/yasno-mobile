package ru.yasno.app.ui.screen.create

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.yasno.app.core.common.toReadableRepositoryError
import ru.yasno.app.data.events.MediaDraftStore
import ru.yasno.app.data.upload.SmartImageUploader
import ru.yasno.app.data.upload.UploadScope
import ru.yasno.app.domain.sno.CheckSnoNameAvailabilityUseCase
import ru.yasno.app.domain.sno.CreateSnoInput
import ru.yasno.app.domain.sno.CreateSnoResult
import ru.yasno.app.domain.sno.CreateSnoUseCase
import ru.yasno.app.domain.university.CreateUniversityUseCase
import ru.yasno.app.domain.university.LoadUniversitiesUseCase
import ru.yasno.app.domain.university.University
import javax.inject.Inject

@HiltViewModel
class CreateSnoViewModel
    @Inject
    constructor(
        private val checkSnoNameAvailabilityUseCase: CheckSnoNameAvailabilityUseCase,
        private val createSnoUseCase: CreateSnoUseCase,
        private val loadUniversitiesUseCase: LoadUniversitiesUseCase,
        private val createUniversityUseCase: CreateUniversityUseCase,
        // Optional because legacy unit tests construct the ViewModel without the uploader.
        // The avatar handler guards against null so non-injected tests behave gracefully.
        private val imageUploader: SmartImageUploader? = null,
        private val localMediaDraftStore: MediaDraftStore,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(CreateSnoUiState())
        val uiState: StateFlow<CreateSnoUiState> = _uiState.asStateFlow()

        private val _events = MutableSharedFlow<CreateSnoNavEvent>()
        val events: SharedFlow<CreateSnoNavEvent> = _events.asSharedFlow()

        private var duplicateCheckJob: Job? = null

        init {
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
                                universitiesError = error.message ?: "Не удалось загрузить университеты",
                            )
                        }
                    },
                )
            }
        }

        fun onNameChange(v: String) {
            _uiState.update { it.copy(name = v, nameError = null, duplicateExists = false) }
            duplicateCheckJob?.cancel()
            val checkedName = v.trim()
            if (checkedName.length >= 3) {
                duplicateCheckJob =
                    viewModelScope.launch {
                        delay(500)
                        val exists = checkSnoNameAvailabilityUseCase(checkedName)
                        _uiState.update {
                            if (it.name.trim() == checkedName) {
                                it.copy(duplicateExists = exists)
                            } else {
                                it
                            }
                        }
                    }
            }
        }

        fun onUniversitySearchQueryChange(v: String) {
            _uiState.update { it.copy(universitySearchQuery = v) }
        }

        fun onUniversitySelected(university: University) {
            _uiState.update {
                it.copy(
                    selectedUniversityId = university.id,
                    selectedUniversityName = university.name,
                    isOtherUniversity = false,
                    newUniversityName = "",
                    universityError = null,
                )
            }
        }

        fun onOtherUniversitySelected() {
            _uiState.update {
                it.copy(
                    selectedUniversityId = "",
                    selectedUniversityName = "",
                    isOtherUniversity = true,
                    universityError = null,
                )
            }
        }

        fun onNewUniversityNameChange(v: String) {
            _uiState.update { it.copy(newUniversityName = v, universityError = null) }
        }

        fun onDescriptionChange(v: String) {
            _uiState.update { it.copy(description = v) }
        }

        fun onCategoryChange(v: String) {
            _uiState.update { it.copy(category = v) }
        }

        fun onTagsChange(v: String) {
            _uiState.update { it.copy(tagsInput = v) }
        }

        fun onAvatarSelected(localUri: String) {
            if (localUri.isBlank()) return
            viewModelScope.launch {
                localMediaDraftStore.deleteIfManaged(_uiState.value.avatarLocalUri)
                val stagedUri =
                    localMediaDraftStore
                        .stageForLocalUse(localUri = localUri, tempDirName = "sno_create_drafts")
                        .getOrElse { error ->
                            _uiState.update { it.copy(error = error.message ?: "Не удалось подготовить логотип") }
                            return@launch
                        }
                _uiState.update {
                    it.copy(
                        avatarUrl = "",
                        avatarLocalUri = stagedUri,
                        isUploadingAvatar = false,
                        error = null,
                    )
                }
            }
        }

        fun onAvatarCleared() {
            localMediaDraftStore.deleteIfManaged(_uiState.value.avatarLocalUri)
            _uiState.update { it.copy(avatarUrl = "", avatarLocalUri = "", error = null) }
        }

        fun onCreate() {
            viewModelScope.launch {
                _uiState.update { it.copy(isCreating = true, error = null) }
                val universityId = resolveUniversityId() ?: return@launch
                val avatarUrl = uploadAvatarIfNeeded() ?: return@launch
                val result =
                    createSnoUseCase(
                        CreateSnoInput(
                            name = _uiState.value.name,
                            universityId = universityId,
                            description = _uiState.value.description,
                            category = _uiState.value.category,
                            tagsInput = _uiState.value.tagsInput,
                            avatarUrl = avatarUrl,
                        ),
                    )
                when (result) {
                    is CreateSnoResult.Success -> {
                        localMediaDraftStore.deleteIfManaged(_uiState.value.avatarLocalUri)
                        _uiState.update { it.copy(isCreating = false) }
                        _events.emit(CreateSnoNavEvent.Created(result.sno.id))
                    }
                    is CreateSnoResult.ValidationFailed -> {
                        _uiState.update {
                            it.copy(
                                isCreating = false,
                                nameError = result.errors.nameError,
                                universityError = result.errors.universityError,
                            )
                        }
                    }
                    CreateSnoResult.DuplicateExists -> {
                        _uiState.update {
                            it.copy(
                                isCreating = false,
                                duplicateExists = true,
                                error = "Сообщество с таким названием уже существует. Подайте запрос на вступление.",
                            )
                        }
                    }
                    is CreateSnoResult.Failure -> {
                        _uiState.update { it.copy(isCreating = false, error = result.message) }
                    }
                }
            }
        }

        private suspend fun resolveUniversityId(): String? {
            val state = _uiState.value
            if (state.selectedUniversityId.isNotBlank()) {
                return state.selectedUniversityId
            }

            if (!state.isOtherUniversity) {
                _uiState.update {
                    it.copy(
                        isCreating = false,
                        universityError = "Выберите университет из списка или пункт «Другое / не найдено»",
                    )
                }
                return null
            }

            val newUniversityName = state.newUniversityName.trim()
            if (newUniversityName.length < 2) {
                _uiState.update {
                    it.copy(
                        isCreating = false,
                        universityError = "Название университета должно быть не менее 2 символов",
                    )
                }
                return null
            }

            val createdUniversity =
                createUniversityUseCase(newUniversityName).getOrElse { error ->
                    _uiState.update {
                        it.copy(
                            isCreating = false,
                            universityError = error.message ?: "Не удалось добавить университет",
                        )
                    }
                    return null
                }

            _uiState.update {
                val updatedUniversities =
                    (it.universities + createdUniversity)
                        .distinctBy { university -> university.id }
                        .sortedBy { university -> university.name }
                it.copy(
                    universities = updatedUniversities,
                    selectedUniversityId = createdUniversity.id,
                    selectedUniversityName = createdUniversity.name,
                    isOtherUniversity = false,
                    newUniversityName = "",
                    universitySearchQuery = createdUniversity.name,
                    universityError = null,
                )
            }

            return createdUniversity.id
        }

        private suspend fun uploadAvatarIfNeeded(): String? {
            val state = _uiState.value
            if (state.avatarLocalUri.isBlank() || state.avatarUrl.isNotBlank()) return state.avatarUrl
            val uploader = imageUploader
            if (uploader == null) {
                _uiState.update {
                    it.copy(
                        isCreating = false,
                        isUploadingAvatar = false,
                        error = "Загрузка изображений недоступна",
                    )
                }
                return null
            }
            _uiState.update { it.copy(isUploadingAvatar = true) }
            return runCatching {
                uploader.upload(state.avatarLocalUri, UploadScope.SnoAvatar).url
            }.fold(
                onSuccess = { avatarUrl ->
                    _uiState.update {
                        it.copy(
                            avatarUrl = avatarUrl,
                            isUploadingAvatar = false,
                            error = null,
                        )
                    }
                    avatarUrl
                },
                onFailure = { error ->
                    val message = error.toReadableRepositoryError().message ?: "Не удалось загрузить логотип"
                    _uiState.update {
                        it.copy(
                            isCreating = false,
                            isUploadingAvatar = false,
                            error = message,
                        )
                    }
                    null
                },
            )
        }

        override fun onCleared() {
            localMediaDraftStore.deleteIfManaged(_uiState.value.avatarLocalUri)
            super.onCleared()
        }
    }

data class CreateSnoUiState(
    val name: String = "",
    val universities: List<University> = emptyList(),
    val universitySearchQuery: String = "",
    val selectedUniversityId: String = "",
    val selectedUniversityName: String = "",
    val isOtherUniversity: Boolean = false,
    val newUniversityName: String = "",
    val isLoadingUniversities: Boolean = false,
    val universitiesError: String? = null,
    val description: String = "",
    val category: String = "",
    val tagsInput: String = "",
    val duplicateExists: Boolean = false,
    val isCreating: Boolean = false,
    val error: String? = null,
    val nameError: String? = null,
    val universityError: String? = null,
    // Logo upload state. `avatarLocalUri` is the picker-returned content:// (or file://)
    // used purely to render an instant preview; `avatarUrl` is the canonical server URL
    // that gets attached to CreateSnoInput once the multipart upload succeeds.
    val avatarLocalUri: String = "",
    val avatarUrl: String = "",
    val isUploadingAvatar: Boolean = false,
)

sealed class CreateSnoNavEvent {
    data class Created(val snoId: String) : CreateSnoNavEvent()
}
