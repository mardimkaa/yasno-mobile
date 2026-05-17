package ru.yasno.app.domain.social

import javax.inject.Inject

class LoadFeedPageUseCase
    @Inject
    constructor(
        private val socialRepository: SocialRepository,
    ) {
        suspend operator fun invoke(
            cursor: String? = null,
            limit: Int = 20,
        ): Result<CursorPage<FeedItem>> =
            socialRepository.getFeed(cursor, limit)
                .map { page -> page.copy(items = page.items.filter { it.hasPublicContent() }) }
    }

class LoadUserWallUseCase
    @Inject
    constructor(
        private val socialRepository: SocialRepository,
    ) {
        suspend operator fun invoke(
            userId: String,
            cursor: String? = null,
            limit: Int = 20,
        ): Result<CursorPage<WallItem>> =
            socialRepository.getUserWall(userId, cursor, limit)
                .map { page -> page.copy(items = page.items.filter { it.hasPublicContent() }) }
    }

class LoadSnoWallUseCase
    @Inject
    constructor(
        private val socialRepository: SocialRepository,
    ) {
        suspend operator fun invoke(
            snoId: String,
            cursor: String? = null,
            limit: Int = 20,
        ): Result<CursorPage<WallItem>> =
            socialRepository.getSnoWall(snoId, cursor, limit)
                .map { page -> page.copy(items = page.items.filter { it.hasPublicContent() }) }
    }

class LoadSnoPostsUseCase
    @Inject
    constructor(
        private val socialRepository: SocialRepository,
    ) {
        suspend operator fun invoke(snoId: String): Result<List<SocialPost>> = socialRepository.getSnoPosts(snoId)
    }

class LoadUserPostsUseCase
    @Inject
    constructor(
        private val socialRepository: SocialRepository,
    ) {
        suspend operator fun invoke(userId: String): Result<List<SocialPost>> = socialRepository.getUserPosts(userId)
    }

class CreateSnoPostUseCase
    @Inject
    constructor(
        private val socialRepository: SocialRepository,
    ) {
        suspend operator fun invoke(
            snoId: String,
            input: CreatePostInput,
        ): Result<SocialPost> {
            validateCreatePostInput(input)?.let { return Result.failure(IllegalArgumentException(it)) }
            return socialRepository.createSnoPost(snoId, input.normalized())
        }

        suspend operator fun invoke(
            snoId: String,
            body: String,
        ): Result<SocialPost> = invoke(snoId, CreatePostInput(body = body))
    }

class CreatePersonalPostUseCase
    @Inject
    constructor(
        private val socialRepository: SocialRepository,
    ) {
        suspend operator fun invoke(input: CreatePostInput): Result<SocialPost> {
            validateCreatePostInput(input)?.let { return Result.failure(IllegalArgumentException(it)) }
            return socialRepository.createPersonalPost(input.normalized())
        }

        suspend operator fun invoke(body: String): Result<SocialPost> = invoke(CreatePostInput(body = body))
    }

class UploadPostMediaUseCase
    @Inject
    constructor(
        private val socialRepository: SocialRepository,
    ) {
        suspend operator fun invoke(localUri: String): Result<PostMediaUpload> = socialRepository.uploadPostMediaAttachment(localUri)
    }

class TogglePostReactionUseCase
    @Inject
    constructor(
        private val socialRepository: SocialRepository,
    ) {
        suspend operator fun invoke(post: SocialPost): Result<SocialPost> =
            if (post.viewerReaction == "LIKE") {
                socialRepository.clearPostReaction(post.id)
            } else {
                socialRepository.setPostReaction(post.id, "LIKE")
            }
    }

class LoadPostCommentsUseCase
    @Inject
    constructor(
        private val socialRepository: SocialRepository,
    ) {
        suspend operator fun invoke(
            postId: String,
            cursor: String? = null,
            limit: Int = 20,
        ): Result<CursorPage<PostComment>> = socialRepository.getPostComments(postId, cursor, limit)
    }

class CreatePostCommentUseCase
    @Inject
    constructor(
        private val socialRepository: SocialRepository,
    ) {
        suspend operator fun invoke(
            postId: String,
            body: String,
        ): Result<PostComment> {
            val normalized = body.trim()
            if (normalized.length !in 1..1000) {
                return Result.failure(IllegalArgumentException("Комментарий должен содержать от 1 до 1000 символов"))
            }
            return socialRepository.createPostComment(postId, normalized)
        }
    }

class TogglePostCommentReactionUseCase
    @Inject
    constructor(
        private val socialRepository: SocialRepository,
    ) {
        suspend operator fun invoke(comment: PostComment): Result<PostComment> =
            socialRepository.togglePostCommentReaction(comment.id, "LIKE")
    }

class DeletePostCommentUseCase
    @Inject
    constructor(
        private val socialRepository: SocialRepository,
    ) {
        suspend operator fun invoke(
            postId: String,
            comment: PostComment,
        ): Result<Unit> = socialRepository.deletePostComment(postId, comment.id, comment.version)
    }

class UpdatePostCommentUseCase
    @Inject
    constructor(
        private val socialRepository: SocialRepository,
    ) {
        suspend operator fun invoke(
            postId: String,
            comment: PostComment,
            body: String,
        ): Result<PostComment> {
            val normalized = body.trim()
            if (normalized.length !in 1..1000) {
                return Result.failure(IllegalArgumentException("Комментарий должен содержать от 1 до 1000 символов"))
            }
            return socialRepository.updatePostComment(postId, comment.id, normalized, comment.version)
        }
    }

class PinSnoPostUseCase
    @Inject
    constructor(
        private val socialRepository: SocialRepository,
    ) {
        suspend operator fun invoke(
            snoId: String,
            postId: String,
        ): Result<SocialPost> = socialRepository.pinSnoPost(snoId, postId)
    }

class UnpinSnoPostUseCase
    @Inject
    constructor(
        private val socialRepository: SocialRepository,
    ) {
        suspend operator fun invoke(
            snoId: String,
            postId: String,
        ): Result<SocialPost> = socialRepository.unpinSnoPost(snoId, postId)
    }

class RepostPostUseCase
    @Inject
    constructor(
        private val socialRepository: SocialRepository,
    ) {
        suspend operator fun invoke(
            postId: String,
            body: String = "",
        ): Result<SocialPost> {
            val normalized = body.trim()
            if (normalized.length > MAX_POST_BODY_LENGTH) {
                return Result.failure(IllegalArgumentException("Текст репоста не должен превышать $MAX_POST_BODY_LENGTH символов"))
            }
            return socialRepository.repostPost(postId, normalized)
        }
    }

class LoadPostUseCase
    @Inject
    constructor(
        private val socialRepository: SocialRepository,
    ) {
        suspend operator fun invoke(postId: String): Result<SocialPost> = socialRepository.getPost(postId)
    }

class HidePostUseCase
    @Inject
    constructor(
        private val socialRepository: SocialRepository,
    ) {
        suspend operator fun invoke(
            post: SocialPost,
            reason: String = "OTHER",
        ): Result<SocialPost> = socialRepository.hidePost(post.id, reason, post.version)
    }

class DeletePostUseCase
    @Inject
    constructor(
        private val socialRepository: SocialRepository,
    ) {
        suspend operator fun invoke(post: SocialPost): Result<Unit> = socialRepository.deletePost(post.id, post.version)
    }

class RestorePostUseCase
    @Inject
    constructor(
        private val socialRepository: SocialRepository,
    ) {
        suspend operator fun invoke(
            post: SocialPost,
            reason: String = "OTHER",
        ): Result<SocialPost> = socialRepository.restorePost(post.id, reason, post.version)
    }

class ReportContentUseCase
    @Inject
    constructor(
        private val socialRepository: SocialRepository,
    ) {
        suspend operator fun invoke(
            targetType: String,
            targetId: String,
            reason: String,
        ): Result<ModerationCase> = socialRepository.report(targetType, targetId, reason)
    }

class LoadModerationCaseUseCase
    @Inject
    constructor(
        private val socialRepository: SocialRepository,
    ) {
        suspend operator fun invoke(caseId: String): Result<ModerationCase> = socialRepository.getModerationCase(caseId)
    }

class HideModerationCaseUseCase
    @Inject
    constructor(
        private val socialRepository: SocialRepository,
    ) {
        suspend operator fun invoke(
            case: ModerationCase,
            reason: String = "OTHER",
        ): Result<ModerationCase> = socialRepository.hideModerationCase(case.id, case.version, reason)
    }

class RestoreModerationCaseUseCase
    @Inject
    constructor(
        private val socialRepository: SocialRepository,
    ) {
        suspend operator fun invoke(
            case: ModerationCase,
            reason: String = "OTHER",
        ): Result<ModerationCase> = socialRepository.restoreModerationCase(case.id, case.version, reason)
    }

class CloseModerationCaseNoActionUseCase
    @Inject
    constructor(
        private val socialRepository: SocialRepository,
    ) {
        suspend operator fun invoke(
            case: ModerationCase,
            reason: String = "OTHER",
        ): Result<ModerationCase> = socialRepository.closeModerationCaseNoAction(case.id, case.version, reason)
    }

class LoadActivityUseCase
    @Inject
    constructor(
        private val socialRepository: SocialRepository,
    ) {
        suspend operator fun invoke(
            scopeType: String,
            scopeId: String,
            cursor: String? = null,
            limit: Int = 20,
        ): Result<CursorPage<ActivityEntry>> = socialRepository.getActivity(scopeType, scopeId, cursor, limit)
    }

private fun validateCreatePostInput(input: CreatePostInput): String? =
    when {
        input.body.length > MAX_POST_BODY_LENGTH -> "Текст публикации не должен превышать $MAX_POST_BODY_LENGTH символов"
        (input.media.size + input.mediaUrls.size) > MAX_POST_MEDIA_ITEMS -> "Можно прикрепить не больше $MAX_POST_MEDIA_ITEMS изображений"
        input.body.trim().isBlank() &&
            input.media.isEmpty() &&
            input.mediaUrls.isEmpty() &&
            input.attachedEventId.isNullOrBlank() &&
            input.repostOfPostId.isNullOrBlank() -> "Добавьте текст, изображение или мероприятие"
        else -> null
    }

private fun CreatePostInput.normalized(): CreatePostInput =
    copy(
        body = body.trim(),
        media = media.filter { it.url.isNotBlank() },
        mediaUrls = mediaUrls.map { it.trim() }.filter { it.isNotBlank() },
        attachedEventId = attachedEventId?.trim()?.takeIf { it.isNotBlank() },
        repostOfPostId = repostOfPostId?.trim()?.takeIf { it.isNotBlank() },
    )

private fun FeedItem.hasPublicContent(): Boolean = post != null || event != null

private fun WallItem.hasPublicContent(): Boolean = post != null || event != null

private const val MAX_POST_BODY_LENGTH = 4000
const val MAX_POST_MEDIA_ITEMS = 10
