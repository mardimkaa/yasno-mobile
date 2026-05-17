package app.yasno.feature.events.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.yasno.core.common.UiText
import app.yasno.core.domain.model.Event
import app.yasno.core.domain.repository.EventRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class EventsListViewModel @Inject constructor(
    private val eventRepository: EventRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(EventsListUiState())
    val uiState: StateFlow<EventsListUiState> = _uiState.asStateFlow()

    init {
        loadEvents()
    }

    fun onEvent(event: EventsListEvent) {
        when (event) {
            is EventsListEvent.Refresh -> refresh()
            is EventsListEvent.Retry -> retry()
        }
    }

    private fun loadEvents() {
        viewModelScope.launch {
            eventRepository.observeApprovedEvents()
                .onStart {
                    _uiState.update { it.copy(isLoading = true, errorMessage = null) }
                }
                .catch { e ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = UiText.literal(
                                e.message ?: "Не удалось загрузить мероприятия",
                            ),
                        )
                    }
                }
                .collect { events ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            events = events,
                            errorMessage = null,
                        )
                    }
                }
        }
    }

    private fun refresh() {
        _uiState.update { it.copy(isRefreshing = true) }
        loadEvents()
    }

    private fun retry() {
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        loadEvents()
    }
}

data class EventsListUiState(
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val events: List<Event> = emptyList(),
    val errorMessage: UiText? = null,
) {
    val isEmpty: Boolean get() = !isLoading && events.isEmpty() && errorMessage == null
}

sealed interface EventsListEvent {
    data object Refresh : EventsListEvent
    data object Retry : EventsListEvent
}
