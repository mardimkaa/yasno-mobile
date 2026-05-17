package ru.yasno.app.data.local

import androidx.room.Entity

@Entity(
    tableName = "chat_summaries",
    primaryKeys = ["userId", "id"],
)
data class ChatSummaryEntity(
    val userId: String,
    val id: String,
    val chatType: String,
    val snoId: String?,
    val snoName: String?,
    val title: String,
    val peerUserId: String?,
    val peerName: String?,
    val peerAvatarUrl: String?,
    val lastMessagePreview: String,
    val lastMessageAt: String,
    val unreadCount: Int,
    val lastReadAt: String,
    val participantsCount: Int,
    val canRead: Boolean,
    val canWrite: Boolean,
    val cachedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "chat_messages",
    primaryKeys = ["userId", "id"],
)
data class ChatMessageEntity(
    val userId: String,
    val id: String,
    val chatId: String,
    val authorUserId: String,
    val authorName: String,
    val body: String,
    val version: Int,
    val createdAt: String,
    val updatedAt: String,
    val visibility: String,
    val deletedAt: String,
    val canEdit: Boolean,
    val canDelete: Boolean,
    val canReport: Boolean,
    val readByCount: Int,
    val isMine: Boolean,
    val cachedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "chat_attachments",
    primaryKeys = ["userId", "id"],
)
data class ChatAttachmentEntity(
    val userId: String,
    val id: String,
    val messageId: String,
    val url: String,
    val mimeType: String,
    val width: Int?,
    val height: Int?,
    val sortOrder: Int,
)

@Entity(
    tableName = "chat_read_states",
    primaryKeys = ["userId", "chatId"],
)
data class ChatReadStateEntity(
    val userId: String,
    val chatId: String,
    val serverUserId: String,
    val lastReadMessageId: String,
    val lastReadAt: String,
    val cachedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "chat_event_cursors",
    primaryKeys = ["userId", "scope"],
)
data class ChatEventCursorEntity(
    val userId: String,
    val scope: String,
    val cursor: String,
    val updatedAt: Long = System.currentTimeMillis(),
)
