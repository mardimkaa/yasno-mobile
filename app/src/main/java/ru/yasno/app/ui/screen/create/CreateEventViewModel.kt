package ru.yasno.app.ui.screen.create

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.yasno.app.data.events.MediaDraftStore
import ru.yasno.app.domain.events.CreateEventInput
import ru.yasno.app.domain.events.CreateEventResult
import ru.yasno.app.domain.events.CreateEventUseCase
import ru.yasno.app.domain.events.EventCategory
import ru.yasno.app.domain.events.EventFormat
import ru.yasno.app.domain.events.EventTagCatalog
import ru.yasno.app.domain.events.LoadEventForEditUseCase
import ru.yasno.app.domain.events.RegistrationFieldConfig
import ru.yasno.app.domain.events.RegistrationFieldKey
import ru.yasno.app.domain.events.UpdateEventUseCase
import ru.yasno.app.domain.events.UploadEventImageUseCase
import ru.yasno.app.domain.events.toEventCategory
import ru.yasno.app.domain.university.LoadUniversitiesUseCase
import ru.yasno.app.domain.university.University
import javax.inject.Inject

@HiltViewModel
class CreateEventViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val createEventUseCase: CreateEventUseCase,
        private val loadEventForEditUseCase: LoadEventForEditUseCase,
        private val updateEventUseCase: UpdateEventUseCase,
        private val uploadEventImageUseCase: UploadEventImageUseCase,
        private val loadUniversitiesUseCase: LoadUniversitiesUseCase,
        private val localMediaDraftStore: MediaDraftStore,
    ) : ViewModel() {
        private val eventId: String = savedStateHandle["eventId"] ?: ""

        private val _uiState =
            MutableStateFlow(
                CreateEventUiState(
                    selectedSnoId = savedStateHandle["snoId"] ?: "",
                    eventId = eventId,
                    isEditMode = eventId.isNotBlank(),
                ),
            )
        val uiState: StateFlow<CreateEventUiState> = _uiState.asStateFlow()

        private val _events = MutableSharedFlow<CreateEventNavEvent>()
        val events: SharedFlow<CreateEventNavEvent> = _events.asSharedFlow()

        private var uploadJob: Job? = null

        init {
            loadUniversities()
            if (eventId.isNotBlank()) {
                loadEventForEdit(eventId)
            }
        }

        fun loadUniversities() {
            viewModelScope.launch {
                _uiState.update { it.copy(isLoadingUniversities = true, universitiesError = null) }
                loadUniversitiesUseCase().fold(
                    onSuccess = { universities ->
                        _uiState.update { state ->
                            state.copy(
                                universities = mergeUniversities(state, universities),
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

        private fun mergeUniversities(
            state: CreateEventUiState,
            loaded: List<University>,
        ): List<University> {
            // Keep the currently selected university in the list even if backend doesn't return it
            // (important for edit mode where the event's existing ВУЗ may not be in the search result).
            val selectedSnapshot =
                if (state.selectedUniversityId.isNotBlank() &&
                    loaded.none { it.id == state.selectedUniversityId }
                ) {
                    University(
                        id = state.selectedUniversityId,
                        name = state.selectedUniversityName.ifBlank { state.selectedUniversityId },
                        fullName = state.selectedUniversityName.ifBlank { state.selectedUniversityId },
                        shortName = state.selectedUniversityName.ifBlank { state.selectedUniversityId },
                    )
                } else {
                    null
                }
            return (loaded + listOfNotNull(selectedSnapshot)).distinctBy { it.id }
        }

        private fun loadEventForEdit(eventId: String) {
            viewModelScope.launch {
                _uiState.update { it.copy(isLoadingExistingEvent = true, error = null) }
                loadEventForEditUseCase(eventId)
                    .onSuccess { event ->
                        _uiState.update { state ->
                            val mergedUniversities =
                                if (event.universityId.isNotBlank() &&
                                    state.universities.none { it.id == event.universityId }
                                ) {
                                    state.universities +
                                        University(
                                            id = event.universityId,
                                            name = event.universityName.ifBlank { event.universityId },
                                            fullName = event.universityName.ifBlank { event.universityId },
                                            shortName = event.universityName.ifBlank { event.universityId },
                                        )
                                } else {
                                    state.universities
                                }
                            state.copy(
                                isLoadingExistingEvent = false,
                                title = event.title,
                                shortDescription =
                                    event.shortDescription.ifBlank {
                                        event.description.take(180)
                                    },
                                description = event.description,
                                date = event.date,
                                time = event.time,
                                endDate = event.endDate.ifBlank { event.date },
                                endTime = event.endTime,
                                registrationDeadline = event.registrationDeadline,
                                location = event.location,
                                onlineLink = event.onlineLink,
                                format = event.format,
                                category = event.category.toEventCategory(),
                                selectedTagIds = event.tags.toSet(),
                                maxParticipants = event.maxParticipants.takeIf { count -> count > 0 }?.toString().orEmpty(),
                                selectedSnoId = event.snoId,
                                universities = mergedUniversities,
                                selectedUniversityId = event.universityId,
                                selectedUniversityName = event.universityName,
                                contactName = event.contactName.ifBlank { event.organizerName },
                                contactTelegramOrEmail =
                                    event.contactTelegram.ifBlank {
                                        event.contactEmail.ifBlank { event.organizerEmail }
                                    },
                                participantRequirements = event.participantRequirements,
                                program = event.program,
                                certificateInfo = event.certificateInfo,
                                selectedImageUri = event.bannerUrl,
                                uploadedImageUrl = event.bannerUrl,
                                expectedVersion = event.version,
                                registrationFields = event.registrationFields,
                                error = null,
                            )
                        }
                    }
                    .onFailure { error ->
                        _uiState.update {
                            it.copy(
                                isLoadingExistingEvent = false,
                                error = error.message ?: "Не удалось загрузить мероприятие",
                            )
                        }
                    }
            }
        }

        fun onTitleChange(v: String) {
            _uiState.update { it.copy(title = v, titleError = null) }
        }

        fun onShortDescriptionChange(v: String) {
            _uiState.update { it.copy(shortDescription = v, shortDescriptionError = null) }
        }

        fun onDescriptionChange(v: String) {
            _uiState.update { it.copy(description = v, descriptionError = null) }
        }

        fun onDatePicked(
            year: Int,
            monthIndex: Int,
            dayOfMonth: Int,
        ) {
            val nextDate = formatDate(dayOfMonth, monthIndex + 1, year)
            _uiState.update {
                it.copy(
                    date = nextDate,
                    endDate = if (it.endDate.isBlank() || it.endDate == it.date) nextDate else it.endDate,
                    dateError = null,
                    endDateError = null,
                )
            }
        }

        fun onTimePicked(
            hour: Int,
            minute: Int,
        ) {
            _uiState.update { it.copy(time = formatTime(hour, minute), timeError = null) }
        }

        fun onEndDatePicked(
            year: Int,
            monthIndex: Int,
            dayOfMonth: Int,
        ) {
            _uiState.update { it.copy(endDate = formatDate(dayOfMonth, monthIndex + 1, year), endDateError = null) }
        }

        fun onEndTimePicked(
            hour: Int,
            minute: Int,
        ) {
            _uiState.update { it.copy(endTime = formatTime(hour, minute), endTimeError = null) }
        }

        fun onDateManualChange(v: String) {
            val nextDate = maskDateInput(v)
            _uiState.update {
                it.copy(
                    date = nextDate,
                    endDate = if (it.endDate.isBlank() || it.endDate == it.date) nextDate else it.endDate,
                    dateError = null,
                    endDateError = null,
                )
            }
        }

        fun onTimeManualChange(v: String) {
            _uiState.update { it.copy(time = maskTimeInput(v), timeError = null) }
        }

        fun onEndDateManualChange(v: String) {
            _uiState.update { it.copy(endDate = maskDateInput(v), endDateError = null) }
        }

        fun onEndTimeManualChange(v: String) {
            _uiState.update { it.copy(endTime = maskTimeInput(v), endTimeError = null) }
        }

        fun onRegistrationDeadlinePicked(
            year: Int,
            monthIndex: Int,
            dayOfMonth: Int,
            hour: Int,
            minute: Int,
        ) {
            val dateText = formatDate(dayOfMonth, monthIndex + 1, year)
            val timeText = formatTime(hour, minute)
            _uiState.update {
                it.copy(
                    registrationDeadline = "$dateText $timeText",
                    registrationDeadlineError = null,
                )
            }
        }

        fun onRegistrationDeadlineChange(v: String) {
            _uiState.update { it.copy(registrationDeadline = maskDateTimeInput(v), registrationDeadlineError = null) }
        }

        fun onLocationChange(v: String) {
            _uiState.update { it.copy(location = v, locationError = null) }
        }

        fun onOnlineLinkChange(v: String) {
            _uiState.update { it.copy(onlineLink = v, onlineLinkError = null) }
        }

        fun onIsOnlineToggle(v: Boolean) {
            _uiState.update {
                it.copy(
                    format = if (v) EventFormat.ONLINE else EventFormat.OFFLINE,
                    locationError = null,
                    onlineLinkError = null,
                )
            }
        }

        fun onFormatChange(v: EventFormat) {
            _uiState.update { it.copy(format = v, locationError = null, onlineLinkError = null) }
        }

        fun onCategoryChange(v: EventCategory) {
            _uiState.update { it.copy(category = v) }
        }

        fun onTagsChange(v: String) {
            _uiState.update { it.copy(tagsInput = v) }
        }

        fun onTagToggle(tagId: String) {
            _uiState.update { state ->
                val current = state.selectedTagIds
                val next =
                    if (tagId in current) {
                        current - tagId
                    } else if (current.size < EventTagCatalog.MAX_SELECTED_TAGS) {
                        current + tagId
                    } else {
                        current
                    }
                state.copy(selectedTagIds = next, tagsError = null)
            }
        }

        fun onUniversitySelected(university: University) {
            _uiState.update {
                it.copy(
                    selectedUniversityId = university.id,
                    selectedUniversityName = university.shortName,
                    universityError = null,
                )
            }
        }

        fun onContactNameChange(v: String) {
            _uiState.update { it.copy(contactName = v, contactError = null) }
        }

        fun onContactChange(v: String) {
            _uiState.update { it.copy(contactTelegramOrEmail = v, contactError = null) }
        }

        fun onParticipantRequirementsChange(v: String) {
            _uiState.update { it.copy(participantRequirements = v) }
        }

        fun onProgramChange(v: String) {
            _uiState.update { it.copy(program = v) }
        }

        fun onCertificateInfoChange(v: String) {
            _uiState.update { it.copy(certificateInfo = v) }
        }

        fun onMaxParticipantsChange(v: String) {
            if (v.isEmpty() || v.all { it.isDigit() }) {
                _uiState.update { it.copy(maxParticipants = v) }
            }
        }

        fun onImageSelected(localUri: String) {
            uploadJob?.cancel()
            localMediaDraftStore.deleteIfManaged(_uiState.value.selectedImageUri)
            uploadJob =
                viewModelScope.launch {
                    _uiState.update {
                        it.copy(
                            selectedImageUri = localUri,
                            isUploadingImage = true,
                            uploadedImageUrl = "",
                            imageError = null,
                        )
                    }

                    localMediaDraftStore.stageForLocalUse(
                        localUri = localUri,
                        tempDirName = "event_drafts",
                    ).fold(
                        onSuccess = { stagedUri ->
                            if (_uiState.value.selectedImageUri != localUri) {
                                localMediaDraftStore.deleteIfManaged(stagedUri)
                                return@fold
                            }
                            _uiState.update { state ->
                                state.copy(selectedImageUri = stagedUri)
                            }
                            uploadEventImageUseCase(stagedUri).fold(
                                onSuccess = { remoteUrl ->
                                    _uiState.update {
                                        it.copy(
                                            isUploadingImage = false,
                                            uploadedImageUrl = remoteUrl,
                                            imageError = null,
                                        )
                                    }
                                    _events.emit(CreateEventNavEvent.ShowMessage("Фото мероприятия загружено"))
                                },
                                onFailure = { error ->
                                    _uiState.update {
                                        it.copy(
                                            isUploadingImage = false,
                                            uploadedImageUrl = "",
                                            imageError = error.message ?: "Не удалось загрузить изображение",
                                        )
                                    }
                                },
                            )
                        },
                        onFailure = { error ->
                            _uiState.update {
                                it.copy(
                                    isUploadingImage = false,
                                    uploadedImageUrl = "",
                                    imageError = error.message ?: "Не удалось подготовить изображение",
                                )
                            }
                        },
                    )
                }
        }

        fun onRemoveImage() {
            uploadJob?.cancel()
            localMediaDraftStore.deleteIfManaged(_uiState.value.selectedImageUri)
            _uiState.update {
                it.copy(
                    selectedImageUri = "",
                    uploadedImageUrl = "",
                    isUploadingImage = false,
                    imageError = null,
                )
            }
        }

        /**
         * Включает или отключает поле регистрации.
         * Если поле уже включено — снимает выбор. Если нет — добавляет с флагом required.
         */
        fun toggleRegistrationField(key: RegistrationFieldKey, required: Boolean = true) {
            _uiState.update { state ->
                val current = state.registrationFields
                val existing = current.find { it.key == key }
                val updated = if (existing != null) {
                    // Если флаг required не изменился — убираем поле; иначе обновляем required
                    if (existing.required == required) {
                        current.filter { it.key != key }
                    } else {
                        current.map { if (it.key == key) it.copy(required = required) else it }
                    }
                } else {
                    current + RegistrationFieldConfig(key = key, required = required)
                }
                state.copy(registrationFields = updated)
            }
        }

        fun onPublish() {
            val currentState = _uiState.value
            if (currentState.isUploadingImage || currentState.isLoadingExistingEvent) return
            if (currentState.selectedImageUri.isNotBlank() && currentState.uploadedImageUrl.isBlank()) {
                _uiState.update {
                    it.copy(
                        imageError = it.imageError ?: "Не удалось загрузить изображение",
                        error = null,
                    )
                }
                return
            }
            viewModelScope.launch {
                _uiState.update { it.copy(isPublishing = true, error = null) }
                val state = _uiState.value
                val input =
                    CreateEventInput(
                        title = state.title,
                        shortDescription = state.shortDescription,
                        description = state.description,
                        date = state.date,
                        time = state.time,
                        endDate = state.endDate.ifBlank { state.date },
                        endTime = state.endTime,
                        registrationDeadline = state.registrationDeadline,
                        location = state.location,
                        onlineLink = state.onlineLink,
                        isOnline = state.format != EventFormat.OFFLINE,
                        format = state.format,
                        universityId = state.selectedUniversityId,
                        contactName = state.contactName,
                        contactTelegramOrEmail = state.contactTelegramOrEmail,
                        participantRequirements = state.participantRequirements,
                        program = state.program,
                        certificateInfo = state.certificateInfo,
                        category = state.category,
                        tagsInput = state.tagsInput,
                        selectedTagIds = state.selectedTagIds,
                        maxParticipants = state.maxParticipants,
                        snoId = state.selectedSnoId,
                        bannerImageUrl = state.uploadedImageUrl,
                        registrationFields = state.registrationFields,
                    )
                val result =
                    if (state.isEditMode) {
                        updateEventUseCase(
                            eventId = state.eventId,
                            expectedVersion = state.expectedVersion,
                            input = input,
                        )
                    } else {
                        createEventUseCase(input)
                    }
                when (result) {
                    CreateEventResult.Success -> {
                        localMediaDraftStore.deleteIfManaged(state.selectedImageUri)
                        _uiState.update { it.copy(isPublishing = false) }
                        _events.emit(CreateEventNavEvent.Saved(isEditMode = state.isEditMode))
                    }
                    is CreateEventResult.ValidationFailed -> {
                        _uiState.update {
                            it.copy(
                                isPublishing = false,
                                titleError = result.errors.titleError,
                                shortDescriptionError = result.errors.shortDescriptionError,
                                descriptionError = result.errors.descriptionError,
                                dateError = result.errors.dateError,
                                timeError = result.errors.timeError,
                                endDateError = result.errors.endDateError,
                                endTimeError = result.errors.endTimeError,
                                registrationDeadlineError = result.errors.registrationDeadlineError,
                                locationError = result.errors.locationError,
                                onlineLinkError = result.errors.onlineLinkError,
                                universityError = result.errors.universityError,
                                contactError = result.errors.contactError,
                                tagsError = result.errors.tagsError,
                                maxParticipantsError = result.errors.maxParticipantsError,
                            )
                        }
                    }
                    is CreateEventResult.Failure -> {
                        _uiState.update {
                            it.copy(isPublishing = false, error = result.message)
                        }
                    }
                }
            }
        }

        override fun onCleared() {
            localMediaDraftStore.deleteIfManaged(_uiState.value.selectedImageUri)
            super.onCleared()
        }
    }

data class CreateEventUiState(
    val eventId: String = "",
    val isEditMode: Boolean = false,
    val isLoadingExistingEvent: Boolean = false,
    val expectedVersion: Int = 1,
    val title: String = "",
    val shortDescription: String = "",
    val description: String = "",
    val date: String = "",
    val time: String = "",
    val endDate: String = "",
    val endTime: String = "",
    val registrationDeadline: String = "",
    val location: String = "",
    val onlineLink: String = "",
    val format: EventFormat = EventFormat.OFFLINE,
    val category: EventCategory = EventCategory.default,
    val tagsInput: String = "",
    val selectedTagIds: Set<String> = emptySet(),
    val maxParticipants: String = "",
    val selectedSnoId: String = "",
    val universities: List<University> = emptyList(),
    val selectedUniversityId: String = "",
    val selectedUniversityName: String = "",
    val isLoadingUniversities: Boolean = false,
    val universitiesError: String? = null,
    val contactName: String = "",
    val contactTelegramOrEmail: String = "",
    val participantRequirements: String = "",
    val program: String = "",
    val certificateInfo: String = "",
    val selectedImageUri: String = "",
    val uploadedImageUrl: String = "",
    val isUploadingImage: Boolean = false,
    val imageError: String? = null,
    val isPublishing: Boolean = false,
    val error: String? = null,
    val titleError: String? = null,
    val shortDescriptionError: String? = null,
    val descriptionError: String? = null,
    val dateError: String? = null,
    val timeError: String? = null,
    val endDateError: String? = null,
    val endTimeError: String? = null,
    val registrationDeadlineError: String? = null,
    val locationError: String? = null,
    val onlineLinkError: String? = null,
    val universityError: String? = null,
    val contactError: String? = null,
    val tagsError: String? = null,
    val maxParticipantsError: String? = null,
    val registrationFields: List<RegistrationFieldConfig> = emptyList(),
)

sealed class CreateEventNavEvent {
    data class Saved(val isEditMode: Boolean) : CreateEventNavEvent()

    data class ShowMessage(val message: String) : CreateEventNavEvent()
}

private fun maskDateInput(value: String): String {
    val digits = value.filter(Char::isDigit).take(8)
    return buildString {
        digits.forEachIndexed { index, char ->
            append(char)
            if ((index == 1 || index == 3) && index != digits.lastIndex) {
                append('.')
            }
        }
    }
}

private fun maskTimeInput(value: String): String {
    val digits = value.filter(Char::isDigit).take(4)
    return buildString {
        digits.forEachIndexed { index, char ->
            append(char)
            if (index == 1 && index != digits.lastIndex) {
                append(':')
            }
        }
    }
}

private fun maskDateTimeInput(value: String): String {
    val digits = value.filter(Char::isDigit).take(12)
    return buildString {
        digits.forEachIndexed { index, char ->
            append(char)
            if ((index == 1 || index == 3) && index != digits.lastIndex) {
                append('.')
            }
            if (index == 7 && index != digits.lastIndex) {
                append(' ')
            }
            if (index == 9 && index != digits.lastIndex) {
                append(':')
            }
        }
    }
}

private fun formatDate(
    dayOfMonth: Int,
    month: Int,
    year: Int,
): String = "${dayOfMonth.twoDigits()}.${month.twoDigits()}.${year.toString().padStart(4, '0')}"

private fun formatTime(
    hour: Int,
    minute: Int,
): String = "${hour.twoDigits()}:${minute.twoDigits()}"

private fun Int.twoDigits(): String = toString().padStart(2, '0')
