package ru.yasno.app.ui.screen.events

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import android.net.Uri
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.yasno.app.domain.events.ApplicationStatus
import ru.yasno.app.domain.events.DeleteEventUseCase
import ru.yasno.app.domain.events.Event
import ru.yasno.app.domain.events.EventApplication
import ru.yasno.app.domain.events.EventApplicationInput
import ru.yasno.app.domain.events.EventRegistrationAction
import ru.yasno.app.domain.events.EventRegistrationResult
import ru.yasno.app.domain.events.EventStatus
import ru.yasno.app.domain.events.ExportEventApplicationsUseCase
import ru.yasno.app.domain.events.RegistrationFieldKey
import ru.yasno.app.domain.events.HideEventFromWallUseCase
import ru.yasno.app.domain.events.InviteEventResponsibleUseCase
import ru.yasno.app.domain.events.LoadEventApplicationsUseCase
import ru.yasno.app.domain.events.LoadEventDetailUseCase
import ru.yasno.app.domain.events.LoadEventResponsibleCandidatesUseCase
import ru.yasno.app.domain.events.RegisterForEventUseCase
import ru.yasno.app.domain.events.ReorderEventResponsiblesUseCase
import ru.yasno.app.domain.events.RestoreEventToWallUseCase
import ru.yasno.app.domain.events.ToggleEventReminderUseCase
import ru.yasno.app.domain.events.UpdateEventApplicationStatusUseCase
import ru.yasno.app.domain.sno.Sno
import ru.yasno.app.domain.sno.SnoMembershipRosterEntry
import ru.yasno.app.domain.social.ActivityEntry
import ru.yasno.app.domain.social.LoadActivityUseCase
import ru.yasno.app.domain.social.ReportContentUseCase
import ru.yasno.app.domain.social.VersionConflict
import ru.yasno.app.domain.university.LoadUniversitiesUseCase
import ru.yasno.app.domain.university.University
import javax.inject.Inject

sealed interface EventDetailUiEffect {
    data class ShowMessage(val message: String) : EventDetailUiEffect

    data class CloseWithMessage(val message: String) : EventDetailUiEffect

    data object ExportApplicationsSuccess : EventDetailUiEffect

    data class ExportApplicationsFailure(val message: String) : EventDetailUiEffect
}

@HiltViewModel
class EventDetailViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val loadEventDetailUseCase: LoadEventDetailUseCase,
        private val registerForEventUseCase: RegisterForEventUseCase,
        private val loadEventApplicationsUseCase: LoadEventApplicationsUseCase,
        private val exportEventApplicationsUseCase: ExportEventApplicationsUseCase,
        private val updateEventApplicationStatusUseCase: UpdateEventApplicationStatusUseCase,
        private val toggleEventReminderUseCase: ToggleEventReminderUseCase,
        private val loadEventResponsibleCandidatesUseCase: LoadEventResponsibleCandidatesUseCase,
        private val inviteEventResponsibleUseCase: InviteEventResponsibleUseCase,
        private val reorderEventResponsiblesUseCase: ReorderEventResponsiblesUseCase,
        private val loadActivityUseCase: LoadActivityUseCase,
        private val hideEventFromWallUseCase: HideEventFromWallUseCase,
        private val restoreEventToWallUseCase: RestoreEventToWallUseCase,
        private val deleteEventUseCase: DeleteEventUseCase,
        private val reportContentUseCase: ReportContentUseCase,
        private val loadUniversitiesUseCase: LoadUniversitiesUseCase,
    ) : ViewModel() {
        private val eventId: String = savedStateHandle["eventId"] ?: ""

        private val _uiState = MutableStateFlow(EventDetailUiState())
        val uiState: StateFlow<EventDetailUiState> = _uiState.asStateFlow()

        private val _effects = MutableSharedFlow<EventDetailUiEffect>()
        val effects: SharedFlow<EventDetailUiEffect> = _effects.asSharedFlow()

        init {
            load()
        }

        fun load() {
            if (eventId.isBlank()) {
                _uiState.update { it.copy(error = "Некорректная ссылка на мероприятие") }
                return
            }
            viewModelScope.launch {
                _uiState.update { it.copy(isLoading = true, error = null, eventConflictMessage = null) }

                loadEventDetailUseCase(eventId)
                    .onSuccess { detail ->
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                event = detail.event,
                                sno = detail.sno,
                                applicationStatus = detail.applicationStatus,
                                isRegistered = detail.applicationStatus == ApplicationStatus.APPROVED,
                                hasReminder = detail.hasReminder,
                                canEditEvent = detail.canEditEvent,
                                canDeleteEvent = detail.canDeleteEvent,
                                canManageResponsibilities = detail.canManageResponsibilities,
                                canModerateEventVisibility = detail.canModerateEventVisibility,
                            )
                        }
                        if (detail.canEditEvent) {
                            loadApplications()
                        }
                        if (detail.event.canViewHistory) {
                            loadActivity()
                        } else {
                            _uiState.update {
                                it.copy(
                                    activityEntries = emptyList(),
                                    isActivityLoading = false,
                                    activityError = null,
                                )
                            }
                        }
                    }
                    .onFailure { error ->
                        _uiState.update {
                            it.copy(isLoading = false, error = error.message ?: "Ошибка загрузки")
                        }
                    }
            }
        }

        fun loadActivity() {
            if (eventId.isBlank() || _uiState.value.event?.canViewHistory != true) return
            viewModelScope.launch {
                _uiState.update { it.copy(isActivityLoading = true, activityError = null) }
                loadActivityUseCase("EVENT", eventId)
                    .onSuccess { page ->
                        _uiState.update {
                            it.copy(
                                isActivityLoading = false,
                                activityEntries = page.items,
                                activityError = null,
                            )
                        }
                    }
                    .onFailure { error ->
                        _uiState.update {
                            it.copy(
                                isActivityLoading = false,
                                activityError = error.message ?: "Не удалось загрузить историю",
                            )
                        }
                    }
            }
        }

        fun onToggleRegistration(applicationInput: EventApplicationInput = EventApplicationInput()) {
            val state = _uiState.value
            val event = state.event ?: return
            if (state.isRegistrationLoading || event.isPast) return
            if (event.status == EventStatus.CANCELLED || event.status == EventStatus.COMPLETED) return
            if (state.applicationStatus == ApplicationStatus.REJECTED) return

            viewModelScope.launch {
                _uiState.update { it.copy(isRegistrationLoading = true) }

                when (val result = registerForEventUseCase(event, state.applicationStatus, applicationInput)) {
                    is EventRegistrationResult.Success -> {
                        _uiState.update {
                            it.copy(
                                isRegistrationLoading = false,
                                applicationStatus = result.applicationStatus,
                                isRegistered = result.applicationStatus == ApplicationStatus.APPROVED,
                                event = result.event,
                            )
                        }
                        _effects.emit(
                            EventDetailUiEffect.ShowMessage(
                                when (result.action) {
                                    EventRegistrationAction.APPLICATION_SUBMITTED -> "Заявка отправлена на рассмотрение"
                                    EventRegistrationAction.APPLICATION_WITHDRAWN -> "Заявка отозвана"
                                    EventRegistrationAction.UNREGISTERED -> "Регистрация отменена"
                                },
                            ),
                        )
                    }
                    EventRegistrationResult.EventFull -> {
                        _uiState.update { it.copy(isRegistrationLoading = false) }
                        _effects.emit(EventDetailUiEffect.ShowMessage("Все места заняты"))
                    }
                    is EventRegistrationResult.Failure -> {
                        _uiState.update { it.copy(isRegistrationLoading = false) }
                        _effects.emit(EventDetailUiEffect.ShowMessage(result.message))
                    }
                }
            }
        }

        fun loadApplications() {
            val event = _uiState.value.event ?: return
            if (!_uiState.value.canEditEvent) return
            viewModelScope.launch {
                _uiState.update { it.copy(isApplicationsLoading = true, applicationsError = null) }
                loadEventApplicationsUseCase(event.id)
                    .onSuccess { applications ->
                        _uiState.update {
                            it.copy(
                                isApplicationsLoading = false,
                                applications = applications,
                                applicationsError = null,
                            )
                        }
                    }
                    .onFailure { error ->
                        _uiState.update {
                            it.copy(
                                isApplicationsLoading = false,
                                applicationsError = error.message ?: "Не удалось загрузить заявки",
                            )
                        }
                    }
            }
        }

        fun onExportApplications(destinationUri: Uri) {
            val event = _uiState.value.event ?: return
            if (!_uiState.value.canEditEvent || _uiState.value.isExportingApplications) return
            viewModelScope.launch {
                _uiState.update {
                    it.copy(
                        isExportingApplications = true,
                        exportApplicationsError = null,
                        exportedApplicationsCount = 0,
                    )
                }
                exportEventApplicationsUseCase(
                    eventId = event.id,
                    destinationUri = destinationUri,
                    includeSensitive = false,
                    onProgress = { count ->
                        _uiState.update { state -> state.copy(exportedApplicationsCount = count) }
                    },
                ).onSuccess {
                    _uiState.update { state ->
                        state.copy(
                            isExportingApplications = false,
                            exportApplicationsError = null,
                        )
                    }
                    _effects.emit(EventDetailUiEffect.ExportApplicationsSuccess)
                }.onFailure { error ->
                    val message = error.message ?: "Не удалось сохранить файл"
                    _uiState.update { state ->
                        state.copy(
                            isExportingApplications = false,
                            exportApplicationsError = message,
                        )
                    }
                    _effects.emit(EventDetailUiEffect.ExportApplicationsFailure(message))
                }
            }
        }

        fun onApproveApplication(application: EventApplication) {
            updateApplication(application, approve = true)
        }

        fun onRejectApplication(application: EventApplication) {
            updateApplication(application, approve = false)
        }

        private fun updateApplication(
            application: EventApplication,
            approve: Boolean,
        ) {
            val targetStatus = if (approve) ApplicationStatus.APPROVED else ApplicationStatus.REJECTED
            if (_uiState.value.applicationActionId != null || application.status == targetStatus) return
            viewModelScope.launch {
                _uiState.update { it.copy(applicationActionId = application.id) }
                val result =
                    if (approve) {
                        updateEventApplicationStatusUseCase.approve(application.id)
                    } else {
                        updateEventApplicationStatusUseCase.reject(application.id)
                    }
                result.onSuccess { updated ->
                    _uiState.update { state ->
                        val currentEvent = state.event
                        val pendingDelta = application.status.deltaTo(updated.status, ApplicationStatus.PENDING)
                        val approvedDelta = application.status.deltaTo(updated.status, ApplicationStatus.APPROVED)
                        state.copy(
                            applicationActionId = null,
                            applications =
                                state.applications.map { item ->
                                    if (item.id == updated.id) updated else item
                                },
                            event =
                                currentEvent?.copy(
                                    participantsCount = (currentEvent.participantsCount + approvedDelta).coerceAtLeast(0),
                                    pendingApplicationsCount = (currentEvent.pendingApplicationsCount + pendingDelta).coerceAtLeast(0),
                                ),
                        )
                    }
                    _effects.emit(
                        EventDetailUiEffect.ShowMessage(
                            if (approve) "Заявка одобрена" else "Заявка отклонена",
                        ),
                    )
                    loadActivity()
                }.onFailure { error ->
                    _uiState.update { it.copy(applicationActionId = null) }
                    _effects.emit(EventDetailUiEffect.ShowMessage(error.message ?: "Не удалось обновить заявку"))
                }
            }
        }

        fun onShowUnregisterDialog() {
            _uiState.update { it.copy(showUnregisterDialog = true) }
        }

        fun onDismissUnregisterDialog() {
            _uiState.update { it.copy(showUnregisterDialog = false) }
        }

        fun onConfirmUnregister() {
            _uiState.update { it.copy(showUnregisterDialog = false) }
            onToggleRegistration()
        }

        fun onShowRegistrationDialog() {
            val event = _uiState.value.event
            _uiState.update {
                val seedUniversityId = it.applicationUniversityId.ifBlank { event?.universityId.orEmpty() }
                val seedUniversityName = it.applicationUniversityName.ifBlank { event?.universityName.orEmpty() }
                it.copy(
                    showRegistrationDialog = true,
                    applicationUniversityId = seedUniversityId,
                    applicationUniversityName = seedUniversityName,
                    applicationSnoId = it.applicationSnoId.ifBlank { event?.snoId.orEmpty() },
                    applicationFormError = null,
                )
            }
            loadApplicationUniversities()
        }

        private fun loadApplicationUniversities() {
            viewModelScope.launch {
                _uiState.update { it.copy(isLoadingApplicationUniversities = true, applicationUniversitiesError = null) }
                loadUniversitiesUseCase().fold(
                    onSuccess = { universities ->
                        _uiState.update { state ->
                            // Preserve already-selected university even if backend doesn't list it
                            // (e.g., the event was created with a university that's no longer active).
                            val merged =
                                if (state.applicationUniversityId.isNotBlank() &&
                                    universities.none { it.id == state.applicationUniversityId }
                                ) {
                                    universities +
                                        University(
                                            id = state.applicationUniversityId,
                                            name = state.applicationUniversityName.ifBlank { state.applicationUniversityId },
                                            fullName = state.applicationUniversityName.ifBlank { state.applicationUniversityId },
                                            shortName = state.applicationUniversityName.ifBlank { state.applicationUniversityId },
                                        )
                                } else {
                                    universities
                                }
                            state.copy(
                                applicationUniversities = merged,
                                isLoadingApplicationUniversities = false,
                                applicationUniversitiesError = null,
                            )
                        }
                    },
                    onFailure = { error ->
                        _uiState.update {
                            it.copy(
                                isLoadingApplicationUniversities = false,
                                applicationUniversitiesError = error.message ?: "Не удалось загрузить ВУЗы",
                            )
                        }
                    },
                )
            }
        }

        fun onDismissRegistrationDialog() {
            _uiState.update { it.copy(showRegistrationDialog = false, applicationFormError = null) }
        }

        fun onApplicationFullNameChange(value: String) {
            _uiState.update { it.copy(applicationFullName = value, applicationFormError = null) }
        }

        fun onApplicationUniversitySelected(university: University) {
            _uiState.update {
                it.copy(
                    applicationUniversityId = university.id,
                    applicationUniversityName = university.shortName.ifBlank { university.name },
                    applicationFormError = null,
                )
            }
        }

        fun onApplicationGroupChange(value: String) {
            _uiState.update { it.copy(applicationGroupOrCourse = value) }
        }

        fun onApplicationEmailChange(value: String) {
            _uiState.update { it.copy(applicationEmail = value, applicationFormError = null) }
        }

        fun onApplicationContactChange(value: String) {
            _uiState.update { it.copy(applicationContact = value, applicationFormError = null) }
        }

        fun onApplicationCommentChange(value: String) {
            _uiState.update { it.copy(applicationComment = value.take(500)) }
        }

        fun onApplicationPassportDataChange(value: String) {
            _uiState.update { it.copy(applicationPassportData = value, applicationFormError = null) }
        }

        fun onApplicationSnilsChange(value: String) {
            _uiState.update { it.copy(applicationSnils = value, applicationFormError = null) }
        }

        fun onApplicationConsentChange(value: Boolean) {
            _uiState.update { it.copy(applicationPersonalDataConsent = value, applicationFormError = null) }
        }

        fun onSubmitRegistrationApplication() {
            val state = _uiState.value
            val fields = state.event?.registrationFields.orEmpty()
            fun isRequired(key: RegistrationFieldKey) = fields.any { it.key == key && it.required }
            fun isVisible(key: RegistrationFieldKey) = fields.any { it.key == key }

            val error =
                when {
                    isRequired(RegistrationFieldKey.FULL_NAME) &&
                        state.applicationFullName.trim().length < 5 -> "Укажите ФИО"
                    isRequired(RegistrationFieldKey.UNIVERSITY_ID) &&
                        state.applicationUniversityId.isBlank() -> "Выберите ВУЗ из списка"
                    isRequired(RegistrationFieldKey.EMAIL) &&
                        !state.applicationEmail.isValidEmail() -> "Укажите корректный email"
                    isRequired(RegistrationFieldKey.CONTACT) &&
                        state.applicationContact.isBlank() -> "Укажите телефон или Telegram"
                    isRequired(RegistrationFieldKey.PASSPORT_DATA) &&
                        state.applicationPassportData.isBlank() -> "Укажите паспортные данные"
                    isRequired(RegistrationFieldKey.SNILS) &&
                        state.applicationSnils.isBlank() -> "Укажите СНИЛС"
                    (isRequired(RegistrationFieldKey.PERSONAL_DATA_CONSENT) ||
                        (isVisible(RegistrationFieldKey.PASSPORT_DATA) || isVisible(RegistrationFieldKey.SNILS))) &&
                        !state.applicationPersonalDataConsent ->
                        "Подтвердите согласие на обработку персональных данных"
                    else -> null
                }
            if (error != null) {
                _uiState.update { it.copy(applicationFormError = error) }
                return
            }

            _uiState.update { it.copy(showRegistrationDialog = false, applicationFormError = null) }
            onToggleRegistration(
                EventApplicationInput(
                    fullName = state.applicationFullName.trim(),
                    universityId = state.applicationUniversityId,
                    universityName = state.applicationUniversityName.trim(),
                    groupOrCourse = state.applicationGroupOrCourse.trim(),
                    email = state.applicationEmail.trim(),
                    contact = state.applicationContact.trim(),
                    snoId = state.applicationSnoId,
                    comment = state.applicationComment.trim(),
                    passportData = state.applicationPassportData.trim(),
                    snils = state.applicationSnils.trim(),
                    personalDataConsent = state.applicationPersonalDataConsent,
                ),
            )
        }

        fun onToggleReminder() {
            val event = _uiState.value.event ?: return
            viewModelScope.launch {
                val result = toggleEventReminderUseCase(event.id, _uiState.value.hasReminder)
                _uiState.update { it.copy(hasReminder = result.hasReminder) }
                _effects.emit(
                    EventDetailUiEffect.ShowMessage(
                        if (result.reminderEnabled) "Напоминание установлено" else "Напоминание отключено",
                    ),
                )
            }
        }

        fun onShowInviteResponsibleDialog() {
            val event = _uiState.value.event ?: return
            viewModelScope.launch {
                _uiState.update {
                    it.copy(
                        showInviteResponsibleDialog = true,
                        isLoadingResponsibleCandidates = true,
                        responsibleCandidatesError = null,
                    )
                }
                loadEventResponsibleCandidatesUseCase(event.id)
                    .onSuccess { candidates ->
                        _uiState.update {
                            it.copy(
                                isLoadingResponsibleCandidates = false,
                                responsibleCandidates = candidates,
                            )
                        }
                    }
                    .onFailure { error ->
                        _uiState.update {
                            it.copy(
                                isLoadingResponsibleCandidates = false,
                                responsibleCandidatesError = error.message ?: "Не удалось загрузить участников",
                            )
                        }
                    }
            }
        }

        fun onDismissInviteResponsibleDialog() {
            _uiState.update {
                it.copy(
                    showInviteResponsibleDialog = false,
                    responsibleInviteMessage = "",
                    responsibleCandidatesError = null,
                )
            }
        }

        fun onResponsibleInviteMessageChange(value: String) {
            if (value.length <= 240) {
                _uiState.update { it.copy(responsibleInviteMessage = value) }
            }
        }

        fun onInviteResponsible(candidate: SnoMembershipRosterEntry) {
            val event = _uiState.value.event ?: return
            if (_uiState.value.responsibleActionUserId != null) return
            viewModelScope.launch {
                _uiState.update { it.copy(responsibleActionUserId = candidate.userId) }
                inviteEventResponsibleUseCase(
                    eventId = event.id,
                    inviteeUserId = candidate.userId,
                    message = _uiState.value.responsibleInviteMessage,
                ).onSuccess {
                    _uiState.update { state ->
                        state.copy(
                            responsibleActionUserId = null,
                            responsibleCandidates = state.responsibleCandidates.filterNot { item -> item.userId == candidate.userId },
                            responsibleInviteMessage = "",
                        )
                    }
                    _effects.emit(EventDetailUiEffect.ShowMessage("Приглашение отправлено"))
                }.onFailure { error ->
                    _uiState.update { it.copy(responsibleActionUserId = null) }
                    _effects.emit(EventDetailUiEffect.ShowMessage(error.message ?: "Не удалось отправить приглашение"))
                }
            }
        }

        fun onMoveResponsible(
            userId: String,
            direction: Int,
        ) {
            val event = _uiState.value.event ?: return
            val current = event.responsibles.sortedBy { it.contributionOrder }
            val index = current.indexOfFirst { it.userId == userId }
            val targetIndex = index + direction
            if (index < 0 || targetIndex !in current.indices || _uiState.value.responsibleActionUserId != null) return

            val reordered =
                current.toMutableList().apply {
                    add(targetIndex, removeAt(index))
                }
            viewModelScope.launch {
                _uiState.update { it.copy(responsibleActionUserId = userId, eventConflictMessage = null) }
                reorderEventResponsiblesUseCase(
                    eventId = event.id,
                    userIds = reordered.map { it.userId },
                    expectedResponsibilitiesVersion = event.responsibilitiesVersion,
                ).onSuccess { responsibles ->
                    _uiState.update {
                        it.copy(
                            responsibleActionUserId = null,
                            event =
                                event.copy(
                                    responsibles = responsibles,
                                    responsibilitiesVersion = event.responsibilitiesVersion + 1,
                                ),
                        )
                    }
                    _effects.emit(EventDetailUiEffect.ShowMessage("Порядок ответственных обновлён"))
                    loadActivity()
                }.onFailure { error ->
                    if (error is VersionConflict) {
                        _uiState.update {
                            it.copy(
                                responsibleActionUserId = null,
                                eventConflictMessage = error.toEventConflictMessage("Порядок ответственных не сохранён"),
                            )
                        }
                    } else {
                        _uiState.update { it.copy(responsibleActionUserId = null) }
                        _effects.emit(EventDetailUiEffect.ShowMessage(error.message ?: "Не удалось изменить порядок"))
                    }
                }
            }
        }

        fun onReportEvent() {
            val event = _uiState.value.event ?: return
            viewModelScope.launch {
                reportContentUseCase("EVENT", event.id, "OTHER")
                    .onSuccess { _effects.emit(EventDetailUiEffect.ShowMessage("Жалоба отправлена")) }
                    .onFailure { error -> _effects.emit(EventDetailUiEffect.ShowMessage(error.message ?: "Не удалось отправить жалобу")) }
            }
        }

        fun onHideEventFromWall() {
            val event = _uiState.value.event ?: return
            if (!_uiState.value.canModerateEventVisibility || _uiState.value.eventVisibilityActionInProgress) return
            viewModelScope.launch {
                _uiState.update { it.copy(eventVisibilityActionInProgress = true, eventConflictMessage = null) }
                hideEventFromWallUseCase(event)
                    .onSuccess { updated ->
                        _uiState.update { it.copy(event = updated, eventVisibilityActionInProgress = false) }
                        _effects.emit(EventDetailUiEffect.ShowMessage("Мероприятие скрыто из ленты"))
                        loadActivity()
                    }
                    .onFailure { error ->
                        if (error is VersionConflict) {
                            _uiState.update {
                                it.copy(
                                    eventVisibilityActionInProgress = false,
                                    eventConflictMessage = error.toEventConflictMessage("Видимость мероприятия не изменена"),
                                )
                            }
                        } else {
                            _uiState.update { it.copy(eventVisibilityActionInProgress = false) }
                            _effects.emit(EventDetailUiEffect.ShowMessage(error.message ?: "Не удалось скрыть мероприятие"))
                        }
                    }
            }
        }

        fun onRestoreEventToWall() {
            val event = _uiState.value.event ?: return
            if (!_uiState.value.canModerateEventVisibility || _uiState.value.eventVisibilityActionInProgress) return
            viewModelScope.launch {
                _uiState.update { it.copy(eventVisibilityActionInProgress = true, eventConflictMessage = null) }
                restoreEventToWallUseCase(event)
                    .onSuccess { updated ->
                        _uiState.update { it.copy(event = updated, eventVisibilityActionInProgress = false) }
                        _effects.emit(EventDetailUiEffect.ShowMessage("Мероприятие возвращено в ленту"))
                        loadActivity()
                    }
                    .onFailure { error ->
                        if (error is VersionConflict) {
                            _uiState.update {
                                it.copy(
                                    eventVisibilityActionInProgress = false,
                                    eventConflictMessage = error.toEventConflictMessage("Видимость мероприятия не восстановлена"),
                                )
                            }
                        } else {
                            _uiState.update { it.copy(eventVisibilityActionInProgress = false) }
                            _effects.emit(EventDetailUiEffect.ShowMessage(error.message ?: "Не удалось восстановить мероприятие"))
                        }
                    }
            }
        }

        fun onDeleteEvent() {
            val event = _uiState.value.event ?: return
            if (!_uiState.value.canDeleteEvent || _uiState.value.isDeleteActionInProgress) return
            viewModelScope.launch {
                _uiState.update { it.copy(isDeleteActionInProgress = true) }
                deleteEventUseCase(event.id)
                    .onSuccess {
                        _uiState.update { it.copy(isDeleteActionInProgress = false) }
                        _effects.emit(EventDetailUiEffect.CloseWithMessage("Мероприятие удалено"))
                    }
                    .onFailure { error ->
                        _uiState.update { it.copy(isDeleteActionInProgress = false) }
                        _effects.emit(EventDetailUiEffect.ShowMessage(error.message ?: "Не удалось удалить мероприятие"))
                    }
            }
        }
    }

data class EventDetailUiState(
    val isLoading: Boolean = false,
    val event: Event? = null,
    val sno: Sno? = null,
    val error: String? = null,
    val applicationStatus: ApplicationStatus? = null,
    val isRegistered: Boolean = false,
    val isRegistrationLoading: Boolean = false,
    val applications: List<EventApplication> = emptyList(),
    val isApplicationsLoading: Boolean = false,
    val applicationsError: String? = null,
    val applicationActionId: String? = null,
    val isExportingApplications: Boolean = false,
    val exportedApplicationsCount: Int = 0,
    val exportApplicationsError: String? = null,
    val hasReminder: Boolean = false,
    val showUnregisterDialog: Boolean = false,
    val showRegistrationDialog: Boolean = false,
    val applicationFullName: String = "",
    val applicationUniversityId: String = "",
    val applicationUniversityName: String = "",
    val applicationUniversities: List<University> = emptyList(),
    val isLoadingApplicationUniversities: Boolean = false,
    val applicationUniversitiesError: String? = null,
    val applicationGroupOrCourse: String = "",
    val applicationEmail: String = "",
    val applicationContact: String = "",
    val applicationSnoId: String = "",
    val applicationComment: String = "",
    val applicationPassportData: String = "",
    val applicationSnils: String = "",
    val applicationPersonalDataConsent: Boolean = false,
    val applicationFormError: String? = null,
    val canEditEvent: Boolean = false,
    val canDeleteEvent: Boolean = false,
    val canManageResponsibilities: Boolean = false,
    val showInviteResponsibleDialog: Boolean = false,
    val responsibleCandidates: List<SnoMembershipRosterEntry> = emptyList(),
    val isLoadingResponsibleCandidates: Boolean = false,
    val responsibleCandidatesError: String? = null,
    val responsibleInviteMessage: String = "",
    val responsibleActionUserId: String? = null,
    val canModerateEventVisibility: Boolean = false,
    val eventVisibilityActionInProgress: Boolean = false,
    val isDeleteActionInProgress: Boolean = false,
    val eventConflictMessage: String? = null,
    val activityEntries: List<ActivityEntry> = emptyList(),
    val isActivityLoading: Boolean = false,
    val activityError: String? = null,
)

private fun VersionConflict.toEventConflictMessage(prefix: String): String =
    buildString {
        append(prefix)
        append(": ")
        append(message.ifBlank { "данные изменились другим пользователем" })
        if (actualVersion > 0) {
            append(". Актуальная версия: ")
            append(actualVersion)
            expectedVersion?.let {
                append(", ваша версия: ")
                append(it)
            }
        }
        if (conflictingFields.isNotEmpty()) {
            append(". Изменены поля: ")
            append(conflictingFields.joinToString())
        }
        if (serverUpdatedAt.isNotBlank()) {
            append(". Обновлено: ")
            append(serverUpdatedAt)
        }
        append(". Обновите экран и повторите действие.")
    }

private fun ApplicationStatus.deltaTo(
    next: ApplicationStatus,
    countedStatus: ApplicationStatus,
): Int = (if (next == countedStatus) 1 else 0) - (if (this == countedStatus) 1 else 0)

private fun String.isValidEmail(): Boolean = Regex("""^[^@\s]+@[^@\s]+\.[^@\s]+$""").matches(trim())
