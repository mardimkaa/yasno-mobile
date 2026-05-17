package ru.yasno.app.domain.chat

import java.util.UUID
import javax.inject.Inject

private const val CHAT_MESSAGE_MAX_LENGTH = 4000
private const val CHAT_MAX_ATTACHMENTS = 5

class LoadChatsUseCase
    @Inject
    constructor(
        private val chatRepository: ChatRepository,
    ) {
        suspend operator fun invoke(): Result<List<ChatSummary>> = chatRepository.getChats()
    }

class StartDirectChatUseCase
    @Inject
    constructor(
        private val chatRepository: ChatRepository,
    ) {
        suspend operator fun invoke(peerUserId: String): Result<ChatSummary> {
            val normalizedPeerId = peerUserId.trim()
            if (normalizedPeerId.isBlank()) {
                return Result.failure(IllegalArgumentException("Пользователь не найден"))
            }
            return chatRepository.startDirectChat(normalizedPeerId)
        }
    }

class StartSnoChatUseCase
    @Inject
    constructor(
        private val chatRepository: ChatRepository,
    ) {
        suspend operator fun invoke(snoId: String): Result<ChatSummary> {
            val normalizedSnoId = snoId.trim()
            if (normalizedSnoId.isBlank()) {
                return Result.failure(IllegalArgumentException("СНО не найдено"))
            }
            return chatRepository.startSnoChat(normalizedSnoId)
        }
    }

class LoadChatMessagesUseCase
    @Inject
    constructor(
        private val chatRepository: ChatRepository,
    ) {
        suspend operator fun invoke(
            chatId: String,
            cursor: String? = null,
            limit: Int = 30,
        ): Result<ChatMessagesPage> = chatRepository.getMessages(chatId, cursor, limit)
    }

class SendChatMessageUseCase
    @Inject
    constructor(
        private val chatRepository: ChatRepository,
    ) {
        suspend operator fun invoke(
            chatId: String,
            body: String,
            localImageUris: List<String> = emptyList(),
            clientMessageId: String = UUID.randomUUID().toString(),
        ): Result<ChatMessage> {
            val trimmed = body.trim()
            if (trimmed.isBlank() && localImageUris.isEmpty()) {
                return Result.failure(IllegalArgumentException("Введите сообщение или добавьте изображение"))
            }
            if (trimmed.length > CHAT_MESSAGE_MAX_LENGTH) {
                return Result.failure(IllegalArgumentException("Сообщение не должно превышать 4000 символов"))
            }
            if (localImageUris.size > CHAT_MAX_ATTACHMENTS) {
                return Result.failure(IllegalArgumentException("Можно прикрепить до 5 изображений"))
            }
            return chatRepository.sendMessage(
                chatId = chatId,
                draft =
                    SendChatMessageDraft(
                        body = trimmed,
                        localImageUris = localImageUris,
                        clientMessageId = clientMessageId,
                    ),
            )
        }
    }

class ObserveChatEventsUseCase
    @Inject
    constructor(
        private val chatRepository: ChatRepository,
    ) {
        operator fun invoke(cursor: String? = null) = chatRepository.observeEvents(cursor)
    }

class LoadChatEventsUseCase
    @Inject
    constructor(
        private val chatRepository: ChatRepository,
    ) {
        suspend operator fun invoke(
            cursor: String? = null,
            limit: Int = 50,
        ): Result<ChatEventsPage> = chatRepository.getEvents(cursor, limit)
    }

class LoadChatUnreadCountUseCase
    @Inject
    constructor(
        private val chatRepository: ChatRepository,
    ) {
        suspend operator fun invoke(): Result<Long> = chatRepository.getUnreadCount()
    }

class MarkChatReadUseCase
    @Inject
    constructor(
        private val chatRepository: ChatRepository,
    ) {
        suspend operator fun invoke(
            chatId: String,
            lastMessageId: String? = null,
        ): Result<ChatReadState> = chatRepository.markRead(chatId, lastMessageId)
    }

class UpdateChatMessageUseCase
    @Inject
    constructor(
        private val chatRepository: ChatRepository,
    ) {
        suspend operator fun invoke(
            chatId: String,
            messageId: String,
            body: String,
            expectedVersion: Int,
        ): Result<ChatMessage> {
            val trimmed = body.trim()
            if (trimmed.isBlank()) return Result.failure(IllegalArgumentException("Введите сообщение"))
            if (trimmed.length > CHAT_MESSAGE_MAX_LENGTH) {
                return Result.failure(IllegalArgumentException("Сообщение не должно превышать 4000 символов"))
            }
            return chatRepository.updateMessage(chatId, messageId, trimmed, expectedVersion)
        }
    }

class DeleteChatMessageUseCase
    @Inject
    constructor(
        private val chatRepository: ChatRepository,
    ) {
        suspend operator fun invoke(
            chatId: String,
            messageId: String,
            expectedVersion: Int,
        ): Result<Unit> = chatRepository.deleteMessage(chatId, messageId, expectedVersion)
    }

class ReportChatMessageUseCase
    @Inject
    constructor(
        private val chatRepository: ChatRepository,
    ) {
        suspend operator fun invoke(
            messageId: String,
            reason: String = "OTHER",
            comment: String = "",
        ): Result<Unit> = chatRepository.reportMessage(messageId, reason, comment)
    }
