package ru.yasno.api.routes

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import io.ktor.server.config.MapApplicationConfig
import io.ktor.server.routing.routing
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import java.util.Date
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import ru.yasno.api.model.ActivityEntryDto
import ru.yasno.api.model.CursorPageDto
import ru.yasno.api.repository.ActivityDataSource
import ru.yasno.api.plugins.configureSecurity
import ru.yasno.api.plugins.configureSerialization
import ru.yasno.api.plugins.configureStatusPages

class SocialRoutesTest {

    @Test
    fun mixedWallRoutes_areRegisteredBehindAuth() = testApplication {
        installSocialRoute()

        assertEquals(HttpStatusCode.Unauthorized, client.get("/api/v1/users/user-1/wall").status)
        assertEquals(HttpStatusCode.Unauthorized, client.get("/api/v1/sno/sno-1/wall").status)
        assertEquals(HttpStatusCode.Unauthorized, client.get("/api/v1/posts/post-1/comments").status)
        assertEquals(HttpStatusCode.Unauthorized, client.get("/api/v1/posts/post-1/reactions").status)
        assertEquals(HttpStatusCode.Unauthorized, client.get("/api/v1/posts/post-1/activity").status)
        assertEquals(HttpStatusCode.Unauthorized, client.get("/api/v1/events/event-1/activity").status)
    }

    @Test
    fun canonicalActivityScopeRoutes_passThroughAuthenticatedRouteResolution() = testApplication {
        val repository = FakeActivityDataSource()
        installSocialRoute(repository)
        val token = testAccessToken("user-1")

        assertEquals(
            HttpStatusCode.OK,
            client.get("/api/v1/users/user-1/activity?cursor=cursor-1&limit=15") {
                bearerAuth(token)
            }.status,
        )
        assertEquals(ActivityCall(scopeType = "USER", scopeId = "user-1", cursor = "cursor-1", limit = 15), repository.lastFindCall)

        assertEquals(
            HttpStatusCode.OK,
            client.get("/api/v1/sno/sno-1/activity") {
                bearerAuth(token)
            }.status,
        )
        assertEquals(ActivityCall(scopeType = "SNO", scopeId = "sno-1", cursor = null, limit = 20), repository.lastFindCall)

        assertEquals(
            HttpStatusCode.OK,
            client.get("/api/v1/events/event-1/activity") {
                bearerAuth(token)
            }.status,
        )
        assertEquals(ActivityEntityHistoryCall(id = "event-1", cursor = null, limit = 20), repository.lastEventHistoryCall)
        assertNotNull(repository.lastEventHistoryCall)
    }

    private fun testAccessToken(userId: String, role: String = "student"): String =
        JWT.create()
            .withIssuer("yasno-api")
            .withAudience("yasno-android")
            .withSubject(userId)
            .withClaim("type", "access")
            .withClaim("role", role)
            .withExpiresAt(Date(System.currentTimeMillis() + 3_600_000))
            .sign(Algorithm.HMAC256("test-jwt-secret-for-unit-tests-32chars!!"))

    private fun ApplicationTestBuilder.installSocialRoute(
        activityRepository: ActivityDataSource = FakeActivityDataSource(),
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
                socialRoutes(activityRepository)
            }
        }
    }
}

private data class ActivityCall(
    val scopeType: String,
    val scopeId: String,
    val cursor: String?,
    val limit: Int,
)

private data class ActivityEntityHistoryCall(
    val id: String,
    val cursor: String?,
    val limit: Int,
)

private class FakeActivityDataSource : ActivityDataSource {
    var lastFindCall: ActivityCall? = null
    var lastPostHistoryCall: ActivityEntityHistoryCall? = null
    var lastEventHistoryCall: ActivityEntityHistoryCall? = null

    override fun find(
        scopeType: String,
        scopeId: String,
        viewerUserId: String,
        cursor: String?,
        limit: Int,
    ): CursorPageDto<ActivityEntryDto> {
        lastFindCall = ActivityCall(scopeType, scopeId, cursor, limit)
        return activityPage(scopeType, scopeId)
    }

    override fun findPostHistory(
        postId: String,
        viewerUserId: String,
        cursor: String?,
        limit: Int,
    ): CursorPageDto<ActivityEntryDto> {
        lastPostHistoryCall = ActivityEntityHistoryCall(postId, cursor, limit)
        return activityPage("POST", postId)
    }

    override fun findEventHistory(
        eventId: String,
        viewerUserId: String,
        cursor: String?,
        limit: Int,
    ): CursorPageDto<ActivityEntryDto> {
        lastEventHistoryCall = ActivityEntityHistoryCall(eventId, cursor, limit)
        return activityPage("EVENT", eventId)
    }

    private fun activityPage(scopeType: String, scopeId: String): CursorPageDto<ActivityEntryDto> =
        CursorPageDto(
            items = listOf(
                ActivityEntryDto(
                    id = "activity-1",
                    scopeType = scopeType,
                    scopeId = scopeId,
                    type = "EVENT_UPDATED",
                    targetType = "EVENT",
                    targetId = "event-1",
                    summary = "Updated",
                    visibility = "PUBLIC",
                    createdAt = "2026-01-01T00:00:00Z",
                ),
            ),
        )
}
