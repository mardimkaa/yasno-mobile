package ru.yasno.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileCacheDao {
    @Query("SELECT * FROM profile_cache WHERE viewerUserId = :viewerUserId AND userId = :userId LIMIT 1")
    suspend fun get(
        viewerUserId: String,
        userId: String,
    ): ProfileCacheEntity?

    @Query("SELECT * FROM profile_cache WHERE viewerUserId = :viewerUserId AND userId = :userId LIMIT 1")
    fun observe(
        viewerUserId: String,
        userId: String,
    ): Flow<ProfileCacheEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ProfileCacheEntity)

    @Query("DELETE FROM profile_cache WHERE viewerUserId = :viewerUserId")
    suspend fun clearForViewer(viewerUserId: String)
}

@Dao
interface PublicProfileCacheDao {
    @Query("SELECT * FROM public_profile_cache WHERE viewerUserId = :viewerUserId AND userId = :userId LIMIT 1")
    suspend fun get(
        viewerUserId: String,
        userId: String,
    ): PublicProfileCacheEntity?

    @Query("SELECT * FROM public_profile_cache WHERE viewerUserId = :viewerUserId AND userId = :userId LIMIT 1")
    fun observe(
        viewerUserId: String,
        userId: String,
    ): Flow<PublicProfileCacheEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: PublicProfileCacheEntity)
}

@Dao
interface PostCacheDao {
    @Query("SELECT * FROM post_cache WHERE postId = :postId LIMIT 1")
    suspend fun get(postId: String): PostCacheEntity?

    @Query("SELECT * FROM post_cache WHERE postId = :postId LIMIT 1")
    fun observe(postId: String): Flow<PostCacheEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: PostCacheEntity)

    @Query("DELETE FROM post_cache WHERE postId = :postId")
    suspend fun delete(postId: String)
}

@Dao
interface WallCacheDao {
    @Query(
        "SELECT * FROM wall_cache WHERE viewerUserId = :viewerUserId AND scopeType = :scopeType " +
            "AND scopeId = :scopeId AND cursor = :cursor LIMIT 1",
    )
    suspend fun get(
        viewerUserId: String,
        scopeType: String,
        scopeId: String,
        cursor: String,
    ): WallCacheEntity?

    @Query(
        "SELECT * FROM wall_cache WHERE viewerUserId = :viewerUserId AND scopeType = :scopeType " +
            "AND scopeId = :scopeId AND cursor = :cursor LIMIT 1",
    )
    fun observe(
        viewerUserId: String,
        scopeType: String,
        scopeId: String,
        cursor: String,
    ): Flow<WallCacheEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: WallCacheEntity)

    @Query("DELETE FROM wall_cache WHERE viewerUserId = :viewerUserId AND scopeType = :scopeType AND scopeId = :scopeId")
    suspend fun clearScope(
        viewerUserId: String,
        scopeType: String,
        scopeId: String,
    )
}

@Dao
interface CommentCacheDao {
    @Query("SELECT * FROM comment_cache WHERE commentId = :commentId LIMIT 1")
    suspend fun get(commentId: String): CommentCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CommentCacheEntity)

    @Query(
        "SELECT * FROM comments_cache WHERE viewerUserId = :viewerUserId AND postId = :postId " +
            "AND cursor = :cursor LIMIT 1",
    )
    suspend fun getPage(
        viewerUserId: String,
        postId: String,
        cursor: String,
    ): CommentsPageCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPage(entity: CommentsPageCacheEntity)

    @Query("DELETE FROM comments_cache WHERE postId = :postId")
    suspend fun clearForPost(postId: String)
}

@Dao
interface UploadedImageCacheDao {
    @Query("SELECT * FROM uploaded_image_cache WHERE sha256 = :sha256 LIMIT 1")
    suspend fun get(sha256: String): UploadedImageCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: UploadedImageCacheEntity)

    @Query("UPDATE uploaded_image_cache SET lastUsedAt = :now WHERE sha256 = :sha256")
    suspend fun touch(
        sha256: String,
        now: Long,
    )

    @Query("DELETE FROM uploaded_image_cache WHERE lastUsedAt < :before")
    suspend fun pruneOlderThan(before: Long)
}
