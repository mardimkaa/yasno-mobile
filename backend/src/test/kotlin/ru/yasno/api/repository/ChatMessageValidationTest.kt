package ru.yasno.api.repository

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ChatMessageValidationTest {

    @Test
    fun normalizeChatMessageBody_trimsValidBody() {
        assertEquals("Привет", normalizeChatMessageBody("  Привет  "))
    }

    @Test
    fun normalizeChatMessageBody_rejectsBlankBody() {
        assertFailsWith<IllegalArgumentException> {
            normalizeChatMessageBody("   ")
        }
    }

    @Test
    fun normalizeChatMessageBody_rejectsBodyOverLimit() {
        assertFailsWith<IllegalArgumentException> {
            normalizeChatMessageBody("а".repeat(4001))
        }
    }

    @Test
    fun normalizeUploadedImageReference_normalizesAbsoluteUploadPath() {
        val reference = normalizeUploadedImageReference("https://api.yasno.ru/uploads/images/chat.webp")

        assertEquals("/uploads/images/chat.webp", reference.url)
        assertEquals("image/webp", reference.mimeType)
    }

    @Test
    fun normalizeUploadedImageReference_normalizesRelativeUploadPath() {
        assertEquals("/uploads/images/chat.webp", normalizeUploadedImageReference("uploads/images/chat.webp").url)
        assertEquals("/uploads/images/chat.webp", normalizeUploadedImageReference("/api/v1/uploads/images/chat.webp").url)
        assertEquals("/uploads/images/chat.webp", normalizeUploadedImageReference("//uploads//images//chat.webp").url)
    }

    @Test
    fun normalizeUploadedImageReference_rejectsInvalidChatAttachmentUrls() {
        assertFailsWith<IllegalArgumentException> {
            normalizeUploadedImageReference("https://evil.example/foo/uploads/images/chat.webp")
        }
        assertFailsWith<IllegalArgumentException> {
            normalizeUploadedImageReference("/uploads/images/chat.webp?token=1")
        }
    }

    @Test
    fun normalizeOptionalUploadedImageReference_supportsBlankEventBanner() {
        assertEquals(null, normalizeOptionalUploadedImageReference("   "))
    }
}
