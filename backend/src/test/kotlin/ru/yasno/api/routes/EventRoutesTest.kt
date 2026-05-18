package ru.yasno.api.routes

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.config.MapApplicationConfig
import io.ktor.server.routing.routing
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import java.util.Date
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import ru.yasno.api.model.EventApplicationExportRowDto
import ru.yasno.api.model.EventApplicationsExportPageResponse
import ru.yasno.api.model.EventDto
import ru.yasno.api.model.EventExportInfoDto
import ru.yasno.api.model.PaginatedResponse
import ru.yasno.api.plugins.configureSecurity
import ru.yasno.api.plugins.configureSerialization
import ru.yasno.api.plugins.configureStatusPages
import ru.yasno.api.repository.EventDataSource
import ru.yasno.api.service.EventApplicationsExportDataSource

class EventRoutesTest {

    @Test
    fun eventsRoute_isRegisteredBehindAuth() = testApplication {
        installEventRoute()

        val response = client.get("/api/v1/events")

        assertEquals(HttpStatusCode.Unauthorized, response.status)
    }

    @Test
    fun eventsRoute_passesEachSupportedQueryParameterToRepository() = testApplication {
        val repository = FakeEventDataSource()
        installEventRoute(repository)
        val token = testAccessToken("user-1", "student")

        assertEquals(HttpStatusCode.OK, client.get("/api/v1/events?category=conference") { bearerAuth(token) }.status)
        assertEquals("conference", repository.lastCall?.category)

        assertEquals(HttpStatusCode.OK, client.get("/api/v1/events?status=published") { bearerAuth(token) }.status)
        assertEquals("published", repository.lastCall?.status)

        assertEquals(HttpStatusCode.OK, client.get("/api/v1/events?is_online=true") { bearerAuth(token) }.status)
        assertEquals(true, repository.lastCall?.isOnline)

        assertEquals(HttpStatusCode.OK, client.get("/api/v1/events?sno_id=sno-42") { bearerAuth(token) }.status)
        assertEquals("sno-42", repository.lastCall?.snoId)

        assertEquals(HttpStatusCode.OK, client.get("/api/v1/events?q=science") { bearerAuth(token) }.status)
        assertEquals("science", repository.lastCall?.query)

        assertEquals(HttpStatusCode.OK, client.get("/api/v1/events?page=1&size=20") { bearerAuth(token) }.status)
        assertEquals(1, repository.lastCall?.page)
        assertEquals(20, repository.lastCall?.size)
    }

    @Test
    fun eventsRoute_passesCombinedQueryParametersWithoutDroppingAnyFilter() = testApplication {
        val repository = FakeEventDataSource()
        installEventRoute(repository)
        val token = testAccessToken("user-1", "student")

        val response = client.get(
            "/api/v1/events?status=published&category=conference&is_online=false&sno_id=sno-42&q=science&page=2&size=40",
        ) {
            bearerAuth(token)
        }

        assertEquals(HttpStatusCode.OK, response.status)
        val call = repository.lastCall
        assertEquals("published", call?.status)
        assertEquals("conference", call?.category)
        assertFalse(call?.isOnline ?: true)
        assertEquals("sno-42", call?.snoId)
        assertEquals("science", call?.query)
        assertEquals(2, call?.page)
        assertEquals(40, call?.size)
        assertEquals("user-1", call?.viewerUserId)
    }

    @Test
    fun eventsRoute_keepsExistingDefaultsForMissingQueryParameters() = testApplication {
        val repository = FakeEventDataSource()
        installEventRoute(repository)
        val token = testAccessToken("user-1", "student")

        val response = client.get("/api/v1/events") {
            bearerAuth(token)
        }

        assertEquals(HttpStatusCode.OK, response.status)
        val call = repository.lastCall
        assertNull(call?.status)
        assertNull(call?.category)
        assertNull(call?.isOnline)
        assertNull(call?.snoId)
        assertNull(call?.query)
        assertEquals(0, call?.page)
        assertEquals(20, call?.size)
    }

    @Test
    fun eventRecommendationsRoute_isRegisteredBehindAuth() = testApplication {
        installEventRoute()

        val response = client.get("/api/v1/events/recommendations")

        assertEquals(HttpStatusCode.Unauthorized, response.status)
    }

    @Test
    fun eventRecommendationsRoute_passesViewerAndPagingToRepository() = testApplication {
        val repository = FakeEventDataSource()
        installEventRoute(repository)
        val token = testAccessToken("user-1", "student")

        val response = client.get("/api/v1/events/recommendations?page=2&size=40") {
            bearerAuth(token)
        }

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(EventRecommendationCall(page = 2, size = 40, viewerUserId = "user-1"), repository.lastRecommendationCall)
    }

    @Test
    fun eventRecommendationsRoute_clampsUnsafePagingValues() = testApplication {
        val repository = FakeEventDataSource()
        installEventRoute(repository)
        val token = testAccessToken("user-1", "student")

        val response = client.get("/api/v1/events/recommendations?page=-1&size=1000") {
            bearerAuth(token)
        }

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(EventRecommendationCall(page = 0, size = 100, viewerUserId = "user-1"), repository.lastRecommendationCall)
    }

    @Test
    fun applicationStatusRoute_rejectsPendingReviewStatusBeforeRepositoryAccess() = testApplication {
        installEventRoute()
        val token = testAccessToken("user-1", "leader")

        val response = client.put("/api/v1/applications/application-1/status") {
            bearerAuth(token)
            contentType(ContentType.Application.Json)
            setBody("""{"status":"PENDING"}""")
        }

        assertEquals(HttpStatusCode.BadRequest, response.status)
    }

    @Test
    fun exportApplicationsDataRoute_isRegisteredBehindAuth() = testApplication {
        installEventRoute()

        val response = client.get("/api/v1/events/event-1/applications/export-data")

        assertEquals(HttpStatusCode.Unauthorized, response.status)
    }

    @Test
    fun exportApplicationsDataRoute_matchesAuthorizedRequestAndPassesParameters() = testApplication {
        val exportService = FakeEventApplicationsExportService()
        installEventRoute(exportService = exportService)
        val token = testAccessToken("user-1", "leader")

        val response = client.get(
            "/api/v1/events/event-1/applications/export-data?status=PENDING&cursor=100&limit=1000&includeSensitive=true",
        ) {
            bearerAuth(token)
        }

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(
            ExportPageCall(
                eventId = "event-1",
                requesterUserId = "user-1",
                requesterRole = "leader",
                status = "PENDING",
                cursor = "100",
                limit = 1000,
                includeSensitive = true,
            ),
            exportService.lastCall,
        )
    }

    private fun testAccessToken(userId: String, role: String): String =
        JWT.create()
            .withIssuer("yasno-api")
            .withAudience("yasno-android")
            .withSubject(userId)
            .withClaim("type", "access")
            .withClaim("role", role)
            .withExpiresAt(Date(System.currentTimeMillis() + 3_600_000))
            .sign(Algorithm.HMAC256("test-jwt-secret-for-unit-tests-32chars!!"))

    private fun ApplicationTestBuilder.installEventRoute(
        repository: EventDataSource = FakeEventDataSource(),
        exportService: EventApplicationsExportDataSource = FakeEventApplicationsExportService(),
    ) {
        environment {
            config = MapApplicationConfig(
                "ktor.development" to "true",
                "jwt.secret" to "test-jwt-secret-for-unit-tests-32chars!!",
                "jwt.issuer" to "yasno-api",
                "jwt.audience" to "yasno-android",
                "jwt.realm" to "yasno",
                "jwt.accessTokenExpireMs" to "3600000",
                "jwt.refreshTokenExpireMs" to "2592000000",
            )
        }
        application {
            configureSerialization()
            configureStatusPages()
            configureSecurity()
            routing {
                eventRoutes(repository, exportService)
            }
        }
    }
}

private data class EventFindAllCall(
    val status: String?,
    val category: String?,
    val isOnline: Boolean?,
    val snoId: String?,
    val query: String?,
    val page: Int,
    val size: Int,
    val viewerUserId: String?,
)

private data class EventRecommendationCall(
    val page: Int,
    val size: Int,
    val viewerUserId: String,
)

private data class ExportPageCall(
    val eventId: String,
    val requesterUserId: String,
    val requesterRole: String,
    val status: String?,
    val cursor: String?,
    val limit: Int?,
    val includeSensitive: Boolean,
)

private class FakeEventApplicationsExportService : EventApplicationsExportDataSource {
    var lastCall: ExportPageCall? = null

    override fun exportPage(
        eventId: String,
        requesterUserId: String,
        requesterRole: String,
        status: String?,
        cursor: String?,
        limit: Int?,
        includeSensitive: Boolean,
    ): EventApplicationsExportPageResponse {
        lastCall =
            ExportPageCall(
                eventId = eventId,
                requesterUserId = requesterUserId,
                requesterRole = requesterRole,
                status = status,
                cursor = cursor,
                limit = limit,
                includeSensitive = includeSensitive,
            )
        return EventApplicationsExportPageResponse(
            event =
                EventExportInfoDto(
                    eventId = eventId,
                    eventTitle = "Conference",
                    eventDateTime = "2026-05-10T09:00:00Z",
                    snoName = "SNO",
                    organizerName = "Organizer",
                ),
            applications =
                listOf(
                    EventApplicationExportRowDto(
                        rowNumber = 1,
                        applicationId = "application-1",
                        status = "PENDING",
                        createdAt = "2026-05-01T09:00:00Z",
                        userFullName = "User",
                    ),
                ),
            generatedAt = "2026-05-17T09:00:00Z",
        )
    }
}

private class FakeEventDataSource : EventDataSource {
    var lastCall: EventFindAllCall? = null
    var lastRecommendationCall: EventRecommendationCall? = null

    override fun findAll(
        status: String?,
        category: String?,
        isOnline: Boolean?,
        snoId: String?,
        query: String?,
        page: Int,
        size: Int,
        viewerUserId: String?,
    ): PaginatedResponse<EventDto> {
        lastCall = EventFindAllCall(
            status = status,
            category = category,
            isOnline = isOnline,
            snoId = snoId,
            query = query,
            page = page,
            size = size,
            viewerUserId = viewerUserId,
        )
        return PaginatedResponse(
            content = listOf(event()),
            page = page,
            size = size,
            totalElements = 1,
            totalPages = 1,
        )
    }

    override fun findRecommendations(
        page: Int,
        size: Int,
        viewerUserId: String,
    ): PaginatedResponse<EventDto> {
        lastRecommendationCall = EventRecommendationCall(
            page = page,
            size = size,
            viewerUserId = viewerUserId,
        )
        return PaginatedResponse(
            content = listOf(event()),
            page = page,
            size = size,
            totalElements = 1,
            totalPages = 1,
        )
    }

    private fun event(): EventDto =
        EventDto(
            id = "event-1",
            title = "Conference",
            startDateTime = "2026-05-10T09:00:00Z",
            endDateTime = "2026-05-10T12:00:00Z",
            organizerId = "user-1",
            snoId = "sno-1",
        )
}
