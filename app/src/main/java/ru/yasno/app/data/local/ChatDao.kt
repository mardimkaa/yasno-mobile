package ru.yasno.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_summaries WHERE userId = :userId ORDER BY lastMessageAt DESC, cachedAt DESC, title ASC")
    suspend fun getSummaries(userId: String): List<ChatSummaryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSummaries(summaries: List<ChatSummaryEntity>)

    @Query("DELETE FROM chat_summaries WHERE userId = :userId")
    suspend fun deleteSummaries(userId: String)

    @Transaction
    suspend fun replaceSummaries(
        userId: String,
        summaries: List<ChatSummaryEntity>,
    ) {
        deleteSummaries(userId)
        if (summaries.isNotEmpty()) upsertSummaries(summaries)
    }

    @Query("SELECT * FROM chat_messages WHERE userId = :userId AND chatId = :chatId ORDER BY createdAt ASC, id ASC")
    suspend fun getMessages(
        userId: String,
        chatId: String,
    ): List<ChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessages(messages: List<ChatMessageEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(message: ChatMessageEntity)

    @Query("DELETE FROM chat_messages WHERE userId = :userId AND chatId = :chatId")
    suspend fun deleteMessagesForChat(
        userId: String,
        chatId: String,
    )

    @Query("SELECT * FROM chat_attachments WHERE userId = :userId AND messageId IN (:messageIds) ORDER BY sortOrder ASC")
    suspend fun getAttachments(
        userId: String,
        messageIds: List<String>,
    ): List<ChatAttachmentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAttachments(attachments: List<ChatAttachmentEntity>)

    @Query("DELETE FROM chat_attachments WHERE userId = :userId AND messageId IN (:messageIds)")
    suspend fun deleteAttachmentsForMessages(
        userId: String,
        messageIds: List<String>,
    )

    @Transaction
    suspend fun replaceMessagesForChat(
        userId: String,
        chatId: String,
        messages: List<ChatMessageEntity>,
        attachments: List<ChatAttachmentEntity>,
    ) {
        deleteMessagesForChat(userId, chatId)
        if (messages.isNotEmpty()) upsertMessages(messages)
        if (attachments.isNotEmpty()) upsertAttachments(attachments)
    }

    @Transaction
    suspend fun upsertMessagesWithAttachments(
        userId: String,
        messages: List<ChatMessageEntity>,
        attachments: List<ChatAttachmentEntity>,
    ) {
        val ids = messages.map { it.id }
        if (ids.isNotEmpty()) deleteAttachmentsForMessages(userId, ids)
        if (messages.isNotEmpty()) upsertMessages(messages)
        if (attachments.isNotEmpty()) upsertAttachments(attachments)
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReadState(state: ChatReadStateEntity)

    @Query("SELECT * FROM chat_read_states WHERE userId = :userId AND chatId = :chatId")
    suspend fun getReadState(
        userId: String,
        chatId: String,
    ): ChatReadStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCursor(cursor: ChatEventCursorEntity)

    @Query("SELECT cursor FROM chat_event_cursors WHERE userId = :userId AND scope = :scope")
    suspend fun getCursor(
        userId: String,
        scope: String,
    ): String?
}
