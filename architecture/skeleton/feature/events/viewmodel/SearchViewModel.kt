package app.yasno.feature.events.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.yasno.core.common.UiText
import app.yasno.core.domain.model.Event
import app.yasno.core.domain.repository.EventFilters
import app.yasno.core.domain.repository.EventRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(FlowPreview::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    private val eventRepository: EventRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private val queryFlow = MutableStateFlow("")
    private val filterOnlineFlow = MutableStateFlow<Boolean?>(null)

    init {
        observeSearch()
    }

    fun onQueryChange(query: String) {
        queryFlow.value = query
        _uiState.update { it.copy(query = query) }
    }

    fun onFilterOnlineChange(isOnline: Boolean?) {
        filterOnlineFlow.value = isOnline
        _uiState.update { it.copy(filterOnline = isOnline) }
    }

    private fun observeSearch() {
        viewModelScope.launch {
            combine(
                queryFlow.debounce(DEBOUNCE_MS),
                filterOnlineFlow,
            ) { query, isOnline ->
                query to isOnline
            }.collectLatest { (query, isOnline) ->
                if (query.length < MIN_QUERY_LENGTH) {
                    _uiState.update {
                        it.copy(results = emptyList(), isSearching = false, errorMessage = null)
                    }
                    return@collectLatest
                }

                _uiState.update { it.copy(isSearching = true, errorMessage = null) }

                try {
                    val filters = EventFilters(isOnline = isOnline)
                    val results = eventRepository.search(query.trim(), filters)
                    _uiState.update {
                        it.copy(isSearching = false, results = results, errorMessage = null)
                    }
                } catch (e: Exception) {
                    _uiState.update {
                        it.copy(
                            isSearching = false,
                            errorMessage = UiText.literal(
                                e.message ?: "Ошибка поиска",
                            ),
                        )
                    }
                }
            }
        }
    }

    companion object {
        const val DEBOUNCE_MS = 400L
        const val MIN_QUERY_LENGTH = 2
    }
}

data class SearchUiState(
    val query: String = "",
    val filterOnline: Boolean? = null,
    val results: List<Event> = emptyList(),
    val isSearching: Boolean = false,
    val errorMessage: UiText? = null,
) {
    val isEmpty: Boolean get() = !isSearching && results.isEmpty() && query.length >= SearchViewModel.MIN_QUERY_LENGTH
}
