package ru.yasno.api.routes

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.ktor.client.statement.bodyAsText
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import io.ktor.server.config.MapApplicationConfig
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import java.util.Date
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import ru.yasno.api.model.CursorPageDto
import ru.yasno.api.model.NotificationDto
import ru.yasno.api.plugins.configureSecurity
import ru.yasno.api.plugins.configureSerialization
import ru.yasno.api.plugins.configureStatusPages
import ru.yasno.api.repository.NOTIFICATION_STATUS_READ
import ru.yasno.api.repository.NOTIFICATION_STATUS_UNREAD
import ru.yasno.api.repository.NotificationDataSource

class NotificationRoutesTest {

    @Test
    fun notificationsRoute_isRegisteredBehindAuth() = testApplication {
        installNotificationRoute()

        val response = client.get("/api/v1/notifications")

        assertEquals(HttpStatusCode.Unauthorized, response.status)
    }

    @Test
    fun notificationsRoute_rejectsInvalidStatusBeforeRepositoryAccess() = testApplication {
        installNotificationRoute()
        val token = testAccessToken("user-1", "student")

        val response = client.get("/api/v1/notifications?status=archived") {
            bearerAuth(token)
        }

        assertEquals(HttpStatusCode.BadRequest, response.status)
    }

    @Test
    fun notificationsRoute_passesUnreadStatusAndReturnsCursorPage() = testApplication {
        val repository = FakeNotificationDataSource()
        installNotificationRoute(repository)
        val token = testAccessToken("user-1", "student")

        val response = client.get("/api/v1/notifications?status=unread&limit=10") {
            bearerAuth(token)
        }

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals("user-1", repository.lastUserId)
        assertEquals(NOTIFICATION_STATUS_UNREAD, repository.lastStatus)
        assertEquals(10, repository.lastLimit)
        val body = response.bodyAsText()
        assertTrue(body.contains("\"items\""))
        assertTrue(body.contains("\"notification-unread\""))
        assertTrue(body.contains("\"has_more\":true"))
    }

    @Test
    fun notificationsRoute_usesStableCursorForNextPage() = testApplication {
        val repository = FakeNotificationDataSource()
        installNotificationRoute(repository)
        val token = testAccessToken("user-1", "student")

        val first = client.get("/api/v1/notifications?limit=1") {
            bearerAuth(token)
        }
        val second = client.get("/api/v1/notifications?cursor=cursor-2&limit=1") {
            bearerAuth(token)
        }

        assertEquals(HttpStatusCode.OK, first.status)
        assertEquals(HttpStatusCode.OK, second.status)
        assertTrue(first.bodyAsText().contains("\"notification-page-1\""))
        assertTrue(second.bodyAsText().contains("\"notification-page-2\""))
        assertEquals("cursor-2", repository.lastCursor)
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

    private fun io.ktor.server.testing.ApplicationTestBuilder.installNotificationRoute(
        repository: NotificationDataSource = FakeNotificationDataSource(),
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
                notificationRoutes(repository)
            }
        }
    }
}

private class FakeNotificationDataSource : NotificationDataSource {
    var lastUserId: String? = null
    var lastCursor: String? = null
    var lastLimit: Int? = null
    var lastStatus: String? = null

    override fun findByUser(
        userId: String,
        cursor: String?,
        limit: Int,
        status: String,
    ): CursorPageDto<NotificationDto> {
        lastUserId = userId
        lastCursor = cursor
        lastLimit = limit
        lastStatus = status
        return when {
            status == NOTIFICATION_STATUS_UNREAD -> CursorPageDto(
                items = listOf(notification("notification-unread", isRead = false)),
                nextCursor = "cursor-2",
                hasMore = true,
            )
            status == NOTIFICATION_STATUS_READ -> CursorPageDto(
                items = listOf(notification("notification-read", isRead = true)),
                hasMore = false,
            )
            cursor == "cursor-2" -> CursorPageDto(
                items = listOf(notification("notification-page-2")),
                hasMore = false,
            )
            else -> CursorPageDto(
                items = listOf(notification("notification-page-1")),
                nextCursor = "cursor-2",
                hasMore = true,
            )
        }
    }

    override fun markAsRead(id: String): Boolean = true
    override fun markAllAsRead(userId: String): Boolean = true
    override fun unreadCount(userId: String): Long = 1
    override fun deleteById(id: String): Boolean = true
    override fun deleteAllByUser(userId: String): Boolean = true
    override fun belongsToUser(id: String, userId: String): Boolean = true
}

private fun notification(id: String, isRead: Boolean = false): NotificationDto =
    NotificationDto(
        id = id,
        userId = "user-1",
        type = "EVENT",
        title = "Title $id",
        body = "Body $id",
        isRead = isRead,
        targetType = "EVENT",
        targetId = "event-1",
        createdAt = "2026-01-01T00:00:00Z",
    )
