package ru.yasno.app.core.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.yasno.app.domain.notifications.LoadUnreadNotificationCountUseCase
import javax.inject.Inject

@HiltViewModel
class NotificationBadgeViewModel
    @Inject
    constructor(
        private val loadUnreadNotificationCountUseCase: LoadUnreadNotificationCountUseCase,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(NotificationBadgeUiState())
        val uiState: StateFlow<NotificationBadgeUiState> = _uiState.asStateFlow()

        fun refresh() {
            viewModelScope.launch {
                loadUnreadNotificationCountUseCase()
                    .onSuccess { count -> _uiState.update { it.copy(unreadCount = count.coerceAtLeast(0)) } }
            }
        }

        fun clear() {
            _uiState.update { it.copy(unreadCount = 0) }
        }
    }

data class NotificationBadgeUiState(
    val unreadCount: Long = 0,
)
