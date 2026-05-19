package ru.yasno.app.ui.screen.messages

import androidx.lifecycle.SavedStateHandle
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
import ru.yasno.app.data.shared.AvatarUpdate
import ru.yasno.app.data.shared.AvatarUpdateBus
import ru.yasno.app.domain.chat.CHAT_TYPE_DIRECT
import ru.yasno.app.domain.chat.CHAT_TYPE_SNO
import ru.yasno.app.domain.chat.CHAT_TYPE_SNO_CONTACT
import ru.yasno.app.domain.chat.ChatSummary
import ru.yasno.app.domain.chat.LoadChatsUseCase
import ru.yasno.app.domain.chat.StartDirectChatUseCase
import timber.log.Timber
import javax.inject.Inject

sealed interface MessagesUiEffect {
    data class OpenChat(val chatId: String) : MessagesUiEffect

    data class ShowMessage(val message: String) : MessagesUiEffect
}

@HiltViewModel
class MessagesViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val loadChatsUseCase: LoadChatsUseCase,
        private val startDirectChatUseCase: StartDirectChatUseCase,
        private val avatarUpdateBus: AvatarUpdateBus = AvatarUpdateBus(),
    ) : ViewModel() {
        private val initialPeerUserId: String = savedStateHandle["peerUserId"] ?: ""

        private val _uiState = MutableStateFlow(MessagesUiState())
        val uiState: StateFlow<MessagesUiState> = _uiState.asStateFlow()

        private val _effects = MutableSharedFlow<MessagesUiEffect>()
        val effects: SharedFlow<MessagesUiEffect> = _effects.asSharedFlow()

        private var didAutoOpenSingleChat = false

        init {
            observeAvatarUpdates()
            if (initialPeerUserId.isNotBlank()) {
                startDirectChat(initialPeerUserId)
            } else {
                load()
            }
        }

        private fun observeAvatarUpdates() {
            viewModelScope.launch {
                avatarUpdateBus.events.collect { update ->
                    _uiState.update { state ->
                        when (update) {
                            is AvatarUpdate.User ->
                                state.copy(
                                    chats =
                                        state.chats.map { chat ->
                                            if (chat.peerUserId == update.userId) {
                                                chat.copy(peerAvatarUrl = update.avatarUrl)
                                            } else {
                                                chat
                                            }
                                        },
                                )
                            is AvatarUpdate.Sno ->
                                state.copy(
                                    chats =
                                        state.chats.map { chat ->
                                            if (chat.snoId == update.snoId) {
                                                chat.copy(peerAvatarUrl = update.avatarUrl)
                                            } else {
                                                chat
                                            }
                                        },
                                )
                        }
                    }
                }
            }
        }

        fun load() {
            viewModelScope.launch {
                Timber.d("Messages: load chats")
                _uiState.update {
                    it.copy(
                        isLoading = true,
                        error = null,
                        isStartingDirectChat = false,
                        directChatError = null,
                        targetPeerUserId = null,
                    )
                }
                loadChatsUseCase()
                    .onSuccess { chats ->
                        Timber.d("Messages: loaded chats count=%d", chats.size)
                        _uiState.update { it.copy(isLoading = false, chats = chats, error = null) }
                        if (chats.size == 1 && !didAutoOpenSingleChat) {
                            didAutoOpenSingleChat = true
                            _effects.emit(MessagesUiEffect.OpenChat(chats.first().id))
                        }
                    }
                    .onFailure { error ->
                        Timber.w(error, "Messages: load chats failed")
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                error = error.message ?: "Не удалось загрузить чаты",
                            )
                        }
                    }
            }
        }

        fun startDirectChat(peerUserId: String) {
            val normalizedPeerUserId = peerUserId.trim()
            viewModelScope.launch {
                Timber.d("Messages: start direct chat peerUserId=%s", normalizedPeerUserId)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = null,
                        isStartingDirectChat = true,
                        directChatError = null,
                        targetPeerUserId = normalizedPeerUserId,
                    )
                }
                startDirectChatUseCase(normalizedPeerUserId)
                    .onSuccess { chat ->
                        Timber.d("Messages: direct chat ready chatId=%s peerUserId=%s", chat.id, normalizedPeerUserId)
                        didAutoOpenSingleChat = true
                        _uiState.update { current ->
                            current.copy(
                                isLoading = false,
                                isStartingDirectChat = false,
                                chats = (listOf(chat) + current.chats).distinctBy { it.id },
                                error = null,
                                directChatError = null,
                            )
                        }
                        _effects.emit(MessagesUiEffect.OpenChat(chat.id))
                    }
                    .onFailure { error ->
                        Timber.w(error, "Messages: direct chat failed peerUserId=%s", normalizedPeerUserId)
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                error = null,
                                isStartingDirectChat = false,
                                directChatError = error.message ?: "Не удалось открыть чат",
                                targetPeerUserId = normalizedPeerUserId,
                            )
                        }
                    }
            }
        }

        fun retryStartDirectChat() {
            val peerUserId = _uiState.value.targetPeerUserId?.takeIf { it.isNotBlank() } ?: initialPeerUserId
            if (peerUserId.isNotBlank()) {
                startDirectChat(peerUserId)
            } else {
                load()
            }
        }

        fun setFilter(filter: MessagesFilter) {
            _uiState.update { it.copy(activeFilter = filter) }
        }

        fun refresh() {
            didAutoOpenSingleChat = false
            load()
        }
    }

enum class MessagesFilter { ALL, PERSONAL, SNO }

data class MessagesUiState(
    val isLoading: Boolean = false,
    val error: String? = null,
    val isStartingDirectChat: Boolean = false,
    val directChatError: String? = null,
    val targetPeerUserId: String? = null,
    val chats: List<ChatSummary> = emptyList(),
    val activeFilter: MessagesFilter = MessagesFilter.ALL,
) {
    val filteredChats: List<ChatSummary>
        get() = when (activeFilter) {
            MessagesFilter.ALL -> chats
            MessagesFilter.PERSONAL -> chats.filter { it.chatType == CHAT_TYPE_DIRECT }
            MessagesFilter.SNO -> chats.filter { it.chatType == CHAT_TYPE_SNO || it.chatType == CHAT_TYPE_SNO_CONTACT }
        }
}
