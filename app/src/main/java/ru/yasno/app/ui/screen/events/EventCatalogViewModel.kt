package ru.yasno.app.ui.screen.events

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.yasno.app.domain.events.Event
import ru.yasno.app.domain.events.EventCategory
import ru.yasno.app.domain.events.EventTag
import ru.yasno.app.domain.events.EventTagCatalog
import ru.yasno.app.domain.events.EventsRepository
import ru.yasno.app.domain.events.toEventCategory
import ru.yasno.app.domain.home.FilterHomeFeedUseCase
import ru.yasno.app.domain.home.HomeFeedFilter
import ru.yasno.app.domain.home.HomeFeedFormat
import javax.inject.Inject

@OptIn(FlowPreview::class)
@HiltViewModel
class EventCatalogViewModel
    @Inject
    constructor(
        private val eventsRepository: EventsRepository,
        private val filterHomeFeedUseCase: FilterHomeFeedUseCase,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(EventCatalogUiState())
        val uiState: StateFlow<EventCatalogUiState> = _uiState.asStateFlow()

        private var allEvents: List<Event> = emptyList()
        private val searchQueryFlow = MutableSharedFlow<String>(extraBufferCapacity = 1)

        init {
            observeSearchDebounce()
            load(forceRefresh = true)
        }

        private fun observeSearchDebounce() {
            viewModelScope.launch {
                searchQueryFlow
                    .debounce(SEARCH_DEBOUNCE_MS)
                    .collect { applyFilters() }
            }
        }

        fun load(forceRefresh: Boolean = false) {
            viewModelScope.launch {
                val showFullLoading = allEvents.isEmpty() && !_uiState.value.isRefreshing
                _uiState.update { it.copy(isLoading = showFullLoading, error = null) }

                eventsRepository.getEvents(forceRefresh = forceRefresh)
                    .onSuccess { events ->
                        allEvents = events
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                isRefreshing = false,
                                availableTags = EventTagCatalog.tags,
                                availableCategories =
                                    EventCategory.entries
                                        .map { category -> category.code }
                                        .filter { category -> events.any { event -> event.category.toEventCategory().code == category } },
                                availableLocations =
                                    events
                                        .filter { event -> !event.isOnline && event.location.isNotBlank() }
                                        .map { event -> event.location }
                                        .distinct()
                                        .sorted(),
                                error = null,
                                refreshError = null,
                            )
                        }
                        applyFilters()
                    }
                    .onFailure { error ->
                        val message = error.message ?: "Ошибка загрузки"
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                isRefreshing = false,
                                error = if (allEvents.isEmpty()) message else null,
                                refreshError = if (allEvents.isNotEmpty() || forceRefresh) message else null,
                            )
                        }
                    }
            }
        }

        fun onRefresh() {
            _uiState.update { it.copy(isRefreshing = true) }
            load(forceRefresh = true)
        }

        fun consumeRefreshError() {
            _uiState.update { it.copy(refreshError = null) }
        }

        fun onSearchQueryChange(query: String) {
            _uiState.update { it.copy(searchQuery = query) }
            searchQueryFlow.tryEmit(query)
        }

        fun onCategorySelected(category: String?) {
            _uiState.update {
                it.copy(selectedCategory = if (it.selectedCategory == category) null else category)
            }
            applyFilters()
        }

        fun onFormatSelected(format: EventCatalogFormat?) {
            _uiState.update {
                it.copy(selectedFormat = if (it.selectedFormat == format) null else format)
            }
            applyFilters()
        }

        fun onLocationSelected(location: String?) {
            _uiState.update {
                it.copy(selectedLocation = if (it.selectedLocation == location) null else location)
            }
            applyFilters()
        }

        fun onTagToggled(tag: String) {
            _uiState.update { state ->
                val current = state.selectedTags
                val updated =
                    if (tag in current) {
                        current - tag
                    } else if (current.size < MAX_SELECTED_TAGS) {
                        current + tag
                    } else {
                        current
                    }
                state.copy(selectedTags = updated)
            }
            applyFilters()
        }

        fun clearFilters() {
            _uiState.update {
                it.copy(
                    searchQuery = "",
                    selectedCategory = null,
                    selectedFormat = null,
                    selectedLocation = null,
                    selectedTags = emptySet(),
                )
            }
            applyFilters()
        }

        private fun applyFilters() {
            val state = _uiState.value
            val sections =
                filterHomeFeedUseCase(
                    allEvents = allEvents,
                    filter =
                        HomeFeedFilter(
                            query = state.searchQuery,
                            selectedCategory = state.selectedCategory,
                            selectedFormat =
                                when (state.selectedFormat) {
                                    EventCatalogFormat.ONLINE -> HomeFeedFormat.ONLINE
                                    EventCatalogFormat.OFFLINE -> HomeFeedFormat.OFFLINE
                                    null -> null
                                },
                            selectedLocation = state.selectedLocation,
                            selectedTags = state.selectedTags,
                        ),
                )

            _uiState.update {
                it.copy(
                    featuredEvents = sections.featuredEvents,
                    recommendedEvents = sections.recommendedEvents,
                    nearbyEvents = sections.nearbyEvents,
                    filteredEvents = sections.filteredEvents,
                    hasActiveFilters = sections.hasActiveFilters,
                    activeFilterCount = sections.activeFilterCount,
                )
            }
        }

        companion object {
            const val MAX_SELECTED_TAGS = 5
            private const val SEARCH_DEBOUNCE_MS = 300L
        }
    }

enum class EventCatalogFormat { ONLINE, OFFLINE }

data class EventCatalogUiState(
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val refreshError: String? = null,
    val searchQuery: String = "",
    val selectedCategory: String? = null,
    val selectedFormat: EventCatalogFormat? = null,
    val selectedLocation: String? = null,
    val selectedTags: Set<String> = emptySet(),
    val hasActiveFilters: Boolean = false,
    val activeFilterCount: Int = 0,
    val availableTags: List<EventTag> = EventTagCatalog.tags,
    val availableCategories: List<String> = emptyList(),
    val availableLocations: List<String> = emptyList(),
    val featuredEvents: List<Event> = emptyList(),
    val recommendedEvents: List<Event> = emptyList(),
    val nearbyEvents: List<Event> = emptyList(),
    val filteredEvents: List<Event> = emptyList(),
)
