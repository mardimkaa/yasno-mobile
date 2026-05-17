package ru.yasno.api.routes

import io.ktor.websocket.CloseReason
import io.ktor.websocket.WebSocketSession
import io.ktor.websocket.close
import java.util.concurrent.ConcurrentHashMap

object ChatWebSocketSessions {
    private val sessionsByUser = ConcurrentHashMap<String, MutableSet<WebSocketSession>>()

    fun register(userId: String, session: WebSocketSession) {
        sessionsByUser.computeIfAbsent(userId) { ConcurrentHashMap.newKeySet() }
            .add(session)
    }

    fun unregister(userId: String, session: WebSocketSession) {
        sessionsByUser[userId]?.remove(session)
    }

    suspend fun closeForUser(userId: String) {
        val sessions = sessionsByUser.remove(userId)?.toList().orEmpty()
        sessions.forEach { session ->
            runCatching {
                session.close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, "chat access revoked"))
            }
        }
    }
}
