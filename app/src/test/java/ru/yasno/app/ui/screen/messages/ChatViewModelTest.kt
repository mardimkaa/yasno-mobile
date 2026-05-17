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
import ru.yasno.app.domain.chat.DeleteChatMessageUseCase
import ru.yasno.app.domain.chat.LoadChatMessagesUseCase
import ru.yasno.app.domain.chat.LoadChatsUseCase
import ru.yasno.app.domain.chat.MarkChatReadUseCase
import ru.yasno.app.domain.chat.ObserveChatEventsUseCase
import ru.yasno.app.domain.chat.ReportChatMessageUseCase
import ru.yasno.app.domain.chat.SendChatMessageDraft
import ru.yasno.app.domain.chat.SendChatMessageUseCase
import ru.yasno.app.domain.chat.UpdateChatMessageUseCase
import ru.yasno.app.testutil.MainDispatcherRule

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun init_loadsFirstPageChronologically() =
        runTest {
            val repository =
                FakeChatScreenRepository().apply {
                    pages[null] =
                        ChatMessagesPage(
                            items = listOf(message("m2", "Новее"), message("m1", "Старее")),
                            nextCursor = "cursor-1",
                            hasMore = true,
                        )
                }

            val viewModel = newViewModel(repository)
            advanceUntilIdle()

            assertThat(viewModel.uiState.value.messages.map { it.id }).containsExactly("m1", "m2").inOrder()
            assertThat(viewModel.uiState.value.nextCursor).isEqualTo("cursor-1")
            assertThat(viewModel.uiState.value.hasMore).isTrue()
        }

    @Test
    fun loadMore_prependsOlderMessages() =
        runTest {
            val repository =
                FakeChatScreenRepository().apply {
                    pages[null] =
                        ChatMessagesPage(
                            items = listOf(message("m2", "Новее"), message("m1", "Старее")),
                            nextCursor = "cursor-1",
                            hasMore = true,
                        )
                    pages["cursor-1"] =
                        ChatMessagesPage(
                            items = listOf(message("m0", "Самое старое")),
                            hasMore = false,
                        )
                }
            val viewModel = newViewModel(repository)
            advanceUntilIdle()

            viewModel.loadMore()
            advanceUntilIdle()

            assertThat(viewModel.uiState.value.messages.map { it.id }).containsExactly("m0", "m1", "m2").inOrder()
            assertThat(viewModel.uiState.value.hasMore).isFalse()
        }

    @Test
    fun send_successAppendsMessageAndClearsDraft() =
        runTest {
            val repository =
                FakeChatScreenRepository().apply {
                    pages[null] = ChatMessagesPage(items = listOf(message("m1", "Привет")))
                    sentMessage = message("m2", "Ответ", isMine = true)
                }
            val viewModel = newViewModel(repository)
            advanceUntilIdle()

            viewModel.onDraftChange(" Ответ ")
            viewModel.send()
            advanceUntilIdle()

            assertThat(repository.sentBodies).containsExactly("Ответ")
            assertThat(viewModel.uiState.value.draft).isEmpty()
            assertThat(viewModel.uiState.value.messages.map { it.id }).containsExactly("m1", "m2").inOrder()
        }

    @Test
    fun send_failureKeepsDraftAndEmitsEffect() =
        runTest {
            val repository =
                FakeChatScreenRepository().apply {
                    pages[null] = ChatMessagesPage(emptyList())
                    sendFailure = IllegalStateException("Нет доступа")
                }
            val viewModel = newViewModel(repository)
            advanceUntilIdle()
            viewModel.onDraftChange("Сообщение")

            viewModel.effects.test {
                viewModel.send()
                advanceUntilIdle()

                assertThat(awaitItem()).isEqualTo(ChatUiEffect.ShowMessage("Нет доступа"))
                assertThat(viewModel.uiState.value.draft).isEqualTo("Сообщение")
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun send_retryAfterFailure_reusesPendingClientMessageId() =
        runTest {
            val repository =
                FakeChatScreenRepository().apply {
                    pages[null] = ChatMessagesPage(emptyList())
                    sendFailure = IllegalStateException("Сеть недоступна")
                }
            val viewModel = newViewModel(repository)
            advanceUntilIdle()
            viewModel.onDraftChange("Сообщение")

            viewModel.effects.test {
                viewModel.send()
                advanceUntilIdle()
                awaitItem()
                val firstClientMessageId = repository.sentClientMessageIds.single()

                repository.sendFailure = null
                repository.sentMessage = message("m2", "Сообщение", isMine = true)
                viewModel.send()
                advanceUntilIdle()

                assertThat(repository.sentClientMessageIds).containsExactly(firstClientMessageId, firstClientMessageId).inOrder()
                assertThat(viewModel.uiState.value.pendingClientMessageId).isNull()
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun send_editingFailedDraftCreatesNewClientMessageId() =
        runTest {
            val repository =
                FakeChatScreenRepository().apply {
                    pages[null] = ChatMessagesPage(emptyList())
                    sendFailure = IllegalStateException("Сеть недоступна")
                }
            val viewModel = newViewModel(repository)
            advanceUntilIdle()
            viewModel.onDraftChange("Сообщение")

            viewModel.effects.test {
                viewModel.send()
                advanceUntilIdle()
                awaitItem()
                val firstClientMessageId = repository.sentClientMessageIds.single()

                viewModel.onDraftChange("Новое сообщение")
                repository.sendFailure = null
                viewModel.send()
                advanceUntilIdle()

                assertThat(repository.sentClientMessageIds.last()).isNotEqualTo(firstClientMessageId)
                cancelAndIgnoreRemainingEvents()
            }
        }

    private fun newViewModel(repository: FakeChatScreenRepository): ChatViewModel =
        ChatViewModel(
            savedStateHandle = SavedStateHandle(mapOf("chatId" to "chat-1")),
            loadChatMessagesUseCase = LoadChatMessagesUseCase(repository),
            loadChatsUseCase = LoadChatsUseCase(repository),
            sendChatMessageUseCase = SendChatMessageUseCase(repository),
            observeChatEventsUseCase = ObserveChatEventsUseCase(repository),
            markChatReadUseCase = MarkChatReadUseCase(repository),
            updateChatMessageUseCase = UpdateChatMessageUseCase(repository),
            deleteChatMessageUseCase = DeleteChatMessageUseCase(repository),
            reportChatMessageUseCase = ReportChatMessageUseCase(repository),
        )
}

private class FakeChatScreenRepository : ChatRepository {
    val pages = mutableMapOf<String?, ChatMessagesPage>()
    val sentBodies = mutableListOf<String>()
    val sentClientMessageIds = mutableListOf<String>()
    var sentMessage: ChatMessage = message("sent", "Отправлено", isMine = true)
    var sendFailure: Throwable? = null

    override suspend fun getChats(): Result<List<ChatSummary>> = Result.success(emptyList())

    override suspend fun startDirectChat(peerUserId: String): Result<ChatSummary> =
        Result.success(
            ChatSummary(
                id = "direct-$peerUserId",
                chatType = CHAT_TYPE_DIRECT,
                title = "Диалог",
                peerUserId = peerUserId,
                peerName = "User $peerUserId",
            ),
        )

    override suspend fun startSnoChat(snoId: String): Result<ChatSummary> =
        Result.failure(UnsupportedOperationException("startSnoChat not used by this fake"))

    override suspend fun getMessages(
        chatId: String,
        cursor: String?,
        limit: Int,
    ): Result<ChatMessagesPage> = Result.success(pages[cursor] ?: ChatMessagesPage(emptyList()))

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
    ): Result<ChatMessage> {
        sentBodies += draft.body
        sentClientMessageIds += draft.clientMessageId
        sendFailure?.let { return Result.failure(it) }
        return Result.success(sentMessage.copy(body = draft.body))
    }

    override suspend fun updateMessage(
        chatId: String,
        messageId: String,
        body: String,
        expectedVersion: Int,
    ): Result<ChatMessage> = Result.success(message(messageId, body, isMine = true))

    override suspend fun deleteMessage(
        chatId: String,
        messageId: String,
        expectedVersion: Int,
    ): Result<Unit> = Result.success(Unit)

    override suspend fun reportMessage(
        messageId: String,
        reason: String,
        comment: String,
    ): Result<Unit> = Result.success(Unit)
}

private fun message(
    id: String,
    body: String,
    isMine: Boolean = false,
): ChatMessage =
    ChatMessage(
        id = id,
        chatId = "chat-1",
        authorUserId = if (isMine) "me" else "user-1",
        authorName = if (isMine) "Я" else "Иван Петров",
        body = body,
        createdAt = "2026-04-21T18:00:00Z",
        isMine = isMine,
    )
