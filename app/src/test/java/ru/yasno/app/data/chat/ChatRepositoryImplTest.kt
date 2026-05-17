package ru.yasno.app.data.chat

import com.google.common.truth.Truth.assertThat
import com.squareup.moshi.Moshi
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Test
import ru.yasno.app.data.local.ChatDao
import ru.yasno.app.data.remote.ChatEventResponse
import ru.yasno.app.data.remote.YasnoApi
import ru.yasno.app.data.shared.SessionStateStore
import ru.yasno.app.data.upload.SmartImageUploader

class ChatRepositoryImplTest {
    @Test
    fun observeEvents_savesServerCursorInsteadOfEventId() =
        runTest {
            val api = mockk<YasnoApi>(relaxed = true)
            val chatDao = mockk<ChatDao>()
            val imageUploader = mockk<SmartImageUploader>(relaxed = true)
            val realtimeClient = mockk<ChatRealtimeClient>()
            val sessionStateStore = mockk<SessionStateStore>()
            val repository =
                ChatRepositoryImpl(
                    api = api,
                    chatDao = chatDao,
                    imageUploader = imageUploader,
                    realtimeClient = realtimeClient,
                    sessionStateStore = sessionStateStore,
                    moshi = Moshi.Builder().build(),
                )

            coEvery { sessionStateStore.ensureLoaded() } just Runs
            every { sessionStateStore.currentUserIdOrAnonymous() } returns "user-1"
            coEvery { chatDao.getCursor("user-1", "global") } returns "cursor-old"
            coEvery { chatDao.upsertCursor(any()) } just Runs
            every { realtimeClient.observe("cursor-old") } returns
                flowOf(
                    ChatEventResponse(
                        id = "event-1",
                        chatId = "chat-1",
                        type = "MESSAGE_CREATED",
                        actorUserId = "user-2",
                        createdAt = "2026-04-21T18:00:01Z",
                        cursor = "cursor-new",
                    ),
                )

            val events = repository.observeEvents(null).toList()

            assertThat(events.single().id).isEqualTo("event-1")
            coVerify {
                chatDao.upsertCursor(
                    match { it.userId == "user-1" && it.scope == "global" && it.cursor == "cursor-new" },
                )
            }
            coVerify(exactly = 0) {
                chatDao.upsertCursor(match { it.cursor == "event-1" })
            }
        }
}
