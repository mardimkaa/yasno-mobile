package app.yasno.feature.home.viewmodel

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
class HomeViewModel @Inject constructor(
    private val eventRepository: EventRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        observeEvents()
    }

    fun onEvent(event: HomeEvent) {
        when (event) {
            is HomeEvent.Refresh -> refresh()
            is HomeEvent.Retry -> retry()
            is HomeEvent.EventClick -> { /* handled by navigation callback */ }
            is HomeEvent.ClearError -> _uiState.update { it.copy(errorMessage = null) }
        }
    }

    private fun observeEvents() {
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
                            featuredEvents = events.filter { e -> e.bannerImageUrl != null }.take(5),
                            errorMessage = null,
                        )
                    }
                }
        }
    }

    private fun refresh() {
        _uiState.update { it.copy(isRefreshing = true) }
        observeEvents()
    }

    private fun retry() {
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        observeEvents()
    }
}

// ── State ────────────────────────────────────────────────────

data class HomeUiState(
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val events: List<Event> = emptyList(),
    val featuredEvents: List<Event> = emptyList(),
    val errorMessage: UiText? = null,
) {
    val isEmpty: Boolean get() = !isLoading && events.isEmpty() && errorMessage == null
}

// ── Events (UI intents) ─────────────────────────────────────

sealed interface HomeEvent {
    data object Refresh : HomeEvent
    data object Retry : HomeEvent
    data class EventClick(val eventId: String) : HomeEvent
    data object ClearError : HomeEvent
}
