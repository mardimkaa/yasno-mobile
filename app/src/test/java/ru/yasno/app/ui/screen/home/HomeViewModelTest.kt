package ru.yasno.app.ui.screen.home

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import ru.yasno.app.domain.events.ApplicationStatus
import ru.yasno.app.domain.events.Event
import ru.yasno.app.domain.events.EventApplication
import ru.yasno.app.domain.events.EventApplicationInput
import ru.yasno.app.domain.events.EventsRepository
import ru.yasno.app.domain.events.RegisterForEventUseCase
import ru.yasno.app.domain.social.ActivityEntry
import ru.yasno.app.domain.social.CreatePostInput
import ru.yasno.app.domain.social.CursorPage
import ru.yasno.app.domain.social.DeletePostUseCase
import ru.yasno.app.domain.social.FeedItem
import ru.yasno.app.domain.social.LoadFeedPageUseCase
import ru.yasno.app.domain.social.ModerationCase
import ru.yasno.app.domain.social.PostComment
import ru.yasno.app.domain.social.PostReactionSummary
import ru.yasno.app.domain.social.RepostPostUseCase
import ru.yasno.app.domain.social.SocialPost
import ru.yasno.app.domain.social.SocialRepository
import ru.yasno.app.domain.social.TogglePostReactionUseCase
import ru.yasno.app.domain.social.WallItem
import ru.yasno.app.testutil.FakeAuthRepository
import ru.yasno.app.testutil.MainDispatcherRule

class HomeViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun init_loadsOnlyPublicFeedItems() =
        runTest {
            val repository =
                FakeHomeSocialRepository(
                    pages =
                        mapOf(
                            null to
                                Result.success(
                                    CursorPage(
                                        items = listOf(publicPostFeedItem("post-1"), activityOnlyFeedItem("activity-1")),
                                        nextCursor = "cursor-1",
                                        hasMore = true,
                                    ),
                                ),
                        ),
                )

            val viewModel = createViewModel(repository)
            advanceUntilIdle()

            assertThat(viewModel.uiState.value.socialFeedItems.map { it.id }).containsExactly("post-1")
            assertThat(viewModel.uiState.value.socialFeedHasMore).isTrue()
            assertThat(viewModel.uiState.value.socialFeedNextCursor).isEqualTo("cursor-1")
        }

    @Test
    fun loadNextSocialFeedPage_appendsNextPage() =
        runTest {
            val repository =
                FakeHomeSocialRepository(
                    pages =
                        mapOf(
                            null to
                                Result.success(
                                    CursorPage(
                                        listOf(publicPostFeedItem("post-1")),
                                        nextCursor = "cursor-1",
                                        hasMore = true,
                                    ),
                                ),
                            "cursor-1" to Result.success(CursorPage(listOf(publicPostFeedItem("post-2")), hasMore = false)),
                        ),
                )
            val viewModel = createViewModel(repository)
            advanceUntilIdle()

            viewModel.loadNextSocialFeedPage()
            advanceUntilIdle()

            assertThat(repository.requestedCursors).containsExactly(null, "cursor-1").inOrder()
            assertThat(viewModel.uiState.value.socialFeedItems.map { it.id }).containsExactly("post-1", "post-2").inOrder()
            assertThat(viewModel.uiState.value.socialFeedHasMore).isFalse()
        }

    @Test
    fun init_whenFeedFails_exposesErrorState() =
        runTest {
            val repository =
                FakeHomeSocialRepository(
                    pages = mapOf(null to Result.failure(IllegalStateException("offline"))),
                )

            val viewModel = createViewModel(repository)
            advanceUntilIdle()

            assertThat(viewModel.uiState.value.error).isEqualTo("offline")
            assertThat(viewModel.uiState.value.isLoading).isFalse()
        }

    @Test
    fun toggleReaction_updatesPostOptimisticallyAndKeepsServerState() =
        runTest {
            val repository =
                FakeHomeSocialRepository(
                    pages = mapOf(null to Result.success(CursorPage(listOf(publicPostFeedItem("post-1"))))),
                )
            val viewModel = createViewModel(repository)
            advanceUntilIdle()

            viewModel.onToggleReaction("post-1")
            advanceUntilIdle()

            val post = viewModel.uiState.value.socialFeedItems.single().post!!
            assertThat(repository.reactionRequests).containsExactly("set:post-1:LIKE")
            assertThat(post.viewerReaction).isEqualTo("LIKE")
            assertThat(post.reactionSummary.likesCount).isEqualTo(1)
            assertThat(viewModel.uiState.value.refreshError).isNull()
        }

    @Test
    fun toggleReaction_whenRequestFails_rollsBackAndShowsRefreshError() =
        runTest {
            val repository =
                FakeHomeSocialRepository(
                    pages = mapOf(null to Result.success(CursorPage(listOf(publicPostFeedItem("post-1"))))),
                ).apply {
                    reactionFailure = IllegalStateException("offline")
                }
            val viewModel = createViewModel(repository)
            advanceUntilIdle()

            viewModel.onToggleReaction("post-1")
            advanceUntilIdle()

            val post = viewModel.uiState.value.socialFeedItems.single().post!!
            assertThat(post.viewerReaction).isNull()
            assertThat(post.reactionSummary.likesCount).isEqualTo(0)
            assertThat(viewModel.uiState.value.refreshError).isEqualTo("offline")
        }

    @Test
    fun deletePost_removesItemFromFeed() =
        runTest {
            val repository =
                FakeHomeSocialRepository(
                    pages = mapOf(null to Result.success(CursorPage(listOf(publicPostFeedItem("post-1"))))),
                )
            val viewModel = createViewModel(repository)
            advanceUntilIdle()

            viewModel.onDeletePost(viewModel.uiState.value.socialFeedItems.single().post!!)
            advanceUntilIdle()

            assertThat(repository.deleteRequests).containsExactly("post-1")
            assertThat(viewModel.uiState.value.socialFeedItems).isEmpty()
            assertThat(viewModel.uiState.value.refreshError).isEqualTo("Публикация удалена")
        }

    @Test
    fun toggleEventRegistration_updatesFeedItem() =
        runTest {
            val repository =
                FakeHomeSocialRepository(
                    pages =
                        mapOf(
                            null to
                                Result.success(
                                    CursorPage(
                                        listOf(
                                            FeedItem(
                                                id = "event-1",
                                                itemType = "EVENT_CREATED",
                                                sourceType = "SNO",
                                                sourceId = "sno-1",
                                                targetType = "EVENT",
                                                targetId = "event-1",
                                                summary = "Event",
                                                createdAt = "2026-04-22T08:00:00Z",
                                                event =
                                                    Event(
                                                        id = "event-1",
                                                        title = "Конференция",
                                                        description = "Описание",
                                                        date = "12.06.2026",
                                                        time = "10:00",
                                                        location = "Hall",
                                                        isOnline = false,
                                                        organizerName = "Организатор",
                                                        snoName = "AI Club",
                                                        snoId = "sno-1",
                                                        category = "Конференция",
                                                        participantsCount = 10,
                                                        maxParticipants = 20,
                                                    ),
                                            ),
                                        ),
                                    ),
                                ),
                        ),
                )
            val viewModel = createViewModel(repository)
            advanceUntilIdle()

            val event = viewModel.uiState.value.socialFeedItems.single().event!!
            viewModel.onToggleEventRegistration(event)
            advanceUntilIdle()

            val updated = viewModel.uiState.value.socialFeedItems.single().event!!
            assertThat(updated.isRegistered).isFalse()
            assertThat(updated.applicationStatus).isEqualTo(ApplicationStatus.PENDING)
            assertThat(updated.participantsCount).isEqualTo(10)
            assertThat(updated.pendingApplicationsCount).isEqualTo(1)
            assertThat(viewModel.uiState.value.refreshError).isEqualTo("Заявка отправлена на рассмотрение")
        }

    @Test
    fun toggleEventRegistration_withPendingApplication_withdrawsApplicationOptimistically() =
        runTest {
            val repository =
                FakeHomeSocialRepository(
                    pages =
                        mapOf(
                            null to
                                Result.success(
                                    CursorPage(
                                        listOf(
                                            FeedItem(
                                                id = "event-1",
                                                itemType = "EVENT_CREATED",
                                                sourceType = "SNO",
                                                sourceId = "sno-1",
                                                targetType = "EVENT",
                                                targetId = "event-1",
                                                summary = "Event",
                                                createdAt = "2026-04-22T08:00:00Z",
                                                event =
                                                    Event(
                                                        id = "event-1",
                                                        title = "Конференция",
                                                        description = "Описание",
                                                        date = "12.06.2026",
                                                        time = "10:00",
                                                        location = "Hall",
                                                        isOnline = false,
                                                        organizerName = "Организатор",
                                                        snoName = "AI Club",
                                                        snoId = "sno-1",
                                                        category = "Конференция",
                                                        participantsCount = 10,
                                                        pendingApplicationsCount = 1,
                                                        maxParticipants = 20,
                                                        applicationId = "application-1",
                                                        applicationStatus = ApplicationStatus.PENDING,
                                                    ),
                                            ),
                                        ),
                                    ),
                                ),
                        ),
                )
            val viewModel = createViewModel(repository)
            advanceUntilIdle()

            val event = viewModel.uiState.value.socialFeedItems.single().event!!
            viewModel.onToggleEventRegistration(event)
            advanceUntilIdle()

            val updated = viewModel.uiState.value.socialFeedItems.single().event!!
            assertThat(updated.isRegistered).isFalse()
            assertThat(updated.applicationStatus).isNull()
            assertThat(updated.pendingApplicationsCount).isEqualTo(0)
            assertThat(viewModel.uiState.value.refreshError).isEqualTo("Заявка отозвана")
        }

    private fun createViewModel(repository: FakeHomeSocialRepository): HomeViewModel =
        HomeViewModel(
            loadFeedPageUseCase = LoadFeedPageUseCase(repository),
            togglePostReactionUseCase = TogglePostReactionUseCase(repository),
            deletePostUseCase = DeletePostUseCase(repository),
            repostPostUseCase = RepostPostUseCase(repository),
            registerForEventUseCase = RegisterForEventUseCase(FakeHomeEventsRepository()),
            authRepository = FakeAuthRepository(),
        )
}

private class FakeHomeSocialRepository(
    private val pages: Map<String?, Result<CursorPage<FeedItem>>>,
) : SocialRepository {
    val requestedCursors = mutableListOf<String?>()
    val reactionRequests = mutableListOf<String>()
    val deleteRequests = mutableListOf<String>()
    var reactionFailure: Throwable? = null
    var deleteFailure: Throwable? = null

    override suspend fun getFeed(
        cursor: String?,
        limit: Int,
    ): Result<CursorPage<FeedItem>> {
        requestedCursors += cursor
        return pages[cursor] ?: Result.success(CursorPage(emptyList()))
    }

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

    override suspend fun getPost(postId: String): Result<SocialPost> = Result.failure(UnsupportedOperationException())

    override suspend fun createSnoPost(
        snoId: String,
        input: CreatePostInput,
    ): Result<SocialPost> =
        Result.failure(
            UnsupportedOperationException(),
        )

    override suspend fun createPersonalPost(input: CreatePostInput): Result<SocialPost> = Result.failure(UnsupportedOperationException())

    override suspend fun uploadPostMedia(localUri: String): Result<String> = Result.failure(UnsupportedOperationException())

    override suspend fun setPostReaction(
        postId: String,
        type: String,
    ): Result<SocialPost> {
        reactionRequests += "set:$postId:$type"
        reactionFailure?.let { return Result.failure(it) }
        return Result.success(serverPost(postId, viewerReaction = type, likesCount = 1))
    }

    override suspend fun clearPostReaction(postId: String): Result<SocialPost> {
        reactionRequests += "clear:$postId"
        reactionFailure?.let { return Result.failure(it) }
        return Result.success(serverPost(postId, viewerReaction = null, likesCount = 0))
    }

    override suspend fun getPostComments(
        postId: String,
        cursor: String?,
        limit: Int,
    ): Result<CursorPage<PostComment>> = Result.success(CursorPage(emptyList()))

    override suspend fun createPostComment(
        postId: String,
        body: String,
    ): Result<PostComment> =
        Result.failure(
            UnsupportedOperationException(),
        )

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
    ): Result<Unit> = deleteFailure?.let { Result.failure(it) } ?: Result.success(Unit).also { deleteRequests += postId }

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
    ): Result<CursorPage<ActivityEntry>> = Result.success(CursorPage(emptyList()))
}

private fun serverPost(
    postId: String,
    viewerReaction: String?,
    likesCount: Int,
): SocialPost =
    SocialPost(
        id = postId,
        authorUserId = "user-1",
        authorName = "Ivan Petrov",
        body = "Post body",
        reactionSummary = PostReactionSummary(likesCount = likesCount),
        viewerReaction = viewerReaction,
        createdAt = "2026-04-22T08:00:00Z",
        updatedAt = "2026-04-22T08:00:00Z",
    )

private fun publicPostFeedItem(id: String): FeedItem =
    FeedItem(
        id = id,
        itemType = "POST_CREATED",
        sourceType = "USER",
        sourceId = "user-1",
        targetType = "POST",
        targetId = id,
        summary = "Post",
        createdAt = "2026-04-22T08:00:00Z",
        post =
            SocialPost(
                id = id,
                authorUserId = "user-1",
                authorName = "Ivan Petrov",
                body = "Post body",
                createdAt = "2026-04-22T08:00:00Z",
                updatedAt = "2026-04-22T08:00:00Z",
            ),
    )

private fun activityOnlyFeedItem(id: String): FeedItem =
    FeedItem(
        id = id,
        itemType = "POST_UPDATED",
        sourceType = "USER",
        sourceId = "user-1",
        targetType = "POST",
        targetId = id,
        summary = "Post updated",
        createdAt = "2026-04-22T08:01:00Z",
    )

private class FakeHomeEventsRepository : EventsRepository {
    override suspend fun getEvents(forceRefresh: Boolean): Result<List<Event>> = Result.success(emptyList())

    override suspend fun getEvent(eventId: String): Result<Event> = Result.failure(NotImplementedError())

    override suspend fun applyForEvent(
        eventId: String,
        input: EventApplicationInput,
    ): Result<EventApplication> =
        Result.success(
            EventApplication(
                id = "application-1",
                eventId = eventId,
                userId = "user-1",
                userName = "User",
                status = ApplicationStatus.PENDING,
                createdAt = "2026-05-01T10:00:00Z",
            ),
        )

    override suspend fun registerForEvent(eventId: String): Result<Unit> = Result.success(Unit)

    override suspend fun unregisterFromEvent(eventId: String): Result<Unit> = Result.success(Unit)

    override suspend fun isRegistered(eventId: String): Boolean = false

    override suspend fun setReminder(eventId: String): Boolean = false

    override suspend fun removeReminder(eventId: String) = Unit

    override suspend fun hasReminder(eventId: String): Boolean = false

    override suspend fun uploadEventBanner(localUri: String): Result<String> = Result.failure(NotImplementedError())

    override suspend fun createEvent(event: Event): Result<Event> = Result.failure(NotImplementedError())
}
