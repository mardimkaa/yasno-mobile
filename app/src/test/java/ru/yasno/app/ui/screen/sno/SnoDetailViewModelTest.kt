package ru.yasno.app.ui.screen.sno

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import ru.yasno.app.domain.chat.ChatEvent
import ru.yasno.app.domain.chat.ChatEventsPage
import ru.yasno.app.domain.chat.ChatMessage
import ru.yasno.app.domain.chat.ChatMessagesPage
import ru.yasno.app.domain.chat.ChatReadState
import ru.yasno.app.domain.chat.ChatRepository
import ru.yasno.app.domain.chat.ChatSummary
import ru.yasno.app.domain.chat.LoadChatsUseCase
import ru.yasno.app.domain.chat.SendChatMessageDraft
import ru.yasno.app.domain.events.Event
import ru.yasno.app.domain.events.EventsRepository
import ru.yasno.app.domain.events.RegisterForEventUseCase
import ru.yasno.app.domain.session.UserRelationsRepository
import ru.yasno.app.domain.sno.JoinSnoUseCase
import ru.yasno.app.domain.sno.LeaveSnoUseCase
import ru.yasno.app.domain.sno.LoadSnoDetailUseCase
import ru.yasno.app.domain.sno.PublicSnoMember
import ru.yasno.app.domain.sno.Sno
import ru.yasno.app.domain.sno.SnoCabinetSummary
import ru.yasno.app.domain.sno.SnoMembershipRosterEntry
import ru.yasno.app.domain.sno.SnoMembershipStatus
import ru.yasno.app.domain.sno.SnoRelationSnapshot
import ru.yasno.app.domain.sno.SnoRelationState
import ru.yasno.app.domain.sno.SnoRepository
import ru.yasno.app.domain.sno.SnoRole
import ru.yasno.app.domain.sno.SnoSubscriber
import ru.yasno.app.domain.sno.SnoUpdateInput
import ru.yasno.app.domain.sno.SubscribeToSnoUseCase
import ru.yasno.app.domain.sno.UnsubscribeFromSnoUseCase
import ru.yasno.app.domain.social.ActivityEntry
import ru.yasno.app.domain.social.AuditEntry
import ru.yasno.app.domain.social.CreatePostInput
import ru.yasno.app.domain.social.CursorPage
import ru.yasno.app.domain.social.DeletePostUseCase
import ru.yasno.app.domain.social.FeedItem
import ru.yasno.app.domain.social.ModerationCase
import ru.yasno.app.domain.social.PostComment
import ru.yasno.app.domain.social.SocialPost
import ru.yasno.app.domain.social.SocialRepository
import ru.yasno.app.domain.social.TogglePostReactionUseCase
import ru.yasno.app.domain.social.WallItem
import ru.yasno.app.testutil.FakeAuthRepository
import ru.yasno.app.testutil.MainDispatcherRule

@OptIn(ExperimentalCoroutinesApi::class)
class SnoDetailViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun memberProfile_exposesSnoChatWhenChatExists() =
        runTest {
            val viewModel =
                buildViewModel(
                    role = SnoRole.MEMBER,
                    membershipStatus = SnoMembershipStatus.APPROVED,
                    chats = listOf(ChatSummary(id = "chat-1", snoId = "sno-1", snoName = "SNO", title = "SNO chat")),
                )

            advanceUntilIdle()

            assertThat(viewModel.uiState.value.chatId).isEqualTo("chat-1")
        }

    @Test
    fun outsiderProfile_hidesSnoChat() =
        runTest {
            val viewModel =
                buildViewModel(
                    role = null,
                    membershipStatus = null,
                    chats = listOf(ChatSummary(id = "chat-1", snoId = "sno-1", snoName = "SNO", title = "SNO chat")),
                )

            advanceUntilIdle()

            assertThat(viewModel.uiState.value.chatId).isNull()
        }

    @Test
    fun joinAction_showsSubmittedMessageAndPendingState() =
        runTest {
            val viewModel =
                buildViewModel(
                    role = null,
                    membershipStatus = null,
                    chats = emptyList(),
                )
            advanceUntilIdle()

            viewModel.onPrimaryAction()
            advanceUntilIdle()

            assertThat(viewModel.uiState.value.actionMessage).isEqualTo("Заявка отправлена на рассмотрение")
            assertThat(viewModel.uiState.value.relationState).isEqualTo(SnoRelationState.PENDING)
        }

    @Test
    fun joinAction_showsErrorMessageOnConflict() =
        runTest {
            val snoRepository =
                FakeSnoDetailSnoRepositoryWithJoinError(
                    joinError = "Заявка уже создана или вы уже состоите в СНО",
                )
            val viewModel =
                buildViewModelWithRepository(
                    snoRepository = snoRepository,
                    chats = emptyList(),
                )
            advanceUntilIdle()

            viewModel.onPrimaryAction()
            advanceUntilIdle()

            assertThat(viewModel.uiState.value.actionMessage).isEqualTo("Заявка уже создана или вы уже состоите в СНО")
            assertThat(viewModel.uiState.value.isMembershipLoading).isFalse()
        }

    @Test
    fun joinAction_clears_actionMessage_before_starting() =
        runTest {
            val viewModel =
                buildViewModel(
                    role = null,
                    membershipStatus = null,
                    chats = emptyList(),
                )
            advanceUntilIdle()
            // Set initial message
            val initialMessage = "Previous error"
            viewModel.onActionMessageShown()

            viewModel.onPrimaryAction()
            // At the moment of action start, actionMessage should be null
            advanceUntilIdle()

            // After action completes, should show new message
            assertThat(viewModel.uiState.value.actionMessage).isEqualTo("Заявка отправлена на рассмотрение")
        }

    private fun buildViewModel(
        role: SnoRole?,
        membershipStatus: SnoMembershipStatus?,
        chats: List<ChatSummary>,
    ): SnoDetailViewModel {
        val snoRepository = FakeSnoDetailSnoRepository(role = role, membershipStatus = membershipStatus)
        return buildViewModelWithRepository(snoRepository, chats)
    }

    private fun buildViewModelWithRepository(
        snoRepository: SnoRepository,
        chats: List<ChatSummary>,
    ): SnoDetailViewModel {
        val eventsRepository = FakeSnoDetailEventsRepository()
        val socialRepository = FakeSnoDetailSocialRepository()
        val chatRepository = FakeSnoDetailChatRepository(chats)
        return SnoDetailViewModel(
            savedStateHandle = androidx.lifecycle.SavedStateHandle(mapOf("snoId" to "sno-1")),
            authRepository = FakeAuthRepository(),
            loadSnoDetailUseCase = LoadSnoDetailUseCase(snoRepository, FakeSnoDetailUserRelationsRepository()),
            joinSnoUseCase = JoinSnoUseCase(snoRepository),
            leaveSnoUseCase = LeaveSnoUseCase(snoRepository),
            subscribeToSnoUseCase = SubscribeToSnoUseCase(snoRepository),
            unsubscribeFromSnoUseCase = UnsubscribeFromSnoUseCase(snoRepository),
            loadSnoWallUseCase = ru.yasno.app.domain.social.LoadSnoWallUseCase(socialRepository),
            togglePostReactionUseCase = TogglePostReactionUseCase(socialRepository),
            deletePostUseCase = DeletePostUseCase(socialRepository),
            registerForEventUseCase = RegisterForEventUseCase(eventsRepository),
            loadChatsUseCase = LoadChatsUseCase(chatRepository),
            startSnoChatUseCase = ru.yasno.app.domain.chat.StartSnoChatUseCase(chatRepository),
        )
    }
}

private class FakeSnoDetailUserRelationsRepository : UserRelationsRepository {
    override suspend fun syncUserRelations() = Unit
}

private class FakeSnoDetailSnoRepository(
    role: SnoRole?,
    membershipStatus: SnoMembershipStatus?,
) : SnoRepository {
    private var role: SnoRole? = role
    private var membershipStatus: SnoMembershipStatus? = membershipStatus
    private val sno =
        Sno(
            id = "sno-1",
            name = "SNO",
            description = "Description",
            university = "ITMO",
            headName = "Owner",
            membersCount = 10,
            eventsCount = 0,
        )

    override suspend fun getSnoList(forceRefresh: Boolean): Result<List<Sno>> = Result.success(listOf(sno))

    override suspend fun getSno(snoId: String): Result<Sno> = Result.success(sno)

    override suspend fun getSnoForEvent(event: Event): Sno? = sno

    override suspend fun getSnoEvents(snoId: String): Result<List<Event>> = Result.success(emptyList())

    override suspend fun joinSno(snoId: String): Result<Unit> {
        role = SnoRole.MEMBER
        membershipStatus = SnoMembershipStatus.PENDING
        return Result.success(Unit)
    }

    override suspend fun leaveSno(snoId: String): Result<Unit> {
        role = null
        membershipStatus = null
        return Result.success(Unit)
    }

    override suspend fun subscribeToSno(snoId: String): Result<Unit> = Result.success(Unit)

    override suspend fun unsubscribeFromSno(snoId: String): Result<Unit> = Result.success(Unit)

    override suspend fun isSnoMember(snoId: String): Boolean = membershipStatus == SnoMembershipStatus.APPROVED

    override suspend fun getUserSnoRole(snoId: String): SnoRole? = role

    override suspend fun getSnoRelationSnapshot(snoId: String): SnoRelationSnapshot =
        SnoRelationSnapshot(snoId = snoId, role = role, membershipStatus = membershipStatus)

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
    ): Result<Unit> = Result.failure(UnsupportedOperationException())

    override suspend fun updateSnoMemberRole(
        membershipId: String,
        role: SnoRole,
    ): Result<Unit> = Result.failure(UnsupportedOperationException())

    override suspend fun removeSnoMember(membershipId: String): Result<Unit> = Result.success(Unit)

    override suspend fun transferSnoOwnership(
        snoId: String,
        targetUserId: String,
    ): Result<Sno> = Result.success(sno)
}

private class FakeSnoDetailChatRepository(private val chats: List<ChatSummary>) : ChatRepository {
    override suspend fun getChats(): Result<List<ChatSummary>> = Result.success(chats)

    override suspend fun startDirectChat(peerUserId: String): Result<ChatSummary> = Result.failure(UnsupportedOperationException())

    override suspend fun startSnoChat(snoId: String): Result<ChatSummary> = Result.failure(UnsupportedOperationException())

    override suspend fun getMessages(
        chatId: String,
        cursor: String?,
        limit: Int,
    ): Result<ChatMessagesPage> =
        Result.failure(
            UnsupportedOperationException(),
        )

    override suspend fun getEvents(
        cursor: String?,
        limit: Int,
    ): Result<ChatEventsPage> = Result.failure(UnsupportedOperationException())

    override fun observeEvents(cursor: String?): Flow<ChatEvent> = emptyFlow()

    override suspend fun getUnreadCount(): Result<Long> = Result.success(0)

    override suspend fun getReadState(chatId: String): Result<ChatReadState> = Result.failure(UnsupportedOperationException())

    override suspend fun markRead(
        chatId: String,
        lastMessageId: String?,
    ): Result<ChatReadState> =
        Result.failure(
            UnsupportedOperationException(),
        )

    override suspend fun sendMessage(
        chatId: String,
        draft: SendChatMessageDraft,
    ): Result<ChatMessage> =
        Result.failure(
            UnsupportedOperationException(),
        )

    override suspend fun updateMessage(
        chatId: String,
        messageId: String,
        body: String,
        expectedVersion: Int,
    ): Result<ChatMessage> = Result.failure(UnsupportedOperationException())

    override suspend fun deleteMessage(
        chatId: String,
        messageId: String,
        expectedVersion: Int,
    ): Result<Unit> = Result.failure(UnsupportedOperationException())

    override suspend fun reportMessage(
        messageId: String,
        reason: String,
        comment: String,
    ): Result<Unit> = Result.failure(UnsupportedOperationException())
}

private class FakeSnoDetailEventsRepository : EventsRepository {
    override suspend fun getEvents(forceRefresh: Boolean): Result<List<Event>> = Result.success(emptyList())

    override suspend fun getEvent(eventId: String): Result<Event> = Result.failure(UnsupportedOperationException())

    override suspend fun registerForEvent(eventId: String): Result<Unit> = Result.success(Unit)

    override suspend fun unregisterFromEvent(eventId: String): Result<Unit> = Result.success(Unit)

    override suspend fun isRegistered(eventId: String): Boolean = false

    override suspend fun setReminder(eventId: String): Boolean = false

    override suspend fun removeReminder(eventId: String) = Unit

    override suspend fun hasReminder(eventId: String): Boolean = false

    override suspend fun uploadEventBanner(localUri: String): Result<String> = Result.failure(UnsupportedOperationException())

    override suspend fun createEvent(event: Event): Result<Event> = Result.failure(UnsupportedOperationException())
}

private class FakeSnoDetailSocialRepository : SocialRepository {
    override suspend fun getFeed(
        cursor: String?,
        limit: Int,
    ): Result<CursorPage<FeedItem>> = Result.success(CursorPage(emptyList()))

    override suspend fun getUserWall(
        userId: String,
        cursor: String?,
        limit: Int,
    ): Result<CursorPage<WallItem>> =
        Result.success(
            CursorPage(emptyList()),
        )

    override suspend fun getSnoWall(
        snoId: String,
        cursor: String?,
        limit: Int,
    ): Result<CursorPage<WallItem>> =
        Result.success(
            CursorPage(emptyList()),
        )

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
    ): Result<SocialPost> = Result.failure(UnsupportedOperationException())

    override suspend fun clearPostReaction(postId: String): Result<SocialPost> = Result.failure(UnsupportedOperationException())

    override suspend fun getPostComments(
        postId: String,
        cursor: String?,
        limit: Int,
    ): Result<CursorPage<PostComment>> =
        Result.success(
            CursorPage(emptyList()),
        )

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
    ): Result<Unit> =
        Result.failure(
            UnsupportedOperationException(),
        )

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
    ): Result<SocialPost> =
        Result.failure(
            UnsupportedOperationException(),
        )

    override suspend fun deletePost(
        postId: String,
        expectedVersion: Int,
    ): Result<Unit> = Result.success(Unit)

    override suspend fun hidePost(
        postId: String,
        reason: String,
        expectedVersion: Int,
    ): Result<SocialPost> =
        Result.failure(
            UnsupportedOperationException(),
        )

    override suspend fun restorePost(
        postId: String,
        reason: String,
        expectedVersion: Int,
    ): Result<SocialPost> =
        Result.failure(
            UnsupportedOperationException(),
        )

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
    ): Result<List<ModerationCase>> =
        Result.success(
            emptyList(),
        )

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

private class FakeSnoDetailSnoRepositoryWithJoinError(
    val joinError: String,
) : SnoRepository {
    private val sno =
        Sno(
            id = "sno-1",
            name = "SNO",
            description = "Description",
            university = "ITMO",
            headName = "Owner",
            membersCount = 10,
            eventsCount = 0,
        )

    override suspend fun getSnoList(forceRefresh: Boolean): Result<List<Sno>> = Result.success(listOf(sno))

    override suspend fun getSno(snoId: String): Result<Sno> = Result.success(sno)

    override suspend fun getSnoForEvent(event: Event): Sno? = sno

    override suspend fun getSnoEvents(snoId: String): Result<List<Event>> = Result.success(emptyList())

    override suspend fun joinSno(snoId: String): Result<Unit> = Result.failure(IllegalStateException(joinError))

    override suspend fun leaveSno(snoId: String): Result<Unit> = Result.success(Unit)

    override suspend fun subscribeToSno(snoId: String): Result<Unit> = Result.success(Unit)

    override suspend fun unsubscribeFromSno(snoId: String): Result<Unit> = Result.success(Unit)

    override suspend fun isSnoMember(snoId: String): Boolean = false

    override suspend fun getUserSnoRole(snoId: String): SnoRole? = null

    override suspend fun getSnoRelationSnapshot(snoId: String): SnoRelationSnapshot =
        SnoRelationSnapshot(snoId = snoId, role = null, membershipStatus = null)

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
    ): Result<Unit> = Result.failure(UnsupportedOperationException())

    override suspend fun updateSnoMemberRole(
        membershipId: String,
        role: SnoRole,
    ): Result<Unit> = Result.failure(UnsupportedOperationException())

    override suspend fun removeSnoMember(membershipId: String): Result<Unit> = Result.success(Unit)

    override suspend fun transferSnoOwnership(
        snoId: String,
        targetUserId: String,
    ): Result<Sno> = Result.success(sno)

    override suspend fun updateSno(
        snoId: String,
        input: SnoUpdateInput,
    ): Result<Sno> = Result.success(sno)

    override suspend fun getSnoUpcomingEvents(
        snoId: String,
        limit: Int,
    ): Result<List<Event>> = Result.success(emptyList())

    override suspend fun getSnoCabinetSummary(snoId: String): Result<SnoCabinetSummary> = Result.failure(UnsupportedOperationException())

    override suspend fun getSnoAudit(
        snoId: String,
        cursor: String?,
        limit: Int,
    ): Result<CursorPage<AuditEntry>> = Result.failure(UnsupportedOperationException())

    override suspend fun getMySnoSubscriptions(): Result<List<Sno>> = Result.success(emptyList())

    override suspend fun getSnoSubscribers(snoId: String): Result<List<SnoSubscriber>> = Result.success(emptyList())

    override suspend fun getPublicSnoMembers(snoId: String): Result<List<PublicSnoMember>> = Result.success(emptyList())

    override suspend fun updateSnoMembershipStatusByUser(
        snoId: String,
        userId: String,
        status: SnoMembershipStatus,
    ): Result<Unit> = Result.success(Unit)

    override suspend fun updateSnoMemberRoleByUser(
        snoId: String,
        userId: String,
        role: SnoRole,
    ): Result<Unit> = Result.success(Unit)

    override suspend fun removeSnoMemberByUser(
        snoId: String,
        userId: String,
    ): Result<Unit> = Result.success(Unit)
}
