package ru.yasno.app.data.local

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import ru.yasno.app.data.remote.ServerAssetUrlResolver
import ru.yasno.app.domain.chat.ChatAttachment
import ru.yasno.app.domain.chat.ChatSummary

class ChatCacheMapperTest {
    @Test
    fun chatCacheRoundTrip_rewritesUploadedPeerAvatarToCurrentServerOrigin() {
        val summary =
            ChatSummary(
                id = "chat-1",
                title = "Direct",
                peerAvatarUrl = "http://localhost:8080/uploads/images/avatar.jpg",
            )

        val entity = summary.toEntity(userId = "viewer-1")
        val mapped = entity.toModel()

        assertThat(entity.peerAvatarUrl).isEqualTo("/uploads/images/avatar.jpg")
        assertThat(mapped.peerAvatarUrl).isEqualTo(ServerAssetUrlResolver().toDisplayUrl("/uploads/images/avatar.jpg"))
    }

    @Test
    fun chatAttachmentCacheRoundTrip_rewritesUploadedAttachmentToCurrentServerOrigin() {
        val attachment =
            ChatAttachment(
                id = "attachment-1",
                url = "http://localhost:8080/uploads/images/message.jpg",
                mimeType = "image/jpeg",
            )

        val entity = attachment.toEntity(userId = "viewer-1", messageId = "message-1")
        val mapped = entity.toModel()

        assertThat(entity.url).isEqualTo("/uploads/images/message.jpg")
        assertThat(mapped.url).isEqualTo(ServerAssetUrlResolver().toDisplayUrl("/uploads/images/message.jpg"))
    }
}
