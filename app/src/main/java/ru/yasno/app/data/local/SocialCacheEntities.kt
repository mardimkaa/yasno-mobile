package ru.yasno.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Stale-while-revalidate cache for the user's own profile data.
 * One row per (viewerUserId × subjectUserId) pair so multi-account
 * installs don't bleed state into each other.
 */
@Entity(tableName = "profile_cache", primaryKeys = ["viewerUserId", "userId"])
data class ProfileCacheEntity(
    val viewerUserId: String,
    val userId: String,
    val json: String,
    val etag: String?,
    val fetchedAt: Long,
)

@Entity(tableName = "public_profile_cache", primaryKeys = ["viewerUserId", "userId"])
data class PublicProfileCacheEntity(
    val viewerUserId: String,
    val userId: String,
    val json: String,
    val etag: String?,
    val fetchedAt: Long,
)

@Entity(tableName = "post_cache")
data class PostCacheEntity(
    @PrimaryKey val postId: String,
    val viewerUserId: String,
    val json: String,
    val version: Int,
    val etag: String?,
    val fetchedAt: Long,
)

/**
 * Wall page snapshot. scopeType ∈ {"USER", "SNO", "FEED"}.
 * cursor is "" for the first page.
 */
@Entity(
    tableName = "wall_cache",
    primaryKeys = ["viewerUserId", "scopeType", "scopeId", "cursor"],
)
data class WallCacheEntity(
    val viewerUserId: String,
    val scopeType: String,
    val scopeId: String,
    val cursor: String,
    val postIdsJson: String,
    val nextCursor: String?,
    val etag: String?,
    val fetchedAt: Long,
)

@Entity(tableName = "comment_cache")
data class CommentCacheEntity(
    @PrimaryKey val commentId: String,
    val postId: String,
    val viewerUserId: String,
    val json: String,
    val version: Int,
    val etag: String?,
    val fetchedAt: Long,
)

@Entity(
    tableName = "comments_cache",
    primaryKeys = ["viewerUserId", "postId", "cursor"],
)
data class CommentsPageCacheEntity(
    val viewerUserId: String,
    val postId: String,
    val cursor: String,
    val commentIdsJson: String,
    val nextCursor: String?,
    val etag: String?,
    val fetchedAt: Long,
)

/**
 * Local SHA-256 → URL dedup cache so the client can short-circuit re-uploads of files
 * it has already prepared once on this device.
 */
@Entity(tableName = "uploaded_image_cache")
data class UploadedImageCacheEntity(
    @PrimaryKey val sha256: String,
    val url: String,
    val mimeType: String,
    val sizeBytes: Long,
    val width: Int?,
    val height: Int?,
    val lastUsedAt: Long,
)
