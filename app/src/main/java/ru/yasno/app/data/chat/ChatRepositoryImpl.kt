package ru.yasno.app.data.chat

import com.squareup.moshi.Moshi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.isActive
import retrofit2.HttpException
import retrofit2.Response
import ru.yasno.app.core.common.toReadableRepositoryError
import ru.yasno.app.data.local.ChatDao
import ru.yasno.app.data.local.ChatEventCursorEntity
import ru.yasno.app.data.local.toEntity
import ru.yasno.app.data.local.toModel
import ru.yasno.app.data.remote.CreateDirectChatRequest
import ru.yasno.app.data.remote.MarkChatReadRequest
import ru.yasno.app.data.remote.ModerationActionRequest
import ru.yasno.app.data.remote.SendChatMessageRequest
import ru.yasno.app.data.remote.ServerAssetUrlResolver
import ru.yasno.app.data.remote.UpdateChatMessageRequest
import ru.yasno.app.data.remote.YasnoApi
import ru.yasno.app.data.remote.toChatEvent
import ru.yasno.app.data.remote.toChatEventsPage
import ru.yasno.app.data.remote.toChatMessage
import ru.yasno.app.data.remote.toChatMessagesPage
import ru.yasno.app.data.remote.toChatReadState
import ru.yasno.app.data.remote.toChatSummary
import ru.yasno.app.data.remote.toConflictAwareRepositoryError
import ru.yasno.app.data.shared.SessionStateStore
import ru.yasno.app.data.upload.SmartImageUploader
import ru.yasno.app.data.upload.UploadScope
import ru.yasno.app.domain.chat.ChatEvent
import ru.yasno.app.domain.chat.ChatEventsPage
import ru.yasno.app.domain.chat.ChatMessage
import ru.yasno.app.domain.chat.ChatMessagesPage
import ru.yasno.app.domain.chat.ChatReadState
import ru.yasno.app.domain.chat.ChatRepository
import ru.yasno.app.domain.chat.ChatSummary
import ru.yasno.app.domain.chat.SendChatMessageDraft
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

private const val CHAT_EVENT_CURSOR_SCOPE = "global"
private const val CHAT_POLL_INTERVAL_MS = 5_000L

@Singleton
class ChatRepositoryImpl
    @Inject
    constructor(
        private val api: YasnoApi,
        private val chatDao: ChatDao,
        private val imageUploader: SmartImageUploader,
        private val realtimeClient: ChatRealtimeClient,
        private val sessionStateStore: SessionStateStore,
        private val moshi: Moshi,
    ) : ChatRepository {
        private val assetUrlResolver = ServerAssetUrlResolver()

        override suspend fun getChats(): Result<List<ChatSummary>> {
            sessionStateStore.ensureLoaded()
            val userId = sessionStateStore.currentUserIdOrAnonymous()
            val cached = readCachedChats(userId)
            return safeCall {
                api.getChats()
                    .map { it.toChatSummary() }
                    .also { chats -> chatDao.replaceSummaries(userId, chats.map { it.toEntity(userId) }) }
            }.recoverWithCache(cached)
        }

        override suspend fun startDirectChat(peerUserId: String): Result<ChatSummary> {
            sessionStateStore.ensureLoaded()
            val userId = sessionStateStore.currentUserIdOrAnonymous()
            return safeCall {
                api.createDirectChat(CreateDirectChatRequest(peerUserId))
                    .toChatSummary()
                    .also { summary ->
                        chatDao.upsertSummaries(listOf(summary.toEntity(userId)))
                    }
            }
        }

        override suspend fun startSnoChat(snoId: String): Result<ChatSummary> {
            sessionStateStore.ensureLoaded()
            val userId = sessionStateStore.currentUserIdOrAnonymous()
            return safeCall {
                api.createSnoContactChat(snoId)
                    .toChatSummary()
                    .also { summary ->
                        chatDao.upsertSummaries(listOf(summary.toEntity(userId)))
                    }
            }
        }

        override suspend fun getMessages(
            chatId: String,
            cursor: String?,
            limit: Int,
        ): Result<ChatMessagesPage> {
            sessionStateStore.ensureLoaded()
            val userId = sessionStateStore.currentUserIdOrAnonymous()
            val cached = readCachedMessages(userId, chatId)
            return safeCall {
                api.getChatMessages(chatId = chatId, cursor = cursor, limit = limit)
                    .toChatMessagesPage()
                    .also { page ->
                        val messages = page.items.map { it.toEntity(userId) }
                        val attachments =
                            page.items.flatMap { message ->
                                message.attachments.map { it.toEntity(userId, message.id) }
                            }
                        if (cursor == null) {
                            chatDao.replaceMessagesForChat(userId, chatId, messages.asReversed(), attachments)
                        } else {
                            chatDao.upsertMessagesWithAttachments(userId, messages, attachments)
                        }
                    }
            }.fold(
                onSuccess = { Result.success(it) },
                onFailure = { error ->
                    if (cursor == null && cached.isNotEmpty()) {
                        Result.success(ChatMessagesPage(items = cached, hasMore = false))
                    } else {
                        Result.failure(error)
                    }
                },
            )
        }

        override suspend fun getEvents(
            cursor: String?,
            limit: Int,
        ): Result<ChatEventsPage> {
            sessionStateStore.ensureLoaded()
            val userId = sessionStateStore.currentUserIdOrAnonymous()
            val effectiveCursor = cursor ?: chatDao.getCursor(userId, CHAT_EVENT_CURSOR_SCOPE)
            return safeCall {
                api.getChatEvents(cursor = effectiveCursor, limit = limit)
                    .toChatEventsPage()
                    .also { page ->
                        page.items.forEach { cacheEvent(userId, it) }
                        page.nextCursor?.let { next -> saveCursor(userId, next) }
                    }
            }
        }

        override fun observeEvents(cursor: String?): Flow<ChatEvent> =
            flow {
                sessionStateStore.ensureLoaded()
                val userId = sessionStateStore.currentUserIdOrAnonymous()
                val effectiveCursor = cursor ?: chatDao.getCursor(userId, CHAT_EVENT_CURSOR_SCOPE)
                realtimeClient.observe(effectiveCursor)
                    .map { it.toChatEvent() }
                    .onEach { event ->
                        cacheEvent(userId, event)
                        event.cursor.takeIf { it.isNotBlank() }?.let { saveCursor(userId, it) }
                    }
                    .collect { emit(it) }
            }.catch { error ->
                Timber.w(error, "Chat WebSocket failed, switching to polling")
                pollEvents(cursor).collect { emit(it) }
            }

        override suspend fun getUnreadCount(): Result<Long> {
            sessionStateStore.ensureLoaded()
            return safeCall { api.getUnreadChatCount().count }
        }

        override suspend fun getReadState(chatId: String): Result<ChatReadState> {
            sessionStateStore.ensureLoaded()
            val userId = sessionStateStore.currentUserIdOrAnonymous()
            return safeCall {
                api.getChatReadState(chatId).toChatReadState()
                    .also { chatDao.upsertReadState(it.toEntity(userId)) }
            }.fold(
                onSuccess = { Result.success(it) },
                onFailure = { error ->
                    chatDao.getReadState(userId, chatId)?.toModel()?.let { Result.success(it) }
                        ?: Result.failure(error)
                },
            )
        }

        override suspend fun markRead(
            chatId: String,
            lastMessageId: String?,
        ): Result<ChatReadState> {
            sessionStateStore.ensureLoaded()
            val userId = sessionStateStore.currentUserIdOrAnonymous()
            return safeCall {
                api.markChatRead(chatId, MarkChatReadRequest(lastMessageId)).toChatReadState()
                    .also { chatDao.upsertReadState(it.toEntity(userId)) }
            }
        }

        override suspend fun sendMessage(
            chatId: String,
            draft: SendChatMessageDraft,
        ): Result<ChatMessage> {
            sessionStateStore.ensureLoaded()
            val userId = sessionStateStore.currentUserIdOrAnonymous()
            return safeCall {
                val attachmentUrls =
                    draft.localImageUris.map { localUri ->
                        assetUrlResolver.toPortableUploadReference(
                            imageUploader.upload(localUri, UploadScope.ChatMedia).url,
                        )
                    }
                api.sendChatMessage(
                    chatId = chatId,
                    body =
                        SendChatMessageRequest(
                            body = draft.body.takeIf { it.isNotBlank() },
                            attachmentUrls = attachmentUrls,
                            clientMessageId = draft.clientMessageId,
                        ),
                ).toChatMessage().also { cacheMessage(userId, it) }
            }
        }

        override suspend fun updateMessage(
            chatId: String,
            messageId: String,
            body: String,
            expectedVersion: Int,
        ): Result<ChatMessage> {
            sessionStateStore.ensureLoaded()
            val userId = sessionStateStore.currentUserIdOrAnonymous()
            return safeCall {
                api.updateChatMessage(chatId, messageId, UpdateChatMessageRequest(body, expectedVersion))
                    .toChatMessage()
                    .also { cacheMessage(userId, it) }
            }
        }

        override suspend fun deleteMessage(
            chatId: String,
            messageId: String,
            expectedVersion: Int,
        ): Result<Unit> {
            sessionStateStore.ensureLoaded()
            return safeCall {
                api.deleteChatMessage(chatId, messageId, expectedVersion).requireSuccessful()
            }
        }

        override suspend fun reportMessage(
            messageId: String,
            reason: String,
            comment: String,
        ): Result<Unit> {
            sessionStateStore.ensureLoaded()
            return safeCall {
                api.reportTarget(
                    targetType = "chat_message",
                    targetId = messageId,
                    body = ModerationActionRequest(reason = reason, comment = comment.takeIf { it.isNotBlank() }),
                )
                Unit
            }
        }

        private fun pollEvents(cursor: String?): Flow<ChatEvent> =
            flow {
                sessionStateStore.ensureLoaded()
                val userId = sessionStateStore.currentUserIdOrAnonymous()
                var nextCursor = cursor ?: chatDao.getCursor(userId, CHAT_EVENT_CURSOR_SCOPE)
                while (currentCoroutineContext().isActive) {
                    getEvents(nextCursor)
                        .onSuccess { page ->
                            page.items.forEach { emit(it) }
                            nextCursor = page.nextCursor ?: nextCursor
                        }
                    delay(CHAT_POLL_INTERVAL_MS)
                }
            }

        private suspend fun readCachedChats(userId: String): List<ChatSummary> =
            runCatching { chatDao.getSummaries(userId).map { it.toModel() } }.getOrDefault(emptyList())

        private suspend fun readCachedMessages(
            userId: String,
            chatId: String,
        ): List<ChatMessage> =
            runCatching {
                val messages = chatDao.getMessages(userId, chatId)
                val attachments =
                    messages
                        .map { it.id }
                        .takeIf { it.isNotEmpty() }
                        ?.let { ids -> chatDao.getAttachments(userId, ids).groupBy { it.messageId } }
                        .orEmpty()
                messages.map { message ->
                    message.toModel(attachments[message.id].orEmpty().map { it.toModel() })
                }
            }.getOrDefault(emptyList())

        private suspend fun cacheMessage(
            userId: String,
            message: ChatMessage,
        ) {
            chatDao.upsertMessagesWithAttachments(
                userId = userId,
                messages = listOf(message.toEntity(userId)),
                attachments = message.attachments.map { it.toEntity(userId, message.id) },
            )
        }

        private suspend fun cacheEvent(
            userId: String,
            event: ChatEvent,
        ) {
            event.message?.let { cacheMessage(userId, it) }
            event.readState?.let { chatDao.upsertReadState(it.toEntity(userId)) }
        }

        private suspend fun saveCursor(
            userId: String,
            cursor: String,
        ) {
            if (cursor.isNotBlank()) {
                chatDao.upsertCursor(ChatEventCursorEntity(userId, CHAT_EVENT_CURSOR_SCOPE, cursor))
            }
        }

        private suspend fun <T> safeCall(block: suspend () -> T): Result<T> {
            sessionStateStore.ensureLoaded()
            return runCatching { block() }.fold(
                onSuccess = { Result.success(it) },
                onFailure = { Result.failure(it.toConflictAwareRepositoryError(moshi)) },
            )
        }
    }

private fun Response<Unit>.requireSuccessful() {
    if (!isSuccessful) throw HttpException(this)
}

private fun <T> Result<T>.recoverWithCache(cached: T): Result<T> =
    fold(
        onSuccess = { Result.success(it) },
        onFailure = { error ->
            val emptyCache =
                when (cached) {
                    is Collection<*> -> cached.isEmpty()
                    else -> false
                }
            if (!emptyCache) Result.success(cached) else Result.failure(error.toReadableRepositoryError())
        },
    )
