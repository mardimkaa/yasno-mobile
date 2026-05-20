package ru.yasno.api.routes

import io.ktor.http.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import ru.yasno.api.model.*
import ru.yasno.api.plugins.*
import ru.yasno.api.repository.EventDataSource
import ru.yasno.api.repository.ApplicationRepository
import ru.yasno.api.repository.EventRepository
import ru.yasno.api.repository.EventResponsibilityRepository
import ru.yasno.api.repository.NotificationRepository
import ru.yasno.api.repository.SnoRepository
import ru.yasno.api.repository.requireReviewApplicationStatus
import ru.yasno.api.service.EventApplicationsExportDataSource
import ru.yasno.api.service.EventApplicationsExportService

fun Route.eventRoutes(
    repository: EventDataSource = EventRepository,
    exportService: EventApplicationsExportDataSource = EventApplicationsExportService,
) {
    authenticate("auth-jwt") {
        route("/api/v1") {

            // ── Events CRUD ──────────────────────────────────

            // GET /api/v1/events
            get("/events") {
                val principal = call.principal<JWTPrincipal>()!!
                val queryParameters = call.request.queryParameters
                val status = queryParameters["status"]
                val category = queryParameters["category"]
                val isOnline = queryParameters["is_online"]?.toBooleanStrictOrNull()
                val snoId = queryParameters["sno_id"]
                val query = queryParameters["q"]
                val page = queryParameters["page"]?.toIntOrNull() ?: 0
                val size = queryParameters["size"]?.toIntOrNull() ?: 20

                val result = repository.findAll(
                    status = status,
                    category = category,
                    isOnline = isOnline,
                    snoId = snoId,
                    query = query,
                    page = page,
                    size = size.coerceIn(1, 100),
                    viewerUserId = principal.userId,
                )
                call.respond(result)
            }

            // GET /api/v1/events/recommendations
            get("/events/recommendations") {
                val principal = call.principal<JWTPrincipal>()!!
                val queryParameters = call.request.queryParameters
                val page = queryParameters["page"]?.toIntOrNull() ?: 0
                val size = queryParameters["size"]?.toIntOrNull() ?: 20

                val result = repository.findRecommendations(
                    page = page.coerceAtLeast(0),
                    size = size.coerceIn(1, 100),
                    viewerUserId = principal.userId,
                )
                call.respond(result)
            }

            // GET /api/v1/events/{id}
            get("/events/{id}") {
                val principal = call.principal<JWTPrincipal>()!!
                val id = call.parameters["id"]
                    ?: throw IllegalArgumentException("Missing event ID")
                val event = EventRepository.findById(id, principal.userId)
                    ?: throw NotFoundException("Event not found")
                call.respond(event)
            }

            // POST /api/v1/events
            post("/events") {
                val principal = call.principal<JWTPrincipal>()!!
                val request = call.receive<CreateEventRequest>()
                require(request.title.isNotBlank()) { "Title is required" }

                SnoRepository.findById(request.snoId)
                    ?: throw NotFoundException("SNO not found")
                if (!SnoRepository.canManageSnoContent(principal.userId, request.snoId)) {
                    throw AuthorizationException()
                }

                val event = EventRepository.create(request, organizerId = principal.userId)
                call.respond(HttpStatusCode.Created, event)
            }

            // PUT /api/v1/events/{id}
            put("/events/{id}") {
                val principal = call.principal<JWTPrincipal>()!!
                val id = call.parameters["id"]
                    ?: throw IllegalArgumentException("Missing event ID")
                EventRepository.findById(id, principal.userId)
                    ?: throw NotFoundException("Event not found")
                if (!EventResponsibilityRepository.canEditEvent(principal.userId, id, principal.role)) {
                    throw AuthorizationException()
                }
                val request = call.receive<UpdateEventRequest>()
                val updated = EventRepository.update(id, request, actorUserId = principal.userId)
                    ?: throw NotFoundException("Event not found")
                call.respond(updated)
            }

            // DELETE /api/v1/events/{id}
            delete("/events/{id}") {
                val principal = call.principal<JWTPrincipal>()!!
                val id = call.parameters["id"]
                    ?: throw IllegalArgumentException("Missing event ID")
                val event = EventRepository.findById(id, principal.userId)
                    ?: throw NotFoundException("Event not found")

                // Authorisation is strictly scoped to THIS event's SNO.
                //
                // Earlier version had `principal.role != "leader"` as an OR-bypass,
                // which allowed any user whose JWT carried role=leader to delete events
                // of any SNO (e.g. leader of SNO «Физики» could delete events of
                // SNO «Программисты»). The role claim describes the user's relation to
                // SOME SNO and must never be used as a global override.
                if (!SnoRepository.canManageSnoContent(principal.userId, event.snoId)) {
                    throw AuthorizationException()
                }
                if (!EventRepository.delete(id)) {
                    throw NotFoundException("Event not found")
                }
                call.respond(HttpStatusCode.NoContent)
            }

            // ── Event Applications ───────────────────────────

            // POST /api/v1/events/{eventId}/applications
            post("/events/{eventId}/applications") {
                val principal = call.principal<JWTPrincipal>()!!
                val eventId = call.parameters["eventId"]
                    ?: throw IllegalArgumentException("Missing event ID")

                EventRepository.findById(eventId, principal.userId)
                    ?: throw NotFoundException("Event not found")

                val request = runCatching { call.receive<EventApplicationRequest>() }
                    .getOrDefault(EventApplicationRequest())
                val application = ApplicationRepository.create(principal.userId, eventId, request)
                call.respond(HttpStatusCode.Created, application)
            }

            // GET /api/v1/events/{eventId}/applications
            get("/events/{eventId}/applications") {
                val principal = call.principal<JWTPrincipal>()!!
                val eventId = call.parameters["eventId"]
                    ?: throw IllegalArgumentException("Missing event ID")
                EventRepository.findById(eventId, principal.userId)
                    ?: throw NotFoundException("Event not found")
                if (!EventResponsibilityRepository.canEditEvent(principal.userId, eventId, principal.role)) {
                    throw AuthorizationException()
                }
                val apps = ApplicationRepository.findByEvent(eventId)
                call.respond(apps)
            }

            // GET /api/v1/events/{eventId}/applications/export-data
            get("/events/{eventId}/applications/export-data") {
                val principal = call.principal<JWTPrincipal>()!!
                val eventId = call.parameters["eventId"]
                    ?: throw IllegalArgumentException("Missing event ID")
                val queryParameters = call.request.queryParameters
                val response =
                    exportService.exportPage(
                        eventId = eventId,
                        requesterUserId = principal.userId,
                        requesterRole = principal.role,
                        status = queryParameters["status"],
                        cursor = queryParameters["cursor"],
                        limit = queryParameters["limit"]?.toIntOrNull(),
                        includeSensitive = queryParameters["includeSensitive"]?.toBooleanStrictOrNull() ?: false,
                    )
                call.respond(response)
            }

            // DELETE /api/v1/events/{eventId}/applications/me
            delete("/events/{eventId}/applications/me") {
                val principal = call.principal<JWTPrincipal>()!!
                val eventId = call.parameters["eventId"]
                    ?: throw IllegalArgumentException("Missing event ID")

                if (!ApplicationRepository.deleteByUserAndEvent(principal.userId, eventId)) {
                    throw NotFoundException("Application not found")
                }
                call.respond(HttpStatusCode.NoContent)
            }

            // PUT /api/v1/applications/{id}/status
            put("/applications/{id}/status") {
                val principal = call.principal<JWTPrincipal>()!!
                val id = call.parameters["id"]
                    ?: throw IllegalArgumentException("Missing application ID")
                val request = call.receive<UpdateStatusRequest>()
                val reviewStatus = requireReviewApplicationStatus(request.status)
                val application = ApplicationRepository.findById(id)
                    ?: throw NotFoundException("Application not found")
                EventRepository.findById(application.eventId, principal.userId)
                    ?: throw NotFoundException("Event not found")
                if (!EventResponsibilityRepository.canEditEvent(principal.userId, application.eventId, principal.role)) {
                    throw AuthorizationException()
                }
                val updated = ApplicationRepository.updateStatus(id, reviewStatus)
                    ?: throw NotFoundException("Application not found")
                call.respond(updated)
            }

            // ── Event Responsibilities ─────────────────────

            get("/events/{eventId}/responsibles") {
                val principal = call.principal<JWTPrincipal>()!!
                val eventId = call.parameters["eventId"]
                    ?: throw IllegalArgumentException("Missing event ID")
                EventRepository.findById(eventId, principal.userId)
                    ?: throw NotFoundException("Event not found")
                call.respond(EventResponsibilityRepository.findResponsibles(eventId))
            }

            get("/events/{eventId}/responsible-candidates") {
                val principal = call.principal<JWTPrincipal>()!!
                val eventId = call.parameters["eventId"]
                    ?: throw IllegalArgumentException("Missing event ID")
                EventRepository.findById(eventId, principal.userId)
                    ?: throw NotFoundException("Event not found")
                if (!EventResponsibilityRepository.canManageResponsibilities(principal.userId, eventId, principal.role)) {
                    throw AuthorizationException()
                }
                call.respond(EventResponsibilityRepository.findCandidates(eventId))
            }

            post("/events/{eventId}/responsibility-invites") {
                val principal = call.principal<JWTPrincipal>()!!
                val eventId = call.parameters["eventId"]
                    ?: throw IllegalArgumentException("Missing event ID")
                val event = EventRepository.findById(eventId, principal.userId)
                    ?: throw NotFoundException("Event not found")
                if (!EventResponsibilityRepository.canManageResponsibilities(principal.userId, eventId, principal.role)) {
                    throw AuthorizationException()
                }

                val request = call.receive<CreateEventResponsibilityInviteRequest>()
                require(request.inviteeUserId.isNotBlank()) { "Invitee is required" }
                if (!SnoRepository.isApprovedSnoParticipant(request.inviteeUserId, event.snoId)) {
                    throw ConflictException("Invitee must be an approved SNO participant")
                }
                if (EventResponsibilityRepository.isResponsible(eventId, request.inviteeUserId)) {
                    throw ConflictException("User is already responsible for this event")
                }
                if (EventResponsibilityRepository.hasPendingInvite(eventId, request.inviteeUserId)) {
                    throw ConflictException("Responsibility invite already exists")
                }

                val invite = EventResponsibilityRepository.createInvite(
                    eventId = eventId,
                    inviterUserId = principal.userId,
                    inviteeUserId = request.inviteeUserId,
                    message = request.message,
                )
                NotificationRepository.createSystem(
                    userId = request.inviteeUserId,
                    type = "responsibility_invite_created",
                    title = "Вас пригласили стать ответственным",
                    body = event.title,
                    targetType = "EVENT",
                    targetId = eventId,
                    actorUserId = principal.userId,
                    dedupeKey = "responsibility_invite_created:${invite.id}:${request.inviteeUserId}",
                )
                call.respond(HttpStatusCode.Created, invite)
            }

            post("/events/{eventId}/responsibility-invites/{inviteId}/accept") {
                val principal = call.principal<JWTPrincipal>()!!
                val eventId = call.parameters["eventId"]
                    ?: throw IllegalArgumentException("Missing event ID")
                val inviteId = call.parameters["inviteId"]
                    ?: throw IllegalArgumentException("Missing invite ID")
                val event = EventRepository.findById(eventId, principal.userId)
                    ?: throw NotFoundException("Event not found")
                if (!SnoRepository.isApprovedSnoParticipant(principal.userId, event.snoId)) {
                    throw ConflictException("Invitee is no longer an approved SNO participant")
                }
                val invite = EventResponsibilityRepository.acceptInvite(eventId, inviteId, principal.userId)
                    ?: throw NotFoundException("Invite not found")
                call.respond(invite)
            }

            post("/events/{eventId}/responsibility-invites/{inviteId}/decline") {
                val principal = call.principal<JWTPrincipal>()!!
                val eventId = call.parameters["eventId"]
                    ?: throw IllegalArgumentException("Missing event ID")
                val inviteId = call.parameters["inviteId"]
                    ?: throw IllegalArgumentException("Missing invite ID")
                EventRepository.findById(eventId, principal.userId)
                    ?: throw NotFoundException("Event not found")
                val invite = EventResponsibilityRepository.declineInvite(eventId, inviteId, principal.userId)
                    ?: throw NotFoundException("Invite not found")
                call.respond(invite)
            }

            post("/events/{eventId}/responsibles/reorder") {
                val principal = call.principal<JWTPrincipal>()!!
                val eventId = call.parameters["eventId"]
                    ?: throw IllegalArgumentException("Missing event ID")
                EventRepository.findById(eventId, principal.userId)
                    ?: throw NotFoundException("Event not found")
                if (!EventResponsibilityRepository.canManageResponsibilities(principal.userId, eventId, principal.role)) {
                    throw AuthorizationException()
                }
                val request = call.receive<ReorderEventResponsiblesRequest>()
                require(request.userIds.isNotEmpty()) { "Responsible list is required" }
                val responsibles = EventResponsibilityRepository.reorder(
                    eventId = eventId,
                    userIds = request.userIds,
                    expectedResponsibilitiesVersion = request.expectedResponsibilitiesVersion,
                    actorUserId = principal.userId,
                )
                    ?: throw ConflictException("Responsible list does not match current event responsibles")
                call.respond(responsibles)
            }
        }
    }
}
