package ru.yasno.app.ui.screen.activity

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import ru.yasno.app.domain.social.ActivityEntry
import ru.yasno.app.domain.social.CreatePostInput
import ru.yasno.app.domain.social.CursorPage
import ru.yasno.app.domain.social.FeedItem
import ru.yasno.app.domain.social.LoadActivityUseCase
import ru.yasno.app.domain.social.ModerationCase
import ru.yasno.app.domain.social.PostComment
import ru.yasno.app.domain.social.SocialPost
import ru.yasno.app.domain.social.SocialRepository
import ru.yasno.app.domain.social.WallItem
import ru.yasno.app.testutil.MainDispatcherRule

class ActivityHistoryViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun init_loadsFirstPage() =
        runTest {
            val repository = FakeSocialRepository()
            repository.pages[null] =
                CursorPage(
                    items = listOf(activity("a1")),
                    nextCursor = "next",
                    hasMore = true,
                )

            val viewModel = newViewModel(repository)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertThat(state.entries.map { it.id }).containsExactly("a1")
            assertThat(state.nextCursor).isEqualTo("next")
            assertThat(state.hasMore).isTrue()
        }

    @Test
    fun loadMore_appendsNextPage() =
        runTest {
            val repository = FakeSocialRepository()
            repository.pages[null] = CursorPage(listOf(activity("a1")), nextCursor = "next", hasMore = true)
            repository.pages["next"] = CursorPage(listOf(activity("a2")), hasMore = false)

            val viewModel = newViewModel(repository)
            advanceUntilIdle()
            viewModel.loadMore()
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertThat(state.entries.map { it.id }).containsExactly("a1", "a2").inOrder()
            assertThat(state.hasMore).isFalse()
        }

    @Test
    fun initialError_setsErrorState() =
        runTest {
            val repository = FakeSocialRepository()
            repository.failure = IllegalStateException("network")

            val viewModel = newViewModel(repository)
            advanceUntilIdle()

            assertThat(viewModel.uiState.value.error).isEqualTo("network")
        }

    private fun newViewModel(repository: FakeSocialRepository): ActivityHistoryViewModel =
        ActivityHistoryViewModel(
            savedStateHandle =
                SavedStateHandle(
                    mapOf(
                        "scopeType" to "EVENT",
                        "scopeId" to "event-1",
                        "title" to "История",
                    ),
                ),
            loadActivityUseCase = LoadActivityUseCase(repository),
        )
}

private class FakeSocialRepository : SocialRepository {
    val pages = mutableMapOf<String?, CursorPage<ActivityEntry>>()
    var failure: Throwable? = null

    override suspend fun getFeed(
        cursor: String?,
        limit: Int,
    ): Result<CursorPage<FeedItem>> = Result.failure(UnsupportedOperationException())

    override suspend fun getUserWall(
        userId: String,
        cursor: String?,
        limit: Int,
    ): Result<CursorPage<WallItem>> = Result.failure(UnsupportedOperationException())

    override suspend fun getSnoWall(
        snoId: String,
        cursor: String?,
        limit: Int,
    ): Result<CursorPage<WallItem>> = Result.failure(UnsupportedOperationException())

    override suspend fun getSnoPosts(snoId: String): Result<List<SocialPost>> = Result.failure(UnsupportedOperationException())

    override suspend fun getUserPosts(userId: String): Result<List<SocialPost>> = Result.failure(UnsupportedOperationException())

    override suspend fun getPost(postId: String): Result<SocialPost> = Result.failure(UnsupportedOperationException())

    override suspend fun createSnoPost(
        snoId: String,
        input: CreatePostInput,
    ): Result<SocialPost> = Result.failure(UnsupportedOperationException())

    override suspend fun createPersonalPost(input: CreatePostInput): Result<SocialPost> = Result.failure(UnsupportedOperationException())

    override suspend fun uploadPostMedia(localUri: String): Result<String> = Result.failure(UnsupportedOperationException())

    override suspend fun setPostReaction(
        postId: String,
        type: String,
    ): Result<SocialPost> = Result.failure(UnsupportedOperationException())

    override suspend fun clearPostReaction(postId: String): Result<SocialPost> = Result.failure(UnsupportedOperationException())

    override suspend fun getPostComments(
        postId: String,
        cursor: String?,
        limit: Int,
    ): Result<CursorPage<PostComment>> = Result.success(CursorPage(emptyList()))

    override suspend fun createPostComment(
        postId: String,
        body: String,
    ): Result<PostComment> = Result.failure(UnsupportedOperationException())

    override suspend fun deletePostComment(
        postId: String,
        commentId: String,
        expectedVersion: Int,
    ): Result<Unit> = Result.failure(UnsupportedOperationException())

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

    override suspend fun repostPost(
        postId: String,
        body: String,
    ): Result<SocialPost> = Result.failure(UnsupportedOperationException())

    override suspend fun updatePost(
        postId: String,
        body: String,
        expectedVersion: Int,
    ): Result<SocialPost> = Result.failure(UnsupportedOperationException())

    override suspend fun deletePost(
        postId: String,
        expectedVersion: Int,
    ): Result<Unit> = Result.failure(UnsupportedOperationException())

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
    ): Result<List<ModerationCase>> = Result.failure(UnsupportedOperationException())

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
    ): Result<CursorPage<ActivityEntry>> = failure?.let { Result.failure(it) } ?: Result.success(pages[cursor] ?: CursorPage(emptyList()))
}

private fun activity(id: String): ActivityEntry =
    ActivityEntry(
        id = id,
        scopeType = "EVENT",
        scopeId = "event-1",
        type = "EVENT_UPDATED",
        targetType = "EVENT",
        targetId = "event-1",
        summary = "Updated",
        visibility = "PUBLIC",
        createdAt = "2026-01-01T00:00:00Z",
    )
