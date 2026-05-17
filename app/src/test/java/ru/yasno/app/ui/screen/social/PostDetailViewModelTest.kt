package ru.yasno.app.ui.screen.social

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import ru.yasno.app.domain.social.ActivityEntry
import ru.yasno.app.domain.social.CreatePostCommentUseCase
import ru.yasno.app.domain.social.CreatePostInput
import ru.yasno.app.domain.social.CursorPage
import ru.yasno.app.domain.social.DeletePostCommentUseCase
import ru.yasno.app.domain.social.DeletePostUseCase
import ru.yasno.app.domain.social.FeedItem
import ru.yasno.app.domain.social.HidePostUseCase
import ru.yasno.app.domain.social.LoadPostCommentsUseCase
import ru.yasno.app.domain.social.LoadPostUseCase
import ru.yasno.app.domain.social.ModerationCase
import ru.yasno.app.domain.social.PostComment
import ru.yasno.app.domain.social.PostReactionSummary
import ru.yasno.app.domain.social.ReportContentUseCase
import ru.yasno.app.domain.social.RepostPostUseCase
import ru.yasno.app.domain.social.RestorePostUseCase
import ru.yasno.app.domain.social.SocialPost
import ru.yasno.app.domain.social.SocialRepository
import ru.yasno.app.domain.social.TogglePostReactionUseCase
import ru.yasno.app.domain.social.WallItem
import ru.yasno.app.testutil.MainDispatcherRule

@OptIn(ExperimentalCoroutinesApi::class)
class PostDetailViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun init_loadsPostAndComments() =
        runTest {
            val repository = FakePostDetailSocialRepository()
            val viewModel = newViewModel(repository)
            advanceUntilIdle()

            assertThat(viewModel.uiState.value.post?.id).isEqualTo("post-1")
            assertThat(viewModel.uiState.value.comments.map { it.id }).containsExactly("comment-1")
        }

    @Test
    fun init_loadsCommentsUsingCanonicalLoadedPostId() =
        runTest {
            val repository = FakePostDetailSocialRepository(loadedPostId = "post-canonical")
            val viewModel =
                newViewModel(
                    repository = repository,
                    savedStateHandle = SavedStateHandle(mapOf("postId" to "legacy-route-id")),
                )
            advanceUntilIdle()

            assertThat(repository.loadedCommentPostIds).containsExactly("post-canonical")
            assertThat(viewModel.uiState.value.post?.id).isEqualTo("post-canonical")
        }

    @Test
    fun sendComment_prependsCommentAndClearsDraft() =
        runTest {
            val repository = FakePostDetailSocialRepository()
            val viewModel = newViewModel(repository)
            advanceUntilIdle()

            viewModel.onCommentBodyChange("  Новый комментарий  ")
            viewModel.sendComment()
            advanceUntilIdle()

            assertThat(repository.createdComments).containsExactly("post-1" to "Новый комментарий")
            assertThat(viewModel.uiState.value.commentBody).isEmpty()
            assertThat(viewModel.uiState.value.comments.first().body).isEqualTo("Новый комментарий")
            assertThat(viewModel.uiState.value.post?.commentsCount).isEqualTo(2)
        }

    @Test
    fun toggleReaction_updatesPostFromRepository() =
        runTest {
            val repository = FakePostDetailSocialRepository()
            val viewModel = newViewModel(repository)
            advanceUntilIdle()

            viewModel.toggleReaction()
            advanceUntilIdle()

            assertThat(repository.reactionRequests).containsExactly("set:post-1:LIKE")
            assertThat(viewModel.uiState.value.post?.viewerReaction).isEqualTo("LIKE")
            assertThat(viewModel.uiState.value.post?.reactionSummary?.likesCount).isEqualTo(1)
        }

    @Test
    fun repost_emitsSuccessMessageAndUpdatesCounter() =
        runTest {
            val repository = FakePostDetailSocialRepository()
            val viewModel = newViewModel(repository)
            advanceUntilIdle()

            viewModel.effects.test {
                viewModel.repost()
                advanceUntilIdle()

                assertThat(awaitItem()).isEqualTo(PostDetailEffect.ShowMessage("Репост опубликован"))
                assertThat(repository.repostRequests).containsExactly("post-1" to "")
                assertThat(viewModel.uiState.value.post?.repostsCount).isEqualTo(1)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun init_withFocusCommentsFlag_requestsCommentsFocus() =
        runTest {
            val repository = FakePostDetailSocialRepository()
            val viewModel =
                newViewModel(
                    repository = repository,
                    savedStateHandle = SavedStateHandle(mapOf("postId" to "post-1", "focusComments" to true)),
                )
            advanceUntilIdle()

            assertThat(viewModel.uiState.value.shouldFocusComments).isTrue()
            viewModel.onCommentsFocusConsumed()
            assertThat(viewModel.uiState.value.shouldFocusComments).isFalse()
        }

    @Test
    fun deletePost_emitsCloseEffect() =
        runTest {
            val repository = FakePostDetailSocialRepository()
            val viewModel = newViewModel(repository)
            advanceUntilIdle()

            viewModel.effects.test {
                viewModel.deletePost()
                advanceUntilIdle()

                assertThat(repository.deletedPosts).containsExactly("post-1")
                assertThat(awaitItem()).isEqualTo(PostDetailEffect.CloseWithMessage("Публикация удалена"))
                cancelAndIgnoreRemainingEvents()
            }
        }

    private fun newViewModel(
        repository: FakePostDetailSocialRepository,
        savedStateHandle: SavedStateHandle = SavedStateHandle(mapOf("postId" to "post-1")),
    ): PostDetailViewModel =
        PostDetailViewModel(
            savedStateHandle = savedStateHandle,
            loadPostUseCase = LoadPostUseCase(repository),
            loadPostCommentsUseCase = LoadPostCommentsUseCase(repository),
            createPostCommentUseCase = CreatePostCommentUseCase(repository),
            deletePostCommentUseCase = DeletePostCommentUseCase(repository),
            deletePostUseCase = DeletePostUseCase(repository),
            togglePostReactionUseCase = TogglePostReactionUseCase(repository),
            repostPostUseCase = RepostPostUseCase(repository),
            hidePostUseCase = HidePostUseCase(repository),
            restorePostUseCase = RestorePostUseCase(repository),
            reportContentUseCase = ReportContentUseCase(repository),
        )
}

private class FakePostDetailSocialRepository(
    private val loadedPostId: String = "post-1",
) : SocialRepository {
    val createdComments = mutableListOf<Pair<String, String>>()
    val reactionRequests = mutableListOf<String>()
    val repostRequests = mutableListOf<Pair<String, String>>()
    val deletedPosts = mutableListOf<String>()
    val loadedCommentPostIds = mutableListOf<String>()

    override suspend fun getPost(postId: String): Result<SocialPost> = Result.success(post())

    override suspend fun getPostComments(
        postId: String,
        cursor: String?,
        limit: Int,
    ): Result<CursorPage<PostComment>> {
        loadedCommentPostIds += postId
        return Result.success(
            CursorPage(
                items =
                    listOf(
                        PostComment(
                            id = "comment-1",
                            postId = postId,
                            authorUserId = "user-2",
                            authorName = "Anna",
                            body = "Первый комментарий",
                            createdAt = "2026-04-22T08:01:00Z",
                            updatedAt = "2026-04-22T08:01:00Z",
                        ),
                    ),
            ),
        )
    }

    override suspend fun createPostComment(
        postId: String,
        body: String,
    ): Result<PostComment> {
        createdComments += postId to body
        return Result.success(
            PostComment(
                id = "comment-2",
                postId = postId,
                authorUserId = "user-1",
                authorName = "Ivan Petrov",
                body = body,
                createdAt = "2026-04-22T08:02:00Z",
                updatedAt = "2026-04-22T08:02:00Z",
                canDelete = true,
            ),
        )
    }

    override suspend fun setPostReaction(
        postId: String,
        type: String,
    ): Result<SocialPost> {
        reactionRequests += "set:$postId:$type"
        return Result.success(post().copy(viewerReaction = type, reactionSummary = PostReactionSummary(likesCount = 1)))
    }

    override suspend fun clearPostReaction(postId: String): Result<SocialPost> {
        reactionRequests += "clear:$postId"
        return Result.success(post())
    }

    override suspend fun repostPost(
        postId: String,
        body: String,
    ): Result<SocialPost> {
        repostRequests += postId to body
        return Result.success(post().copy(id = "repost-1"))
    }

    override suspend fun getFeed(
        cursor: String?,
        limit: Int,
    ): Result<CursorPage<FeedItem>> = Result.success(CursorPage(emptyList()))

    override suspend fun getUserWall(
        userId: String,
        cursor: String?,
        limit: Int,
    ): Result<CursorPage<WallItem>> = Result.success(CursorPage(emptyList()))

    override suspend fun getSnoWall(
        snoId: String,
        cursor: String?,
        limit: Int,
    ): Result<CursorPage<WallItem>> = Result.success(CursorPage(emptyList()))

    override suspend fun getSnoPosts(snoId: String): Result<List<SocialPost>> = Result.success(emptyList())

    override suspend fun getUserPosts(userId: String): Result<List<SocialPost>> = Result.success(emptyList())

    override suspend fun createSnoPost(
        snoId: String,
        input: CreatePostInput,
    ): Result<SocialPost> = Result.failure(UnsupportedOperationException())

    override suspend fun createPersonalPost(input: CreatePostInput): Result<SocialPost> = Result.failure(UnsupportedOperationException())

    override suspend fun uploadPostMedia(localUri: String): Result<String> = Result.failure(UnsupportedOperationException())

    override suspend fun deletePostComment(
        postId: String,
        commentId: String,
        expectedVersion: Int,
    ): Result<Unit> = Result.success(Unit)

    override suspend fun updatePostComment(
        postId: String,
        commentId: String,
        body: String,
        expectedVersion: Int,
    ): Result<PostComment> =
        Result.failure(
            UnsupportedOperationException(),
        )

    override suspend fun pinSnoPost(
        snoId: String,
        postId: String,
    ): Result<SocialPost> = Result.failure(UnsupportedOperationException())

    override suspend fun unpinSnoPost(
        snoId: String,
        postId: String,
    ): Result<SocialPost> = Result.failure(UnsupportedOperationException())

    override suspend fun updatePost(
        postId: String,
        body: String,
        expectedVersion: Int,
    ): Result<SocialPost> = Result.failure(UnsupportedOperationException())

    override suspend fun deletePost(
        postId: String,
        expectedVersion: Int,
    ): Result<Unit> = Result.success(Unit).also { deletedPosts += postId }

    override suspend fun hidePost(
        postId: String,
        reason: String,
        expectedVersion: Int,
    ): Result<SocialPost> = Result.failure(UnsupportedOperationException())

    override suspend fun restorePost(
        postId: String,
        reason: String,
        expectedVersion: Int,
    ): Result<SocialPost> = Result.failure(UnsupportedOperationException())

    override suspend fun report(
        targetType: String,
        targetId: String,
        reason: String,
        comment: String,
    ): Result<ModerationCase> = Result.failure(UnsupportedOperationException())

    override suspend fun getModerationCase(caseId: String): Result<ModerationCase> = Result.failure(UnsupportedOperationException())

    override suspend fun getModerationCases(
        scopeType: String?,
        scopeId: String?,
    ): Result<List<ModerationCase>> = Result.success(emptyList())

    override suspend fun hideModerationCase(
        caseId: String,
        expectedVersion: Int,
        reason: String,
    ): Result<ModerationCase> = Result.failure(UnsupportedOperationException())

    override suspend fun restoreModerationCase(
        caseId: String,
        expectedVersion: Int,
        reason: String,
    ): Result<ModerationCase> = Result.failure(UnsupportedOperationException())

    override suspend fun closeModerationCaseNoAction(
        caseId: String,
        expectedVersion: Int,
        reason: String,
    ): Result<ModerationCase> = Result.failure(UnsupportedOperationException())

    override suspend fun getActivity(
        scopeType: String,
        scopeId: String,
        cursor: String?,
        limit: Int,
    ): Result<CursorPage<ActivityEntry>> = Result.success(CursorPage(emptyList()))

    private fun post(): SocialPost =
        SocialPost(
            id = loadedPostId,
            authorUserId = "user-1",
            authorName = "Ivan Petrov",
            body = "Post body",
            commentsCount = 1,
            createdAt = "2026-04-22T08:00:00Z",
            updatedAt = "2026-04-22T08:00:00Z",
        )
}
