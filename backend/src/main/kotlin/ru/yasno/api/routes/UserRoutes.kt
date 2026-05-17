package ru.yasno.api.routes

import io.ktor.http.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import ru.yasno.api.model.*
import ru.yasno.api.plugins.*
import ru.yasno.api.repository.EventResponsibilityRepository
import ru.yasno.api.repository.UserRepository
import ru.yasno.api.service.VkAuthService

fun Route.userRoutes(
    vkAuthService: VkAuthService = VkAuthService.default(),
) {
    authenticate("auth-jwt") {
        route("/api/v1/users") {

            // GET /api/v1/users/me
            get("/me") {
                val principal = call.principal<JWTPrincipal>()!!
                val user = UserRepository.findById(principal.userId)
                    ?: throw NotFoundException("User not found")
                call.respond(user)
            }

            // GET /api/v1/users/me/events
            get("/me/events") {
                val principal = call.principal<JWTPrincipal>()!!
                call.respond(EventResponsibilityRepository.getMyEvents(principal.userId))
            }

            // GET /api/v1/users/me/auth-links
            get("/me/auth-links") {
                val principal = call.principal<JWTPrincipal>()!!
                val links = UserRepository.getAuthLinks(principal.userId)
                    ?: throw NotFoundException("User not found")
                call.respond(links)
            }

            // POST /api/v1/users/me/auth-links/vk
            post("/me/auth-links/vk") {
                val principal = call.principal<JWTPrincipal>()!!
                val request = call.receive<VkAuthRequest>()
                val record = vkAuthService.linkVk(principal.userId, request)
                call.respond(AuthLinksResponse(vkLinked = record.vkSub != null))
            }

            // GET /api/v1/users/search?q=&limit=
            get("/search") {
                val query = call.request.queryParameters["q"]
                val limit = call.request.queryParameters["limit"]?.toIntOrNull()?.coerceIn(1, 50) ?: 20
                call.respond(UserRepository.searchPublicUsers(query, limit))
            }

            // GET /api/v1/users/{id}/public
            get("/{id}/public") {
                val principal = call.principal<JWTPrincipal>()!!
                val id = call.parameters["id"]
                    ?: throw IllegalArgumentException("Missing user ID")
                val profile = UserRepository.findPublicProfileById(id, principal.userId)
                    ?: throw NotFoundException("User not found")
                call.respond(profile)
            }

            // GET /api/v1/users/{id}
            get("/{id}") {
                val id = call.parameters["id"]
                    ?: throw IllegalArgumentException("Missing user ID")
                val user = UserRepository.findById(id)
                    ?: throw NotFoundException("User not found")
                call.respond(user)
            }

            // PUT /api/v1/users/{id}
            put("/{id}") {
                val principal = call.principal<JWTPrincipal>()!!
                val id = call.parameters["id"]
                    ?: throw IllegalArgumentException("Missing user ID")

                // Users can only update their own profile (unless admin)
                if (principal.userId != id && principal.role != "leader") {
                    throw AuthorizationException()
                }

                val request = call.receive<UpdateUserRequest>()
                val updated = UserRepository.update(id, request)
                    ?: throw NotFoundException("User not found")
                call.respond(updated)
            }

            // Avatar handling: clients upload the image via POST /api/v1/uploads/images
            // (multipart with sha256 dedup) and then call PUT /api/v1/users/{id} with the
            // returned URL in `profile_image_url`. To clear the avatar, pass an empty
            // string in the same field. This keeps a single canonical upload pipeline
            // (UploadRoutes -> UploadedImageRepository) and removes the previous
            // placeholder PUT/DELETE /users/{id}/avatar endpoints that never actually
            // stored a file.

            // GET /api/v1/users/me/applications
            get("/me/applications") {
                val principal = call.principal<JWTPrincipal>()!!
                val apps = ru.yasno.api.repository.ApplicationRepository.findByUser(principal.userId)
                call.respond(apps)
            }

            // GET /api/v1/users/me/memberships
            get("/me/memberships") {
                val principal = call.principal<JWTPrincipal>()!!
                val memberships = ru.yasno.api.repository.SnoRepository.findMembershipsByUser(principal.userId)
                call.respond(memberships)
            }

            // GET /api/v1/users/me/sno-subscriptions
            get("/me/sno-subscriptions") {
                val principal = call.principal<JWTPrincipal>()!!
                call.respond(ru.yasno.api.repository.SnoRepository.findSubscriptionsByUser(principal.userId))
            }

        }
    }
}
