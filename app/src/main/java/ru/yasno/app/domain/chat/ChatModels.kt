package ru.yasno.app.domain.chat

const val CHAT_TYPE_SNO = "SNO"
const val CHAT_TYPE_DIRECT = "DIRECT"
const val CHAT_TYPE_SNO_CONTACT = "SNO_CONTACT"

data class ChatSummary(
    val id: String,
    val chatType: String = CHAT_TYPE_SNO,
    val snoId: String? = null,
    val snoName: String? = null,
    val title: String,
    val peerUserId: String? = null,
    val peerName: String? = null,
    val peerAvatarUrl: String? = null,
    val lastMessagePreview: String = "",
    val lastMessageAt: String = "",
    val unreadCount: Int = 0,
    val lastReadAt: String = "",
    val participantsCount: Int = 0,
    val canRead: Boolean = true,
    val canWrite: Boolean = true,
)

data class ChatAttachment(
    val id: String,
    val url: String,
    val mimeType: String,
    val width: Int? = null,
    val height: Int? = null,
    val sortOrder: Int = 0,
)

data class ChatMessage(
    val id: String,
    val chatId: String,
    val authorUserId: String,
    val authorName: String = "",
    val body: String,
    val attachments: List<ChatAttachment> = emptyList(),
    val version: Int = 1,
    val createdAt: String,
    val updatedAt: String = createdAt,
    val visibility: String = CHAT_VISIBILITY_VISIBLE,
    val deletedAt: String = "",
    val canEdit: Boolean = false,
    val canDelete: Boolean = false,
    val canReport: Boolean = false,
    val readByCount: Int = 0,
    val isMine: Boolean = false,
)

data class ChatMessagesPage(
    val items: List<ChatMessage>,
    val nextCursor: String? = null,
    val hasMore: Boolean = false,
)

data class ChatReadState(
    val chatId: String,
    val userId: String,
    val lastReadMessageId: String = "",
    val lastReadAt: String = "",
)

data class ChatEvent(
    val id: String,
    val chatId: String,
    val type: String,
    val actorUserId: String,
    val messageId: String = "",
    val message: ChatMessage? = null,
    val readState: ChatReadState? = null,
    val payload: Map<String, String> = emptyMap(),
    val createdAt: String,
    val cursor: String = "",
)

data class ChatEventsPage(
    val items: List<ChatEvent>,
    val nextCursor: String? = null,
    val hasMore: Boolean = false,
)

data class SendChatMessageDraft(
    val body: String = "",
    val localImageUris: List<String> = emptyList(),
    val clientMessageId: String,
)

const val CHAT_VISIBILITY_VISIBLE = "VISIBLE"
const val CHAT_VISIBILITY_HIDDEN = "HIDDEN"
const val CHAT_VISIBILITY_DELETED = "DELETED"

const val CHAT_EVENT_MESSAGE_CREATED = "MESSAGE_CREATED"
const val CHAT_EVENT_MESSAGE_UPDATED = "MESSAGE_UPDATED"
const val CHAT_EVENT_MESSAGE_DELETED = "MESSAGE_DELETED"
const val CHAT_EVENT_READ = "READ"
