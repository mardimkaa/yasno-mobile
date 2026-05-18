package ru.yasno.app.domain

import com.google.common.truth.Truth.assertThat
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import io.mockk.Runs
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Before
import org.junit.Test
import ru.yasno.app.data.events.EventApplicationsFileExportManager
import ru.yasno.app.data.events.EventApplicationsXlsxWriter
import ru.yasno.app.data.events.EventImageUploader
import ru.yasno.app.data.events.EventsRepositoryImpl
import ru.yasno.app.data.local.PreferencesManager
import ru.yasno.app.data.shared.SessionStateStore
import ru.yasno.app.data.shared.UserRelationsRepositoryImpl
import ru.yasno.app.data.shared.UserRelationsSyncSupport
import ru.yasno.app.data.sno.SnoRepositoryImpl
import ru.yasno.app.domain.events.LoadEventDetailUseCase
import ru.yasno.app.domain.home.LoadHomeFeedUseCase
import ru.yasno.app.domain.profile.LoadProfileDataUseCase
import ru.yasno.app.domain.social.ActivityEntry
import ru.yasno.app.domain.social.CreatePostInput
import ru.yasno.app.domain.social.CursorPage
import ru.yasno.app.domain.social.FeedItem
import ru.yasno.app.domain.social.ModerationCase
import ru.yasno.app.domain.social.PostComment
import ru.yasno.app.domain.social.SocialPost
import ru.yasno.app.domain.social.SocialRepository
import ru.yasno.app.domain.social.WallItem
import ru.yasno.app.testutil.FakeAuthRepository
import ru.yasno.app.testutil.InMemoryEventCacheDao
import ru.yasno.app.testutil.InMemoryEventRegistrationDao
import ru.yasno.app.testutil.InMemoryEventReminderDao
import ru.yasno.app.testutil.InMemoryNotificationDao
import ru.yasno.app.testutil.InMemorySnoCacheDao
import ru.yasno.app.testutil.InMemorySnoMembershipDao
import ru.yasno.app.testutil.TestApiFactory
import ru.yasno.app.testutil.TestFixtures
import ru.yasno.app.testutil.TestTokenStorage
import ru.yasno.app.testutil.enqueueJsonFixture
import java.util.concurrent.TimeUnit

class LoadUseCasesContractTest {
    private lateinit var mockWebServer: MockWebServer
    private lateinit var preferencesManager: PreferencesManager
    private lateinit var authRepository: FakeAuthRepository
    private lateinit var tokenStorage: TestTokenStorage
    private lateinit var eventCacheDao: InMemoryEventCacheDao
    private lateinit var snoCacheDao: InMemorySnoCacheDao
    private lateinit var eventRegistrationDao: InMemoryEventRegistrationDao
    private lateinit var snoMembershipDao: InMemorySnoMembershipDao
    private lateinit var eventReminderDao: InMemoryEventReminderDao
    private lateinit var notificationDao: InMemoryNotificationDao
    private lateinit var sessionStateStore: SessionStateStore
    private lateinit var eventImageUploader: EventImageUploader
    private lateinit var eventsRepository: EventsRepositoryImpl
    private lateinit var snoRepository: SnoRepositoryImpl
    private lateinit var userRelationsRepository: UserRelationsRepositoryImpl

    @Before
    fun setUp() {
        preferencesManager = mockk(relaxed = true)
        every { preferencesManager.clear() } just Runs
        every { preferencesManager.getSubscribedSnoIds(any()) } returns emptySet()
        every { preferencesManager.setSubscribedSnoIds(any(), any()) } just Runs
        mockWebServer = MockWebServer().apply { start() }
        authRepository = FakeAuthRepository()
        tokenStorage =
            TestTokenStorage(
                accessToken = "access-token",
                refreshToken = "refresh-token",
            )
        eventCacheDao = InMemoryEventCacheDao()
        snoCacheDao = InMemorySnoCacheDao()
        eventRegistrationDao = InMemoryEventRegistrationDao()
        snoMembershipDao = InMemorySnoMembershipDao()
        eventReminderDao = InMemoryEventReminderDao()
        notificationDao = InMemoryNotificationDao()
        eventImageUploader =
            object : EventImageUploader {
                override suspend fun upload(localUri: String): String = "https://cdn.yasno.ru/uploads/images/test.jpg"
            }

        val api = TestApiFactory.createApi(mockWebServer.url("/"), tokenStorage)
        val moshi =
            Moshi.Builder()
                .addLast(KotlinJsonAdapterFactory())
                .build()
        sessionStateStore =
            SessionStateStore(
                eventRegistrationDao = eventRegistrationDao,
                snoMembershipDao = snoMembershipDao,
                eventReminderDao = eventReminderDao,
                notificationDao = notificationDao,
                preferencesManager = preferencesManager,
                authRepository = authRepository,
            )
        userRelationsRepository =
            UserRelationsRepositoryImpl(
                UserRelationsSyncSupport(
                    api = api,
                    sessionStateStore = sessionStateStore,
                ),
            )
        eventsRepository =
            EventsRepositoryImpl(
                eventCacheDao = eventCacheDao,
                snoCacheDao = snoCacheDao,
                api = api,
                sessionStateStore = sessionStateStore,
                eventImageUploader = eventImageUploader,
                moshi = moshi,
                exportFileManager = mockk<EventApplicationsFileExportManager>(relaxed = true),
                xlsxWriter = EventApplicationsXlsxWriter(),
            )
        snoRepository =
            SnoRepositoryImpl(
                snoCacheDao = snoCacheDao,
                api = api,
                sessionStateStore = sessionStateStore,
                userRelationsSyncSupport =
                    UserRelationsSyncSupport(
                        api = api,
                        sessionStateStore = sessionStateStore,
                    ),
                authRepository = authRepository,
            )
    }

    @After
    fun tearDown() {
        mockWebServer.shutdown()
    }

    @Test
    fun loadHomeFeed_syncsRelationsBeforeEvents() =
        runTest {
            mockWebServer.enqueueJsonFixture("fixtures/data/empty_applications.json")
            mockWebServer.enqueueJsonFixture("fixtures/data/empty_memberships.json")
            mockWebServer.enqueueJsonFixture("fixtures/data/events_page.json")

            val result =
                LoadHomeFeedUseCase(
                    eventsRepository,
                    userRelationsRepository,
                    FakeSocialRepository(),
                ).invoke()

            assertThat(result.getOrThrow().allEvents).hasSize(1)
            assertThat(drainPaths()).containsExactly(
                "/api/v1/users/me/applications",
                "/api/v1/users/me/memberships",
                "/api/v1/events/recommendations",
            ).inOrder()
        }

    @Test
    fun loadProfileData_syncsRelationsOnce_thenLoadsEventsAndSnoList() =
        runTest {
            mockWebServer.dispatcher =
                object : Dispatcher() {
                    override fun dispatch(request: RecordedRequest): MockResponse =
                        when (request.requestUrl?.encodedPath) {
                            "/api/v1/users/me/applications" -> jsonFixture("fixtures/data/empty_applications.json")
                            "/api/v1/users/me/memberships" -> jsonFixture("fixtures/data/empty_memberships.json")
                            "/api/v1/users/me/events" -> jsonFixture("fixtures/data/my_events_empty.json")
                            "/api/v1/events/recommendations" -> jsonFixture("fixtures/data/events_page.json")
                            "/api/v1/sno" -> jsonFixture("fixtures/data/sno_list.json")
                            "/api/v1/users/me/sno-subscriptions" -> jsonFixture("fixtures/data/sno_list.json")
                            else -> MockResponse().setResponseCode(404)
                        }
                }

            val result =
                LoadProfileDataUseCase(
                    eventsRepository = eventsRepository,
                    snoRepository = snoRepository,
                    userRelationsRepository = userRelationsRepository,
                ).invoke()

            assertThat(result.error).isNull()
            val paths = drainPaths()
            assertThat(paths.take(2)).containsExactly(
                "/api/v1/users/me/applications",
                "/api/v1/users/me/memberships",
            ).inOrder()
            assertThat(paths.drop(2).toSet()).containsExactly(
                "/api/v1/users/me/events",
                "/api/v1/events/recommendations",
                "/api/v1/sno",
                "/api/v1/users/me/sno-subscriptions",
            )
            assertThat(paths).hasSize(6)
        }

    @Test
    fun loadEventDetail_syncsRelationsOnce_thenLoadsEventAndSno() =
        runTest {
            mockWebServer.enqueueJsonFixture("fixtures/data/empty_applications.json")
            mockWebServer.enqueueJsonFixture("fixtures/data/empty_memberships.json")
            mockWebServer.enqueueJsonFixture("fixtures/data/event_detail.json")
            mockWebServer.enqueueJsonFixture("fixtures/data/sno_detail.json")

            val result =
                LoadEventDetailUseCase(
                    eventsRepository = eventsRepository,
                    snoRepository = snoRepository,
                    userRelationsRepository = userRelationsRepository,
                    authRepository = authRepository,
                ).invoke("event-1")

            assertThat(result.getOrThrow().sno?.id).isEqualTo("sno-1")
            assertThat(drainPaths()).containsExactly(
                "/api/v1/users/me/applications",
                "/api/v1/users/me/memberships",
                "/api/v1/events/event-1",
                "/api/v1/sno/sno-1",
            ).inOrder()
        }

    private fun drainPaths(): List<String> =
        buildList {
            while (true) {
                val request = mockWebServer.takeRequest(100, TimeUnit.MILLISECONDS) ?: break
                add(request.requestUrl?.encodedPath.orEmpty())
            }
        }

    private fun jsonFixture(path: String): MockResponse =
        MockResponse()
            .setResponseCode(200)
            .setHeader("Content-Type", "application/json")
            .setBody(TestFixtures.load(path))
}

private class FakeSocialRepository : SocialRepository {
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
    ): Result<SocialPost> =
        Result.failure(
            UnsupportedOperationException(),
        )

    override suspend fun deletePost(
        postId: String,
        expectedVersion: Int,
    ): Result<Unit> = Result.failure(UnsupportedOperationException())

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
