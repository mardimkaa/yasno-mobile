package app.yasno.feature.notifications.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.yasno.core.common.UiText
import app.yasno.core.domain.model.Notification
import app.yasno.core.domain.repository.AuthRepository
import app.yasno.core.domain.repository.NotificationRepository
import timber.log.Timber
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class NotificationsViewModel @Inject constructor(
    private val notificationRepository: NotificationRepository,
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(NotificationsUiState())
    val uiState: StateFlow<NotificationsUiState> = _uiState.asStateFlow()

    private var observeJob: Job? = null

    init {
        loadNotifications()
    }

    fun onEvent(event: NotificationsEvent) {
        when (event) {
            is NotificationsEvent.MarkAsRead -> markAsRead(event.notificationId)
            NotificationsEvent.MarkAllAsRead -> markAllAsRead()
            is NotificationsEvent.Delete -> delete(event.notificationId)
            NotificationsEvent.Refresh -> refresh()
            NotificationsEvent.Retry -> refresh()
            NotificationsEvent.ClearError -> _uiState.update { it.copy(errorMessage = null) }
        }
    }

    private fun loadNotifications() {
        viewModelScope.launch {
            val user = authRepository.getCurrentUser()
            if (user == null) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = UiText.literal("Не удалось определить пользователя"),
                    )
                }
                return@launch
            }

            _uiState.update { it.copy(userId = user.id) }
            observeNotifications(user.id)
        }
    }

    private fun observeNotifications(userId: String) {
        observeJob?.cancel()
        observeJob = viewModelScope.launch {
            notificationRepository.observeByUser(userId)
                .onStart { _uiState.update { it.copy(isLoading = true) } }
                .catch { e ->
                    Timber.e(e, "Failed to observe notifications")
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = UiText.literal("Ошибка загрузки уведомлений"),
                        )
                    }
                }
                .collect { notifications ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            notifications = notifications,
                            unreadCount = notifications.count { n -> !n.isRead },
                        )
                    }
                }
        }
    }

    private fun markAsRead(notificationId: String) {
        viewModelScope.launch {
            notificationRepository.markAsRead(notificationId)
                .onFailure { e ->
                    Timber.e(e, "Failed to mark notification %s as read", notificationId)
                    _uiState.update {
                        it.copy(errorMessage = UiText.literal("Ошибка обновления"))
                    }
                }
        }
    }

    private fun markAllAsRead() {
        val userId = _uiState.value.userId ?: return
        viewModelScope.launch {
            notificationRepository.markAllAsRead(userId)
                .onFailure { e ->
                    Timber.e(e, "Failed to mark all notifications as read")
                    _uiState.update {
                        it.copy(errorMessage = UiText.literal("Ошибка обновления"))
                    }
                }
        }
    }

    private fun delete(notificationId: String) {
        viewModelScope.launch {
            notificationRepository.deleteById(notificationId)
                .onFailure { e ->
                    Timber.e(e, "Failed to delete notification %s", notificationId)
                    _uiState.update {
                        it.copy(errorMessage = UiText.literal("Ошибка удаления"))
                    }
                }
        }
    }

    private fun refresh() {
        val userId = _uiState.value.userId ?: run {
            loadNotifications()
            return
        }
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        observeNotifications(userId)
    }
}

// ── State ────────────────────────────────────────────────────

data class NotificationsUiState(
    val isLoading: Boolean = true,
    val userId: String? = null,
    val notifications: List<Notification> = emptyList(),
    val unreadCount: Int = 0,
    val errorMessage: UiText? = null,
) {
    val isEmpty: Boolean
        get() = !isLoading && notifications.isEmpty()
}

// ── Events ───────────────────────────────────────────────────

sealed interface NotificationsEvent {
    data class MarkAsRead(val notificationId: String) : NotificationsEvent
    data object MarkAllAsRead : NotificationsEvent
    data class Delete(val notificationId: String) : NotificationsEvent
    data object Refresh : NotificationsEvent
    data object Retry : NotificationsEvent
    data object ClearError : NotificationsEvent
}
