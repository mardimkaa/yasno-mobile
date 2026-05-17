package ru.yasno.api.routes

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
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
import kotlin.test.assertTrue
import ru.yasno.api.model.ChatMessageDto
import ru.yasno.api.model.ChatSummaryDto
import ru.yasno.api.model.CursorPageDto
import ru.yasno.api.model.SendChatMessageRequest
import ru.yasno.api.plugins.AuthorizationException
import ru.yasno.api.plugins.configureSecurity
import ru.yasno.api.plugins.configureSerialization
import ru.yasno.api.plugins.configureStatusPages
import ru.yasno.api.plugins.configureWebSockets
import ru.yasno.api.repository.ChatDataSource
import ru.yasno.api.repository.normalizeChatMessageBody

class ChatRoutesTest {

    @Test
    fun chatRoutes_areRegisteredBehindAuth() = testApplication {
        installChatRoute()

        assertEquals(HttpStatusCode.Unauthorized, client.get("/api/v1/chats").status)
        assertEquals(HttpStatusCode.Unauthorized, client.post("/api/v1/chats/direct").status)
        assertEquals(HttpStatusCode.Unauthorized, client.get("/api/v1/chats/chat-1/messages").status)
        assertEquals(HttpStatusCode.Unauthorized, client.post("/api/v1/chats/chat-1/messages").status)
    }

    @Test
    fun chatsRoute_returnsAccessibleChats() = testApplication {
        installChatRoute()
        val token = testAccessToken("member-1")

        val response = client.get("/api/v1/chats") {
            bearerAuth(token)
        }

        assertEquals(HttpStatusCode.OK, response.status)
        val body = response.bodyAsText()
        assertTrue(body.contains("\"id\":\"chat-1\""))
        assertTrue(body.contains("\"sno_name\":\"AI Club\""))
        assertTrue(body.contains("\"unread_count\":0"))
    }

    @Test
    fun chatMessages_rejectForbiddenViewer() = testApplication {
        installChatRoute(FakeChatDataSource(denyAccess = true))
        val token = testAccessToken("outsider-1")

        val getResponse = client.get("/api/v1/chats/chat-1/messages") {
            bearerAuth(token)
        }
        val postResponse = client.post("/api/v1/chats/chat-1/messages") {
            bearerAuth(token)
            contentType(ContentType.Application.Json)
            setBody("""{"body":"Привет"}""")
        }

        assertEquals(HttpStatusCode.Forbidden, getResponse.status)
        assertEquals(HttpStatusCode.Forbidden, postResponse.status)
    }

    @Test
    fun sendMessage_rejectsBlankMessage() = testApplication {
        val repository = FakeChatDataSource()
        installChatRoute(repository)
        val token = testAccessToken("member-1")

        val response = client.post("/api/v1/chats/chat-1/messages") {
            bearerAuth(token)
            contentType(ContentType.Application.Json)
            setBody("""{"body":"   "}""")
        }

        assertEquals(HttpStatusCode.BadRequest, response.status)
        assertTrue(repository.sentBodies.isEmpty())
    }

    @Test
    fun sendMessage_returnsCreatedMessageWithMineFlag() = testApplication {
        installChatRoute()
        val token = testAccessToken("member-1")

        val response = client.post("/api/v1/chats/chat-1/messages") {
            bearerAuth(token)
            contentType(ContentType.Application.Json)
            setBody("""{"body":" Привет "}""")
        }

        assertEquals(HttpStatusCode.Created, response.status)
        val body = response.bodyAsText()
        assertTrue(body.contains("\"body\":\"Привет\""))
        assertTrue(body.contains("\"is_mine\":true"))
    }

    @Test
    fun messagesRoute_passesCursorAndLimitForPaging() = testApplication {
        val repository = FakeChatDataSource()
        installChatRoute(repository)
        val token = testAccessToken("member-1")

        val response = client.get("/api/v1/chats/chat-1/messages?cursor=cursor-2&limit=1") {
            bearerAuth(token)
        }

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals("cursor-2", repository.lastCursor)
        assertEquals(1, repository.lastLimit)
        assertTrue(response.bodyAsText().contains("\"has_more\":true"))
    }

    @Test
    fun directChatRoute_createsOrReturnsDirectChat() = testApplication {
        val repository = FakeChatDataSource()
        installChatRoute(repository)
        val token = testAccessToken("member-1")

        val response = client.post("/api/v1/chats/direct") {
            bearerAuth(token)
            contentType(ContentType.Application.Json)
            setBody("""{"peer_user_id":"user-2"}""")
        }

        assertEquals(HttpStatusCode.Created, response.status)
        assertEquals("member-1" to "user-2", repository.lastDirectChatRequest)
        val body = response.bodyAsText()
        assertTrue(body.contains("\"chat_type\":\"DIRECT\""))
        assertTrue(body.contains("\"peer_user_id\":\"user-2\""))
    }

    @Test
    fun directChatRoute_rejectsSelfChat() = testApplication {
        val repository = FakeChatDataSource()
        installChatRoute(repository)
        val token = testAccessToken("member-1")

        val response = client.post("/api/v1/chats/direct") {
            bearerAuth(token)
            contentType(ContentType.Application.Json)
            setBody("""{"peer_user_id":"member-1"}""")
        }

        assertEquals(HttpStatusCode.BadRequest, response.status)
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

    private fun ApplicationTestBuilder.installChatRoute(
        repository: ChatDataSource = FakeChatDataSource(),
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
            configureWebSockets()
            routing {
                chatRoutes(repository)
            }
        }
    }
}

private class FakeChatDataSource(
    private val denyAccess: Boolean = false,
) : ChatDataSource {
    var lastCursor: String? = null
    var lastLimit: Int? = null
    var lastDirectChatRequest: Pair<String, String>? = null
    val sentBodies = mutableListOf<String>()

    override fun findChats(userId: String): List<ChatSummaryDto> =
        listOf(
            ChatSummaryDto(
                id = "chat-1",
                chatType = "SNO",
                snoId = "sno-1",
                snoName = "AI Club",
                title = "AI Club",
                lastMessagePreview = "Последнее сообщение",
                lastMessageAt = "2026-04-21T18:00:00Z",
            ),
        )

    override fun createDirectChat(userId: String, peerUserId: String): ChatSummaryDto {
        require(userId != peerUserId) { "Нельзя написать самому себе" }
        lastDirectChatRequest = userId to peerUserId
        return ChatSummaryDto(
            id = "direct-1",
            chatType = "DIRECT",
            title = "Пользователь 2",
            peerUserId = peerUserId,
            peerName = "Пользователь 2",
            lastMessagePreview = "",
            lastMessageAt = "2026-04-21T18:00:00Z",
            participantsCount = 2,
        )
    }

    override fun findMessages(
        userId: String,
        chatId: String,
        cursor: String?,
        limit: Int,
    ): CursorPageDto<ChatMessageDto> {
        if (denyAccess) throw AuthorizationException()
        lastCursor = cursor
        lastLimit = limit
        return CursorPageDto(
            items = listOf(message(id = if (cursor == null) "message-1" else "message-2", userId = userId)),
            nextCursor = "cursor-3",
            hasMore = true,
        )
    }

    override fun sendMessage(
        userId: String,
        chatId: String,
        request: SendChatMessageRequest,
    ): ChatMessageDto {
        if (denyAccess) throw AuthorizationException()
        val body = normalizeChatMessageBody(request.body)
        sentBodies += body
        return message(id = "message-new", userId = userId, body = body)
    }

    private fun message(
        id: String,
        userId: String,
        body: String = "Привет",
    ): ChatMessageDto =
        ChatMessageDto(
            id = id,
            chatId = "chat-1",
            authorUserId = userId,
            authorName = "Иван Петров",
            body = body,
            createdAt = "2026-04-21T18:00:00Z",
            isMine = true,
        )
}
