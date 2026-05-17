package ru.yasno.app.ui.screen.notifications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.yasno.app.domain.notifications.AppNotification
import ru.yasno.app.domain.notifications.DeleteAllNotificationsUseCase
import ru.yasno.app.domain.notifications.DeleteNotificationUseCase
import ru.yasno.app.domain.notifications.LoadNotificationsPageUseCase
import ru.yasno.app.domain.notifications.MarkAllNotificationsReadUseCase
import ru.yasno.app.domain.notifications.MarkNotificationReadUseCase
import ru.yasno.app.domain.notifications.NotificationStatusFilter
import javax.inject.Inject

sealed interface NotificationsUiEffect {
    data class ShowMessage(val message: String) : NotificationsUiEffect
}

@HiltViewModel
class NotificationsViewModel
    @Inject
    constructor(
        private val loadNotificationsPageUseCase: LoadNotificationsPageUseCase,
        private val markNotificationReadUseCase: MarkNotificationReadUseCase,
        private val markAllNotificationsReadUseCase: MarkAllNotificationsReadUseCase,
        private val deleteNotificationUseCase: DeleteNotificationUseCase,
        private val deleteAllNotificationsUseCase: DeleteAllNotificationsUseCase,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(NotificationsUiState())
        val uiState: StateFlow<NotificationsUiState> = _uiState.asStateFlow()

        private val _effects = MutableSharedFlow<NotificationsUiEffect>()
        val effects: SharedFlow<NotificationsUiEffect> = _effects.asSharedFlow()

        init {
            loadInitial()
        }

        fun load() = loadInitial()

        fun loadInitial() {
            viewModelScope.launch {
                _uiState.update { it.copy(isInitialLoading = true, error = null, paginationError = null) }
                loadNotificationsPageUseCase(filter = _uiState.value.selectedFilter)
                    .onSuccess { page ->
                        _uiState.update {
                            it.copy(
                                isInitialLoading = false,
                                items = page.items,
                                nextCursor = page.nextCursor,
                                hasMore = page.hasMore,
                            )
                        }
                    }
                    .onFailure { error ->
                        _uiState.update { it.copy(isInitialLoading = false, error = error.message ?: "Ошибка") }
                    }
            }
        }

        fun refresh() {
            viewModelScope.launch {
                _uiState.update { it.copy(isRefreshing = true, error = null, paginationError = null) }
                loadNotificationsPageUseCase(filter = _uiState.value.selectedFilter)
                    .onSuccess { page ->
                        _uiState.update {
                            it.copy(
                                isRefreshing = false,
                                items = page.items,
                                nextCursor = page.nextCursor,
                                hasMore = page.hasMore,
                            )
                        }
                    }
                    .onFailure { error ->
                        _uiState.update { it.copy(isRefreshing = false, error = error.message ?: "Ошибка") }
                    }
            }
        }

        fun loadMore() {
            val state = _uiState.value
            val cursor = state.nextCursor ?: return
            if (!state.hasMore || state.isLoadingMore || state.isInitialLoading) return
            viewModelScope.launch {
                _uiState.update { it.copy(isLoadingMore = true, paginationError = null) }
                loadNotificationsPageUseCase(cursor = cursor, filter = state.selectedFilter)
                    .onSuccess { page ->
                        _uiState.update {
                            val knownIds = it.items.map { item -> item.id }.toSet()
                            it.copy(
                                isLoadingMore = false,
                                items = it.items + page.items.filterNot { item -> item.id in knownIds },
                                nextCursor = page.nextCursor,
                                hasMore = page.hasMore,
                            )
                        }
                    }
                    .onFailure { error ->
                        _uiState.update {
                            it.copy(
                                isLoadingMore = false,
                                paginationError = error.message ?: "Не удалось загрузить ещё",
                            )
                        }
                    }
            }
        }

        fun onFilterSelected(filter: NotificationStatusFilter) {
            if (_uiState.value.selectedFilter == filter) return
            _uiState.update {
                it.copy(
                    selectedFilter = filter,
                    items = emptyList(),
                    nextCursor = null,
                    hasMore = false,
                    error = null,
                    paginationError = null,
                )
            }
            loadInitial()
        }

        fun onMarkRead(id: String) {
            viewModelScope.launch {
                markNotificationReadUseCase(id)
                    .onSuccess {
                        _uiState.update { state ->
                            state.copy(
                                items =
                                    state.items.map {
                                        if (it.id == id) {
                                            it.copy(
                                                isRead = true,
                                            )
                                        } else {
                                            it
                                        }
                                    }.visibleForCurrentFilter(state.selectedFilter),
                            )
                        }
                    }
                    .onFailure { error ->
                        _effects.emit(NotificationsUiEffect.ShowMessage(error.message ?: "Ошибка"))
                    }
            }
        }

        fun onMarkAllRead() {
            viewModelScope.launch {
                markAllNotificationsReadUseCase()
                    .onSuccess {
                        _uiState.update { state ->
                            state.copy(items = state.items.map { it.copy(isRead = true) }.visibleForCurrentFilter(state.selectedFilter))
                        }
                    }
                    .onFailure { error ->
                        _effects.emit(NotificationsUiEffect.ShowMessage(error.message ?: "Ошибка"))
                    }
            }
        }

        fun onDelete(id: String) {
            viewModelScope.launch {
                deleteNotificationUseCase(id)
                    .onSuccess {
                        _uiState.update { state -> state.copy(items = state.items.filterNot { it.id == id }) }
                    }
                    .onFailure { error ->
                        _effects.emit(NotificationsUiEffect.ShowMessage(error.message ?: "Ошибка"))
                    }
            }
        }

        fun onDeleteAll() {
            viewModelScope.launch {
                deleteAllNotificationsUseCase()
                    .onSuccess {
                        _uiState.update {
                            it.copy(
                                items = emptyList(),
                                nextCursor = null,
                                hasMore = false,
                                paginationError = null,
                            )
                        }
                    }
                    .onFailure { error ->
                        _effects.emit(NotificationsUiEffect.ShowMessage(error.message ?: "Ошибка"))
                    }
            }
        }
    }

data class NotificationsUiState(
    val isInitialLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val error: String? = null,
    val paginationError: String? = null,
    val items: List<AppNotification> = emptyList(),
    val selectedFilter: NotificationStatusFilter = NotificationStatusFilter.ALL,
    val nextCursor: String? = null,
    val hasMore: Boolean = false,
) {
    val hasUnread: Boolean get() = items.any { !it.isRead }
}

private fun List<AppNotification>.visibleForCurrentFilter(statusFilter: NotificationStatusFilter): List<AppNotification> =
    filter {
        when (statusFilter) {
            NotificationStatusFilter.ALL -> true
            NotificationStatusFilter.UNREAD -> !it.isRead
            NotificationStatusFilter.READ -> it.isRead
        }
    }
