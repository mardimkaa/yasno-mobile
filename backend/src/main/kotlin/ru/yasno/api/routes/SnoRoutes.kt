package ru.yasno.api.routes

import io.ktor.http.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.slf4j.LoggerFactory
import ru.yasno.api.model.*
import ru.yasno.api.plugins.*
import ru.yasno.api.repository.MEMBERSHIP_POSITION_ADMIN
import ru.yasno.api.repository.MEMBERSHIP_POSITION_MEMBER
import ru.yasno.api.repository.MEMBERSHIP_STATUS_APPROVED
import ru.yasno.api.repository.SnoMembershipRequestDataSource
import ru.yasno.api.repository.SnoMembershipRequestResult
import ru.yasno.api.repository.SnoRepository
import ru.yasno.api.repository.UniversityRepository
import ru.yasno.api.repository.requireValidMembershipStatus

private val snoRoutesLogger = LoggerFactory.getLogger("SnoRoutes")

fun Route.snoRoutes(
    membershipRequestDataSource: SnoMembershipRequestDataSource = SnoRepository,
) {
    authenticate("auth-jwt") {
        route("/api/v1/sno") {

            // GET /api/v1/sno
            get {
                val principal = call.principal<JWTPrincipal>()!!
                try {
                    call.respond(SnoRepository.findAll(principal.userId))
                } catch (error: Throwable) {
                    // We log here in addition to StatusPages so the diagnostic explicitly
                    // ties the failure to the SNO listing endpoint (one of the most common
                    // user-visible 500 paths after a schema-drift deploy: e.g. when V4
                    // `repair_sno_runtime_schema` hasn't been applied on the running DB).
                    snoRoutesLogger.error(
                        "GET /api/v1/sno failed for userId={}: {}",
                        principal.userId,
                        error.message,
                        error,
                    )
                    throw error
                }
            }

            // GET /api/v1/sno/{id}
            get("/{id}") {
                val id = call.parameters["id"]
                    ?: throw IllegalArgumentException("Missing SNO ID")
                val principal = call.principal<JWTPrincipal>()!!
                val sno = SnoRepository.findById(id, principal.userId)
                    ?: throw NotFoundException("SNO not found")
                call.respondWithCache("sno-detail:$id:$sno", CacheTtl.SNO_DETAIL_S, sno)
            }

            // POST /api/v1/sno/{id}/subscription
            post("/{id}/subscription") {
                val principal = call.principal<JWTPrincipal>()!!
                val snoId = call.parameters["id"]
                    ?: throw IllegalArgumentException("Missing SNO ID")
                SnoRepository.findById(snoId, principal.userId)
                    ?: throw NotFoundException("SNO not found")
                if (!SnoRepository.subscribe(snoId, principal.userId)) {
                    throw ConflictException("Subscription cannot be created")
                }
                call.respond(HttpStatusCode.Created)
            }

            // DELETE /api/v1/sno/{id}/subscription
            delete("/{id}/subscription") {
                val principal = call.principal<JWTPrincipal>()!!
                val snoId = call.parameters["id"]
                    ?: throw IllegalArgumentException("Missing SNO ID")
                SnoRepository.findById(snoId, principal.userId)
                    ?: throw NotFoundException("SNO not found")
                SnoRepository.unsubscribe(snoId, principal.userId)
                call.respond(HttpStatusCode.NoContent)
            }

            // GET /api/v1/sno/{id}/subscribers
            get("/{id}/subscribers") {
                val principal = call.principal<JWTPrincipal>()!!
                val snoId = call.parameters["id"]
                    ?: throw IllegalArgumentException("Missing SNO ID")
                SnoRepository.findById(snoId, principal.userId)
                    ?: throw NotFoundException("SNO not found")
                val subscribers = SnoRepository.findSubscribersBySno(snoId)
                call.respondWithCache("sno-subscribers:$snoId:$subscribers", CacheTtl.SNO_DETAIL_S, subscribers)
            }

            // GET /api/v1/sno/{id}/members
            get("/{id}/members") {
                val principal = call.principal<JWTPrincipal>()!!
                val snoId = call.parameters["id"]
                    ?: throw IllegalArgumentException("Missing SNO ID")
                SnoRepository.findById(snoId, principal.userId)
                    ?: throw NotFoundException("SNO not found")
                val members = SnoRepository.findPublicMembersBySno(snoId)
                call.respondWithCache("sno-public-members:$snoId:$members", CacheTtl.SNO_DETAIL_S, members)
            }

            // PUT /api/v1/sno/{id}
            put("/{id}") {
                val principal = call.principal<JWTPrincipal>()!!
                val id = call.parameters["id"]
                    ?: throw IllegalArgumentException("Missing SNO ID")
                val request = call.receive<UpdateSnoRequest>()
                val updated = SnoRepository.update(id, principal.userId, request)
                    ?: throw NotFoundException("SNO not found")
                call.respond(updated)
            }

            // GET /api/v1/sno/{id}/upcoming-events?limit=10
            get("/{id}/upcoming-events") {
                val principal = call.principal<JWTPrincipal>()!!
                val id = call.parameters["id"]
                    ?: throw IllegalArgumentException("Missing SNO ID")
                SnoRepository.findById(id, principal.userId) ?: throw NotFoundException("SNO not found")
                val limit = call.request.queryParameters["limit"]?.toIntOrNull()?.coerceIn(1, 20) ?: 10
                val events = SnoRepository.findUpcomingEvents(id, principal.userId, limit)
                call.respondWithCache("sno-upcoming:$id:$limit:$events", CacheTtl.EVENT_CATALOG_S, events)
            }

            // GET /api/v1/sno/{id}/cabinet/summary
            get("/{id}/cabinet/summary") {
                val principal = call.principal<JWTPrincipal>()!!
                val id = call.parameters["id"]
                    ?: throw IllegalArgumentException("Missing SNO ID")
                val summary = SnoRepository.cabinetSummary(id, principal.userId)
                call.respondWithCache("sno-cabinet-summary:$id:${principal.userId}:$summary", CacheTtl.SNO_DETAIL_S, summary)
            }

            // GET /api/v1/sno/{id}/audit?cursor=&limit=
            get("/{id}/audit") {
                val principal = call.principal<JWTPrincipal>()!!
                val id = call.parameters["id"]
                    ?: throw IllegalArgumentException("Missing SNO ID")
                val cursor = call.request.queryParameters["cursor"]
                val limit = call.request.queryParameters["limit"]?.toIntOrNull()?.coerceIn(1, 50) ?: 20
                val page = SnoRepository.findAuditEntries(id, principal.userId, cursor, limit)
                call.respond(page)
            }

            // GET /api/v1/sno/check?name=...
            get("/check") {
                val name = call.request.queryParameters["name"]?.trim().orEmpty()
                if (name.isBlank()) {
                    call.respond(SnoExistsResponse(exists = false))
                    return@get
                }
                call.respond(SnoExistsResponse(exists = SnoRepository.existsByFullName(name)))
            }

            // POST /api/v1/sno
            post {
                val principal = call.principal<JWTPrincipal>()!!
                val request = call.receive<CreateSnoRequest>()
                require(request.fullName.isNotBlank()) { "SNO name is required" }
                require(request.universityId.isNotBlank()) { "University is required" }

                if (SnoRepository.hasBlockingSnoRelation(principal.userId)) {
                    throw ConflictException("User already has an active SNO relation")
                }

                UniversityRepository.findById(request.universityId)
                    ?: throw NotFoundException("University not found")

                if (SnoRepository.existsByFullName(request.fullName)) {
                    throw ConflictException("SNO already exists")
                }

                val created = SnoRepository.create(request, headId = principal.userId)
                call.respond(HttpStatusCode.Created, created)
            }

            // GET /api/v1/sno/{id}/memberships?status=PENDING|APPROVED|REJECTED
            get("/{id}/memberships") {
                val principal = call.principal<JWTPrincipal>()!!
                val snoId = call.parameters["id"]
                    ?: throw IllegalArgumentException("Missing SNO ID")
                val normalizedStatus = call.request.queryParameters["status"]?.let(::requireValidMembershipStatus)

                SnoRepository.findById(snoId, principal.userId)
                    ?: throw NotFoundException("SNO not found")
                if (principal.role != "leader" && !SnoRepository.canManageSnoMembers(principal.userId, snoId)) {
                    throw AuthorizationException()
                }

                call.respond(SnoRepository.findMembershipsBySno(snoId, normalizedStatus))
            }

            // POST /api/v1/sno/{id}/membership
            post("/{id}/membership") {
                val principal = call.principal<JWTPrincipal>()!!
                val snoId = call.parameters["id"]
                    ?: throw IllegalArgumentException("Missing SNO ID")

                when (membershipRequestDataSource.requestMembership(snoId, principal.userId)) {
                    SnoMembershipRequestResult.Created -> {
                        snoRoutesLogger.info(
                            "SNO membership request created snoId={} userId={} status=201",
                            snoId,
                            principal.userId,
                        )
                        call.respond(HttpStatusCode.Created)
                    }
                    SnoMembershipRequestResult.SnoNotFound -> {
                        snoRoutesLogger.info(
                            "SNO membership request rejected snoId={} userId={} reason=sno_not_found status=404",
                            snoId,
                            principal.userId,
                        )
                        throw NotFoundException("SNO not found")
                    }
                    SnoMembershipRequestResult.BlockedByActiveRelation -> {
                        snoRoutesLogger.info(
                            "SNO membership request rejected snoId={} userId={} reason=active_relation status=409",
                            snoId,
                            principal.userId,
                        )
                        throw ConflictException("User already has an active SNO relation or membership request")
                    }
                }
            }

            // DELETE /api/v1/sno/{id}/membership
            delete("/{id}/membership") {
                val principal = call.principal<JWTPrincipal>()!!
                val snoId = call.parameters["id"]
                    ?: throw IllegalArgumentException("Missing SNO ID")

                val sno = SnoRepository.findById(snoId)
                    ?: throw NotFoundException("SNO not found")
                if (sno.headId == principal.userId) {
                    throw ConflictException("Owner must transfer ownership before leaving the SNO")
                }

                if (!SnoRepository.deleteMembershipByUserAndSno(snoId, principal.userId)) {
                    throw NotFoundException("Membership request not found")
                }
                ChatWebSocketSessions.closeForUser(principal.userId)
                call.respond(HttpStatusCode.NoContent)
            }

            // PUT /api/v1/sno/membership/{id}/status
            put("/membership/{id}/status") {
                val principal = call.principal<JWTPrincipal>()!!
                val membershipId = call.parameters["id"]
                    ?: throw IllegalArgumentException("Missing membership ID")
                val request = call.receive<UpdateStatusRequest>()
                val normalizedStatus = requireValidMembershipStatus(request.status)

                val membership = SnoRepository.findMembershipById(membershipId)
                    ?: throw NotFoundException("Membership request not found")
                val sno = SnoRepository.findById(membership.snoId)
                    ?: throw NotFoundException("SNO not found")
                if (principal.role != "leader" && !SnoRepository.canManageSnoMembers(principal.userId, sno.id)) {
                    throw AuthorizationException()
                }

                if (
                    normalizedStatus == MEMBERSHIP_STATUS_APPROVED &&
                    SnoRepository.hasBlockingSnoRelation(
                        userId = membership.userId,
                        excludingMembershipId = membershipId,
                    )
                ) {
                    throw ConflictException("User already has another active SNO relation")
                }

                if (!SnoRepository.updateMembershipStatus(membershipId, normalizedStatus)) {
                    throw NotFoundException("Membership request not found")
                }
                if (normalizedStatus != MEMBERSHIP_STATUS_APPROVED) {
                    ChatWebSocketSessions.closeForUser(membership.userId)
                }
                call.respond(HttpStatusCode.OK)
            }

            // PUT /api/v1/sno/membership/{id}/role
            put("/membership/{id}/role") {
                val principal = call.principal<JWTPrincipal>()!!
                val membershipId = call.parameters["id"]
                    ?: throw IllegalArgumentException("Missing membership ID")
                val request = call.receive<UpdateSnoRoleRequest>()
                val targetPosition = when (request.role.trim().uppercase()) {
                    "ADMIN" -> MEMBERSHIP_POSITION_ADMIN
                    "MEMBER" -> MEMBERSHIP_POSITION_MEMBER
                    else -> throw IllegalArgumentException("Invalid role")
                }

                val membership = SnoRepository.findMembershipById(membershipId)
                    ?: throw NotFoundException("Membership not found")
                val sno = SnoRepository.findById(membership.snoId)
                    ?: throw NotFoundException("SNO not found")
                if (principal.role != "leader" && sno.headId != principal.userId) {
                    throw AuthorizationException()
                }
                if (membership.status != MEMBERSHIP_STATUS_APPROVED) {
                    throw ConflictException("Only approved members can change role")
                }

                if (!SnoRepository.updateMembershipPosition(membershipId, targetPosition)) {
                    throw NotFoundException("Membership not found")
                }
                call.respond(HttpStatusCode.OK)
            }

            // DELETE /api/v1/sno/membership/{id}
            delete("/membership/{id}") {
                val principal = call.principal<JWTPrincipal>()!!
                val membershipId = call.parameters["id"]
                    ?: throw IllegalArgumentException("Missing membership ID")

                val membership = SnoRepository.findMembershipById(membershipId)
                    ?: throw NotFoundException("Membership not found")
                val sno = SnoRepository.findById(membership.snoId)
                    ?: throw NotFoundException("SNO not found")
                if (principal.role != "leader" && !SnoRepository.canManageSnoMembers(principal.userId, sno.id)) {
                    throw AuthorizationException()
                }
                if (membership.position.trim().lowercase() == MEMBERSHIP_POSITION_ADMIN && sno.headId != principal.userId && principal.role != "leader") {
                    throw AuthorizationException()
                }
                if (membership.status != MEMBERSHIP_STATUS_APPROVED) {
                    throw ConflictException("Only approved members can be removed")
                }

                if (!SnoRepository.deleteMembershipById(membershipId)) {
                    throw NotFoundException("Membership not found")
                }
                ChatWebSocketSessions.closeForUser(membership.userId)
                call.respond(HttpStatusCode.NoContent)
            }

            // PUT /api/v1/sno/{snoId}/members/{userId}/status
            put("/{snoId}/members/{userId}/status") {
                val principal = call.principal<JWTPrincipal>()!!
                val snoId = call.parameters["snoId"] ?: throw IllegalArgumentException("Missing SNO ID")
                val userId = call.parameters["userId"] ?: throw IllegalArgumentException("Missing user ID")
                val request = call.receive<UpdateStatusRequest>()
                val membership = SnoRepository.findMembershipByUserAndSno(snoId, userId)
                    ?: throw NotFoundException("Membership request not found")
                if (
                    request.status.trim().uppercase() == MEMBERSHIP_STATUS_APPROVED &&
                    SnoRepository.hasBlockingSnoRelation(userId = userId, excludingMembershipId = membership.id)
                ) {
                    throw ConflictException("User already has another active SNO relation")
                }
                if (!SnoRepository.updateMembershipStatusByUser(snoId, principal.userId, userId, request.status)) {
                    throw NotFoundException("Membership request not found")
                }
                if (request.status.trim().uppercase() != MEMBERSHIP_STATUS_APPROVED) {
                    ChatWebSocketSessions.closeForUser(userId)
                }
                call.respond(HttpStatusCode.OK)
            }

            // PUT /api/v1/sno/{snoId}/members/{userId}/role
            put("/{snoId}/members/{userId}/role") {
                val principal = call.principal<JWTPrincipal>()!!
                val snoId = call.parameters["snoId"] ?: throw IllegalArgumentException("Missing SNO ID")
                val userId = call.parameters["userId"] ?: throw IllegalArgumentException("Missing user ID")
                val request = call.receive<UpdateSnoRoleRequest>()
                if (!SnoRepository.updateMemberRoleByUser(snoId, principal.userId, userId, request.role)) {
                    throw NotFoundException("Membership not found")
                }
                call.respond(HttpStatusCode.OK)
            }

            // DELETE /api/v1/sno/{snoId}/members/{userId}
            delete("/{snoId}/members/{userId}") {
                val principal = call.principal<JWTPrincipal>()!!
                val snoId = call.parameters["snoId"] ?: throw IllegalArgumentException("Missing SNO ID")
                val userId = call.parameters["userId"] ?: throw IllegalArgumentException("Missing user ID")
                if (!SnoRepository.removeMemberByUser(snoId, principal.userId, userId)) {
                    throw NotFoundException("Membership not found")
                }
                ChatWebSocketSessions.closeForUser(userId)
                call.respond(HttpStatusCode.NoContent)
            }

            // PUT /api/v1/sno/{snoId}/owner
            put("/{snoId}/owner") {
                val principal = call.principal<JWTPrincipal>()!!
                val snoId = call.parameters["snoId"] ?: throw IllegalArgumentException("Missing SNO ID")
                val request = call.receive<TransferSnoOwnershipRequest>()
                val sno = SnoRepository.findById(snoId) ?: throw NotFoundException("SNO not found")
                if (principal.role != "leader" && sno.headId != principal.userId) {
                    throw AuthorizationException()
                }
                if (request.userId == sno.headId) {
                    throw ConflictException("User is already SNO owner")
                }
                val updated = SnoRepository.transferOwnership(
                    snoId = snoId,
                    oldOwnerUserId = sno.headId,
                    newOwnerUserId = request.userId,
                ) ?: throw ConflictException("Ownership transfer failed")
                call.respond(updated)
            }

            // POST /api/v1/sno/{id}/transfer-ownership
            post("/{id}/transfer-ownership") {
                val principal = call.principal<JWTPrincipal>()!!
                val snoId = call.parameters["id"]
                    ?: throw IllegalArgumentException("Missing SNO ID")
                val request = call.receive<TransferSnoOwnershipRequest>()

                val sno = SnoRepository.findById(snoId)
                    ?: throw NotFoundException("SNO not found")
                if (principal.role != "leader" && sno.headId != principal.userId) {
                    throw AuthorizationException()
                }
                if (request.userId == sno.headId) {
                    throw ConflictException("User is already SNO owner")
                }

                val targetMembership = SnoRepository.findMembershipByUserAndSno(snoId, request.userId)
                    ?: throw NotFoundException("Target member not found")
                if (targetMembership.status != MEMBERSHIP_STATUS_APPROVED) {
                    throw ConflictException("Ownership can be transferred only to approved members")
                }

                val updated = SnoRepository.transferOwnership(
                    snoId = snoId,
                    oldOwnerUserId = sno.headId,
                    newOwnerUserId = request.userId,
                ) ?: throw ConflictException("Ownership transfer failed")
                call.respond(updated)
            }
        }
    }
}
