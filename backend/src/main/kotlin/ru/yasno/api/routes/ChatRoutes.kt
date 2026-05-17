package ru.yasno.api.routes

import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.jwt.JWTPrincipal
import io.ktor.server.auth.principal
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import io.ktor.server.routing.route
import io.ktor.server.websocket.webSocket
import io.ktor.websocket.Frame
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import ru.yasno.api.model.CreateDirectChatRequest
import ru.yasno.api.model.ChatEventDto
import ru.yasno.api.model.MarkChatReadRequest
import ru.yasno.api.model.SendChatMessageRequest
import ru.yasno.api.model.UpdateChatMessageRequest
import ru.yasno.api.plugins.userId
import ru.yasno.api.repository.ChatDataSource
import ru.yasno.api.repository.ChatRepository

fun Route.chatRoutes(repository: ChatDataSource = ChatRepository) {
    authenticate("auth-jwt") {
        route("/api/v1/chats") {
            get("/unread-count") {
                val principal = call.principal<JWTPrincipal>()!!
                call.respond(mapOf("count" to repository.unreadCount(principal.userId)))
            }

            get("/events") {
                val principal = call.principal<JWTPrincipal>()!!
                val cursor = call.request.queryParameters["cursor"]
                val limit = call.request.queryParameters["limit"]?.toIntOrNull()?.coerceIn(1, 100) ?: 50
                call.respond(repository.findEvents(principal.userId, cursor, limit))
            }

            webSocket("/ws") {
                val principal = call.principal<JWTPrincipal>()!!
                var cursor = call.request.queryParameters["cursor"]
                ChatWebSocketSessions.register(principal.userId, this)
                try {
                    while (true) {
                        val page = repository.findEvents(principal.userId, cursor, limit = 50)
                        page.items.forEach { event ->
                            send(Frame.Text(ChatEventJson.encodeToString(ChatEventDto.serializer(), event)))
                        }
                        cursor = page.nextCursor ?: cursor
                        delay(2_000)
                    }
                } finally {
                    ChatWebSocketSessions.unregister(principal.userId, this)
                }
            }

            get {
                val principal = call.principal<JWTPrincipal>()!!
                call.respond(repository.findChats(principal.userId))
            }

            post("/direct") {
                val principal = call.principal<JWTPrincipal>()!!
                val request = call.receive<CreateDirectChatRequest>()
                call.respond(HttpStatusCode.Created, repository.createDirectChat(principal.userId, request.peerUserId))
            }

            post("/sno/{snoId}") {
                val principal = call.principal<JWTPrincipal>()!!
                val snoId = call.parameters["snoId"]?.trim()
                    ?: throw IllegalArgumentException("Не указан идентификатор СНО")
                val summary = ChatRepository.snoContactChatSummary(principal.userId, snoId)
                call.respond(HttpStatusCode.OK, summary)
            }

            get("/{id}/messages") {
                val principal = call.principal<JWTPrincipal>()!!
                val chatId = call.parameters["id"] ?: throw IllegalArgumentException("Missing chat ID")
                val cursor = call.request.queryParameters["cursor"]
                val limit = call.request.queryParameters["limit"]?.toIntOrNull()?.coerceIn(1, 50) ?: 20
                call.respond(repository.findMessages(principal.userId, chatId, cursor, limit))
            }

            get("/{id}/read-state") {
                val principal = call.principal<JWTPrincipal>()!!
                val chatId = call.parameters["id"] ?: throw IllegalArgumentException("Missing chat ID")
                call.respond(repository.readState(principal.userId, chatId))
            }

            post("/{id}/messages") {
                val principal = call.principal<JWTPrincipal>()!!
                val chatId = call.parameters["id"] ?: throw IllegalArgumentException("Missing chat ID")
                val request = call.receive<SendChatMessageRequest>()
                call.respond(HttpStatusCode.Created, repository.sendMessage(principal.userId, chatId, request))
            }

            put("/{chatId}/messages/{messageId}") {
                val principal = call.principal<JWTPrincipal>()!!
                val chatId = call.parameters["chatId"] ?: throw IllegalArgumentException("Missing chat ID")
                val messageId = call.parameters["messageId"] ?: throw IllegalArgumentException("Missing message ID")
                val request = call.receive<UpdateChatMessageRequest>()
                call.respond(repository.updateMessage(principal.userId, chatId, messageId, request))
            }

            delete("/{chatId}/messages/{messageId}") {
                val principal = call.principal<JWTPrincipal>()!!
                val chatId = call.parameters["chatId"] ?: throw IllegalArgumentException("Missing chat ID")
                val messageId = call.parameters["messageId"] ?: throw IllegalArgumentException("Missing message ID")
                val expectedVersion = call.request.queryParameters["expected_version"]?.toIntOrNull()
                if (!repository.deleteMessage(principal.userId, chatId, messageId, expectedVersion)) {
                    call.respond(HttpStatusCode.NotFound)
                } else {
                    call.respond(HttpStatusCode.NoContent)
                }
            }

            put("/{id}/read") {
                val principal = call.principal<JWTPrincipal>()!!
                val chatId = call.parameters["id"] ?: throw IllegalArgumentException("Missing chat ID")
                val request = runCatching { call.receive<MarkChatReadRequest>() }
                    .getOrDefault(MarkChatReadRequest())
                call.respond(repository.markRead(principal.userId, chatId, request))
            }
        }
    }
}

private val ChatEventJson = Json {
    encodeDefaults = true
}
