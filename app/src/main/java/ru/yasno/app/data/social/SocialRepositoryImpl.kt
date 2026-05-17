package ru.yasno.app.data.social

import com.squareup.moshi.Moshi
import ru.yasno.app.data.remote.CreatePostCommentRequest
import ru.yasno.app.data.remote.CreatePostRequest
import ru.yasno.app.data.remote.CreateRepostRequest
import ru.yasno.app.data.remote.ModerationActionRequest
import ru.yasno.app.data.remote.PostMediaInputRequest
import ru.yasno.app.data.remote.PostReactionRequest
import ru.yasno.app.data.remote.ServerAssetUrlResolver
import ru.yasno.app.data.remote.UpdatePostCommentRequest
import ru.yasno.app.data.remote.UpdatePostRequest
import ru.yasno.app.data.remote.YasnoApi
import ru.yasno.app.data.remote.toActivityEntry
import ru.yasno.app.data.remote.toConflictAwareRepositoryError
import ru.yasno.app.data.remote.toCursorPage
import ru.yasno.app.data.remote.toFeedItem
import ru.yasno.app.data.remote.toModerationCase
import ru.yasno.app.data.remote.toPostComment
import ru.yasno.app.data.remote.toReactionActor
import ru.yasno.app.data.remote.toSocialPost
import ru.yasno.app.data.remote.toWallItem
import ru.yasno.app.data.shared.SessionStateStore
import ru.yasno.app.data.upload.SmartImageUploader
import ru.yasno.app.data.upload.UploadScope
import ru.yasno.app.domain.social.ActivityEntry
import ru.yasno.app.domain.social.CreatePostInput
import ru.yasno.app.domain.social.CursorPage
import ru.yasno.app.domain.social.FeedItem
import ru.yasno.app.domain.social.ModerationCase
import ru.yasno.app.domain.social.PostComment
import ru.yasno.app.domain.social.PostMediaUpload
import ru.yasno.app.domain.social.ReactionActor
import ru.yasno.app.domain.social.SocialPost
import ru.yasno.app.domain.social.SocialRepository
import ru.yasno.app.domain.social.VersionConflict
import ru.yasno.app.domain.social.WallItem
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SocialRepositoryImpl
    @Inject
    constructor(
        private val api: YasnoApi,
        private val sessionStateStore: SessionStateStore,
        private val moshi: Moshi,
        private val imageUploader: SmartImageUploader,
    ) : SocialRepository {
        private val serverAssetUrlResolver = ServerAssetUrlResolver()

        override suspend fun getFeed(
            cursor: String?,
            limit: Int,
        ): Result<CursorPage<FeedItem>> =
            safeCall {
                api.getFeed(cursor, limit).toCursorPage { it.toFeedItem() }.also { page ->
                    Timber.d(
                        "SocialRepository: feed page items=%d postsWithMedia=%d events=%d nextCursor=%s",
                        page.items.size,
                        page.items.count { it.post?.media?.isNotEmpty() == true },
                        page.items.count { it.event != null },
                        page.nextCursor ?: "<none>",
                    )
                }
            }

        override suspend fun getUserWall(
            userId: String,
            cursor: String?,
            limit: Int,
        ): Result<CursorPage<WallItem>> =
            safeCall {
                api.getUserWall(userId, cursor, limit).toCursorPage { it.toWallItem() }.also { page ->
                    Timber.d(
                        "SocialRepository: user wall userId=%s items=%d postsWithMedia=%d nextCursor=%s",
                        userId,
                        page.items.size,
                        page.items.count { it.post?.media?.isNotEmpty() == true },
                        page.nextCursor ?: "<none>",
                    )
                }
            }

        override suspend fun getSnoWall(
            snoId: String,
            cursor: String?,
            limit: Int,
        ): Result<CursorPage<WallItem>> =
            safeCall {
                api.getSnoWall(snoId, cursor, limit).toCursorPage { it.toWallItem() }.also { page ->
                    Timber.d(
                        "SocialRepository: sno wall snoId=%s items=%d postsWithMedia=%d nextCursor=%s",
                        snoId,
                        page.items.size,
                        page.items.count { it.post?.media?.isNotEmpty() == true },
                        page.nextCursor ?: "<none>",
                    )
                }
            }

        override suspend fun getSnoPosts(snoId: String): Result<List<SocialPost>> =
            safeCall {
                api.getSnoPosts(snoId).map { it.toSocialPost() }
            }

        override suspend fun getUserPosts(userId: String): Result<List<SocialPost>> =
            safeCall {
                api.getUserPosts(userId).map { it.toSocialPost() }
            }

        override suspend fun getPost(postId: String): Result<SocialPost> =
            safeCall {
                api.getPost(postId).toSocialPost().also { post ->
                    Timber.d(
                        "SocialRepository: post loaded id=%s mediaCount=%d media=%s",
                        post.id,
                        post.media.size,
                        post.media.joinToString { it.url },
                    )
                }
            }

        override suspend fun createSnoPost(
            snoId: String,
            input: CreatePostInput,
        ): Result<SocialPost> =
            safeCall {
                val request = input.toCreatePostRequest()
                Timber.d(
                    "SocialRepository: create SNO post snoId=%s bodyChars=%d mediaCount=%d attachedEventId=%s media=%s",
                    snoId,
                    request.body?.length ?: 0,
                    request.mediaUrls.size,
                    request.attachedEventId ?: "<none>",
                    request.mediaUrls.joinToString(),
                )
                api.createSnoPost(snoId, request).toSocialPost().also { post ->
                    Timber.d(
                        "SocialRepository: created SNO post id=%s mediaCount=%d media=%s",
                        post.id,
                        post.media.size,
                        post.media.joinToString { it.url },
                    )
                }
            }

        override suspend fun createPersonalPost(input: CreatePostInput): Result<SocialPost> =
            safeCall {
                val request = input.toCreatePostRequest()
                Timber.d(
                    "SocialRepository: create personal post bodyChars=%d mediaCount=%d attachedEventId=%s media=%s",
                    request.body?.length ?: 0,
                    request.mediaUrls.size,
                    request.attachedEventId ?: "<none>",
                    request.mediaUrls.joinToString(),
                )
                api.createPersonalPost(request).toSocialPost().also { post ->
                    Timber.d(
                        "SocialRepository: created personal post id=%s mediaCount=%d media=%s",
                        post.id,
                        post.media.size,
                        post.media.joinToString { it.url },
                    )
                }
            }

        override suspend fun uploadPostMedia(localUri: String): Result<String> = uploadPostMediaAttachment(localUri).map { it.url }

        override suspend fun uploadPostMediaAttachment(localUri: String): Result<PostMediaUpload> =
            safeCall {
                Timber.d("SocialRepository: upload post media localUri=%s", localUri)
                imageUploader.upload(localUri, UploadScope.PostMedia).let { uploaded ->
                    PostMediaUpload(
                        url = serverAssetUrlResolver.toPortableUploadReference(uploaded.url),
                        sha256 = uploaded.sha256,
                        mimeType = uploaded.mimeType,
                        sizeBytes = uploaded.sizeBytes,
                        width = uploaded.width,
                        height = uploaded.height,
                    )
                }.also { media ->
                    Timber.d("SocialRepository: upload post media success localUri=%s portableUrl=%s", localUri, media.url)
                }
            }

        override suspend fun setPostReaction(
            postId: String,
            type: String,
        ): Result<SocialPost> =
            safeCall {
                api.setPostReaction(postId, PostReactionRequest(type)).toSocialPost()
            }

        override suspend fun clearPostReaction(postId: String): Result<SocialPost> =
            safeCall {
                api.clearPostReaction(postId).toSocialPost()
            }

        override suspend fun getPostReactions(
            postId: String,
            cursor: String?,
            limit: Int,
        ): Result<CursorPage<ReactionActor>> =
            safeCall {
                api.getPostReactions(postId, cursor, limit).toCursorPage { it.toReactionActor() }
            }

        override suspend fun getPostComments(
            postId: String,
            cursor: String?,
            limit: Int,
        ): Result<CursorPage<PostComment>> =
            safeCall {
                api.getPostComments(postId, cursor, limit).toCursorPage { it.toPostComment() }
            }

        override suspend fun createPostComment(
            postId: String,
            body: String,
        ): Result<PostComment> =
            safeCall {
                api.createPostComment(postId, CreatePostCommentRequest(body)).toPostComment()
            }

        override suspend fun togglePostCommentReaction(
            commentId: String,
            type: String,
        ): Result<PostComment> =
            safeCall {
                api.togglePostCommentReaction(commentId, PostReactionRequest(type)).toPostComment()
            }

        override suspend fun deletePostComment(
            postId: String,
            commentId: String,
            expectedVersion: Int,
        ): Result<Unit> =
            safeCall {
                api.deletePostComment(postId, commentId, expectedVersion)
            }

        override suspend fun updatePostComment(
            postId: String,
            commentId: String,
            body: String,
            expectedVersion: Int,
        ): Result<PostComment> =
            safeCall {
                api.updatePostComment(
                    postId = postId,
                    commentId = commentId,
                    body = UpdatePostCommentRequest(body = body, expectedVersion = expectedVersion),
                ).toPostComment()
            }

        override suspend fun pinSnoPost(
            snoId: String,
            postId: String,
        ): Result<SocialPost> =
            safeCall {
                api.pinSnoPost(snoId, postId).toSocialPost()
            }

        override suspend fun unpinSnoPost(
            snoId: String,
            postId: String,
        ): Result<SocialPost> =
            safeCall {
                api.unpinSnoPost(snoId, postId).toSocialPost()
            }

        override suspend fun repostPost(
            postId: String,
            body: String,
        ): Result<SocialPost> =
            safeCall {
                api.repostPost(postId, CreateRepostRequest(body.takeIf { it.isNotBlank() })).toSocialPost()
            }

        override suspend fun updatePost(
            postId: String,
            body: String,
            expectedVersion: Int,
        ): Result<SocialPost> =
            safeCall {
                api.updatePost(postId, UpdatePostRequest(body = body, expectedVersion = expectedVersion)).toSocialPost()
            }

        override suspend fun deletePost(
            postId: String,
            expectedVersion: Int,
        ): Result<Unit> =
            safeCall {
                api.deletePost(postId, expectedVersion)
            }

        override suspend fun hidePost(
            postId: String,
            reason: String,
            expectedVersion: Int,
        ): Result<SocialPost> =
            safeCall {
                api.hidePost(postId, ModerationActionRequest(reason = reason, expectedVersion = expectedVersion)).toSocialPost()
            }

        override suspend fun restorePost(
            postId: String,
            reason: String,
            expectedVersion: Int,
        ): Result<SocialPost> =
            safeCall {
                api.restorePost(postId, ModerationActionRequest(reason = reason, expectedVersion = expectedVersion)).toSocialPost()
            }

        override suspend fun report(
            targetType: String,
            targetId: String,
            reason: String,
            comment: String,
        ): Result<ModerationCase> =
            safeCall {
                api.reportTarget(
                    targetType.lowercase(),
                    targetId,
                    ModerationActionRequest(
                        reason = reason,
                        comment =
                            comment.takeIf {
                                it.isNotBlank()
                            },
                    ),
                ).toModerationCase()
            }

        override suspend fun getModerationCase(caseId: String): Result<ModerationCase> =
            safeCall {
                api.getModerationCase(caseId).toModerationCase()
            }

        override suspend fun getModerationCases(
            scopeType: String?,
            scopeId: String?,
        ): Result<List<ModerationCase>> =
            safeCall {
                api.getModerationCases(scopeType = scopeType, scopeId = scopeId).map { it.toModerationCase() }
            }

        override suspend fun hideModerationCase(
            caseId: String,
            expectedVersion: Int,
            reason: String,
        ): Result<ModerationCase> =
            safeCall {
                api.hideModerationCase(
                    caseId,
                    ModerationActionRequest(reason = reason, expectedVersion = expectedVersion),
                ).toModerationCase()
            }

        override suspend fun restoreModerationCase(
            caseId: String,
            expectedVersion: Int,
            reason: String,
        ): Result<ModerationCase> =
            safeCall {
                api.restoreModerationCase(
                    caseId,
                    ModerationActionRequest(reason = reason, expectedVersion = expectedVersion),
                ).toModerationCase()
            }

        override suspend fun closeModerationCaseNoAction(
            caseId: String,
            expectedVersion: Int,
            reason: String,
        ): Result<ModerationCase> =
            safeCall {
                api.closeModerationCaseNoAction(
                    caseId,
                    ModerationActionRequest(reason = reason, expectedVersion = expectedVersion),
                ).toModerationCase()
            }

        override suspend fun getActivity(
            scopeType: String,
            scopeId: String,
            cursor: String?,
            limit: Int,
        ): Result<CursorPage<ActivityEntry>> =
            safeCall {
                when (val apiScope = scopeType.toActivityApiScope()) {
                    "posts" -> api.getPostActivity(scopeId, cursor, limit)
                    "users", "sno", "events" -> api.getActivity(apiScope, scopeId, cursor, limit)
                    else -> throw IllegalArgumentException("Неподдерживаемый тип истории: $scopeType")
                }.toCursorPage { it.toActivityEntry() }
            }

        private suspend fun <T> safeCall(block: suspend () -> T): Result<T> {
            sessionStateStore.ensureLoaded()
            return runCatching { block() }.fold(
                onSuccess = { Result.success(it) },
                onFailure = { error ->
                    if (error is VersionConflict) {
                        Result.failure(error)
                    } else {
                        Result.failure(error.toConflictAwareRepositoryError(moshi))
                    }
                },
            )
        }
    }

private fun CreatePostInput.toCreatePostRequest(): CreatePostRequest =
    CreatePostRequest(
        body = body.takeIf { it.isNotBlank() },
        media =
            media.map {
                PostMediaInputRequest(
                    url = it.url,
                    sha256 = it.sha256,
                    mimeType = it.mimeType,
                    sizeBytes = it.sizeBytes,
                    width = it.width,
                    height = it.height,
                )
            },
        mediaUrls = mediaUrls.takeIf { media.isEmpty() }.orEmpty(),
        attachedEventId = attachedEventId,
        repostOfPostId = repostOfPostId,
    )

private fun String.toActivityApiScope(): String =
    when (uppercase()) {
        "USER", "USERS" -> "users"
        "SNO" -> "sno"
        "EVENT", "EVENTS" -> "events"
        "POST", "POSTS" -> "posts"
        else -> this
    }
