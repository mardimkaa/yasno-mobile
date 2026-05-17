package ru.yasno.app.domain.chat

import kotlinx.coroutines.flow.Flow

interface ChatRepository {
    suspend fun getChats(): Result<List<ChatSummary>>

    suspend fun startDirectChat(peerUserId: String): Result<ChatSummary>

    suspend fun startSnoChat(snoId: String): Result<ChatSummary>

    suspend fun getMessages(
        chatId: String,
        cursor: String? = null,
        limit: Int = 30,
    ): Result<ChatMessagesPage>

    suspend fun getEvents(
        cursor: String? = null,
        limit: Int = 50,
    ): Result<ChatEventsPage>

    fun observeEvents(cursor: String? = null): Flow<ChatEvent>

    suspend fun getUnreadCount(): Result<Long>

    suspend fun getReadState(chatId: String): Result<ChatReadState>

    suspend fun markRead(
        chatId: String,
        lastMessageId: String? = null,
    ): Result<ChatReadState>

    suspend fun sendMessage(
        chatId: String,
        draft: SendChatMessageDraft,
    ): Result<ChatMessage>

    suspend fun updateMessage(
        chatId: String,
        messageId: String,
        body: String,
        expectedVersion: Int,
    ): Result<ChatMessage>

    suspend fun deleteMessage(
        chatId: String,
        messageId: String,
        expectedVersion: Int,
    ): Result<Unit>

    suspend fun reportMessage(
        messageId: String,
        reason: String = "OTHER",
        comment: String = "",
    ): Result<Unit>
}
