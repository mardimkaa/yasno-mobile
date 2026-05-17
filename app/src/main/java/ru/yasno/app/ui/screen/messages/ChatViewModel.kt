package ru.yasno.app.ui.screen.messages

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.yasno.app.domain.chat.CHAT_EVENT_MESSAGE_CREATED
import ru.yasno.app.domain.chat.CHAT_EVENT_MESSAGE_DELETED
import ru.yasno.app.domain.chat.CHAT_EVENT_MESSAGE_UPDATED
import ru.yasno.app.domain.chat.CHAT_VISIBILITY_DELETED
import ru.yasno.app.domain.chat.ChatEvent
import ru.yasno.app.domain.chat.ChatMessage
import ru.yasno.app.domain.chat.ChatSummary
import ru.yasno.app.domain.chat.DeleteChatMessageUseCase
import ru.yasno.app.domain.chat.LoadChatMessagesUseCase
import ru.yasno.app.domain.chat.LoadChatsUseCase
import ru.yasno.app.domain.chat.MarkChatReadUseCase
import ru.yasno.app.domain.chat.ObserveChatEventsUseCase
import ru.yasno.app.domain.chat.ReportChatMessageUseCase
import ru.yasno.app.domain.chat.SendChatMessageUseCase
import ru.yasno.app.domain.chat.UpdateChatMessageUseCase
import java.time.Instant
import java.util.UUID
import javax.inject.Inject

sealed interface ChatUiEffect {
    data class ShowMessage(val message: String) : ChatUiEffect
}

@HiltViewModel
class ChatViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val loadChatMessagesUseCase: LoadChatMessagesUseCase,
        private val loadChatsUseCase: LoadChatsUseCase,
        private val sendChatMessageUseCase: SendChatMessageUseCase,
        private val observeChatEventsUseCase: ObserveChatEventsUseCase,
        private val markChatReadUseCase: MarkChatReadUseCase,
        private val updateChatMessageUseCase: UpdateChatMessageUseCase,
        private val deleteChatMessageUseCase: DeleteChatMessageUseCase,
        private val reportChatMessageUseCase: ReportChatMessageUseCase,
    ) : ViewModel() {
        private val chatId: String = savedStateHandle["chatId"] ?: ""
        private var eventsJob: Job? = null

        private val _uiState = MutableStateFlow(ChatUiState(chatId = chatId))
        val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

        private val _effects = MutableSharedFlow<ChatUiEffect>()
        val effects: SharedFlow<ChatUiEffect> = _effects.asSharedFlow()

        init {
            loadSummary()
            loadInitial()
            observeEvents()
        }

        private fun loadSummary() {
            if (chatId.isBlank()) return
            viewModelScope.launch {
                loadChatsUseCase()
                    .onSuccess { chats ->
                        chats.firstOrNull { it.id == chatId }?.let { summary ->
                            _uiState.update { it.copy(chatSummary = summary) }
                        }
                    }
            }
        }

        fun loadInitial() {
            if (chatId.isBlank()) {
                _uiState.update { it.copy(error = "Чат не найден") }
                return
            }
            viewModelScope.launch {
                _uiState.update { it.copy(isLoading = true, error = null, paginationError = null) }
                loadChatMessagesUseCase(chatId = chatId)
                    .onSuccess { page ->
                        val orderedMessages = page.items.asReversed()
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                messages = orderedMessages,
                                nextCursor = page.nextCursor,
                                hasMore = page.hasMore,
                                error = null,
                                accessMessage = null,
                            )
                        }
                        markRead(orderedMessages.lastOrNull()?.id)
                    }
                    .onFailure { error ->
                        val isRevoked = error.isAccessRevoked()
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                error = if (isRevoked) null else error.message ?: "Не удалось загрузить сообщения",
                                isReadOnly = isRevoked,
                                accessMessage = if (isRevoked) "Доступ к чату отозван" else it.accessMessage,
                            )
                        }
                    }
            }
        }

        fun loadMore() {
            val state = _uiState.value
            val cursor = state.nextCursor ?: return
            if (!state.hasMore || state.isLoadingMore || state.isLoading) return
            viewModelScope.launch {
                _uiState.update { it.copy(isLoadingMore = true, paginationError = null) }
                loadChatMessagesUseCase(chatId = chatId, cursor = cursor)
                    .onSuccess { page ->
                        _uiState.update { current ->
                            val knownIds = current.messages.map { it.id }.toSet()
                            val older =
                                page.items
                                    .asReversed()
                                    .filterNot { it.id in knownIds }
                            current.copy(
                                isLoadingMore = false,
                                messages = older + current.messages,
                                nextCursor = page.nextCursor,
                                hasMore = page.hasMore,
                            )
                        }
                    }
                    .onFailure { error ->
                        _uiState.update {
                            it.copy(
                                isLoadingMore = false,
                                paginationError = error.message ?: "Не удалось загрузить историю",
                            )
                        }
                    }
            }
        }

        fun onDraftChange(value: String) {
            _uiState.update { it.copy(draft = value, pendingClientMessageId = null) }
        }

        fun onAddImages(values: List<String>) {
            if (values.isEmpty()) return
            val current = _uiState.value.pendingImageUris
            val next = (current + values).distinct()
            if (next.size > MAX_PENDING_IMAGES) {
                viewModelScope.launch {
                    _effects.emit(ChatUiEffect.ShowMessage("Можно прикрепить до 5 изображений"))
                }
            }
            _uiState.update { it.copy(pendingImageUris = next.take(MAX_PENDING_IMAGES), pendingClientMessageId = null) }
        }

        fun onRemoveImage(value: String) {
            _uiState.update { it.copy(pendingImageUris = it.pendingImageUris - value, pendingClientMessageId = null) }
        }

        fun send() {
            val state = _uiState.value
            val body = state.draft
            val pendingImageUris = state.pendingImageUris
            val clientMessageId = state.pendingClientMessageId ?: UUID.randomUUID().toString()
            if (state.isSending || state.isReadOnly) return
            viewModelScope.launch {
                _uiState.update { it.copy(isSending = true, pendingClientMessageId = clientMessageId) }
                sendChatMessageUseCase(chatId, body, pendingImageUris, clientMessageId)
                    .onSuccess { message ->
                        _uiState.update { current ->
                            current.copy(
                                isSending = false,
                                draft = "",
                                pendingImageUris = emptyList(),
                                pendingClientMessageId = null,
                                messages = current.messages.upsert(message),
                            )
                        }
                        markRead(message.id)
                    }
                    .onFailure { error ->
                        val isRevoked = error.isAccessRevoked()
                        _uiState.update { it.copy(isSending = false) }
                        if (isRevoked) {
                            _uiState.update {
                                it.copy(
                                    isReadOnly = true,
                                    accessMessage = "Доступ к чату отозван",
                                )
                            }
                        }
                        _effects.emit(ChatUiEffect.ShowMessage(error.message ?: "Не удалось отправить сообщение"))
                    }
            }
        }

        fun updateMessage(
            messageId: String,
            body: String,
            expectedVersion: Int,
        ) {
            if (_uiState.value.isReadOnly) return
            viewModelScope.launch {
                updateChatMessageUseCase(chatId, messageId, body, expectedVersion)
                    .onSuccess { updated ->
                        _uiState.update { it.copy(messages = it.messages.upsert(updated)) }
                        _effects.emit(ChatUiEffect.ShowMessage("Сообщение обновлено"))
                    }
                    .onFailure { error ->
                        if (error.isAccessRevoked()) {
                            _uiState.update { it.copy(isReadOnly = true, accessMessage = "Доступ к чату отозван") }
                        }
                        _effects.emit(ChatUiEffect.ShowMessage(error.message ?: "Не удалось обновить сообщение"))
                    }
            }
        }

        fun deleteMessage(message: ChatMessage) {
            if (_uiState.value.isReadOnly) return
            viewModelScope.launch {
                deleteChatMessageUseCase(chatId, message.id, message.version)
                    .onSuccess {
                        val deleted =
                            message.copy(
                                body = "",
                                visibility = CHAT_VISIBILITY_DELETED,
                                deletedAt = Instant.now().toString(),
                                canEdit = false,
                                canDelete = false,
                            )
                        _uiState.update { it.copy(messages = it.messages.upsert(deleted)) }
                        _effects.emit(ChatUiEffect.ShowMessage("Сообщение удалено"))
                    }
                    .onFailure { error ->
                        if (error.isAccessRevoked()) {
                            _uiState.update { it.copy(isReadOnly = true, accessMessage = "Доступ к чату отозван") }
                        }
                        _effects.emit(ChatUiEffect.ShowMessage(error.message ?: "Не удалось удалить сообщение"))
                    }
            }
        }

        fun reportMessage(message: ChatMessage) {
            viewModelScope.launch {
                reportChatMessageUseCase(message.id)
                    .onSuccess { _effects.emit(ChatUiEffect.ShowMessage("Жалоба отправлена")) }
                    .onFailure { error -> _effects.emit(ChatUiEffect.ShowMessage(error.message ?: "Не удалось отправить жалобу")) }
            }
        }

        private fun observeEvents() {
            if (chatId.isBlank()) return
            eventsJob?.cancel()
            eventsJob =
                viewModelScope.launch {
                    observeChatEventsUseCase()
                        .onStart { _uiState.update { it.copy(isRealtimeConnected = true) } }
                        .catch { error ->
                            val isRevoked = error.isAccessRevoked()
                            _uiState.update {
                                it.copy(
                                    isRealtimeConnected = false,
                                    isReadOnly = isRevoked || it.isReadOnly,
                                    accessMessage = if (isRevoked) "Доступ к чату отозван" else it.accessMessage,
                                )
                            }
                        }
                        .collect { event ->
                            if (event.chatId == chatId) {
                                applyEvent(event)
                            }
                        }
                }
        }

        private fun applyEvent(event: ChatEvent) {
            when (event.type) {
                CHAT_EVENT_MESSAGE_CREATED,
                CHAT_EVENT_MESSAGE_UPDATED,
                CHAT_EVENT_MESSAGE_DELETED,
                ->
                    event.message?.let { message ->
                        _uiState.update { it.copy(messages = it.messages.upsert(message), isRealtimeConnected = true) }
                        if (event.type == CHAT_EVENT_MESSAGE_CREATED) markRead(message.id)
                    }
            }
        }

        private fun markRead(lastMessageId: String?) {
            if (lastMessageId.isNullOrBlank()) return
            viewModelScope.launch {
                markChatReadUseCase(chatId, lastMessageId)
            }
        }
    }

data class ChatUiState(
    val chatId: String = "",
    val chatSummary: ChatSummary? = null,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isSending: Boolean = false,
    val isReadOnly: Boolean = false,
    val isRealtimeConnected: Boolean = false,
    val error: String? = null,
    val accessMessage: String? = null,
    val paginationError: String? = null,
    val messages: List<ChatMessage> = emptyList(),
    val nextCursor: String? = null,
    val hasMore: Boolean = false,
    val draft: String = "",
    val pendingImageUris: List<String> = emptyList(),
    val pendingClientMessageId: String? = null,
)

private const val MAX_PENDING_IMAGES = 5

private fun List<ChatMessage>.upsert(message: ChatMessage): List<ChatMessage> =
    (filterNot { it.id == message.id } + message)
        .sortedWith(compareBy<ChatMessage> { it.createdAt }.thenBy { it.id })

private fun Throwable.isAccessRevoked(): Boolean = message?.contains("Недостаточно прав", ignoreCase = true) == true
