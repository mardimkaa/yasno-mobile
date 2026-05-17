package ru.yasno.app.ui.screen.profile

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import ru.yasno.app.auth.AuthEvent
import ru.yasno.app.auth.AuthRepository
import ru.yasno.app.auth.AuthState
import ru.yasno.app.auth.AuthUser
import ru.yasno.app.auth.UserProfileUpdate
import ru.yasno.app.domain.events.Event
import ru.yasno.app.domain.events.EventsRepository
import ru.yasno.app.domain.profile.AcceptEventResponsibilityInviteUseCase
import ru.yasno.app.domain.profile.DeclineEventResponsibilityInviteUseCase
import ru.yasno.app.domain.profile.LoadProfileDataUseCase
import ru.yasno.app.domain.sno.Sno
import ru.yasno.app.domain.sno.SnoMembershipRosterEntry
import ru.yasno.app.domain.sno.SnoMembershipStatus
import ru.yasno.app.domain.sno.SnoRelationSnapshot
import ru.yasno.app.domain.sno.SnoRepository
import ru.yasno.app.domain.sno.SnoRole
import ru.yasno.app.domain.social.ActivityEntry
import ru.yasno.app.domain.social.CreatePostInput
import ru.yasno.app.domain.social.CursorPage
import ru.yasno.app.domain.social.DeletePostUseCase
import ru.yasno.app.domain.social.FeedItem
import ru.yasno.app.domain.social.LoadUserPostsUseCase
import ru.yasno.app.domain.social.ModerationCase
import ru.yasno.app.domain.social.PostComment
import ru.yasno.app.domain.social.SocialPost
import ru.yasno.app.domain.social.SocialRepository
import ru.yasno.app.domain.social.TogglePostReactionUseCase
import ru.yasno.app.domain.social.WallItem
import ru.yasno.app.testutil.FakeUserRelationsRepository
import ru.yasno.app.testutil.MainDispatcherRule

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun init_loadsProfileDataForAuthenticatedUser() =
        runTest {
            val authRepository = FakeProfileAuthRepository()
            val eventsRepository = FakeProfileEventsRepository()
            val snoRepository = FakeProfileSnoRepository()
            val userRelationsRepository = FakeUserRelationsRepository()
            val socialRepository = FakeProfileSocialRepository()

            val viewModel =
                ProfileViewModel(
                    authRepository = authRepository,
                    loadProfileDataUseCase =
                        LoadProfileDataUseCase(
                            eventsRepository,
                            snoRepository,
                            userRelationsRepository,
                        ),
                    acceptEventResponsibilityInviteUseCase = AcceptEventResponsibilityInviteUseCase(eventsRepository),
                    declineEventResponsibilityInviteUseCase = DeclineEventResponsibilityInviteUseCase(eventsRepository),
                    loadUserPostsUseCase = LoadUserPostsUseCase(socialRepository),
                    togglePostReactionUseCase = TogglePostReactionUseCase(socialRepository),
                    deletePostUseCase = DeletePostUseCase(socialRepository),
                )

            advanceUntilIdle()

            assertThat(viewModel.uiState.value.registeredEvents.map { it.id }).containsExactly("event-1")
            assertThat(viewModel.uiState.value.joinedSnoList.map { it.id }).containsExactly("sno-1")
            assertThat(viewModel.uiState.value.subscribedSnoList.map { it.id }).containsExactly("sno-2")
            assertThat(viewModel.uiState.value.personalPosts.map { it.id }).containsExactly("post-1")
        }
}

private class FakeProfileAuthRepository : AuthRepository {
    private val initialUser =
        AuthUser(
            id = "user-1",
            email = "user@example.com",
            firstName = "Ivan",
            lastName = "Petrov",
            university = "ITMO",
        )

    private val mutableAuthState =
        MutableStateFlow(
            AuthState(isAuthenticated = true, user = initialUser),
        )
    private val mutableAuthEvents = MutableSharedFlow<AuthEvent>(extraBufferCapacity = 1)

    override val authState: StateFlow<AuthState> = mutableAuthState
    override val authEvents: SharedFlow<AuthEvent> = mutableAuthEvents.asSharedFlow()

    override suspend fun login(
        email: String,
        password: String,
    ): Result<AuthUser> {
        error("Not used in ProfileViewModelTest")
    }

    override suspend fun register(
        email: String,
        password: String,
        firstName: String,
        lastName: String,
        middleName: String?,
    ): Result<AuthUser> {
        error("Not used in ProfileViewModelTest")
    }

    override suspend fun logout() {
        mutableAuthState.value = AuthState()
        mutableAuthEvents.tryEmit(AuthEvent.ExplicitLogout)
    }

    override fun isLoggedIn(): Boolean = mutableAuthState.value.isAuthenticated

    override suspend fun updateProfile(profile: UserProfileUpdate): Result<AuthUser> {
        val updated =
            mutableAuthState.value.user!!.copy(
                about = profile.about,
                avatarUri = profile.avatarUri,
            )
        mutableAuthState.value = AuthState(isAuthenticated = true, user = updated)
        return Result.success(updated)
    }

    override suspend fun refreshCurrentUser(): Result<AuthUser> =
        mutableAuthState.value.user?.let { Result.success(it) }
            ?: Result.failure(IllegalStateException("Пользователь не авторизован"))

    override suspend fun changePassword(
        currentPassword: String,
        newPassword: String,
    ): Result<Unit> {
        error("Not used in ProfileViewModelTest")
    }

    override suspend fun requestPasswordReset(email: String): Result<Unit> {
        error("Not used in ProfileViewModelTest")
    }

    override suspend fun validatePasswordResetToken(token: String): Result<Unit> {
        error("Not used in ProfileViewModelTest")
    }

    override suspend fun confirmPasswordReset(
        token: String,
        newPassword: String,
    ): Result<Unit> {
        error("Not used in ProfileViewModelTest")
    }
}

private class FakeProfileEventsRepository : EventsRepository {
    private val events =
        listOf(
            Event(
                id = "event-1",
                title = "Conference",
                description = "Desc",
                date = "12.06.2026",
                time = "10:00",
                location = "Hall",
                isOnline = false,
                organizerName = "",
                snoName = "SNO",
                category = "Conf",
            ),
            Event(
                id = "event-2",
                title = "Meetup",
                description = "Desc",
                date = "13.06.2026",
                time = "11:00",
                location = "Room",
                isOnline = false,
                organizerName = "",
                snoName = "SNO",
                category = "Meetup",
            ),
        )

    override suspend fun getEvents(forceRefresh: Boolean): Result<List<Event>> = Result.success(events)

    override suspend fun getEvent(eventId: String): Result<Event> = Result.success(events.first { it.id == eventId })

    override suspend fun registerForEvent(eventId: String): Result<Unit> = Result.success(Unit)

    override suspend fun unregisterFromEvent(eventId: String): Result<Unit> = Result.success(Unit)

    override suspend fun isRegistered(eventId: String): Boolean = eventId == "event-1"

    override suspend fun setReminder(eventId: String): Boolean = true

    override suspend fun removeReminder(eventId: String) = Unit

    override suspend fun hasReminder(eventId: String): Boolean = false

    override suspend fun uploadEventBanner(localUri: String): Result<String> =
        Result.success(
            "https://cdn.yasno.ru/uploads/images/profile-test.jpg",
        )

    override suspend fun createEvent(event: Event): Result<Event> = Result.success(event)
}

private class FakeProfileSnoRepository : SnoRepository {
    private val snoList =
        listOf(
            Sno(
                id = "sno-1",
                name = "AI Club",
                description = "Desc",
                university = "ITMO",
                headName = "Lead",
                membersCount = 10,
                eventsCount = 2,
            ),
            Sno(
                id = "sno-2",
                name = "Math Club",
                description = "Desc",
                university = "ITMO",
                headName = "Lead",
                membersCount = 8,
                eventsCount = 1,
            ),
        )

    override suspend fun getSnoList(forceRefresh: Boolean): Result<List<Sno>> = Result.success(snoList)

    override suspend fun getSno(snoId: String): Result<Sno> = Result.success(snoList.first { it.id == snoId })

    override suspend fun getSnoForEvent(event: Event): Sno? = snoList.first()

    override suspend fun getSnoEvents(snoId: String): Result<List<Event>> = Result.success(emptyList())

    override suspend fun joinSno(snoId: String): Result<Unit> = Result.success(Unit)

    override suspend fun leaveSno(snoId: String): Result<Unit> = Result.success(Unit)

    override suspend fun subscribeToSno(snoId: String): Result<Unit> = Result.success(Unit)

    override suspend fun unsubscribeFromSno(snoId: String): Result<Unit> = Result.success(Unit)

    override suspend fun isSnoMember(snoId: String): Boolean = snoId == "sno-1"

    override suspend fun getUserSnoRole(snoId: String): SnoRole? = if (snoId == "sno-1") SnoRole.MEMBER else null

    override suspend fun getSnoRelationSnapshot(snoId: String): SnoRelationSnapshot =
        SnoRelationSnapshot(
            snoId = snoId,
            role = if (snoId == "sno-1") SnoRole.MEMBER else null,
            membershipStatus = if (snoId == "sno-1") SnoMembershipStatus.APPROVED else null,
            isSubscribed = snoId == "sno-2",
        )

    override suspend fun hasApprovedSnoMembership(excludingSnoId: String?): Boolean = false

    override suspend fun hasPendingSnoApplication(excludingSnoId: String?): Boolean = false

    override suspend fun createSno(sno: Sno): Result<Sno> = Result.success(sno)

    override suspend fun checkSnoExists(name: String): Boolean = false

    override suspend fun getSnoMemberships(
        snoId: String,
        status: SnoMembershipStatus?,
    ): Result<List<SnoMembershipRosterEntry>> = Result.success(emptyList())

    override suspend fun updateSnoMembershipStatus(
        membershipId: String,
        status: SnoMembershipStatus,
    ): Result<Unit> = Result.success(Unit)

    override suspend fun updateSnoMemberRole(
        membershipId: String,
        role: SnoRole,
    ): Result<Unit> = Result.success(Unit)

    override suspend fun removeSnoMember(membershipId: String): Result<Unit> = Result.success(Unit)

    override suspend fun transferSnoOwnership(
        snoId: String,
        targetUserId: String,
    ): Result<Sno> = Result.success(snoList.first())
}

private class FakeProfileSocialRepository : SocialRepository {
    private val posts =
        mutableListOf(
            SocialPost(
                id = "post-1",
                authorUserId = "user-1",
                authorName = "Ivan Petrov",
                body = "Existing post",
                createdAt = "2026-04-18T10:00:00Z",
                updatedAt = "2026-04-18T10:00:00Z",
                canEdit = true,
            ),
        )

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

    override suspend fun getUserPosts(userId: String): Result<List<SocialPost>> = Result.success(posts.toList())

    override suspend fun getPost(postId: String): Result<SocialPost> =
        posts.firstOrNull { it.id == postId }?.let { Result.success(it) }
            ?: Result.failure(NoSuchElementException(postId))

    override suspend fun createSnoPost(
        snoId: String,
        input: CreatePostInput,
    ): Result<SocialPost> = Result.failure(UnsupportedOperationException("Not used in ProfileViewModelTest"))

    override suspend fun createPersonalPost(input: CreatePostInput): Result<SocialPost> {
        val post =
            SocialPost(
                id = "post-${posts.size + 1}",
                authorUserId = "user-1",
                authorName = "Ivan Petrov",
                body = input.body,
                createdAt = "2026-04-18T11:00:00Z",
                updatedAt = "2026-04-18T11:00:00Z",
                canEdit = true,
            )
        posts.add(0, post)
        return Result.success(post)
    }

    override suspend fun uploadPostMedia(localUri: String): Result<String> =
        Result.failure(UnsupportedOperationException("Not used in ProfileViewModelTest"))

    override suspend fun setPostReaction(
        postId: String,
        type: String,
    ): Result<SocialPost> = Result.failure(UnsupportedOperationException("Not used in ProfileViewModelTest"))

    override suspend fun clearPostReaction(postId: String): Result<SocialPost> =
        Result.failure(UnsupportedOperationException("Not used in ProfileViewModelTest"))

    override suspend fun getPostComments(
        postId: String,
        cursor: String?,
        limit: Int,
    ): Result<CursorPage<PostComment>> = Result.success(CursorPage(emptyList()))

    override suspend fun createPostComment(
        postId: String,
        body: String,
    ): Result<PostComment> = Result.failure(UnsupportedOperationException("Not used in ProfileViewModelTest"))

    override suspend fun deletePostComment(
        postId: String,
        commentId: String,
        expectedVersion: Int,
    ): Result<Unit> = Result.failure(UnsupportedOperationException("Not used in ProfileViewModelTest"))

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
    ): Result<SocialPost> = Result.failure(UnsupportedOperationException("Not used in ProfileViewModelTest"))

    override suspend fun updatePost(
        postId: String,
        body: String,
        expectedVersion: Int,
    ): Result<SocialPost> = Result.failure(UnsupportedOperationException("Not used in ProfileViewModelTest"))

    override suspend fun deletePost(
        postId: String,
        expectedVersion: Int,
    ): Result<Unit> = Result.failure(UnsupportedOperationException("Not used in ProfileViewModelTest"))

    override suspend fun hidePost(
        postId: String,
        reason: String,
        expectedVersion: Int,
    ): Result<SocialPost> = Result.failure(UnsupportedOperationException("Not used in ProfileViewModelTest"))

    override suspend fun restorePost(
        postId: String,
        reason: String,
        expectedVersion: Int,
    ): Result<SocialPost> = Result.failure(UnsupportedOperationException("Not used in ProfileViewModelTest"))

    override suspend fun report(
        targetType: String,
        targetId: String,
        reason: String,
        comment: String,
    ): Result<ModerationCase> = Result.failure(UnsupportedOperationException("Not used in ProfileViewModelTest"))

    override suspend fun getModerationCase(caseId: String): Result<ModerationCase> =
        Result.failure(UnsupportedOperationException("Not used in ProfileViewModelTest"))

    override suspend fun getModerationCases(
        scopeType: String?,
        scopeId: String?,
    ): Result<List<ModerationCase>> = Result.success(emptyList())

    override suspend fun hideModerationCase(
        caseId: String,
        expectedVersion: Int,
        reason: String,
    ): Result<ModerationCase> = Result.failure(UnsupportedOperationException("Not used in ProfileViewModelTest"))

    override suspend fun restoreModerationCase(
        caseId: String,
        expectedVersion: Int,
        reason: String,
    ): Result<ModerationCase> = Result.failure(UnsupportedOperationException("Not used in ProfileViewModelTest"))

    override suspend fun closeModerationCaseNoAction(
        caseId: String,
        expectedVersion: Int,
        reason: String,
    ): Result<ModerationCase> = Result.failure(UnsupportedOperationException("Not used in ProfileViewModelTest"))

    override suspend fun getActivity(
        scopeType: String,
        scopeId: String,
        cursor: String?,
        limit: Int,
    ): Result<CursorPage<ActivityEntry>> = Result.success(CursorPage(emptyList()))
}
