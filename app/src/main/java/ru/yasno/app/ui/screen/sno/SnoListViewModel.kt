package ru.yasno.app.ui.screen.sno

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.yasno.app.data.shared.AvatarUpdate
import ru.yasno.app.data.shared.AvatarUpdateBus
import ru.yasno.app.domain.sno.FilterSnoListUseCase
import ru.yasno.app.domain.sno.Sno
import ru.yasno.app.domain.sno.SnoRepository
import javax.inject.Inject

enum class SnoSortOrder { POPULAR, ALPHABETICAL, NEWEST }

@HiltViewModel
class SnoListViewModel
    @Inject
    constructor(
        private val repository: SnoRepository,
        private val filterSnoList: FilterSnoListUseCase,
        private val avatarUpdateBus: AvatarUpdateBus = AvatarUpdateBus(),
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(SnoListUiState())
        val uiState: StateFlow<SnoListUiState> = _uiState.asStateFlow()

        private var allSnoList: List<Sno> = emptyList()

        private val searchFlow = MutableSharedFlow<String>(extraBufferCapacity = 1)

        init {
            observeAvatarUpdates()
            viewModelScope.launch {
                @OptIn(kotlinx.coroutines.FlowPreview::class)
                searchFlow.debounce(300L).collect { query ->
                    applyFilters()
                }
            }
            load()
        }

        private fun observeAvatarUpdates() {
            viewModelScope.launch {
                avatarUpdateBus.events.collect { update ->
                    if (update is AvatarUpdate.Sno) {
                        allSnoList =
                            allSnoList.map { sno ->
                                if (sno.id == update.snoId) sno.copy(avatarUrl = update.avatarUrl.orEmpty()) else sno
                            }
                        applyFilters()
                    }
                }
            }
        }

        fun load() {
            viewModelScope.launch {
                _uiState.update { it.copy(isLoading = true, error = null) }

                repository.getSnoList()
                    .onSuccess { list ->
                        allSnoList = list
                        val universities = list.map { it.university }.distinct().sorted()
                        val categories = list.mapNotNull { it.category.ifBlank { null } }.distinct().sorted()
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                availableUniversities = universities,
                                availableCategories = categories,
                            )
                        }
                        applyFilters()
                    }
                    .onFailure { e ->
                        _uiState.update {
                            it.copy(isLoading = false, error = e.message ?: "Ошибка загрузки")
                        }
                    }
            }
        }

        fun onRefresh() {
            viewModelScope.launch {
                _uiState.update { it.copy(isRefreshing = true) }
                repository.getSnoList(forceRefresh = true)
                    .onSuccess { list ->
                        allSnoList = list
                        _uiState.update { it.copy(isRefreshing = false) }
                        applyFilters()
                    }
                    .onFailure { e ->
                        _uiState.update {
                            it.copy(
                                isRefreshing = false,
                                refreshError = e.message ?: "Ошибка обновления",
                            )
                        }
                    }
            }
        }

        fun onRefreshErrorShown() {
            _uiState.update { it.copy(refreshError = null) }
        }

        fun onSearchQueryChange(query: String) {
            _uiState.update { it.copy(searchQuery = query) }
            searchFlow.tryEmit(query)
        }

        fun onUniversitySelected(university: String?) {
            _uiState.update {
                it.copy(selectedUniversity = if (it.selectedUniversity == university) null else university)
            }
            applyFilters()
        }

        fun onCategorySelected(category: String?) {
            _uiState.update {
                it.copy(selectedCategory = if (it.selectedCategory == category) null else category)
            }
            applyFilters()
        }

        fun onSortOrderChanged(order: SnoSortOrder) {
            _uiState.update { it.copy(sortOrder = order) }
            applyFilters()
        }

        fun clearFilters() {
            _uiState.update {
                it.copy(
                    searchQuery = "",
                    selectedUniversity = null,
                    selectedCategory = null,
                    sortOrder = SnoSortOrder.POPULAR,
                )
            }
            applyFilters()
        }

        private fun applyFilters() {
            val state = _uiState.value
            val filtered = filterSnoList(allSnoList, state)
            val hasActiveFilters =
                state.searchQuery.isNotBlank() ||
                    state.selectedUniversity != null ||
                    state.selectedCategory != null
            _uiState.update {
                it.copy(filteredSnoList = filtered, hasActiveFilters = hasActiveFilters)
            }
        }
    }

data class SnoListUiState(
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val refreshError: String? = null,
    val searchQuery: String = "",
    val selectedUniversity: String? = null,
    val selectedCategory: String? = null,
    val sortOrder: SnoSortOrder = SnoSortOrder.POPULAR,
    val availableUniversities: List<String> = emptyList(),
    val availableCategories: List<String> = emptyList(),
    val filteredSnoList: List<Sno> = emptyList(),
    val hasActiveFilters: Boolean = false,
)
