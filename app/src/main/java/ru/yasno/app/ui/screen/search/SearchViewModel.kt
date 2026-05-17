package ru.yasno.app.ui.screen.search

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.yasno.app.domain.events.Event
import ru.yasno.app.domain.profile.PublicProfileRepository
import ru.yasno.app.domain.profile.PublicUserSearchResult
import ru.yasno.app.domain.search.LoadSearchContentUseCase
import ru.yasno.app.domain.search.SearchContentQuery
import ru.yasno.app.domain.search.SearchContentSort
import ru.yasno.app.domain.search.SearchContentUseCase
import ru.yasno.app.domain.sno.Sno
import javax.inject.Inject

enum class SearchTab { EVENTS, COMMUNITIES, USERS }

enum class SearchSort { RELEVANCE, DATE }

@HiltViewModel
class SearchViewModel
    @Inject
    constructor(
        private val loadSearchContentUseCase: LoadSearchContentUseCase,
        private val searchContentUseCase: SearchContentUseCase,
        private val publicProfileRepository: PublicProfileRepository,
        savedStateHandle: SavedStateHandle,
    ) : ViewModel() {
        private val _uiState =
            MutableStateFlow(
                SearchUiState(
                    query = savedStateHandle.get<String>("query").orEmpty(),
                    selectedTab =
                        savedStateHandle.get<String>("tab")
                            ?.takeIf { it.isNotBlank() }
                            ?.let(::tabFromArgument)
                            ?: SearchTab.EVENTS,
                ),
            )
        val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

        private var allEvents: List<Event> = emptyList()
        private var allSnoList: List<Sno> = emptyList()
        private var allUsers: List<PublicUserSearchResult> = emptyList()
        private val snoIdFilter: String = savedStateHandle.get<String>("snoId").orEmpty()
        private var userSearchJob: Job? = null
        private var userSearchRequestId: Long = 0

        init {
            loadData()
        }

        fun retry() = loadData()

        fun retryUserSearch() {
            scheduleUserSearch(immediate = true)
        }

        private fun loadData() {
            viewModelScope.launch {
                _uiState.update { it.copy(isLoading = true, error = null) }
                val content = loadSearchContentUseCase()
                allEvents = content.events
                allSnoList = content.snoList
                allUsers = content.users
                _uiState.update { it.copy(isLoading = false, error = content.error) }
                applySearch()
                if (_uiState.value.selectedTab == SearchTab.USERS || _uiState.value.query.isNotBlank()) {
                    scheduleUserSearch(immediate = true)
                }
            }
        }

        fun onQueryChange(query: String) {
            _uiState.update { it.copy(query = query) }
            applySearch()
            if (_uiState.value.selectedTab == SearchTab.USERS) {
                scheduleUserSearch(immediate = false)
            }
        }

        fun onTabChange(tab: SearchTab) {
            _uiState.update { it.copy(selectedTab = tab) }
            if (tab == SearchTab.USERS) {
                scheduleUserSearch(immediate = true)
            }
        }

        fun onSortChange(sort: SearchSort) {
            _uiState.update { it.copy(sortOrder = sort) }
            applySearch()
        }

        private fun applySearch() {
            val result =
                searchContentUseCase(
                    events = allEvents,
                    snoList = allSnoList,
                    users = allUsers,
                    query =
                        SearchContentQuery(
                            query = _uiState.value.query,
                            sort =
                                when (_uiState.value.sortOrder) {
                                    SearchSort.RELEVANCE -> SearchContentSort.RELEVANCE
                                    SearchSort.DATE -> SearchContentSort.DATE
                                },
                            snoId = snoIdFilter,
                        ),
                )

            _uiState.update {
                it.copy(
                    filteredEvents = result.filteredEvents,
                    filteredSnoList = result.filteredSnoList,
                    filteredUsers = result.filteredUsers,
                )
            }
        }

        private fun scheduleUserSearch(immediate: Boolean) {
            userSearchJob?.cancel()
            val requestId = ++userSearchRequestId
            userSearchJob =
                viewModelScope.launch {
                    if (!immediate) delay(USER_SEARCH_DEBOUNCE_MS)

                    val query = _uiState.value.query
                    _uiState.update { it.copy(isUserSearchLoading = true, userSearchError = null) }

                    publicProfileRepository.searchUsers(query = query, limit = USER_SEARCH_LIMIT)
                        .onSuccess { users ->
                            if (requestId != userSearchRequestId) return@launch
                            allUsers = users
                            _uiState.update { it.copy(isUserSearchLoading = false, userSearchError = null) }
                            applySearch()
                        }
                        .onFailure { error ->
                            if (requestId != userSearchRequestId) return@launch
                            _uiState.update {
                                it.copy(
                                    isUserSearchLoading = false,
                                    userSearchError = error.message ?: "Не удалось найти пользователей",
                                )
                            }
                        }
                }
        }
    }

private const val USER_SEARCH_DEBOUNCE_MS = 300L
private const val USER_SEARCH_LIMIT = 50

private fun tabFromArgument(value: String): SearchTab =
    when (value.lowercase()) {
        "community", "communities", "sno" -> SearchTab.COMMUNITIES
        "user", "users", "people" -> SearchTab.USERS
        else -> SearchTab.EVENTS
    }

data class SearchUiState(
    val isLoading: Boolean = false,
    val isUserSearchLoading: Boolean = false,
    val error: String? = null,
    val userSearchError: String? = null,
    val query: String = "",
    val selectedTab: SearchTab = SearchTab.EVENTS,
    val sortOrder: SearchSort = SearchSort.RELEVANCE,
    val filteredEvents: List<Event> = emptyList(),
    val filteredSnoList: List<Sno> = emptyList(),
    val filteredUsers: List<PublicUserSearchResult> = emptyList(),
)
