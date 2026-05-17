package ru.yasno.app.ui.screen.messages

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import ru.yasno.app.domain.chat.CHAT_TYPE_DIRECT
import ru.yasno.app.domain.chat.ChatEvent
import ru.yasno.app.domain.chat.ChatEventsPage
import ru.yasno.app.domain.chat.ChatMessage
import ru.yasno.app.domain.chat.ChatMessagesPage
import ru.yasno.app.domain.chat.ChatReadState
import ru.yasno.app.domain.chat.ChatRepository
import ru.yasno.app.domain.chat.ChatSummary
import ru.yasno.app.domain.chat.LoadChatsUseCase
import ru.yasno.app.domain.chat.SendChatMessageDraft
import ru.yasno.app.domain.chat.StartDirectChatUseCase
import ru.yasno.app.testutil.MainDispatcherRule

@OptIn(ExperimentalCoroutinesApi::class)
class MessagesViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun init_withZeroChats_exposesEmptyState() =
        runTest {
            val repository = FakeMessagesChatRepository(chats = emptyList())

            val viewModel =
                MessagesViewModel(
                    savedStateHandle = SavedStateHandle(),
                    loadChatsUseCase = LoadChatsUseCase(repository),
                    startDirectChatUseCase = StartDirectChatUseCase(repository),
                )
            advanceUntilIdle()

            assertThat(viewModel.uiState.value.isLoading).isFalse()
            assertThat(viewModel.uiState.value.chats).isEmpty()
        }

    @Test
    fun init_withOneChat_emitsOpenChatEffect() =
        runTest {
            val repository = FakeMessagesChatRepository(chats = listOf(chat("chat-1")))
            val viewModel =
                MessagesViewModel(
                    savedStateHandle = SavedStateHandle(),
                    loadChatsUseCase = LoadChatsUseCase(repository),
                    startDirectChatUseCase = StartDirectChatUseCase(repository),
                )

            viewModel.effects.test {
                advanceUntilIdle()

                assertThat(awaitItem()).isEqualTo(MessagesUiEffect.OpenChat("chat-1"))
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun init_withManyChats_keepsListWithoutAutoOpen() =
        runTest {
            val repository = FakeMessagesChatRepository(chats = listOf(chat("chat-1"), chat("chat-2")))

            val viewModel =
                MessagesViewModel(
                    savedStateHandle = SavedStateHandle(),
                    loadChatsUseCase = LoadChatsUseCase(repository),
                    startDirectChatUseCase = StartDirectChatUseCase(repository),
                )
            advanceUntilIdle()

            assertThat(viewModel.uiState.value.chats.map { it.id }).containsExactly("chat-1", "chat-2")
        }

    @Test
    fun init_withPeerUserId_startsDirectChatAndEmitsOpenEffect() =
        runTest {
            val repository = FakeMessagesChatRepository(chats = emptyList())
            val viewModel =
                MessagesViewModel(
                    savedStateHandle = SavedStateHandle(mapOf("peerUserId" to "user-2")),
                    loadChatsUseCase = LoadChatsUseCase(repository),
                    startDirectChatUseCase = StartDirectChatUseCase(repository),
                )

            viewModel.effects.test {
                advanceUntilIdle()

                assertThat(repository.startedDirectChats).containsExactly("user-2")
                assertThat(awaitItem()).isEqualTo(MessagesUiEffect.OpenChat("direct-user-2"))
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun init_withPeerUserId_doesNotReloadGenericChatsAfterDirectStart() =
        runTest {
            val repository = FakeMessagesChatRepository(chats = emptyList())
            val viewModel =
                MessagesViewModel(
                    savedStateHandle = SavedStateHandle(mapOf("peerUserId" to "user-2")),
                    loadChatsUseCase = LoadChatsUseCase(repository),
                    startDirectChatUseCase = StartDirectChatUseCase(repository),
                )

            viewModel.effects.test {
                advanceUntilIdle()

                assertThat(awaitItem()).isEqualTo(MessagesUiEffect.OpenChat("direct-user-2"))
                assertThat(repository.getChatsCalls).isEqualTo(0)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun init_withPeerUserIdFailure_keepsTargetedErrorWithoutGenericEmptyFallback() =
        runTest {
            val repository =
                FakeMessagesChatRepository(
                    chats = emptyList(),
                    directChatFailure = IllegalStateException("Не удалось открыть чат"),
                )
            val viewModel =
                MessagesViewModel(
                    savedStateHandle = SavedStateHandle(mapOf("peerUserId" to "user-2")),
                    loadChatsUseCase = LoadChatsUseCase(repository),
                    startDirectChatUseCase = StartDirectChatUseCase(repository),
                )
            advanceUntilIdle()

            assertThat(viewModel.uiState.value.isStartingDirectChat).isFalse()
            assertThat(viewModel.uiState.value.directChatError).isEqualTo("Не удалось открыть чат")
            assertThat(viewModel.uiState.value.error).isNull()
            assertThat(viewModel.uiState.value.chats).isEmpty()
        }
}

private class FakeMessagesChatRepository(
    private val chats: List<ChatSummary>,
    private val directChatFailure: Throwable? = null,
) : ChatRepository {
    var getChatsCalls: Int = 0
    val startedDirectChats = mutableListOf<String>()

    override suspend fun getChats(): Result<List<ChatSummary>> {
        getChatsCalls += 1
        return Result.success(chats)
    }

    override suspend fun startDirectChat(peerUserId: String): Result<ChatSummary> {
        directChatFailure?.let { return Result.failure(it) }
        startedDirectChats += peerUserId
        return Result.success(
            ChatSummary(
                id = "direct-$peerUserId",
                chatType = CHAT_TYPE_DIRECT,
                title = "Диалог",
                peerUserId = peerUserId,
                peerName = "User $peerUserId",
            ),
        )
    }

    override suspend fun startSnoChat(snoId: String): Result<ChatSummary> =
        Result.failure(UnsupportedOperationException("startSnoChat not used by this fake"))

    override suspend fun getMessages(
        chatId: String,
        cursor: String?,
        limit: Int,
    ): Result<ChatMessagesPage> = Result.success(ChatMessagesPage(emptyList()))

    override fun observeEvents(cursor: String?): Flow<ChatEvent> = emptyFlow()

    override suspend fun getEvents(
        cursor: String?,
        limit: Int,
    ): Result<ChatEventsPage> = Result.success(ChatEventsPage(emptyList()))

    override suspend fun getUnreadCount(): Result<Long> = Result.success(0)

    override suspend fun getReadState(chatId: String): Result<ChatReadState> = Result.success(ChatReadState(chatId = chatId, userId = "me"))

    override suspend fun markRead(
        chatId: String,
        lastMessageId: String?,
    ): Result<ChatReadState> = Result.success(ChatReadState(chatId = chatId, userId = "me", lastReadMessageId = lastMessageId.orEmpty()))

    override suspend fun sendMessage(
        chatId: String,
        draft: SendChatMessageDraft,
    ): Result<ChatMessage> = Result.failure(UnsupportedOperationException())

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

private fun chat(id: String): ChatSummary =
    ChatSummary(
        id = id,
        chatType = "SNO",
        snoId = "sno-$id",
        snoName = "AI Club",
        title = "AI Club",
    )
