package ru.yasno.api.repository

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import ru.yasno.api.model.CreatePostRequest
import ru.yasno.api.model.PostMediaInput

class PostDraftValidationTest {

    @Test
    fun normalizePostDraftShape_acceptsTextOnlyPost() {
        val draft = normalizePostDraftShape(CreatePostRequest(body = "  Текст публикации  "))

        assertEquals("Текст публикации", draft.body)
        assertTrue(draft.media.isEmpty())
        assertNull(draft.attachedEventId)
    }

    @Test
    fun normalizePostDraftShape_acceptsMediaOnlyPostAndPreservesOrder() {
        val draft = normalizePostDraftShape(
            CreatePostRequest(
                mediaUrls = listOf(
                    "https://api.yasno.ru/uploads/images/first.webp",
                    "https://api.yasno.ru/uploads/images/second.jpg",
                ),
            ),
        )

        assertEquals("", draft.body)
        assertEquals(2, draft.media.size)
        assertEquals("/uploads/images/first.webp", draft.media[0].url)
        assertEquals("image/webp", draft.media[0].mimeType)
        assertEquals(0, draft.media[0].sortOrder)
        assertEquals("/uploads/images/second.jpg", draft.media[1].url)
        assertEquals("image/jpeg", draft.media[1].mimeType)
        assertEquals(1, draft.media[1].sortOrder)
    }

    @Test
    fun normalizePostDraftShape_acceptsStructuredMediaMetadataAndLegacyUrls() {
        val draft = normalizePostDraftShape(
            CreatePostRequest(
                media = listOf(
                    PostMediaInput(
                        url = "/uploads/images/structured.webp",
                        sha256 = "a".repeat(64),
                        mimeType = "image/webp",
                        sizeBytes = 1234,
                        width = 800,
                        height = 600,
                    ),
                ),
                mediaUrls = listOf("/uploads/images/legacy.jpg"),
            ),
        )

        assertEquals(2, draft.media.size)
        assertEquals("/uploads/images/structured.webp", draft.media[0].url)
        assertEquals("a".repeat(64), draft.media[0].sha256)
        assertEquals(1234, draft.media[0].sizeBytes)
        assertEquals(800, draft.media[0].width)
        assertEquals(0, draft.media[0].sortOrder)
        assertEquals("/uploads/images/legacy.jpg", draft.media[1].url)
        assertEquals(1, draft.media[1].sortOrder)
    }

    @Test
    fun normalizePostDraftShape_rejectsInvalidStructuredMediaMetadata() {
        assertFailsWith<IllegalArgumentException> {
            normalizePostDraftShape(
                CreatePostRequest(
                    media = listOf(PostMediaInput(url = "/uploads/images/file.jpg", sha256 = "bad")),
                ),
            )
        }
        assertFailsWith<IllegalArgumentException> {
            normalizePostDraftShape(
                CreatePostRequest(
                    media = listOf(PostMediaInput(url = "/uploads/images/file.jpg", width = 4096)),
                ),
            )
        }
    }

    @Test
    fun normalizePostDraftShape_acceptsAttachedEventOnlyPost() {
        val draft = normalizePostDraftShape(CreatePostRequest(attachedEventId = "event-1"))

        assertEquals("", draft.body)
        assertTrue(draft.media.isEmpty())
        assertEquals("event-1", draft.attachedEventId)
    }

    @Test
    fun normalizePostDraftShape_rejectsEmptyPost() {
        assertFailsWith<IllegalArgumentException> {
            normalizePostDraftShape(CreatePostRequest(body = "   "))
        }
    }

    @Test
    fun normalizePostDraftShape_rejectsMoreThanTenImages() {
        val urls = (1..11).map { index ->
            "https://api.yasno.ru/uploads/images/$index.png"
        }

        assertFailsWith<IllegalArgumentException> {
            normalizePostDraftShape(CreatePostRequest(mediaUrls = urls))
        }
    }

    @Test
    fun normalizePostDraftShape_rejectsUnsupportedImageExtension() {
        assertFailsWith<IllegalArgumentException> {
            normalizePostDraftShape(
                CreatePostRequest(mediaUrls = listOf("https://api.yasno.ru/uploads/images/file.bmp")),
            )
        }
    }

    @Test
    fun normalizePostDraftShape_rejectsNonUploadImageUrl() {
        assertFailsWith<IllegalArgumentException> {
            normalizePostDraftShape(
                CreatePostRequest(mediaUrls = listOf("https://cdn.example.com/images/file.png")),
            )
        }
    }

    @Test
    fun normalizePostDraftShape_rejectsEmbeddedUploadPathOnExternalUrl() {
        assertFailsWith<IllegalArgumentException> {
            normalizePostDraftShape(
                CreatePostRequest(mediaUrls = listOf("https://evil.example/foo/uploads/images/file.png")),
            )
        }
    }

    @Test
    fun normalizePostDraftShape_rejectsQueryFragmentAndTraversal() {
        assertFailsWith<IllegalArgumentException> {
            normalizePostDraftShape(
                CreatePostRequest(mediaUrls = listOf("https://api.yasno.ru/uploads/images/file.png?token=1")),
            )
        }
        assertFailsWith<IllegalArgumentException> {
            normalizePostDraftShape(
                CreatePostRequest(mediaUrls = listOf("/uploads/images/file.png#fragment")),
            )
        }
        assertFailsWith<IllegalArgumentException> {
            normalizePostDraftShape(
                CreatePostRequest(mediaUrls = listOf("/uploads/images/../secret.png")),
            )
        }
    }

    @Test
    fun normalizePostDraftShape_acceptsPortableUploadUrl() {
        val draft = normalizePostDraftShape(
            CreatePostRequest(mediaUrls = listOf("/uploads/images/file.png")),
        )

        assertEquals("/uploads/images/file.png", draft.media.single().url)
        assertEquals("image/png", draft.media.single().mimeType)
    }

    @Test
    fun normalizeRepostDraftShape_acceptsEmptyRepostAndOptionalComment() {
        val empty = normalizeRepostDraftShape(CreatePostRequest())
        val withComment = normalizeRepostDraftShape(CreatePostRequest(body = "  Репост  "))

        assertEquals("", empty.body)
        assertTrue(empty.media.isEmpty())
        assertEquals("Репост", withComment.body)
    }

    @Test
    fun socialInteractionValidators_rejectInvalidInput() {
        assertEquals("LIKE", requirePostReactionType(" like "))
        assertEquals("Комментарий", requirePostCommentBody("  Комментарий  "))

        assertFailsWith<IllegalArgumentException> { requirePostReactionType("LOVE") }
        assertFailsWith<IllegalArgumentException> { requirePostCommentBody("   ") }
    }
}
