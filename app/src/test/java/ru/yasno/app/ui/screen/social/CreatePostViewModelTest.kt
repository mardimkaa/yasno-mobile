package ru.yasno.app.ui.screen.social

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import ru.yasno.app.R
import ru.yasno.app.data.events.MediaDraftStore
import ru.yasno.app.domain.events.Event
import ru.yasno.app.domain.events.EventResponsibilityInvite
import ru.yasno.app.domain.events.EventResponsible
import ru.yasno.app.domain.events.EventsRepository
import ru.yasno.app.domain.events.MyEvents
import ru.yasno.app.domain.sno.SnoMembershipRosterEntry
import ru.yasno.app.domain.social.ActivityEntry
import ru.yasno.app.domain.social.CreatePersonalPostUseCase
import ru.yasno.app.domain.social.CreatePostInput
import ru.yasno.app.domain.social.CreateSnoPostUseCase
import ru.yasno.app.domain.social.CursorPage
import ru.yasno.app.domain.social.FeedItem
import ru.yasno.app.domain.social.ModerationCase
import ru.yasno.app.domain.social.PostComment
import ru.yasno.app.domain.social.SocialPost
import ru.yasno.app.domain.social.SocialRepository
import ru.yasno.app.domain.social.UploadPostMediaUseCase
import ru.yasno.app.domain.social.WallItem
import ru.yasno.app.testutil.MainDispatcherRule

@OptIn(ExperimentalCoroutinesApi::class)
class CreatePostViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun publish_textOnly_createsPersonalPost() =
        runTest {
            val repository = FakeCreatePostRepository()
            val viewModel = newViewModel(repository)
            advanceUntilIdle()

            viewModel.events.test {
                viewModel.onBodyChange("  Hello science  ")
                viewModel.onPublish()
                advanceUntilIdle()

                assertThat(awaitItem()).isEqualTo(CreatePostNavEvent.Created("post-1"))
                assertThat(repository.personalInputs.single().body).isEqualTo("Hello science")
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun publish_mediaOnly_uploadsAndCreatesPost() =
        runTest {
            val repository = FakeCreatePostRepository()
            val viewModel = newViewModel(repository)
            advanceUntilIdle()

            viewModel.onMediaSelected(listOf("content://image-1"))
            advanceUntilIdle()
            assertThat(repository.uploadedUris).isEmpty()

            viewModel.events.test {
                viewModel.onPublish()
                advanceUntilIdle()

                assertThat(awaitItem()).isEqualTo(CreatePostNavEvent.Created("post-1"))
                assertThat(repository.uploadedUris).containsExactly("file:///cache/post_drafts/image-1.jpg")
                assertThat(repository.personalInputs.single().media.map { it.url }).containsExactly("/uploads/images/image-1.jpg")
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun publish_attachedEventOnly_createsSnoPost() =
        runTest {
            val repository = FakeCreatePostRepository()
            val eventsRepository = FakeCreatePostEventsRepository()
            val viewModel =
                newViewModel(
                    repository,
                    SavedStateHandle(
                        mapOf(
                            "targetType" to CreatePostViewModel.TARGET_SNO,
                            "targetId" to "sno-1",
                            "attachedEventId" to "event-1",
                        ),
                    ),
                    eventsRepository = eventsRepository,
                )
            advanceUntilIdle()

            viewModel.events.test {
                viewModel.onPublish()
                advanceUntilIdle()

                assertThat(awaitItem()).isEqualTo(CreatePostNavEvent.Created("post-1"))
                assertThat(repository.snoInputs.single()).isEqualTo("sno-1" to CreatePostInput(attachedEventId = "event-1"))
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun publish_emptyDraft_setsValidationError() =
        runTest {
            val repository = FakeCreatePostRepository()
            val viewModel = newViewModel(repository)
            advanceUntilIdle()

            viewModel.onPublish()
            advanceUntilIdle()

            assertThat(viewModel.uiState.value.error?.resId).isEqualTo(R.string.create_post_error_empty)
            assertThat(repository.personalInputs).isEmpty()
        }

    @Test
    fun uploadFailure_keepsDraftAndBlocksPublishUntilRetryOrRemove() =
        runTest {
            val repository = FakeCreatePostRepository(uploadFailure = IllegalStateException("upload failed"))
            val viewModel = newViewModel(repository)
            advanceUntilIdle()

            viewModel.onMediaSelected(listOf("content://image-1"))
            advanceUntilIdle()

            assertThat(viewModel.uiState.value.media.single().localUri).isEqualTo("file:///cache/post_drafts/image-1.jpg")
            assertThat(viewModel.uiState.value.media.single().error).isNull()
            assertThat(repository.uploadedUris).isEmpty()

            viewModel.onPublish()
            advanceUntilIdle()

            assertThat(viewModel.uiState.value.error?.resId).isEqualTo(R.string.create_post_error_media_failed_action)
            assertThat(viewModel.uiState.value.media.single().error?.raw).isEqualTo("upload failed")
            assertThat(repository.personalInputs).isEmpty()
        }

    @Test
    fun init_loadsAttachableEventsForPersonalPost() =
        runTest {
            val viewModel = newViewModel(FakeCreatePostRepository())
            advanceUntilIdle()

            assertThat(viewModel.uiState.value.availableEvents.map { it.id }).containsExactly("event-1", "event-2")
        }

    @Test
    fun init_filtersAttachableEventsForSnoTarget() =
        runTest {
            val viewModel =
                newViewModel(
                    repository = FakeCreatePostRepository(),
                    savedStateHandle =
                        SavedStateHandle(
                            mapOf(
                                "targetType" to CreatePostViewModel.TARGET_SNO,
                                "targetId" to "sno-2",
                            ),
                        ),
                )
            advanceUntilIdle()

            assertThat(viewModel.uiState.value.availableEvents.map { it.id }).containsExactly("event-2")
        }

    @Test
    fun selectAndClearAttachedEvent_updatesDraftValidity() =
        runTest {
            val viewModel = newViewModel(FakeCreatePostRepository())
            advanceUntilIdle()

            val event = viewModel.uiState.value.availableEvents.first()
            viewModel.onSelectAttachedEvent(event)

            assertThat(viewModel.uiState.value.selectedAttachedEvent?.id).isEqualTo(event.id)
            assertThat(viewModel.uiState.value.hasPublishableDraft).isTrue()

            viewModel.onClearAttachedEvent()

            assertThat(viewModel.uiState.value.selectedAttachedEvent).isNull()
            assertThat(viewModel.uiState.value.hasPublishableDraft).isFalse()
        }

    private fun newViewModel(
        repository: FakeCreatePostRepository,
        savedStateHandle: SavedStateHandle = SavedStateHandle(),
        eventsRepository: FakeCreatePostEventsRepository = FakeCreatePostEventsRepository(),
        mediaDraftStore: FakeMediaDraftStore = FakeMediaDraftStore(),
    ): CreatePostViewModel =
        CreatePostViewModel(
            savedStateHandle = savedStateHandle,
            createPersonalPostUseCase = CreatePersonalPostUseCase(repository),
            createSnoPostUseCase = CreateSnoPostUseCase(repository),
            uploadPostMediaUseCase = UploadPostMediaUseCase(repository),
            eventsRepository = eventsRepository,
            localMediaDraftStore = mediaDraftStore,
        )
}

private class FakeMediaDraftStore : MediaDraftStore {
    val staged = mutableListOf<String>()
    val deleted = mutableListOf<String>()

    override suspend fun stageForLocalUse(
        localUri: String,
        tempDirName: String,
    ): Result<String> {
        staged += "$tempDirName::$localUri"
        val name = localUri.substringAfterLast('/').substringAfterLast(':')
        return Result.success("file:///cache/$tempDirName/$name.jpg")
    }

    override fun deleteIfManaged(localUri: String) {
        deleted += localUri
    }
}

private class FakeCreatePostEventsRepository : EventsRepository {
    private val events =
        listOf(
            event("event-1", "sno-1"),
            event("event-2", "sno-2"),
        )

    override suspend fun getEvents(forceRefresh: Boolean): Result<List<Event>> = Result.success(events)

    override suspend fun getEvent(eventId: String): Result<Event> =
        events.firstOrNull { it.id == eventId }?.let { Result.success(it) }
            ?: Result.failure(NoSuchElementException(eventId))

    override suspend fun getMyEvents(): Result<MyEvents> = Result.success(MyEvents())

    override suspend fun getEventResponsibleCandidates(eventId: String): Result<List<SnoMembershipRosterEntry>> =
        Result.success(emptyList())

    override suspend fun inviteEventResponsible(
        eventId: String,
        inviteeUserId: String,
        message: String,
    ): Result<EventResponsibilityInvite> = Result.failure(UnsupportedOperationException())

    override suspend fun acceptEventResponsibilityInvite(
        eventId: String,
        inviteId: String,
    ): Result<EventResponsibilityInvite> = Result.failure(UnsupportedOperationException())

    override suspend fun declineEventResponsibilityInvite(
        eventId: String,
        inviteId: String,
    ): Result<EventResponsibilityInvite> = Result.failure(UnsupportedOperationException())

    override suspend fun reorderEventResponsibles(
        eventId: String,
        userIds: List<String>,
        expectedResponsibilitiesVersion: Int?,
    ): Result<List<EventResponsible>> = Result.success(emptyList())

    override suspend fun registerForEvent(eventId: String): Result<Unit> = Result.success(Unit)

    override suspend fun unregisterFromEvent(eventId: String): Result<Unit> = Result.success(Unit)

    override suspend fun isRegistered(eventId: String): Boolean = false

    override suspend fun setReminder(eventId: String): Boolean = true

    override suspend fun removeReminder(eventId: String) = Unit

    override suspend fun hasReminder(eventId: String): Boolean = false

    override suspend fun uploadEventBanner(localUri: String): Result<String> = Result.success("https://cdn.example/event.jpg")

    override suspend fun createEvent(event: Event): Result<Event> = Result.success(event)

    override suspend fun updateEvent(
        event: Event,
        expectedVersion: Int,
    ): Result<Event> = Result.success(event)

    override suspend fun hideEventFromWall(
        eventId: String,
        expectedVersion: Int,
        reason: String,
    ): Result<Event> = getEvent(eventId)

    override suspend fun restoreEventToWall(
        eventId: String,
        expectedVersion: Int,
        reason: String,
    ): Result<Event> = getEvent(eventId)

    private fun event(
        id: String,
        snoId: String,
    ): Event =
        Event(
            id = id,
            title = "Event $id",
            description = "Description",
            date = "12.06.2026",
            time = "10:00",
            location = "Hall",
            isOnline = false,
            organizerName = "Organizer",
            snoName = "SNO $snoId",
            snoId = snoId,
            category = "conference",
        )
}

private class FakeCreatePostRepository(
    private val uploadFailure: Throwable? = null,
) : SocialRepository {
    val personalInputs = mutableListOf<CreatePostInput>()
    val snoInputs = mutableListOf<Pair<String, CreatePostInput>>()
    val uploadedUris = mutableListOf<String>()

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

    override suspend fun getPost(postId: String): Result<SocialPost> = Result.failure(UnsupportedOperationException())

    override suspend fun createSnoPost(
        snoId: String,
        input: CreatePostInput,
    ): Result<SocialPost> {
        snoInputs += snoId to input
        return Result.success(post())
    }

    override suspend fun createPersonalPost(input: CreatePostInput): Result<SocialPost> {
        personalInputs += input
        return Result.success(post())
    }

    override suspend fun uploadPostMedia(localUri: String): Result<String> {
        uploadFailure?.let { return Result.failure(it) }
        uploadedUris += localUri
        val fileName = localUri.substringAfterLast('/').substringAfterLast(':').substringBeforeLast('.')
        return Result.success("/uploads/images/$fileName.jpg")
    }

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
    ): Result<CursorPage<ActivityEntry>> = Result.success(CursorPage(emptyList()))

    private fun post(): SocialPost =
        SocialPost(
            id = "post-1",
            authorUserId = "user-1",
            authorName = "Ivan Petrov",
            body = "",
            createdAt = "2026-04-18T10:00:00Z",
            updatedAt = "2026-04-18T10:00:00Z",
        )
}
