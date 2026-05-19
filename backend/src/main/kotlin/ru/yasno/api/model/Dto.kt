package ru.yasno.api.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// ── Registration Fields ───────────────────────────────────────

/** Ключи полей, которые организатор может потребовать при регистрации на мероприятие. */
enum class RegistrationFieldKey {
    FULL_NAME,
    GROUP_NUMBER,
    UNIVERSITY_ID,
    EMAIL,
    CONTACT,
    PASSPORT_DATA,
    SNILS,
    COMMENT,
    SNO_AFFILIATION,
    PERSONAL_DATA_CONSENT,
}

/**
 * Описание одного поля регистрации.
 * [key]      — машинный идентификатор поля (из [RegistrationFieldKey])
 * [required] — поле обязательно к заполнению
 */
@Serializable
data class RegistrationFieldConfig(
    val key: String,
    val required: Boolean = true,
)

// ── Auth ─────────────────────────────────────────────────────

@Serializable
data class LoginRequest(
    val email: String,
    val password: String,
)

@Serializable
data class RegisterRequest(
    val email: String,
    val password: String,
    @SerialName("first_name") val firstName: String,
    @SerialName("last_name") val lastName: String,
    @SerialName("middle_name") val middleName: String? = null,
)

@Serializable
data class GoogleAuthRequest(
    @SerialName("id_token") val idToken: String,
    /**
     * Optional explicit intent of the client: "login" or "register".
     * Null means legacy behaviour (treated as "login").
     * - "login":    fails with account_not_found_register_required when the email is unknown.
     * - "register": fails with existing_email_requires_password_login when the email is in use without Google linked.
     */
    val mode: String? = null,
)

@Serializable
data class VkAuthRequest(
    val code: String,
    @SerialName("device_id") val deviceId: String,
    @SerialName("code_verifier") val codeVerifier: String,
    /** See [GoogleAuthRequest.mode]. */
    val mode: String? = null,
)

@Serializable
data class RefreshTokenRequest(
    @SerialName("refresh_token") val refreshToken: String,
)

@Serializable
data class ChangePasswordRequest(
    @SerialName("current_password") val currentPassword: String,
    @SerialName("new_password") val newPassword: String,
)

@Serializable
data class PasswordResetRequest(
    val email: String,
)

@Serializable
data class PasswordResetConfirmRequest(
    val token: String,
    @SerialName("new_password") val newPassword: String,
)

@Serializable
data class AuthResponse(
    val user: UserDto,
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String,
    @SerialName("expires_in") val expiresIn: Long,
    /** TRUE if this call just created the user — clients should route to ProfileSetup. */
    @SerialName("is_new_user") val isNewUser: Boolean = false,
)

@Serializable
data class TokenResponse(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String? = null,
    @SerialName("expires_in") val expiresIn: Long,
)

@Serializable
data class AuthLinksResponse(
    @SerialName("vk_linked") val vkLinked: Boolean,
    @SerialName("google_linked") val googleLinked: Boolean = false,
    /**
     * Whether the user has a real password set (vs. a synthetic OAuth-only placeholder hash).
     * Drives the client-side "you cannot unlink the last login method" guard.
     */
    @SerialName("has_password") val hasPassword: Boolean = true,
)

// ── Users ────────────────────────────────────────────────────

@Serializable
data class UserDto(
    val id: String,
    val email: String,
    @SerialName("first_name") val firstName: String,
    @SerialName("last_name") val lastName: String,
    @SerialName("middle_name") val middleName: String? = null,
    val role: String = "student",
    @SerialName("university_id") val universityId: String? = null,
    @SerialName("university_name") val universityName: String? = null,
    @SerialName("profile_description") val profileDescription: String? = null,
    @SerialName("profile_image_url") val profileImageUrl: String? = null,
    @SerialName("social_links") val socialLinks: List<SocialLinkDto> = emptyList(),
    @SerialName("is_active") val isActive: Boolean = true,
    /** TRUE when the required profile fields (first/last name + university) are filled in. */
    @SerialName("profile_completed") val profileCompleted: Boolean = true,
    /** Mirrors users.has_password — clients use it to decide whether unlinking the last provider is safe. */
    @SerialName("has_password") val hasPassword: Boolean = true,
)

@Serializable
data class SocialLinkDto(
    val platform: String,
    val url: String,
)

@Serializable
data class UpdateUserRequest(
    @SerialName("first_name") val firstName: String? = null,
    @SerialName("last_name") val lastName: String? = null,
    @SerialName("middle_name") val middleName: String? = null,
    @SerialName("university_id") val universityId: String? = null,
    @SerialName("profile_description") val profileDescription: String? = null,
    @SerialName("profile_image_url") val profileImageUrl: String? = null,
    @SerialName("social_links") val socialLinks: List<SocialLinkDto>? = null,
)

@Serializable
data class ImageUploadResponse(
    @SerialName("image_url") val imageUrl: String,
    val sha256: String? = null,
    @SerialName("mime_type") val mimeType: String? = null,
    @SerialName("size_bytes") val sizeBytes: Long? = null,
    val width: Int? = null,
    val height: Int? = null,
    val deduplicated: Boolean = false,
)

@Serializable
data class UploadedImageDto(
    val url: String,
    val sha256: String,
    @SerialName("mime_type") val mimeType: String,
    @SerialName("size_bytes") val sizeBytes: Long,
    val width: Int? = null,
    val height: Int? = null,
)

// ── Events ───────────────────────────────────────────────────

@Serializable
data class EventDto(
    val id: String,
    val title: String,
    val description: String? = null,
    @SerialName("start_date_time") val startDateTime: String,
    @SerialName("end_date_time") val endDateTime: String,
    val location: String? = null,
    @SerialName("is_online") val isOnline: Boolean = false,
    @SerialName("online_link") val onlineLink: String? = null,
    @SerialName("organizer_id") val organizerId: String,
    @SerialName("organizer_name") val organizerName: String? = null,
    @SerialName("sno_id") val snoId: String,
    @SerialName("sno_name") val snoName: String? = null,
    val category: String? = null,
    val tags: List<String> = emptyList(),
    @SerialName("event_type") val eventType: String = "OPEN",
    val status: String = "PLANNED",
    @SerialName("approval_status") val approvalStatus: String = "PENDING",
    @SerialName("is_archived") val isArchived: Boolean = false,
    @SerialName("registration_deadline") val registrationDeadline: String? = null,
    @SerialName("banner_image_url") val bannerImageUrl: String? = null,
    @SerialName("participant_count") val participantCount: Int = 0,
    @SerialName("approved_participant_count") val approvedParticipantCount: Int = 0,
    @SerialName("pending_application_count") val pendingApplicationCount: Int = 0,
    @SerialName("max_participants") val maxParticipants: Int = 0,
    val responsibles: List<EventResponsibleDto> = emptyList(),
    val version: Int = 1,
    @SerialName("responsibilities_version") val responsibilitiesVersion: Int = 1,
    val visibility: String = "VISIBLE",
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("is_registered") val isRegistered: Boolean = false,
    @SerialName("application_id") val applicationId: String? = null,
    @SerialName("application_status") val applicationStatus: String? = null,
    @SerialName("can_view_history") val canViewHistory: Boolean = false,
    @SerialName("registration_fields") val registrationFields: List<RegistrationFieldConfig> = emptyList(),
)

@Serializable
data class CreateEventRequest(
    val title: String,
    val description: String? = null,
    @SerialName("start_date_time") val startDateTime: String,
    @SerialName("end_date_time") val endDateTime: String,
    val location: String? = null,
    @SerialName("is_online") val isOnline: Boolean = false,
    @SerialName("online_link") val onlineLink: String? = null,
    @SerialName("sno_id") val snoId: String,
    val category: String? = null,
    val tags: List<String> = emptyList(),
    @SerialName("banner_image_url") val bannerImageUrl: String? = null,
    @SerialName("event_type") val eventType: String = "OPEN",
    @SerialName("max_participants") val maxParticipants: Int? = null,
    @SerialName("registration_fields") val registrationFields: List<RegistrationFieldConfig> = emptyList(),
)

@Serializable
data class UpdateEventRequest(
    val title: String? = null,
    val description: String? = null,
    @SerialName("start_date_time") val startDateTime: String? = null,
    @SerialName("end_date_time") val endDateTime: String? = null,
    val location: String? = null,
    @SerialName("is_online") val isOnline: Boolean? = null,
    @SerialName("online_link") val onlineLink: String? = null,
    val category: String? = null,
    val tags: List<String>? = null,
    @SerialName("banner_image_url") val bannerImageUrl: String? = null,
    @SerialName("event_type") val eventType: String? = null,
    val status: String? = null,
    @SerialName("max_participants") val maxParticipants: Int? = null,
    @SerialName("expected_version") val expectedVersion: Int? = null,
    @SerialName("registration_fields") val registrationFields: List<RegistrationFieldConfig>? = null,
)

@Serializable
data class EventResponsibleDto(
    @SerialName("user_id") val userId: String,
    @SerialName("first_name") val firstName: String,
    @SerialName("last_name") val lastName: String,
    @SerialName("middle_name") val middleName: String? = null,
    @SerialName("display_name") val displayName: String,
    @SerialName("contribution_order") val contributionOrder: Int,
    @SerialName("is_primary") val isPrimary: Boolean,
)

@Serializable
data class CreateEventResponsibilityInviteRequest(
    @SerialName("invitee_user_id") val inviteeUserId: String,
    val message: String? = null,
)

@Serializable
data class ReorderEventResponsiblesRequest(
    @SerialName("user_ids") val userIds: List<String>,
    @SerialName("expected_responsibilities_version") val expectedResponsibilitiesVersion: Int? = null,
)

@Serializable
data class EventResponsibilityInviteDto(
    val id: String,
    @SerialName("event_id") val eventId: String,
    @SerialName("event_title") val eventTitle: String,
    @SerialName("sno_id") val snoId: String,
    @SerialName("sno_name") val snoName: String,
    @SerialName("inviter_user_id") val inviterUserId: String,
    @SerialName("inviter_name") val inviterName: String,
    @SerialName("invitee_user_id") val inviteeUserId: String,
    @SerialName("invitee_name") val inviteeName: String,
    val status: String,
    val message: String? = null,
    @SerialName("created_at") val createdAt: String,
    @SerialName("resolved_at") val resolvedAt: String? = null,
)

@Serializable
data class MyEventsResponse(
    @SerialName("responsible_planned") val responsiblePlanned: List<EventDto>,
    @SerialName("responsible_completed") val responsibleCompleted: List<EventDto>,
    @SerialName("registered_events") val registeredEvents: List<EventDto>,
    @SerialName("pending_responsibility_invites") val pendingResponsibilityInvites: List<EventResponsibilityInviteDto>,
)

@Serializable
data class PublicUserProfileDto(
    val id: String,
    @SerialName("first_name") val firstName: String,
    @SerialName("last_name") val lastName: String,
    @SerialName("middle_name") val middleName: String? = null,
    @SerialName("university_id") val universityId: String? = null,
    @SerialName("university_name") val universityName: String? = null,
    @SerialName("profile_description") val profileDescription: String? = null,
    @SerialName("profile_image_url") val profileImageUrl: String? = null,
    @SerialName("social_links") val socialLinks: List<SocialLinkDto> = emptyList(),
    @SerialName("responsible_events") val responsibleEvents: List<EventDto> = emptyList(),
    val posts: List<PostDto> = emptyList(),
)

@Serializable
data class PublicUserSearchResultDto(
    val id: String,
    @SerialName("first_name") val firstName: String,
    @SerialName("last_name") val lastName: String,
    @SerialName("middle_name") val middleName: String? = null,
    @SerialName("university_id") val universityId: String? = null,
    @SerialName("university_name") val universityName: String? = null,
    @SerialName("profile_description") val profileDescription: String? = null,
    @SerialName("profile_image_url") val profileImageUrl: String? = null,
)

// ── Social / Feed / Activity / Moderation ───────────────────

@Serializable
data class PostDto(
    val id: String,
    @SerialName("author_user_id") val authorUserId: String,
    @SerialName("author_name") val authorName: String,
    @SerialName("author_profile_image_url") val authorProfileImageUrl: String? = null,
    @SerialName("sno_id") val snoId: String? = null,
    @SerialName("sno_name") val snoName: String? = null,
    val body: String? = null,
    val media: List<PostMediaDto> = emptyList(),
    @SerialName("attached_event") val attachedEvent: EventDto? = null,
    @SerialName("reaction_summary") val reactionSummary: PostReactionSummaryDto = PostReactionSummaryDto(),
    @SerialName("viewer_reaction") val viewerReaction: String? = null,
    @SerialName("comments_count") val commentsCount: Int = 0,
    @SerialName("comments_preview") val commentsPreview: List<PostCommentDto> = emptyList(),
    @SerialName("reposts_count") val repostsCount: Int = 0,
    @SerialName("repost_of") val repostOf: RepostedPostPreviewDto? = null,
    @SerialName("original_post") val originalPost: RepostedPostPreviewDto? = null,
    val visibility: String = "VISIBLE",
    val version: Int = 1,
    @SerialName("pinned_at") val pinnedAt: String? = null,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String = createdAt,
    @SerialName("can_edit") val canEdit: Boolean = false,
    @SerialName("can_delete") val canDelete: Boolean = false,
    @SerialName("can_hide") val canHide: Boolean = false,
    @SerialName("can_restore") val canRestore: Boolean = false,
    @SerialName("can_comment") val canComment: Boolean = true,
    @SerialName("can_repost") val canRepost: Boolean = true,
    @SerialName("can_view_history") val canViewHistory: Boolean = false,
    @SerialName("is_pinned") val isPinned: Boolean = false,
    @SerialName("can_pin") val canPin: Boolean = false,
)

@Serializable
data class PostMediaDto(
    val id: String,
    val url: String,
    @SerialName("mime_type") val mimeType: String,
    val sha256: String? = null,
    @SerialName("size_bytes") val sizeBytes: Long? = null,
    val width: Int? = null,
    val height: Int? = null,
    @SerialName("sort_order") val sortOrder: Int,
)

@Serializable
data class PostReactionSummaryDto(
    @SerialName("likes_count") val likesCount: Int = 0,
)

@Serializable
data class PostMediaInput(
    val url: String,
    val sha256: String? = null,
    @SerialName("mime_type") val mimeType: String? = null,
    @SerialName("size_bytes") val sizeBytes: Long? = null,
    val width: Int? = null,
    val height: Int? = null,
)

@Serializable
data class ReactionActorDto(
    @SerialName("user_id") val userId: String,
    @SerialName("user_name") val userName: String,
    @SerialName("profile_image_url") val profileImageUrl: String? = null,
    val type: String,
    @SerialName("created_at") val createdAt: String,
)

@Serializable
data class RepostedPostPreviewDto(
    val id: String,
    @SerialName("author_user_id") val authorUserId: String,
    @SerialName("author_name") val authorName: String,
    @SerialName("author_profile_image_url") val authorProfileImageUrl: String? = null,
    @SerialName("sno_id") val snoId: String? = null,
    @SerialName("sno_name") val snoName: String? = null,
    val body: String? = null,
    val media: List<PostMediaDto> = emptyList(),
    @SerialName("attached_event") val attachedEvent: EventDto? = null,
    @SerialName("created_at") val createdAt: String,
    @SerialName("can_view_history") val canViewHistory: Boolean = false,
)

@Serializable
data class PostReactionRequest(
    val type: String,
)

@Serializable
data class PostCommentDto(
    val id: String,
    @SerialName("post_id") val postId: String,
    @SerialName("author_user_id") val authorUserId: String,
    @SerialName("author_name") val authorName: String,
    val body: String,
    val version: Int = 1,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String = "",
    @SerialName("reaction_summary") val reactionSummary: PostReactionSummaryDto = PostReactionSummaryDto(),
    @SerialName("viewer_reaction") val viewerReaction: String? = null,
    @SerialName("can_delete") val canDelete: Boolean = false,
    @SerialName("can_edit") val canEdit: Boolean = false,
)

@Serializable
data class UpdatePostCommentRequest(
    val body: String,
    @SerialName("expected_version") val expectedVersion: Int? = null,
)

@Serializable
data class CreatePostCommentRequest(
    val body: String,
)

@Serializable
data class CreateRepostRequest(
    val body: String? = null,
)

@Serializable
data class CreatePostRequest(
    val body: String? = null,
    val media: List<PostMediaInput> = emptyList(),
    @SerialName("media_urls") val mediaUrls: List<String> = emptyList(),
    @SerialName("attached_event_id") val attachedEventId: String? = null,
    @SerialName("repost_of_post_id") val repostOfPostId: String? = null,
)

@Serializable
data class UpdatePostRequest(
    val body: String? = null,
    val media: List<PostMediaInput>? = null,
    @SerialName("attached_event_id") val attachedEventId: String? = null,
    @SerialName("expected_version") val expectedVersion: Int? = null,
)

@Serializable
data class ChatDto(
    val id: String,
    @SerialName("chat_type") val chatType: String = "SNO",
    @SerialName("sno_id") val snoId: String? = null,
    val title: String,
    @SerialName("last_message") val lastMessage: ChatMessageDto? = null,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
)

@Serializable
data class ChatSummaryDto(
    val id: String,
    @SerialName("chat_type") val chatType: String = "SNO",
    @SerialName("sno_id") val snoId: String? = null,
    @SerialName("sno_name") val snoName: String? = null,
    val title: String,
    @SerialName("peer_user_id") val peerUserId: String? = null,
    @SerialName("peer_name") val peerName: String? = null,
    @SerialName("peer_avatar_url") val peerAvatarUrl: String? = null,
    @SerialName("last_message_preview") val lastMessagePreview: String? = null,
    @SerialName("last_message_at") val lastMessageAt: String? = null,
    @SerialName("unread_count") val unreadCount: Int = 0,
    @SerialName("last_read_at") val lastReadAt: String? = null,
    @SerialName("participants_count") val participantsCount: Int = 0,
    @SerialName("can_read") val canRead: Boolean = true,
    @SerialName("can_write") val canWrite: Boolean = true,
)

@Serializable
data class ChatAttachmentDto(
    val id: String,
    val url: String,
    @SerialName("mime_type") val mimeType: String,
    val width: Int? = null,
    val height: Int? = null,
    @SerialName("sort_order") val sortOrder: Int,
)

@Serializable
data class ChatMessageDto(
    val id: String,
    @SerialName("chat_id") val chatId: String,
    @SerialName("author_user_id") val authorUserId: String,
    @SerialName("author_name") val authorName: String? = null,
    val body: String,
    val attachments: List<ChatAttachmentDto> = emptyList(),
    val version: Int = 1,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String = "",
    val visibility: String = "VISIBLE",
    @SerialName("deleted_at") val deletedAt: String? = null,
    @SerialName("can_edit") val canEdit: Boolean = false,
    @SerialName("can_delete") val canDelete: Boolean = false,
    @SerialName("can_report") val canReport: Boolean = false,
    @SerialName("read_by_count") val readByCount: Int = 0,
    @SerialName("is_mine") val isMine: Boolean = false,
)

@Serializable
data class SendChatMessageRequest(
    val body: String? = null,
    @SerialName("attachment_urls") val attachmentUrls: List<String> = emptyList(),
    @SerialName("client_message_id") val clientMessageId: String? = null,
)

@Serializable
data class CreateDirectChatRequest(
    @SerialName("peer_user_id") val peerUserId: String,
)

@Serializable
data class UpdateChatMessageRequest(
    val body: String,
    @SerialName("expected_version") val expectedVersion: Int? = null,
)

@Serializable
data class MarkChatReadRequest(
    @SerialName("last_message_id") val lastMessageId: String? = null,
)

@Serializable
data class ChatReadStateDto(
    @SerialName("chat_id") val chatId: String,
    @SerialName("user_id") val userId: String,
    @SerialName("last_read_message_id") val lastReadMessageId: String? = null,
    @SerialName("last_read_at") val lastReadAt: String? = null,
)

@Serializable
data class ChatEventDto(
    val id: String,
    @SerialName("chat_id") val chatId: String,
    val type: String,
    @SerialName("actor_user_id") val actorUserId: String,
    @SerialName("message_id") val messageId: String? = null,
    val message: ChatMessageDto? = null,
    @SerialName("read_state") val readState: ChatReadStateDto? = null,
    val payload: Map<String, String> = emptyMap(),
    @SerialName("created_at") val createdAt: String,
    val cursor: String? = null,
)

@Serializable
data class AuditEntryDto(
    val id: String,
    @SerialName("actor_user_id") val actorUserId: String? = null,
    @SerialName("actor_name") val actorName: String? = null,
    val action: String,
    @SerialName("target_type") val targetType: String,
    @SerialName("target_id") val targetId: String,
    val before: Map<String, String> = emptyMap(),
    val after: Map<String, String> = emptyMap(),
    val metadata: Map<String, String> = emptyMap(),
    @SerialName("created_at") val createdAt: String,
)

@Serializable
data class ModerationActionRequest(
    val reason: String,
    val comment: String? = null,
    @SerialName("expected_version") val expectedVersion: Int? = null,
)

@Serializable
data class FeedItemDto(
    val id: String,
    @SerialName("item_type") val itemType: String,
    @SerialName("source_type") val sourceType: String,
    @SerialName("source_id") val sourceId: String,
    @SerialName("source_name") val sourceName: String? = null,
    @SerialName("target_type") val targetType: String,
    @SerialName("target_id") val targetId: String,
    @SerialName("actor_user_id") val actorUserId: String? = null,
    @SerialName("actor_name") val actorName: String? = null,
    @SerialName("sno_id") val snoId: String? = null,
    @SerialName("sno_name") val snoName: String? = null,
    @SerialName("event_id") val eventId: String? = null,
    @SerialName("post_id") val postId: String? = null,
    val summary: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("rank_time") val rankTime: String,
    val post: PostDto? = null,
    val event: EventDto? = null,
)

@Serializable
data class WallItemDto(
    val id: String,
    @SerialName("item_type") val itemType: String,
    @SerialName("target_type") val targetType: String,
    @SerialName("target_id") val targetId: String,
    @SerialName("actor_user_id") val actorUserId: String? = null,
    @SerialName("actor_name") val actorName: String? = null,
    @SerialName("sno_id") val snoId: String? = null,
    @SerialName("sno_name") val snoName: String? = null,
    @SerialName("event_id") val eventId: String? = null,
    @SerialName("post_id") val postId: String? = null,
    val summary: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("rank_time") val rankTime: String,
    val post: PostDto? = null,
    val event: EventDto? = null,
    val activity: ActivityEntryDto? = null,
)

@Serializable
data class CursorPageDto<T>(
    val items: List<T>,
    @SerialName("next_cursor") val nextCursor: String? = null,
    @SerialName("has_more") val hasMore: Boolean = false,
)

@Serializable
data class ActivityEntryDto(
    val id: String,
    @SerialName("scope_type") val scopeType: String,
    @SerialName("scope_id") val scopeId: String,
    @SerialName("actor_user_id") val actorUserId: String? = null,
    @SerialName("actor_name") val actorName: String? = null,
    val type: String,
    @SerialName("target_type") val targetType: String,
    @SerialName("target_id") val targetId: String,
    val summary: String,
    val visibility: String,
    @SerialName("created_at") val createdAt: String,
)

@Serializable
data class ModerationCaseDto(
    val id: String,
    @SerialName("target_type") val targetType: String,
    @SerialName("target_id") val targetId: String,
    @SerialName("scope_type") val scopeType: String,
    @SerialName("scope_id") val scopeId: String,
    val status: String,
    val reason: String,
    @SerialName("created_by") val createdBy: String,
    val version: Int,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("closed_at") val closedAt: String? = null,
    val actions: List<ModerationActionDto> = emptyList(),
)

@Serializable
data class ModerationActionDto(
    val id: String,
    @SerialName("case_id") val caseId: String,
    @SerialName("actor_user_id") val actorUserId: String,
    @SerialName("actor_name") val actorName: String? = null,
    @SerialName("action_type") val actionType: String,
    val reason: String? = null,
    val comment: String? = null,
    @SerialName("created_at") val createdAt: String,
)

@Serializable
data class ConflictResponse(
    val error: String = "version_conflict",
    @SerialName("entity_type") val entityType: String,
    @SerialName("entity_id") val entityId: String,
    @SerialName("expected_version") val expectedVersion: Int?,
    @SerialName("actual_version") val actualVersion: Int,
    @SerialName("server_updated_at") val serverUpdatedAt: String? = null,
    @SerialName("server_updated_by") val serverUpdatedBy: UserSummaryDto? = null,
    @SerialName("conflicting_fields") val conflictingFields: List<String> = emptyList(),
    val message: String = "Entity was changed by another user",
)

@Serializable
data class UserSummaryDto(
    val id: String,
    val name: String,
)

@Serializable
data class PaginatedResponse<T>(
    val content: List<T>,
    val page: Int,
    val size: Int,
    @SerialName("total_elements") val totalElements: Long,
    @SerialName("total_pages") val totalPages: Int,
)

// ── Universities ─────────────────────────────────────────────

@Serializable
data class UniversityDto(
    val id: String,
    val name: String,
    val city: String? = null,
    val status: String = "ACTIVE",
    @SerialName("created_at") val createdAt: String,
)

@Serializable
data class CreateUniversityRequest(
    val name: String,
    val city: String? = null,
)

// ── Applications ─────────────────────────────────────────────

@Serializable
data class ApplicationDto(
    val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("user_name") val userName: String? = null,
    @SerialName("full_name") val fullName: String? = null,
    @SerialName("first_name") val firstName: String? = null,
    @SerialName("last_name") val lastName: String? = null,
    @SerialName("middle_name") val middleName: String? = null,
    @SerialName("profile_image_url") val profileImageUrl: String? = null,
    @SerialName("university_id") val universityId: String? = null,
    @SerialName("university_name") val universityName: String? = null,
    @SerialName("group_or_course") val groupOrCourse: String? = null,
    val email: String? = null,
    val contact: String? = null,
    @SerialName("sno_id") val snoId: String? = null,
    val comment: String? = null,
    @SerialName("passport_data") val passportData: String? = null,
    val snils: String? = null,
    @SerialName("personal_data_consent") val personalDataConsent: Boolean = false,
    @SerialName("event_id") val eventId: String,
    val status: String = "PENDING",
    @SerialName("created_at") val createdAt: String,
)

@Serializable
data class EventApplicationsExportPageResponse(
    val event: EventExportInfoDto,
    val applications: List<EventApplicationExportRowDto>,
    @SerialName("next_cursor") val nextCursor: String? = null,
    @SerialName("has_more") val hasMore: Boolean = false,
    @SerialName("generated_at") val generatedAt: String,
    @SerialName("generated_by") val generatedBy: String? = null,
)

@Serializable
data class EventExportInfoDto(
    @SerialName("event_id") val eventId: String,
    @SerialName("event_title") val eventTitle: String,
    @SerialName("event_date_time") val eventDateTime: String,
    @SerialName("sno_name") val snoName: String? = null,
    @SerialName("organizer_name") val organizerName: String? = null,
)

@Serializable
data class EventApplicationExportRowDto(
    @SerialName("row_number") val rowNumber: Int,
    @SerialName("application_id") val applicationId: String,
    val status: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("user_full_name") val userFullName: String,
    val email: String? = null,
    val phone: String? = null,
    @SerialName("university_name") val universityName: String? = null,
    @SerialName("group_or_course") val groupOrCourse: String? = null,
    val comment: String? = null,
    @SerialName("personal_data_consent") val personalDataConsent: Boolean = false,
    @SerialName("passport_data") val passportData: String? = null,
    val snils: String? = null,
)

@Serializable
data class EventApplicationRequest(
    @SerialName("full_name") val fullName: String? = null,
    @SerialName("university_id") val universityId: String? = null,
    @SerialName("university_name") val universityName: String? = null,
    @SerialName("group_or_course") val groupOrCourse: String? = null,
    val email: String? = null,
    val contact: String? = null,
    @SerialName("sno_id") val snoId: String? = null,
    val comment: String? = null,
    @SerialName("passport_data") val passportData: String? = null,
    val snils: String? = null,
    @SerialName("personal_data_consent") val personalDataConsent: Boolean? = null,
)

@Serializable
data class UpdateStatusRequest(
    val status: String,
)

@Serializable
data class UpdateSnoRoleRequest(
    val role: String,
)

@Serializable
data class TransferSnoOwnershipRequest(
    @SerialName("user_id") val userId: String,
)

@Serializable
data class UpdateSnoRequest(
    val description: String? = null,
    @SerialName("profile_image_url") val profileImageUrl: String? = null,
    @SerialName("social_links") val socialLinks: List<SocialLinkDto>? = null,
)

@Serializable
data class SnoCabinetSummaryDto(
    @SerialName("members_count") val membersCount: Int,
    @SerialName("pending_count") val pendingCount: Int,
    @SerialName("upcoming_events_count") val upcomingEventsCount: Int,
    @SerialName("posts_week_count") val postsWeekCount: Int,
    @SerialName("latest_posts") val latestPosts: List<PostDto> = emptyList(),
    @SerialName("upcoming_events") val upcomingEvents: List<EventDto> = emptyList(),
)

// ── SNO ──────────────────────────────────────────────────────

@Serializable
data class SnoDto(
    val id: String,
    @SerialName("full_name") val fullName: String,
    val description: String? = null,
    @SerialName("university_id") val universityId: String,
    @SerialName("university_name") val universityName: String? = null,
    @SerialName("head_id") val headId: String,
    @SerialName("head_name") val headName: String? = null,
    @SerialName("profile_image_url") val profileImageUrl: String? = null,
    @SerialName("social_links") val socialLinks: List<SocialLinkDto> = emptyList(),
    val category: String? = null,
    val tags: List<String> = emptyList(),
    @SerialName("member_count") val memberCount: Int = 0,
    @SerialName("event_count") val eventCount: Int = 0,
    @SerialName("subscribers_count") val subscribersCount: Int = 0,
    @SerialName("viewer_is_subscribed") val viewerIsSubscribed: Boolean = false,
)

@Serializable
data class CreateSnoRequest(
    @SerialName("full_name") val fullName: String,
    val description: String? = null,
    @SerialName("university_id") val universityId: String,
    @SerialName("profile_image_url") val profileImageUrl: String? = null,
    val category: String? = null,
    val tags: List<String> = emptyList(),
)

@Serializable
data class SnoExistsResponse(
    val exists: Boolean,
)

@Serializable
data class SnoMembershipDto(
    val id: String,
    @SerialName("sno_id") val snoId: String,
    @SerialName("user_id") val userId: String,
    val status: String,
    val position: String,
    val role: String,
    @SerialName("created_at") val createdAt: String,
)

@Serializable
data class SnoMembershipRosterEntryDto(
    @SerialName("membership_id") val membershipId: String? = null,
    @SerialName("sno_id") val snoId: String,
    @SerialName("user_id") val userId: String,
    val email: String,
    @SerialName("first_name") val firstName: String,
    @SerialName("last_name") val lastName: String,
    @SerialName("middle_name") val middleName: String? = null,
    val status: String,
    val position: String,
    val role: String,
    @SerialName("is_owner") val isOwner: Boolean = false,
    @SerialName("created_at") val createdAt: String,
)

@Serializable
data class PublicSnoMemberDto(
    @SerialName("user_id") val userId: String,
    @SerialName("first_name") val firstName: String,
    @SerialName("last_name") val lastName: String,
    @SerialName("middle_name") val middleName: String? = null,
    @SerialName("profile_image_url") val profileImageUrl: String? = null,
    val role: String? = null,
    @SerialName("is_owner") val isOwner: Boolean = false,
    @SerialName("created_at") val createdAt: String,
)

@Serializable
data class SnoSubscriberDto(
    @SerialName("user_id") val userId: String,
    @SerialName("first_name") val firstName: String,
    @SerialName("last_name") val lastName: String,
    @SerialName("middle_name") val middleName: String? = null,
    @SerialName("profile_image_url") val profileImageUrl: String? = null,
    @SerialName("created_at") val createdAt: String,
)

// ── Notifications ────────────────────────────────────────────

@Serializable
data class NotificationDto(
    val id: String,
    @SerialName("user_id") val userId: String,
    val type: String = "system",
    val title: String,
    val body: String? = null,
    val payload: Map<String, String> = emptyMap(),
    @SerialName("is_read") val isRead: Boolean = false,
    @SerialName("read_at") val readAt: String? = null,
    @SerialName("target_type") val targetType: String? = null,
    @SerialName("target_id") val targetId: String? = null,
    @SerialName("actor_user_id") val actorUserId: String? = null,
    @SerialName("created_at") val createdAt: String,
)

// ── Health ───────────────────────────────────────────────────

@Serializable
data class HealthResponse(
    val status: String = "ok",
    val version: String = "0.1.0",
)
