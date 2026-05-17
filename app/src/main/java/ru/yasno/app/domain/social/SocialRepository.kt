package ru.yasno.app.domain.social

interface SocialRepository {
    suspend fun getFeed(
        cursor: String? = null,
        limit: Int = 20,
    ): Result<CursorPage<FeedItem>>

    suspend fun getUserWall(
        userId: String,
        cursor: String? = null,
        limit: Int = 20,
    ): Result<CursorPage<WallItem>>

    suspend fun getSnoWall(
        snoId: String,
        cursor: String? = null,
        limit: Int = 20,
    ): Result<CursorPage<WallItem>>

    suspend fun getSnoPosts(snoId: String): Result<List<SocialPost>>

    suspend fun getUserPosts(userId: String): Result<List<SocialPost>>

    suspend fun getPost(postId: String): Result<SocialPost>

    suspend fun createSnoPost(
        snoId: String,
        input: CreatePostInput,
    ): Result<SocialPost>

    suspend fun createPersonalPost(input: CreatePostInput): Result<SocialPost>

    suspend fun uploadPostMedia(localUri: String): Result<String>

    suspend fun uploadPostMediaAttachment(localUri: String): Result<PostMediaUpload> =
        uploadPostMedia(localUri).map { url ->
            PostMediaUpload(
                url = url,
                sha256 = "",
                mimeType = "image/jpeg",
                sizeBytes = 0L,
            )
        }

    suspend fun setPostReaction(
        postId: String,
        type: String = "LIKE",
    ): Result<SocialPost>

    suspend fun clearPostReaction(postId: String): Result<SocialPost>

    suspend fun getPostReactions(
        postId: String,
        cursor: String? = null,
        limit: Int = 20,
    ): Result<CursorPage<ReactionActor>> = Result.failure(UnsupportedOperationException("Post reactions list is not implemented"))

    suspend fun getPostComments(
        postId: String,
        cursor: String? = null,
        limit: Int = 20,
    ): Result<CursorPage<PostComment>>

    suspend fun createPostComment(
        postId: String,
        body: String,
    ): Result<PostComment>

    suspend fun togglePostCommentReaction(
        commentId: String,
        type: String = "LIKE",
    ): Result<PostComment> = Result.failure(UnsupportedOperationException("Comment reactions are not implemented"))

    suspend fun deletePostComment(
        postId: String,
        commentId: String,
        expectedVersion: Int,
    ): Result<Unit>

    suspend fun updatePostComment(
        postId: String,
        commentId: String,
        body: String,
        expectedVersion: Int,
    ): Result<PostComment>

    suspend fun pinSnoPost(
        snoId: String,
        postId: String,
    ): Result<SocialPost>

    suspend fun unpinSnoPost(
        snoId: String,
        postId: String,
    ): Result<SocialPost>

    suspend fun repostPost(
        postId: String,
        body: String = "",
    ): Result<SocialPost>

    suspend fun updatePost(
        postId: String,
        body: String,
        expectedVersion: Int,
    ): Result<SocialPost>

    suspend fun deletePost(
        postId: String,
        expectedVersion: Int,
    ): Result<Unit>

    suspend fun hidePost(
        postId: String,
        reason: String,
        expectedVersion: Int,
    ): Result<SocialPost>

    suspend fun restorePost(
        postId: String,
        reason: String,
        expectedVersion: Int,
    ): Result<SocialPost>

    suspend fun report(
        targetType: String,
        targetId: String,
        reason: String,
        comment: String = "",
    ): Result<ModerationCase>

    suspend fun getModerationCase(caseId: String): Result<ModerationCase>

    suspend fun getModerationCases(
        scopeType: String? = null,
        scopeId: String? = null,
    ): Result<List<ModerationCase>>

    suspend fun hideModerationCase(
        caseId: String,
        expectedVersion: Int,
        reason: String = "OTHER",
    ): Result<ModerationCase>

    suspend fun restoreModerationCase(
        caseId: String,
        expectedVersion: Int,
        reason: String = "OTHER",
    ): Result<ModerationCase>

    suspend fun closeModerationCaseNoAction(
        caseId: String,
        expectedVersion: Int,
        reason: String = "OTHER",
    ): Result<ModerationCase>

    suspend fun getActivity(
        scopeType: String,
        scopeId: String,
        cursor: String? = null,
        limit: Int = 20,
    ): Result<CursorPage<ActivityEntry>>
}
