package ru.yasno.app.domain.social

import ru.yasno.app.domain.events.Event

data class PostMedia(
    val id: String,
    val url: String,
    val mimeType: String,
    val sha256: String? = null,
    val sizeBytes: Long? = null,
    val width: Int? = null,
    val height: Int? = null,
    val sortOrder: Int = 0,
)

data class PostMediaUpload(
    val url: String,
    val sha256: String,
    val mimeType: String,
    val sizeBytes: Long,
    val width: Int? = null,
    val height: Int? = null,
)

data class CreatePostInput(
    val body: String = "",
    val media: List<PostMediaUpload> = emptyList(),
    val mediaUrls: List<String> = emptyList(),
    val attachedEventId: String? = null,
    val repostOfPostId: String? = null,
)

data class PostReactionSummary(
    val likesCount: Int = 0,
)

data class RepostedPostPreview(
    val id: String,
    val authorUserId: String,
    val authorName: String,
    val authorProfileImageUrl: String? = null,
    val snoId: String? = null,
    val snoName: String? = null,
    val snoProfileImageUrl: String? = null,
    val body: String = "",
    val media: List<PostMedia> = emptyList(),
    val attachedEvent: Event? = null,
    val createdAt: String,
    val canViewHistory: Boolean = false,
)

data class SocialPost(
    val id: String,
    val authorUserId: String,
    val authorName: String,
    val authorProfileImageUrl: String? = null,
    val snoId: String? = null,
    val snoName: String? = null,
    val snoProfileImageUrl: String? = null,
    val body: String,
    val media: List<PostMedia> = emptyList(),
    val attachedEvent: Event? = null,
    val reactionSummary: PostReactionSummary = PostReactionSummary(),
    val viewerReaction: String? = null,
    val commentsCount: Int = 0,
    val commentsPreview: List<PostComment> = emptyList(),
    val repostsCount: Int = 0,
    val repostOf: RepostedPostPreview? = null,
    val visibility: String = "VISIBLE",
    val version: Int = 1,
    val pinnedAt: String? = null,
    val createdAt: String,
    val updatedAt: String,
    val canEdit: Boolean = false,
    val canDelete: Boolean = false,
    val canHide: Boolean = false,
    val canRestore: Boolean = false,
    val canComment: Boolean = true,
    val canRepost: Boolean = true,
    val canViewHistory: Boolean = false,
    val isPinned: Boolean = false,
    val canPin: Boolean = false,
)

data class PostComment(
    val id: String,
    val postId: String,
    val authorUserId: String,
    val authorName: String,
    val authorProfileImageUrl: String? = null,
    val body: String,
    val version: Int = 1,
    val createdAt: String,
    val updatedAt: String,
    val reactionSummary: PostReactionSummary = PostReactionSummary(),
    val viewerReaction: String? = null,
    val canDelete: Boolean = false,
    val canEdit: Boolean = false,
)

data class ReactionActor(
    val userId: String,
    val userName: String,
    val profileImageUrl: String? = null,
    val type: String,
    val createdAt: String,
)

data class FeedItem(
    val id: String,
    val itemType: String,
    val sourceType: String,
    val sourceId: String,
    val sourceName: String = "",
    val targetType: String,
    val targetId: String,
    val actorUserId: String = "",
    val actorName: String = "",
    val snoId: String = "",
    val snoName: String = "",
    val eventId: String = "",
    val postId: String = "",
    val summary: String,
    val createdAt: String,
    val post: SocialPost? = null,
    val event: Event? = null,
)

data class WallItem(
    val id: String,
    val itemType: String,
    val targetType: String,
    val targetId: String,
    val actorUserId: String = "",
    val actorName: String = "",
    val snoId: String = "",
    val snoName: String = "",
    val eventId: String = "",
    val postId: String = "",
    val summary: String,
    val createdAt: String,
    val rankTime: String,
    val post: SocialPost? = null,
    val event: Event? = null,
    val activity: ActivityEntry? = null,
)

data class ActivityEntry(
    val id: String,
    val scopeType: String,
    val scopeId: String,
    val actorUserId: String = "",
    val actorName: String = "",
    val type: String,
    val targetType: String,
    val targetId: String,
    val summary: String,
    val visibility: String,
    val createdAt: String,
)

data class AuditEntry(
    val id: String,
    val actorUserId: String = "",
    val actorName: String = "",
    val action: String,
    val targetType: String,
    val targetId: String,
    val before: Map<String, String> = emptyMap(),
    val after: Map<String, String> = emptyMap(),
    val metadata: Map<String, String> = emptyMap(),
    val createdAt: String,
)

data class CursorPage<T>(
    val items: List<T>,
    val nextCursor: String? = null,
    val hasMore: Boolean = false,
)

data class ModerationCase(
    val id: String,
    val targetType: String,
    val targetId: String,
    val scopeType: String,
    val scopeId: String,
    val status: String,
    val reason: String,
    val version: Int,
)

data class VersionConflict(
    val entityType: String,
    val entityId: String,
    val expectedVersion: Int?,
    val actualVersion: Int,
    val serverUpdatedAt: String = "",
    val conflictingFields: List<String> = emptyList(),
    override val message: String = "Данные были изменены другим пользователем",
) : RuntimeException(message)
