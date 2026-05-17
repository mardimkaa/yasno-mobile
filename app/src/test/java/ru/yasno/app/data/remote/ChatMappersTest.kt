package ru.yasno.app.data.remote

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ChatMappersTest {
    @Test
    fun chatSummaryResponse_mapsToDomain() {
        val summary =
            ChatSummaryResponse(
                id = "chat-1",
                snoId = "sno-1",
                snoName = "AI Club",
                title = "AI Club",
                lastMessagePreview = "Привет",
                lastMessageAt = "2026-04-21T18:00:00Z",
                unreadCount = 2,
                lastReadAt = "2026-04-21T17:00:00Z",
                participantsCount = 7,
                canRead = true,
                canWrite = false,
            ).toChatSummary()

        assertThat(summary.id).isEqualTo("chat-1")
        assertThat(summary.snoName).isEqualTo("AI Club")
        assertThat(summary.lastMessagePreview).isEqualTo("Привет")
        assertThat(summary.unreadCount).isEqualTo(2)
        assertThat(summary.lastReadAt).isEqualTo("2026-04-21T17:00:00Z")
        assertThat(summary.participantsCount).isEqualTo(7)
        assertThat(summary.canWrite).isFalse()
    }

    @Test
    fun chatMessageResponse_mapsToDomain() {
        val message =
            ChatMessageResponse(
                id = "message-1",
                chatId = "chat-1",
                authorUserId = "user-1",
                authorName = "Иван Петров",
                body = "Привет",
                attachments =
                    listOf(
                        ChatAttachmentResponse(
                            id = "att-1",
                            url = "/uploads/chat/image.webp",
                            mimeType = "image/webp",
                            width = 640,
                            height = 480,
                            sortOrder = 0,
                        ),
                    ),
                version = 3,
                createdAt = "2026-04-21T18:00:00Z",
                updatedAt = "2026-04-21T18:01:00Z",
                visibility = "VISIBLE",
                canEdit = true,
                canDelete = true,
                canReport = false,
                readByCount = 4,
                isMine = true,
            ).toChatMessage()

        assertThat(message.id).isEqualTo("message-1")
        assertThat(message.authorName).isEqualTo("Иван Петров")
        assertThat(message.body).isEqualTo("Привет")
        assertThat(message.attachments).hasSize(1)
        assertThat(message.attachments.first().mimeType).isEqualTo("image/webp")
        assertThat(message.version).isEqualTo(3)
        assertThat(message.updatedAt).isEqualTo("2026-04-21T18:01:00Z")
        assertThat(message.canEdit).isTrue()
        assertThat(message.readByCount).isEqualTo(4)
        assertThat(message.isMine).isTrue()
    }

    @Test
    fun chatEventResponse_mapsToDomain() {
        val event =
            ChatEventResponse(
                id = "event-1",
                chatId = "chat-1",
                type = "MESSAGE_CREATED",
                actorUserId = "user-1",
                messageId = "message-1",
                message =
                    ChatMessageResponse(
                        id = "message-1",
                        chatId = "chat-1",
                        authorUserId = "user-1",
                        body = "Новое сообщение",
                        createdAt = "2026-04-21T18:00:00Z",
                    ),
                payload = mapOf("kind" to "chat"),
                createdAt = "2026-04-21T18:00:01Z",
                cursor = "cursor-event-1",
            ).toChatEvent()

        assertThat(event.id).isEqualTo("event-1")
        assertThat(event.chatId).isEqualTo("chat-1")
        assertThat(event.message?.id).isEqualTo("message-1")
        assertThat(event.payload["kind"]).isEqualTo("chat")
        assertThat(event.cursor).isEqualTo("cursor-event-1")
    }
}
