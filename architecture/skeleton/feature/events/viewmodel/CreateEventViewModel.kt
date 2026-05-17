package app.yasno.feature.events.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.yasno.core.common.UiText
import app.yasno.core.domain.model.Event
import app.yasno.core.domain.model.EventType
import app.yasno.core.domain.repository.EventRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class CreateEventViewModel @Inject constructor(
    private val eventRepository: EventRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(CreateEventUiState())
    val uiState: StateFlow<CreateEventUiState> = _uiState.asStateFlow()

    private val _events = Channel<CreateEventUiEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    fun onEvent(event: CreateEventFormEvent) {
        when (event) {
            is CreateEventFormEvent.TitleChanged -> {
                _uiState.update { it.copy(title = event.value, titleError = null) }
            }
            is CreateEventFormEvent.DescriptionChanged -> {
                _uiState.update { it.copy(description = event.value, descriptionError = null) }
            }
            is CreateEventFormEvent.StartDateChanged -> {
                _uiState.update { it.copy(startDateTime = event.value, startDateError = null) }
            }
            is CreateEventFormEvent.EndDateChanged -> {
                _uiState.update { it.copy(endDateTime = event.value, endDateError = null) }
            }
            is CreateEventFormEvent.LocationChanged -> {
                _uiState.update { it.copy(location = event.value, locationError = null) }
            }
            is CreateEventFormEvent.IsOnlineChanged -> {
                _uiState.update {
                    it.copy(
                        isOnline = event.value,
                        locationError = null,
                        onlineLinkError = null,
                    )
                }
            }
            is CreateEventFormEvent.OnlineLinkChanged -> {
                _uiState.update { it.copy(onlineLink = event.value, onlineLinkError = null) }
            }
            is CreateEventFormEvent.SnoIdChanged -> {
                _uiState.update { it.copy(snoId = event.value, snoIdError = null) }
            }
            is CreateEventFormEvent.EventTypeChanged -> {
                _uiState.update { it.copy(eventType = event.value) }
            }
            is CreateEventFormEvent.TagsChanged -> {
                _uiState.update { it.copy(tags = event.value) }
            }
            is CreateEventFormEvent.Submit -> submit()
        }
    }

    private fun submit() {
        val state = _uiState.value

        val titleError = EventFormValidators.validateTitle(state.title)
        val descriptionError = EventFormValidators.validateDescription(state.description)
        val startDateError = EventFormValidators.validateStartDate(state.startDateTime)
        val endDateError = EventFormValidators.validateEndDate(state.startDateTime, state.endDateTime)
        val locationError = EventFormValidators.validateLocation(state.location, state.isOnline)
        val onlineLinkError = EventFormValidators.validateOnlineLink(state.onlineLink, state.isOnline)
        val snoIdError = EventFormValidators.validateSnoId(state.snoId)

        val hasErrors = listOfNotNull(
            titleError, descriptionError, startDateError,
            endDateError, locationError, onlineLinkError, snoIdError,
        ).isNotEmpty()

        if (hasErrors) {
            _uiState.update {
                it.copy(
                    titleError = titleError,
                    descriptionError = descriptionError,
                    startDateError = startDateError,
                    endDateError = endDateError,
                    locationError = locationError,
                    onlineLinkError = onlineLinkError,
                    snoIdError = snoIdError,
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null) }

            val event = Event(
                id = UUID.randomUUID().toString(),
                title = state.title.trim(),
                description = state.description.trim(),
                startDateTime = state.startDateTime!!,
                endDateTime = state.endDateTime!!,
                location = state.location.trim().ifBlank { null },
                isOnline = state.isOnline,
                onlineLink = state.onlineLink.trim().ifBlank { null },
                organizerId = "", // filled by repository/backend
                snoId = state.snoId,
                tags = state.tags,
                eventType = state.eventType,
            )

            eventRepository.create(event)
                .onSuccess {
                    _uiState.update { it.copy(isSubmitting = false) }
                    _events.send(CreateEventUiEvent.Created)
                }
                .onFailure { e ->
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            errorMessage = UiText.literal(
                                e.message ?: "Ошибка создания мероприятия",
                            ),
                        )
                    }
                }
        }
    }
}

// ── State ────────────────────────────────────────────────────

data class CreateEventUiState(
    val title: String = "",
    val description: String = "",
    val startDateTime: Instant? = null,
    val endDateTime: Instant? = null,
    val location: String = "",
    val isOnline: Boolean = false,
    val onlineLink: String = "",
    val snoId: String = "",
    val eventType: EventType = EventType.OPEN,
    val tags: List<String> = emptyList(),
    val isSubmitting: Boolean = false,
    val errorMessage: UiText? = null,
    val titleError: String? = null,
    val descriptionError: String? = null,
    val startDateError: String? = null,
    val endDateError: String? = null,
    val locationError: String? = null,
    val onlineLinkError: String? = null,
    val snoIdError: String? = null,
)

// ── Form events ──────────────────────────────────────────────

sealed interface CreateEventFormEvent {
    data class TitleChanged(val value: String) : CreateEventFormEvent
    data class DescriptionChanged(val value: String) : CreateEventFormEvent
    data class StartDateChanged(val value: Instant) : CreateEventFormEvent
    data class EndDateChanged(val value: Instant) : CreateEventFormEvent
    data class LocationChanged(val value: String) : CreateEventFormEvent
    data class IsOnlineChanged(val value: Boolean) : CreateEventFormEvent
    data class OnlineLinkChanged(val value: String) : CreateEventFormEvent
    data class SnoIdChanged(val value: String) : CreateEventFormEvent
    data class EventTypeChanged(val value: EventType) : CreateEventFormEvent
    data class TagsChanged(val value: List<String>) : CreateEventFormEvent
    data object Submit : CreateEventFormEvent
}

// ── UI events (one-shot) ─────────────────────────────────────

sealed interface CreateEventUiEvent {
    data object Created : CreateEventUiEvent
}
