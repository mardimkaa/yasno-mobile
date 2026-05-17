package ru.yasno.api.routes

import io.ktor.http.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import ru.yasno.api.plugins.*
import ru.yasno.api.repository.NotificationDataSource
import ru.yasno.api.repository.NotificationRepository
import ru.yasno.api.repository.requireNotificationStatus

fun Route.notificationRoutes(repository: NotificationDataSource = NotificationRepository) {
    authenticate("auth-jwt") {
        route("/api/v1/notifications") {

            // GET /api/v1/notifications
            get {
                val principal = call.principal<JWTPrincipal>()!!
                val cursor = call.request.queryParameters["cursor"]
                val limit = call.request.queryParameters["limit"]?.toIntOrNull()?.coerceIn(1, 50) ?: 20
                val status = requireNotificationStatus(call.request.queryParameters["status"])
                call.respond(repository.findByUser(principal.userId, cursor, limit, status))
            }

            get("/unread-count") {
                val principal = call.principal<JWTPrincipal>()!!
                call.respond(mapOf("count" to repository.unreadCount(principal.userId)))
            }

            // PUT /api/v1/notifications/{id}/read
            put("/{id}/read") {
                val principal = call.principal<JWTPrincipal>()!!
                val id = call.parameters["id"]
                    ?: throw IllegalArgumentException("Missing notification ID")
                if (!repository.belongsToUser(id, principal.userId)) {
                    throw AuthorizationException()
                }
                if (!repository.markAsRead(id)) {
                    throw NotFoundException("Notification not found")
                }
                call.respond(HttpStatusCode.OK)
            }

            // PUT /api/v1/notifications/read-all
            put("/read-all") {
                val principal = call.principal<JWTPrincipal>()!!
                repository.markAllAsRead(principal.userId)
                call.respond(HttpStatusCode.OK)
            }

            // DELETE /api/v1/notifications/{id}
            delete("/{id}") {
                val principal = call.principal<JWTPrincipal>()!!
                val id = call.parameters["id"]
                    ?: throw IllegalArgumentException("Missing notification ID")
                if (!repository.belongsToUser(id, principal.userId)) {
                    throw AuthorizationException()
                }
                if (!repository.deleteById(id)) {
                    throw NotFoundException("Notification not found")
                }
                call.respond(HttpStatusCode.NoContent)
            }

            // DELETE /api/v1/notifications
            delete {
                val principal = call.principal<JWTPrincipal>()!!
                repository.deleteAllByUser(principal.userId)
                call.respond(HttpStatusCode.NoContent)
            }
        }
    }
}
