package ru.yasno.api.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class RedesignContractsTest {

    @Test
    fun postMediaAndChatTables_exposeExpectedSchemaNames() {
        assertEquals("post_media", PostMedia.tableName)
        assertEquals("chats", Chats.tableName)
        assertEquals("chat_messages", ChatMessages.tableName)
        assertNotNull(Posts.columns.singleOrNull { it.name == "attached_event_id" })
        assertNotNull(Posts.columns.singleOrNull { it.name == "pinned_at" })
        assertNotNull(PostMedia.columns.singleOrNull { it.name == "sha256" })
        assertNotNull(PostMedia.columns.singleOrNull { it.name == "size_bytes" })
        assertEquals("post_comment_reactions", PostCommentReactions.tableName)
        assertNotNull(Snos.columns.singleOrNull { it.name == "category" })
        assertNotNull(Snos.columns.singleOrNull { it.name == "tags" })
    }

    @Test
    fun postDto_serializesPhaseTwoFieldsWithoutDroppingLegacyFields() {
        val json = Json.encodeToString(
            PostDto(
                id = "post-1",
                authorUserId = "user-1",
                authorName = "Автор",
                authorProfileImageUrl = "/uploads/images/user-avatar.webp",
                snoId = "sno-1",
                snoName = "СНО",
                snoProfileImageUrl = "/uploads/images/sno-avatar.webp",
                media = listOf(
                    PostMediaDto(
                        id = "media-1",
                        url = "/uploads/images/post.webp",
                        mimeType = "image/webp",
                        sha256 = "a".repeat(64),
                        sizeBytes = 2048,
                        sortOrder = 0,
                    ),
                ),
                commentsPreview = listOf(
                    PostCommentDto(
                        id = "comment-1",
                        postId = "post-1",
                        authorUserId = "user-2",
                        authorName = "Комментатор",
                        authorProfileImageUrl = "/uploads/images/comment-avatar.webp",
                        body = "Комментарий",
                        createdAt = "2026-04-21T18:00:00Z",
                    ),
                ),
                pinnedAt = "2026-04-21T18:00:00Z",
                createdAt = "2026-04-21T18:00:00Z",
            ),
        )

        assertTrue(json.contains("\"comments_preview\""))
        assertTrue(json.contains("\"author_profile_image_url\":\"/uploads/images/user-avatar.webp\""))
        assertTrue(json.contains("\"sno_profile_image_url\":\"/uploads/images/sno-avatar.webp\""))
        assertTrue(json.contains("\"author_profile_image_url\":\"/uploads/images/comment-avatar.webp\""))
        assertTrue(json.contains("\"pinned_at\":\"2026-04-21T18:00:00Z\""))
        assertTrue(json.contains("\"sha256\":\"${"a".repeat(64)}\""))
        assertTrue(json.contains("\"size_bytes\":2048"))
        assertTrue(json.contains("\"media\""))
    }

    @Test
    fun chatDtos_serializeWithSnakeCaseContracts() {
        val json = Json.encodeToString(
            ChatSummaryDto(
                id = "chat-1",
                snoId = "sno-1",
                snoName = "СНО",
                title = "СНО",
                lastMessagePreview = "Привет",
                lastMessageAt = "2026-04-21T18:00:00Z",
                unreadCount = 3,
                canRead = true,
                canWrite = false,
            ),
        )

        assertTrue(json.contains("\"sno_id\":\"sno-1\""))
        assertTrue(json.contains("\"sno_name\":\"СНО\""))
        assertTrue(json.contains("\"last_message_preview\":\"Привет\""))
        assertTrue(json.contains("\"unread_count\":3"))
        assertTrue(json.contains("\"can_write\":false"))
    }

    @Test
    fun auditEntryDto_serializesBeforeAfterMetadataMaps() {
        val json = Json.encodeToString(
            AuditEntryDto(
                id = "audit-1",
                actorUserId = "user-1",
                actorName = "Иван Петров",
                action = "POST_HIDDEN",
                targetType = "POST",
                targetId = "post-1",
                before = mapOf("visibility" to "VISIBLE"),
                after = mapOf("visibility" to "HIDDEN"),
                metadata = mapOf("reason" to "SPAM"),
                createdAt = "2026-04-21T18:00:00Z",
            ),
        )

        assertTrue(json.contains("\"actor_user_id\":\"user-1\""))
        assertTrue(json.contains("\"before\":{\"visibility\":\"VISIBLE\"}"))
        assertTrue(json.contains("\"after\":{\"visibility\":\"HIDDEN\"}"))
        assertTrue(json.contains("\"metadata\":{\"reason\":\"SPAM\"}"))
    }

    @Test
    fun avatarUrlRequests_decodeProfileImageUrl() {
        val userRequest = Json.decodeFromString<UpdateUserRequest>(
            """{"profile_description":"Описание","profile_image_url":"https://api.yasno.ru/uploads/images/avatar.webp"}""",
        )
        val snoRequest = Json.decodeFromString<CreateSnoRequest>(
            """{"full_name":"СНО","university_id":"university-1","profile_image_url":"https://api.yasno.ru/uploads/images/sno.webp"}""",
        )

        assertEquals("https://api.yasno.ru/uploads/images/avatar.webp", userRequest.profileImageUrl)
        assertEquals("https://api.yasno.ru/uploads/images/sno.webp", snoRequest.profileImageUrl)
    }

    @Test
    fun createSnoRequest_preservesCategoryAndTagsContract() {
        val request = Json.decodeFromString<CreateSnoRequest>(
            """
            {
              "full_name": "СНО",
              "university_id": "university-1",
              "category": "Информационные технологии",
              "tags": ["AI", "mobile"]
            }
            """.trimIndent(),
        )

        assertEquals("Информационные технологии", request.category)
        assertEquals(listOf("AI", "mobile"), request.tags)

        val encoded = Json.encodeToString(
            SnoDto(
                id = "sno-1",
                fullName = request.fullName,
                universityId = request.universityId,
                headId = "user-1",
                category = request.category,
                tags = request.tags,
            ),
        )

        assertTrue(encoded.contains("\"category\":\"Информационные технологии\""))
        assertTrue(encoded.contains("\"tags\":[\"AI\",\"mobile\"]"))
    }

    @Test
    fun createSnoRequest_isBackwardCompatibleWithoutCategoryAndTags() {
        val request = Json.decodeFromString<CreateSnoRequest>(
            """{"full_name":"СНО","university_id":"university-1"}""",
        )

        assertEquals(null, request.category)
        assertEquals(emptyList(), request.tags)
    }

    @Test
    fun eventDto_serializesViewerApplicationStatusAndSeparateCounters() {
        val json = Json.encodeToString(
            EventDto(
                id = "event-1",
                title = "Конференция",
                startDateTime = "2026-05-10T09:00:00Z",
                endDateTime = "2026-05-10T12:00:00Z",
                organizerId = "user-1",
                snoId = "sno-1",
                participantCount = 7,
                approvedParticipantCount = 5,
                pendingApplicationCount = 2,
                isRegistered = false,
                applicationId = "application-1",
                applicationStatus = "PENDING",
            ),
        )

        assertTrue(json.contains("\"participant_count\":7"))
        assertTrue(json.contains("\"approved_participant_count\":5"))
        assertTrue(json.contains("\"pending_application_count\":2"))
        assertFalse(json.contains("\"is_registered\":true"))
        assertTrue(json.contains("\"application_id\":\"application-1\""))
        assertTrue(json.contains("\"application_status\":\"PENDING\""))
    }

    @Test
    fun applicationDto_serializesApplicantDetails() {
        val json = Json.encodeToString(
            ApplicationDto(
                id = "application-1",
                userId = "user-1",
                userName = "Дмитренко Марина",
                fullName = "Дмитренко Марина",
                universityId = "university-1",
                universityName = "Московский Политех",
                groupOrCourse = "221-321",
                email = "marina@example.com",
                contact = "@marina",
                snoId = "sno-1",
                comment = "Хочу принять участие",
                personalDataConsent = true,
                eventId = "event-1",
                status = "PENDING",
                createdAt = "2026-05-08T10:00:00Z",
            ),
        )

        assertTrue(json.contains("\"full_name\":\"Дмитренко Марина\""))
        assertTrue(json.contains("\"university_name\":\"Московский Политех\""))
        assertTrue(json.contains("\"group_or_course\":\"221-321\""))
        assertTrue(json.contains("\"email\":\"marina@example.com\""))
        assertTrue(json.contains("\"contact\":\"@marina\""))
        assertTrue(json.contains("\"comment\":\"Хочу принять участие\""))
        assertTrue(json.contains("\"personal_data_consent\":true"))
    }

    @Test
    fun eventApplicationsTable_exposesApplicantDetailColumns() {
        val columns = EventApplications.columns.map { it.name }.toSet()

        assertTrue("full_name" in columns)
        assertTrue("university_id" in columns)
        assertTrue("university_name" in columns)
        assertTrue("group_or_course" in columns)
        assertTrue("email" in columns)
        assertTrue("contact" in columns)
        assertTrue("sno_id" in columns)
        assertTrue("comment" in columns)
        assertTrue("personal_data_consent" in columns)
    }
}
