package ru.yasno.app.core.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.yasno.app.domain.chat.LoadChatUnreadCountUseCase
import javax.inject.Inject

@HiltViewModel
class ChatBadgeViewModel
    @Inject
    constructor(
        private val loadChatUnreadCountUseCase: LoadChatUnreadCountUseCase,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(ChatBadgeUiState())
        val uiState: StateFlow<ChatBadgeUiState> = _uiState.asStateFlow()

        fun refresh() {
            viewModelScope.launch {
                loadChatUnreadCountUseCase()
                    .onSuccess { count -> _uiState.update { it.copy(unreadCount = count.coerceAtLeast(0)) } }
            }
        }

        fun clear() {
            _uiState.update { it.copy(unreadCount = 0) }
        }
    }

data class ChatBadgeUiState(
    val unreadCount: Long = 0,
)
