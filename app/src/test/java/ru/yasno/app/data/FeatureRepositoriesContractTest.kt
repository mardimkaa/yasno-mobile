package ru.yasno.app.data

import android.net.Uri
import com.google.common.truth.Truth.assertThat
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import io.mockk.Runs
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Before
import org.junit.Test
import ru.yasno.app.data.events.EventApplicationsFileExportManager
import ru.yasno.app.data.events.EventApplicationsXlsxWriter
import ru.yasno.app.data.events.EventImageUploader
import ru.yasno.app.data.events.EventsRepositoryImpl
import ru.yasno.app.data.local.PreferencesManager
import ru.yasno.app.data.local.toEntity
import ru.yasno.app.data.notifications.NotificationsRepositoryImpl
import ru.yasno.app.data.settings.SettingsRepositoryImpl
import ru.yasno.app.data.shared.SessionStateStore
import ru.yasno.app.data.shared.UserRelationsSyncSupport
import ru.yasno.app.data.sno.SnoRepositoryImpl
import ru.yasno.app.domain.events.Event
import ru.yasno.app.domain.sno.Sno
import ru.yasno.app.domain.sno.SnoMembershipStatus
import ru.yasno.app.testutil.FakeAuthRepository
import ru.yasno.app.testutil.InMemoryEventCacheDao
import ru.yasno.app.testutil.InMemoryEventRegistrationDao
import ru.yasno.app.testutil.InMemoryEventReminderDao
import ru.yasno.app.testutil.InMemoryNotificationDao
import ru.yasno.app.testutil.InMemorySnoCacheDao
import ru.yasno.app.testutil.InMemorySnoMembershipDao
import ru.yasno.app.testutil.TestApiFactory
import ru.yasno.app.testutil.TestTokenStorage
import ru.yasno.app.testutil.enqueueEmptyResponse
import ru.yasno.app.testutil.enqueueJsonFixture
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

class FeatureRepositoriesContractTest {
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
    private lateinit var notificationsRepository: NotificationsRepositoryImpl
    private lateinit var settingsRepository: SettingsRepositoryImpl

    @Before
    fun setUp() {
        preferencesManager = mockk(relaxed = true)
        every { preferencesManager.isOnboardingCompleted } returns false
        every { preferencesManager.themeModeFlow } returns MutableStateFlow(0)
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
                override suspend fun upload(localUri: String): String =
                    "https://cdn.yasno.ru/uploads/images/${localUri.substringAfterLast('/')}.jpg"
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
        notificationsRepository =
            NotificationsRepositoryImpl(
                notificationDao = notificationDao,
                api = api,
                sessionStateStore = sessionStateStore,
            )
        settingsRepository = SettingsRepositoryImpl(preferencesManager)
    }

    @After
    fun tearDown() {
        mockWebServer.shutdown()
    }

    @Test
    fun getEvents_readsBackendPayload_andPersistsCache() =
        runTest {
            mockWebServer.enqueueJsonFixture("fixtures/data/events_page.json")

            val result = eventsRepository.getEvents()
            val events = result.getOrThrow()

            assertThat(events).hasSize(1)
            assertThat(events.first().id).isEqualTo("event-1")
            assertThat(events.first().title).isEqualTo("Научная конференция")
            assertThat(events.first().snoName).isEqualTo("СНО ИИ")
            assertThat(eventCacheDao.getById("event-1")).isNotNull()

            val eventsRequest = mockWebServer.takeRequest()
            assertThat(eventsRequest.requestUrl?.encodedPath).isEqualTo("/api/v1/events")
            assertThat(eventsRequest.requestUrl?.queryParameter("page")).isEqualTo("0")
            assertThat(eventsRequest.requestUrl?.queryParameter("size")).isEqualTo("100")
            assertThat(eventsRequest.getHeader("Authorization")).isEqualTo("Bearer access-token")
        }

    @Test
    fun getEvents_readsAllCatalogPagesWithoutRecommendationsEndpoint() =
        runTest {
            mockWebServer.enqueue(eventsPageResponse(eventId = "event-1", title = "Первое", page = 0, totalPages = 2))
            mockWebServer.enqueue(eventsPageResponse(eventId = "event-2", title = "Второе", page = 1, totalPages = 2))

            val result = eventsRepository.getEvents(forceRefresh = true)

            assertThat(result.getOrThrow().map { it.id }).containsExactly("event-1", "event-2").inOrder()
            val requests = drainRequests()
            assertThat(requests.map { it.requestUrl?.encodedPath }).containsExactly(
                "/api/v1/events",
                "/api/v1/events",
            ).inOrder()
            assertThat(requests.map { it.requestUrl?.queryParameter("page") }).containsExactly("0", "1").inOrder()
        }

    @Test
    fun getEvents_forceRefreshReplacesStaleCatalogCache() =
        runTest {
            eventCacheDao.upsertAll(listOf(catalogTestEvent(id = "stale-event", title = "Старое").toEntity()))
            mockWebServer.enqueue(eventsPageResponse(eventId = "event-1", title = "Новое", page = 0, totalPages = 1))

            val result = eventsRepository.getEvents(forceRefresh = true)

            assertThat(result.getOrThrow().map { it.id }).containsExactly("event-1")
            assertThat(eventCacheDao.getAll().map { it.id }).containsExactly("event-1")
        }

    @Test
    fun getEvent_readsDetailPayload() =
        runTest {
            mockWebServer.enqueueJsonFixture("fixtures/data/event_detail.json")

            val result = eventsRepository.getEvent("event-1")

            assertThat(result.getOrThrow().description).isEqualTo("Описание конференции")
            val detailRequest = drainRequests().last()
            assertThat(detailRequest.requestUrl?.encodedPath).isEqualTo("/api/v1/events/event-1")
        }

    @Test
    fun registerAndUnregisterForEvent_updatesPersistentState_andUsesApplicationsFlow() =
        runTest {
            mockWebServer.enqueueJsonFixture("fixtures/data/apply_success.json")

            val registerResult = eventsRepository.registerForEvent("event-1")

            assertThat(registerResult.isSuccess).isTrue()
            assertThat(eventsRepository.isRegistered("event-1")).isFalse()
            assertThat(eventRegistrationDao.getAllForUser("user-1").single().status).isEqualTo("PENDING")

            val registerRequest = mockWebServer.takeRequest()
            assertThat(registerRequest.method).isEqualTo("POST")
            assertThat(registerRequest.requestUrl?.encodedPath).isEqualTo("/api/v1/events/event-1/applications")

            mockWebServer.enqueueEmptyResponse()

            val unregisterResult = eventsRepository.unregisterFromEvent("event-1")

            assertThat(unregisterResult.isSuccess).isTrue()
            assertThat(eventsRepository.isRegistered("event-1")).isFalse()
            assertThat(eventRegistrationDao.getAllForUser("user-1")).isEmpty()

            val unregisterRequest = mockWebServer.takeRequest()
            assertThat(unregisterRequest.method).isEqualTo("DELETE")
            assertThat(unregisterRequest.requestUrl?.encodedPath).isEqualTo("/api/v1/events/event-1/applications/me")
        }

    @Test
    fun reviewEventApplications_usesBackendApplicationEndpoints() =
        runTest {
            mockWebServer.enqueueJsonFixture("fixtures/data/event_applications.json")
            mockWebServer.enqueueJsonFixture("fixtures/data/application_approved.json")
            mockWebServer.enqueueJsonFixture("fixtures/data/application_rejected.json")

            val applications = eventsRepository.getEventApplications("event-1").getOrThrow()
            val approved = eventsRepository.approveEventApplication("application-1").getOrThrow()
            val rejected = eventsRepository.rejectEventApplication("application-2").getOrThrow()

            assertThat(applications.map { it.id }).containsExactly("application-1", "application-2").inOrder()
            assertThat(approved.status.name).isEqualTo("APPROVED")
            assertThat(rejected.status.name).isEqualTo("REJECTED")

            val listRequest = mockWebServer.takeRequest()
            assertThat(listRequest.method).isEqualTo("GET")
            assertThat(listRequest.requestUrl?.encodedPath).isEqualTo("/api/v1/events/event-1/applications")

            val approveRequest = mockWebServer.takeRequest()
            assertThat(approveRequest.method).isEqualTo("PUT")
            assertThat(approveRequest.requestUrl?.encodedPath).isEqualTo("/api/v1/applications/application-1/status")
            assertThat(approveRequest.body.readUtf8()).contains("\"status\":\"APPROVED\"")

            val rejectRequest = mockWebServer.takeRequest()
            assertThat(rejectRequest.method).isEqualTo("PUT")
            assertThat(rejectRequest.requestUrl?.encodedPath).isEqualTo("/api/v1/applications/application-2/status")
            assertThat(rejectRequest.body.readUtf8()).contains("\"status\":\"REJECTED\"")
        }

    @Test
    fun exportEventApplicationsToExcel_fetchesAllPagesBeforeWritingFile() =
        runTest {
            val output = ByteArrayOutputStream()
            val exportFileManager =
                mockk<EventApplicationsFileExportManager> {
                    every { openOutputStream(any()) } answers {
                        assertThat(mockWebServer.requestCount).isEqualTo(2)
                        output
                    }
                }
            eventsRepository =
                EventsRepositoryImpl(
                    eventCacheDao = eventCacheDao,
                    snoCacheDao = snoCacheDao,
                    api = TestApiFactory.createApi(mockWebServer.url("/"), tokenStorage),
                    sessionStateStore = sessionStateStore,
                    eventImageUploader = eventImageUploader,
                    moshi =
                        Moshi.Builder()
                            .addLast(KotlinJsonAdapterFactory())
                            .build(),
                    exportFileManager = exportFileManager,
                    xlsxWriter = EventApplicationsXlsxWriter(),
                )
            mockWebServer.enqueue(exportPageResponse(nextCursor = "1", hasMore = true, applicationId = "application-1"))
            mockWebServer.enqueue(exportPageResponse(nextCursor = null, hasMore = false, applicationId = "application-2"))

            val result =
                eventsRepository.exportEventApplicationsToExcel(
                    eventId = "event-1",
                    destinationUri = mockk<Uri>(relaxed = true),
                    status = null,
                    includeSensitive = false,
                    onProgress = {},
                )

            assertThat(result.isSuccess).isTrue()
            assertThat(output.size()).isGreaterThan(0)
            val requests = drainRequests()
            assertThat(requests.map { it.requestUrl?.encodedPath }).containsExactly(
                "/api/v1/events/event-1/applications/export-data",
                "/api/v1/events/event-1/applications/export-data",
            ).inOrder()
            assertThat(requests[0].requestUrl?.queryParameter("cursor")).isNull()
            assertThat(requests[1].requestUrl?.queryParameter("cursor")).isEqualTo("1")
            assertThat(requests[0].requestUrl?.queryParameter("limit")).isEqualTo("100")
            assertThat(requests[1].requestUrl?.queryParameter("limit")).isEqualTo("100")
        }

    @Test
    fun exportEventApplicationsToExcel_fallsBackToLegacyApplicationsWhenExportEndpointIsMissing() =
        runTest {
            val output = ByteArrayOutputStream()
            val exportFileManager =
                mockk<EventApplicationsFileExportManager> {
                    every { openOutputStream(any()) } answers {
                        assertThat(mockWebServer.requestCount).isEqualTo(3)
                        output
                    }
                }
            eventsRepository =
                EventsRepositoryImpl(
                    eventCacheDao = eventCacheDao,
                    snoCacheDao = snoCacheDao,
                    api = TestApiFactory.createApi(mockWebServer.url("/"), tokenStorage),
                    sessionStateStore = sessionStateStore,
                    eventImageUploader = eventImageUploader,
                    moshi =
                        Moshi.Builder()
                            .addLast(KotlinJsonAdapterFactory())
                            .build(),
                    exportFileManager = exportFileManager,
                    xlsxWriter = EventApplicationsXlsxWriter(),
                )
            mockWebServer.enqueue(MockResponse().setResponseCode(404).setBody("Not Found"))
            mockWebServer.enqueueJsonFixture("fixtures/data/event_detail.json")
            mockWebServer.enqueueJsonFixture("fixtures/data/event_applications.json")

            val result =
                eventsRepository.exportEventApplicationsToExcel(
                    eventId = "event-1",
                    destinationUri = mockk<Uri>(relaxed = true),
                    status = null,
                    includeSensitive = false,
                    onProgress = {},
                )

            assertThat(result.isSuccess).isTrue()
            assertThat(output.size()).isGreaterThan(0)
            assertThat(drainRequests().map { it.requestUrl?.encodedPath }).containsExactly(
                "/api/v1/events/event-1/applications/export-data",
                "/api/v1/events/event-1",
                "/api/v1/events/event-1/applications",
            ).inOrder()
        }

    @Test
    fun createEvent_postsBackendPayload_andCachesCreatedEvent() =
        runTest {
            mockWebServer.enqueueJsonFixture("fixtures/data/create_event_response.json")

            val result =
                eventsRepository.createEvent(
                    Event(
                        id = "",
                        title = "Новый митап",
                        description = "Описание нового митапа",
                        date = "12.06.2026",
                        time = "10:00",
                        location = "Точка кипения",
                        isOnline = false,
                        organizerName = "",
                        snoName = "СНО ИИ",
                        snoId = "sno-1",
                        category = "Митап",
                        tags = listOf("backend", "architecture"),
                        maxParticipants = 50,
                        bannerUrl = "https://cdn.yasno.ru/uploads/images/banner-event.jpg",
                    ),
                )

            val created = result.getOrThrow()
            assertThat(created.id).isEqualTo("event-created")
            assertThat(created.maxParticipants).isEqualTo(50)
            assertThat(eventCacheDao.getById("event-created")).isNotNull()

            val request = mockWebServer.takeRequest()
            assertThat(request.method).isEqualTo("POST")
            assertThat(request.requestUrl?.encodedPath).isEqualTo("/api/v1/events")
            val body = request.body.readUtf8()
            assertThat(body).contains("\"sno_id\":\"sno-1\"")
            assertThat(body).contains("\"title\":\"Новый митап\"")
            assertThat(body).contains("\"category\":\"other\"")
            assertThat(body).contains("\"banner_image_url\":\"https://cdn.yasno.ru/uploads/images/banner-event.jpg\"")
        }

    @Test
    fun getSno_readsBackendPayload_andPersistsCache() =
        runTest {
            mockWebServer.enqueueJsonFixture("fixtures/data/sno_detail.json")

            val result = snoRepository.getSno("sno-1")

            assertThat(result.getOrThrow().name).isEqualTo("СНО ИИ")
            assertThat(snoCacheDao.getById("sno-1")).isNotNull()

            val detailRequest = drainRequests().last()
            assertThat(detailRequest.requestUrl?.encodedPath).isEqualTo("/api/v1/sno/sno-1")
        }

    @Test
    fun getSno_refreshesBackendBeforeFreshCache() =
        runTest {
            snoCacheDao.upsertAll(
                listOf(
                    ru.yasno.app.data.local.SnoCacheEntity(
                        id = "sno-1",
                        name = "Cached SNO",
                        description = "Cached",
                        university = "Cached University",
                        headName = "Cached Head",
                        membersCount = 1,
                        eventsCount = 5,
                    ),
                ),
            )
            mockWebServer.enqueueJsonFixture("fixtures/data/sno_detail.json")

            val result = snoRepository.getSno("sno-1")

            assertThat(result.getOrThrow().name).isEqualTo("СНО ИИ")
            assertThat(result.getOrThrow().eventsCount).isEqualTo(7)
            assertThat(mockWebServer.takeRequest().requestUrl?.encodedPath).isEqualTo("/api/v1/sno/sno-1")
        }

    @Test
    fun getSno_usesFreshCacheOnlyWhenBackendIsUnreachable() =
        runTest {
            snoCacheDao.upsertAll(
                listOf(
                    ru.yasno.app.data.local.SnoCacheEntity(
                        id = "sno-1",
                        name = "Cached SNO",
                        description = "Cached",
                        university = "Cached University",
                        headName = "Cached Head",
                        membersCount = 1,
                        eventsCount = 5,
                    ),
                ),
            )
            mockWebServer.shutdown()

            val result = snoRepository.getSno("sno-1")

            assertThat(result.getOrThrow().name).isEqualTo("Cached SNO")
            assertThat(result.getOrThrow().eventsCount).isEqualTo(5)
        }

    @Test
    fun joinAndLeaveSno_updatesPersistentMembershipState() =
        runTest {
            mockWebServer.enqueueEmptyResponse()
            mockWebServer.enqueueJsonFixture("fixtures/data/empty_applications.json")
            mockWebServer.enqueueJsonFixture("fixtures/data/pending_memberships.json")

            val joinResult = snoRepository.joinSno("sno-1")

            assertThat(joinResult.isSuccess).isTrue()
            assertThat(snoRepository.isSnoMember("sno-1")).isFalse()
            assertThat(
                snoRepository.getSnoRelationSnapshot("sno-1").membershipStatus,
            ).isEqualTo(SnoMembershipStatus.PENDING)
            assertThat(snoMembershipDao.getAllForUser("user-1")).hasSize(1)

            val joinRequest = mockWebServer.takeRequest()
            assertThat(joinRequest.method).isEqualTo("POST")
            assertThat(joinRequest.requestUrl?.encodedPath).isEqualTo("/api/v1/sno/sno-1/membership")
            assertThat(mockWebServer.takeRequest().requestUrl?.encodedPath)
                .isEqualTo("/api/v1/users/me/applications")
            assertThat(mockWebServer.takeRequest().requestUrl?.encodedPath)
                .isEqualTo("/api/v1/users/me/memberships")

            mockWebServer.enqueueEmptyResponse()

            val leaveResult = snoRepository.leaveSno("sno-1")

            assertThat(leaveResult.isSuccess).isTrue()
            assertThat(snoRepository.isSnoMember("sno-1")).isFalse()
            assertThat(snoMembershipDao.getAllForUser("user-1")).isEmpty()

            val leaveRequest = mockWebServer.takeRequest()
            assertThat(leaveRequest.method).isEqualTo("DELETE")
            assertThat(leaveRequest.requestUrl?.encodedPath).isEqualTo("/api/v1/sno/sno-1/membership")
        }

    @Test
    fun joinSno_mapsMembershipConflictToReadableMessage() =
        runTest {
            mockWebServer.enqueue(
                MockResponse()
                    .setResponseCode(409)
                    .setHeader("Content-Type", "application/json")
                    .setBody("""{"error":"User already has an active SNO relation or membership request"}"""),
            )

            val result = snoRepository.joinSno("sno-1")

            assertThat(result.isFailure).isTrue()
            assertThat(result.exceptionOrNull()?.message).isEqualTo("Заявка уже создана или вы уже состоите в СНО")
            assertThat(mockWebServer.takeRequest().requestUrl?.encodedPath).isEqualTo("/api/v1/sno/sno-1/membership")
        }

    @Test
    fun subscribeAndUnsubscribeSno_updatesLocalSubscriptionState() =
        runTest {
            mockWebServer.enqueueEmptyResponse()

            val subscribeResult = snoRepository.subscribeToSno("sno-1")

            assertThat(subscribeResult.isSuccess).isTrue()
            assertThat(snoRepository.getSnoRelationSnapshot("sno-1").isSubscribed).isTrue()
            val subscribeRequest = mockWebServer.takeRequest()
            assertThat(subscribeRequest.method).isEqualTo("POST")
            assertThat(subscribeRequest.requestUrl?.encodedPath).isEqualTo("/api/v1/sno/sno-1/subscription")

            mockWebServer.enqueueEmptyResponse()

            val unsubscribeResult = snoRepository.unsubscribeFromSno("sno-1")

            assertThat(unsubscribeResult.isSuccess).isTrue()
            assertThat(snoRepository.getSnoRelationSnapshot("sno-1").isSubscribed).isFalse()
            val unsubscribeRequest = mockWebServer.takeRequest()
            assertThat(unsubscribeRequest.method).isEqualTo("DELETE")
            assertThat(unsubscribeRequest.requestUrl?.encodedPath).isEqualTo("/api/v1/sno/sno-1/subscription")
        }

    @Test
    fun createSno_postsBackendPayload_andReturnsMappedModel() =
        runTest {
            mockWebServer.enqueueJsonFixture("fixtures/data/create_sno_response.json")

            val result =
                snoRepository.createSno(
                    Sno(
                        id = "",
                        name = "Новое СНО",
                        description = "Описание нового сообщества",
                        university = "uni-created",
                        headName = "",
                        membersCount = 1,
                        eventsCount = 0,
                        category = "Информационные технологии",
                        tags = listOf("AI", "mobile"),
                    ),
                )

            val created = result.getOrThrow()
            assertThat(created.id).isEqualTo("sno-created")
            assertThat(created.university).isEqualTo("Новый университет")
            assertThat(created.category).isEqualTo("Информационные технологии")
            assertThat(created.tags).containsExactly("AI", "mobile").inOrder()

            val request = mockWebServer.takeRequest()
            assertThat(request.method).isEqualTo("POST")
            assertThat(request.requestUrl?.encodedPath).isEqualTo("/api/v1/sno")
            val body = request.body.readUtf8()
            assertThat(body).contains("\"full_name\":\"Новое СНО\"")
            assertThat(body).contains("\"category\":\"Информационные технологии\"")
            assertThat(body).contains("\"tags\":[\"AI\",\"mobile\"]")
        }

    @Test
    fun getNotifications_readsBackendPayload_andCachesIt() =
        runTest {
            mockWebServer.enqueueJsonFixture("fixtures/data/notifications.json")

            val result = notificationsRepository.getNotifications()
            val page = result.getOrThrow()
            val notifications = page.items

            assertThat(notifications).hasSize(2)
            assertThat(notifications.map { it.id }).containsExactly("notification-1", "notification-2").inOrder()
            assertThat(page.hasMore).isFalse()
            assertThat(notificationDao.getAllForUser("user-1")).hasSize(2)

            val request = mockWebServer.takeRequest()
            assertThat(request.requestUrl?.encodedPath).isEqualTo("/api/v1/notifications")
            assertThat(request.requestUrl?.queryParameter("limit")).isEqualTo("20")
            assertThat(request.requestUrl?.queryParameter("status")).isEqualTo("all")
        }

    @Test
    fun notificationMutations_updateRoomState_andUseCorrectRoutes() =
        runTest {
            mockWebServer.enqueueJsonFixture("fixtures/data/notifications.json")
            notificationsRepository.getNotifications()
            mockWebServer.takeRequest()

            mockWebServer.enqueueEmptyResponse()
            val markReadResult = notificationsRepository.markNotificationRead("notification-1")
            assertThat(markReadResult.isSuccess).isTrue()
            assertThat(
                notificationDao.getAllForUser("user-1")
                    .first { it.id == "notification-1" }
                    .isRead,
            ).isTrue()
            assertThat(mockWebServer.takeRequest().requestUrl?.encodedPath)
                .isEqualTo("/api/v1/notifications/notification-1/read")

            mockWebServer.enqueueEmptyResponse()
            val deleteAllResult = notificationsRepository.deleteAllNotifications()
            assertThat(deleteAllResult.isSuccess).isTrue()
            assertThat(notificationDao.getAllForUser("user-1")).isEmpty()
            assertThat(mockWebServer.takeRequest().requestUrl?.encodedPath)
                .isEqualTo("/api/v1/notifications")
        }

    @Test
    fun getEvents_returnsCachedData_whenBackendFails() =
        runTest {
            mockWebServer.enqueueJsonFixture("fixtures/data/events_page.json")
            val primed = eventsRepository.getEvents().getOrThrow()
            assertThat(primed).hasSize(1)
            drainRequests()

            mockWebServer.enqueueJsonFixture("fixtures/data/unauthorized.json", code = 500)
            mockWebServer.enqueueJsonFixture("fixtures/data/unauthorized.json", code = 500)

            val fallbackResult = eventsRepository.getEvents(forceRefresh = true)

            assertThat(fallbackResult.getOrThrow()).hasSize(1)
            assertThat(fallbackResult.getOrThrow().first().id).isEqualTo("event-1")
        }

    @Test
    fun getSnoList_returnsCachedData_whenBackendFails() =
        runTest {
            mockWebServer.enqueueJsonFixture("fixtures/data/sno_list.json")
            val primed = snoRepository.getSnoList().getOrThrow()
            assertThat(primed).hasSize(1)
            drainRequests()

            mockWebServer.enqueueJsonFixture("fixtures/data/unauthorized.json", code = 500)

            val fallbackResult = snoRepository.getSnoList(forceRefresh = true)

            assertThat(fallbackResult.getOrThrow()).hasSize(1)
            assertThat(fallbackResult.getOrThrow().first().id).isEqualTo("sno-1")
        }

    @Test
    fun getEvents_usesFreshCache_withoutSecondBackendRequest() =
        runTest {
            mockWebServer.enqueueJsonFixture("fixtures/data/events_page.json")

            eventsRepository.getEvents().getOrThrow()
            assertThat(drainRequests()).hasSize(1)

            val cachedResult = eventsRepository.getEvents()

            assertThat(cachedResult.getOrThrow()).hasSize(1)
            assertThat(drainRequests()).isEmpty()
        }

    @Test
    fun getSnoList_forceRefresh_hitsBackend_evenWhenCacheIsFresh() =
        runTest {
            mockWebServer.enqueueJsonFixture("fixtures/data/sno_list.json")
            snoRepository.getSnoList().getOrThrow()
            assertThat(drainRequests()).hasSize(1)

            mockWebServer.enqueueJsonFixture("fixtures/data/sno_list.json")

            val refreshed = snoRepository.getSnoList(forceRefresh = true)

            assertThat(refreshed.getOrThrow()).hasSize(1)
            assertThat(drainRequests()).hasSize(1)
        }

    @Test
    fun getNotifications_returnsCachedData_whenBackendFails() =
        runTest {
            mockWebServer.enqueueJsonFixture("fixtures/data/notifications.json")
            val primed = notificationsRepository.getNotifications().getOrThrow()
            assertThat(primed.items).hasSize(2)
            mockWebServer.takeRequest()

            mockWebServer.enqueueJsonFixture("fixtures/data/unauthorized.json", code = 500)

            val fallbackResult = notificationsRepository.getNotifications()

            val fallbackPage = fallbackResult.getOrThrow()
            assertThat(fallbackPage.items).hasSize(2)
            assertThat(fallbackPage.items.first().id).isEqualTo("notification-2")
        }

    @Test
    fun getEvents_mapsUnauthorizedToReadableError_whenCacheMissing() =
        runTest {
            mockWebServer.enqueueJsonFixture("fixtures/data/unauthorized.json", code = 401)
            mockWebServer.enqueueJsonFixture("fixtures/data/unauthorized.json", code = 401)

            val result = eventsRepository.getEvents()

            assertThat(result.isFailure).isTrue()
            assertThat(result.exceptionOrNull()?.message).isEqualTo("Требуется повторная авторизация")
        }

    @Test
    fun settingsRepository_readsAndWritesPreferences() =
        runTest {
            every { preferencesManager.pushNotificationsEnabled } returns true
            every { preferencesManager.emailNotificationsEnabled } returns false
            every { preferencesManager.themeMode } returns 2
            every { preferencesManager.themeModeFlow } returns MutableStateFlow(2)

            assertThat(settingsRepository.isOnboardingCompleted).isFalse()
            assertThat(settingsRepository.pushNotificationsEnabled).isTrue()
            assertThat(settingsRepository.emailNotificationsEnabled).isFalse()
            assertThat(settingsRepository.themeMode).isEqualTo(2)
            assertThat(settingsRepository.observeThemeMode().first()).isEqualTo(2)
        }

    private fun drainRequests() =
        buildList {
            while (true) {
                val request = mockWebServer.takeRequest(100, TimeUnit.MILLISECONDS) ?: break
                add(request)
            }
        }

    private fun exportPageResponse(
        nextCursor: String?,
        hasMore: Boolean,
        applicationId: String,
    ): MockResponse {
        val nextCursorJson = nextCursor?.let { "\"$it\"" } ?: "null"
        return MockResponse()
            .setResponseCode(200)
            .setHeader("Content-Type", "application/json")
            .setBody(
                """
                {
                  "event": {
                    "event_id": "event-1",
                    "event_title": "Конференция",
                    "event_date_time": "2026-05-10T09:00:00Z",
                    "sno_name": "СНО ИИ",
                    "organizer_name": "Организатор"
                  },
                  "applications": [
                    {
                      "row_number": 1,
                      "application_id": "$applicationId",
                      "status": "PENDING",
                      "created_at": "2026-05-01T09:00:00Z",
                      "updated_at": "2026-05-01T09:00:00Z",
                      "user_full_name": "Иван Иванов",
                      "email": "ivan@example.com",
                      "phone": "+79990000000",
                      "university_name": "Университет",
                      "group_or_course": "101",
                      "comment": "Комментарий",
                      "personal_data_consent": true
                    }
                  ],
                  "next_cursor": $nextCursorJson,
                  "has_more": $hasMore,
                  "generated_at": "2026-05-17T09:00:00Z"
                }
                """.trimIndent(),
            )
    }

    private fun eventsPageResponse(
        eventId: String,
        title: String,
        page: Int,
        totalPages: Int,
    ): MockResponse =
        MockResponse()
            .setResponseCode(200)
            .setHeader("Content-Type", "application/json")
            .setBody(
                """
                {
                  "content": [
                    {
                      "id": "$eventId",
                      "title": "$title",
                      "description": "Описание",
                      "start_date_time": "2026-05-10T09:00:00Z",
                      "end_date_time": "2026-05-10T12:00:00Z",
                      "location": "Москва",
                      "is_online": false,
                      "organizer_id": "user-1",
                      "organizer_name": "Иван Петров",
                      "sno_id": "sno-$page",
                      "sno_name": "СНО $page",
                      "event_type": "OPEN",
                      "status": "PLANNED",
                      "approval_status": "APPROVED",
                      "visibility": "VISIBLE"
                    }
                  ],
                  "page": $page,
                  "size": 100,
                  "total_elements": $totalPages,
                  "total_pages": $totalPages
                }
                """.trimIndent(),
            )

    private fun catalogTestEvent(
        id: String,
        title: String,
    ): Event =
        Event(
            id = id,
            title = title,
            description = "Описание",
            date = "10.05.2026",
            time = "09:00",
            location = "Москва",
            isOnline = false,
            organizerName = "Иван Петров",
            snoName = "СНО",
            snoId = "sno-1",
            category = "CONFERENCE",
        )
}
