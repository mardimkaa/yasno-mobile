package ru.yasno.app.data.social

import com.google.common.truth.Truth.assertThat
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.just
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Before
import org.junit.Test
import ru.yasno.app.data.shared.SessionStateStore
import ru.yasno.app.data.upload.SmartImageUploader
import ru.yasno.app.testutil.TestApiFactory
import ru.yasno.app.testutil.TestTokenStorage

class SocialRepositoryImplTest {
    private lateinit var mockWebServer: MockWebServer
    private lateinit var repository: SocialRepositoryImpl

    @Before
    fun setUp() {
        mockWebServer = MockWebServer().apply { start() }
        val sessionStateStore = mockk<SessionStateStore>()
        coEvery { sessionStateStore.ensureLoaded() } just Runs

        repository =
            SocialRepositoryImpl(
                api =
                    TestApiFactory.createApi(
                        baseUrl = mockWebServer.url("/"),
                        tokenStorage = TestTokenStorage(accessToken = "access-token"),
                    ),
                sessionStateStore = sessionStateStore,
                moshi =
                    Moshi.Builder()
                        .addLast(KotlinJsonAdapterFactory())
                        .build(),
                imageUploader = mockk<SmartImageUploader>(relaxed = true),
            )
    }

    @After
    fun tearDown() {
        mockWebServer.shutdown()
    }

    @Test
    fun getActivity_mapsNavigationScopesToBackendPathSegments() =
        runTest {
            assertActivityRequest(
                scopeType = "USER",
                scopeId = "user-1",
                expectedPath = "/api/v1/users/user-1/activity",
            )
            assertActivityRequest(
                scopeType = "SNO",
                scopeId = "sno-1",
                expectedPath = "/api/v1/sno/sno-1/activity",
            )
            assertActivityRequest(
                scopeType = "EVENT",
                scopeId = "event-1",
                expectedPath = "/api/v1/events/event-1/activity",
            )
        }

    private suspend fun assertActivityRequest(
        scopeType: String,
        scopeId: String,
        expectedPath: String,
    ) {
        mockWebServer.enqueueActivityPage()

        val result =
            repository.getActivity(
                scopeType = scopeType,
                scopeId = scopeId,
                cursor = "cursor-1",
                limit = 15,
            )

        assertThat(result.isSuccess).isTrue()
        val request = mockWebServer.takeRequest()
        assertThat(request.requestUrl?.encodedPath).isEqualTo(expectedPath)
        assertThat(request.requestUrl?.queryParameter("cursor")).isEqualTo("cursor-1")
        assertThat(request.requestUrl?.queryParameter("limit")).isEqualTo("15")
        assertThat(request.getHeader("Authorization")).isEqualTo("Bearer access-token")
    }
}

private fun MockWebServer.enqueueActivityPage() {
    enqueue(
        MockResponse()
            .setHeader("Content-Type", "application/json")
            .setBody(
                """
                {
                  "items": [
                    {
                      "id": "activity-1",
                      "scope_type": "EVENT",
                      "scope_id": "event-1",
                      "actor_user_id": "user-1",
                      "actor_name": "Иван Петров",
                      "type": "EVENT_UPDATED",
                      "target_type": "EVENT",
                      "target_id": "event-1",
                      "summary": "Мероприятие обновлено",
                      "visibility": "PUBLIC",
                      "created_at": "2026-01-01T00:00:00Z"
                    }
                  ],
                  "next_cursor": null,
                  "has_more": false
                }
                """.trimIndent(),
            ),
    )
}
