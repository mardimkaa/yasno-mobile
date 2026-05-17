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
import ru.yasno.api.model.CreatePostRequest
import ru.yasno.api.model.CreatePostCommentRequest
import ru.yasno.api.model.CreateRepostRequest
import ru.yasno.api.model.ModerationActionRequest
import ru.yasno.api.model.PostReactionRequest
import ru.yasno.api.model.UpdatePostRequest
import ru.yasno.api.plugins.AuthorizationException
import ru.yasno.api.plugins.CacheTtl
import ru.yasno.api.plugins.NotFoundException
import ru.yasno.api.plugins.respondWithCache
import ru.yasno.api.plugins.userId
import ru.yasno.api.repository.ActivityDataSource
import ru.yasno.api.repository.ActivityRepository
import ru.yasno.api.repository.EventRepository
import ru.yasno.api.repository.FeedRepository
import ru.yasno.api.repository.ModerationRepository
import ru.yasno.api.repository.PostRepository
import ru.yasno.api.repository.SnoRepository
import ru.yasno.api.repository.UserRepository
import ru.yasno.api.repository.WallRepository

fun Route.socialRoutes(activityRepository: ActivityDataSource = ActivityRepository) {
    authenticate("auth-jwt") {
        route("/api/v1") {
            get("/feed") {
                val principal = call.principal<JWTPrincipal>()!!
                val cursor = call.request.queryParameters["cursor"]
                val limit = call.request.queryParameters["limit"]?.toIntOrNull()?.coerceIn(1, 50) ?: 20
                val page = FeedRepository.findForUser(principal.userId, cursor, limit)
                call.respondWithCache("feed:${principal.userId}:$cursor:$limit:$page", CacheTtl.FEED_S, page)
            }

            get("/users/{id}/posts") {
                val principal = call.principal<JWTPrincipal>()!!
                val userId = call.parameters["id"] ?: throw IllegalArgumentException("Missing user ID")
                val posts = PostRepository.findByUser(userId, principal.userId)
                call.respondWithCache("user-posts:$userId:${principal.userId}:$posts", CacheTtl.WALL_S, posts)
            }

            get("/users/{id}/wall") {
                val principal = call.principal<JWTPrincipal>()!!
                val userId = call.parameters["id"] ?: throw IllegalArgumentException("Missing user ID")
                UserRepository.findById(userId) ?: throw NotFoundException("User not found")
                val cursor = call.request.queryParameters["cursor"]
                val limit = call.request.queryParameters["limit"]?.toIntOrNull()?.coerceIn(1, 50) ?: 20
                val page = WallRepository.findUserWall(userId, principal.userId, cursor, limit)
                call.respondWithCache("user-wall:$userId:${principal.userId}:$cursor:$limit:$page", CacheTtl.WALL_S, page)
            }

            post("/users/me/posts") {
                val principal = call.principal<JWTPrincipal>()!!
                val request = call.receive<CreatePostRequest>()
                call.respond(HttpStatusCode.Created, PostRepository.createPersonalPost(principal.userId, request))
            }

            get("/sno/{id}/posts") {
                val principal = call.principal<JWTPrincipal>()!!
                val snoId = call.parameters["id"] ?: throw IllegalArgumentException("Missing SNO ID")
                SnoRepository.findById(snoId) ?: throw NotFoundException("SNO not found")
                val posts = PostRepository.findBySno(snoId, principal.userId)
                call.respondWithCache("sno-posts:$snoId:${principal.userId}:$posts", CacheTtl.WALL_S, posts)
            }

            get("/sno/{id}/wall") {
                val principal = call.principal<JWTPrincipal>()!!
                val snoId = call.parameters["id"] ?: throw IllegalArgumentException("Missing SNO ID")
                SnoRepository.findById(snoId) ?: throw NotFoundException("SNO not found")
                val cursor = call.request.queryParameters["cursor"]
                val limit = call.request.queryParameters["limit"]?.toIntOrNull()?.coerceIn(1, 50) ?: 20
                val page = WallRepository.findSnoWall(snoId, principal.userId, cursor, limit)
                call.respondWithCache("sno-wall:$snoId:${principal.userId}:$cursor:$limit:$page", CacheTtl.WALL_S, page)
            }

            post("/sno/{id}/posts") {
                val principal = call.principal<JWTPrincipal>()!!
                val snoId = call.parameters["id"] ?: throw IllegalArgumentException("Missing SNO ID")
                SnoRepository.findById(snoId) ?: throw NotFoundException("SNO not found")
                if (!PostRepository.canCreateSnoPost(principal.userId, snoId)) {
                    throw AuthorizationException()
                }
                val request = call.receive<CreatePostRequest>()
                call.respond(HttpStatusCode.Created, PostRepository.createSnoPost(principal.userId, snoId, request))
            }

            get("/posts/{id}") {
                val principal = call.principal<JWTPrincipal>()!!
                val id = call.parameters["id"] ?: throw IllegalArgumentException("Missing post ID")
                val post = PostRepository.findById(id, principal.userId) ?: throw NotFoundException("Post not found")
                call.respondWithCache("post:$id:${principal.userId}:$post", CacheTtl.WALL_S, post)
            }

            post("/posts/{id}/reaction") {
                val principal = call.principal<JWTPrincipal>()!!
                val id = call.parameters["id"] ?: throw IllegalArgumentException("Missing post ID")
                val request = call.receive<PostReactionRequest>()
                call.respond(PostRepository.setReaction(id, principal.userId, request.type) ?: throw NotFoundException("Post not found"))
            }

            delete("/posts/{id}/reaction") {
                val principal = call.principal<JWTPrincipal>()!!
                val id = call.parameters["id"] ?: throw IllegalArgumentException("Missing post ID")
                call.respond(PostRepository.clearReaction(id, principal.userId) ?: throw NotFoundException("Post not found"))
            }

            get("/posts/{id}/reactions") {
                val principal = call.principal<JWTPrincipal>()!!
                val id = call.parameters["id"] ?: throw IllegalArgumentException("Missing post ID")
                val cursor = call.request.queryParameters["cursor"]
                val limit = call.request.queryParameters["limit"]?.toIntOrNull()?.coerceIn(1, 50) ?: 20
                val page = PostRepository.findReactions(id, principal.userId, cursor, limit)
                    ?: throw NotFoundException("Post not found")
                call.respondWithCache("post-reactions:$id:${principal.userId}:$cursor:$limit:$page", CacheTtl.WALL_S, page)
            }

            get("/posts/{id}/comments") {
                val principal = call.principal<JWTPrincipal>()!!
                val id = call.parameters["id"] ?: throw IllegalArgumentException("Missing post ID")
                val cursor = call.request.queryParameters["cursor"]
                val limit = call.request.queryParameters["limit"]?.toIntOrNull()?.coerceIn(1, 50) ?: 20
                val page = PostRepository.findComments(id, principal.userId, cursor, limit)
                    ?: throw NotFoundException("Post not found")
                call.respondWithCache("post-comments:$id:${principal.userId}:$cursor:$limit:$page", CacheTtl.COMMENTS_S, page)
            }

            get("/posts/{id}/activity") {
                val principal = call.principal<JWTPrincipal>()!!
                val id = call.parameters["id"] ?: throw IllegalArgumentException("Missing post ID")
                val cursor = call.request.queryParameters["cursor"]
                val limit = call.request.queryParameters["limit"]?.toIntOrNull()?.coerceIn(1, 50) ?: 20
                call.respond(activityRepository.findPostHistory(id, principal.userId, cursor, limit))
            }

            post("/posts/{id}/comments") {
                val principal = call.principal<JWTPrincipal>()!!
                val id = call.parameters["id"] ?: throw IllegalArgumentException("Missing post ID")
                val request = call.receive<CreatePostCommentRequest>()
                call.respond(HttpStatusCode.Created, PostRepository.createComment(id, principal.userId, request) ?: throw NotFoundException("Post not found"))
            }

            post("/comments/{commentId}/reaction") {
                val principal = call.principal<JWTPrincipal>()!!
                val commentId = call.parameters["commentId"] ?: throw IllegalArgumentException("Missing comment ID")
                val request = call.receive<PostReactionRequest>()
                call.respond(
                    PostRepository.toggleCommentReaction(commentId, principal.userId, request.type)
                        ?: throw NotFoundException("Comment not found"),
                )
            }

            delete("/posts/{postId}/comments/{commentId}") {
                val principal = call.principal<JWTPrincipal>()!!
                val postId = call.parameters["postId"] ?: throw IllegalArgumentException("Missing post ID")
                val commentId = call.parameters["commentId"] ?: throw IllegalArgumentException("Missing comment ID")
                val expectedVersion = call.request.queryParameters["expected_version"]?.toIntOrNull()
                if (!PostRepository.deleteComment(postId, commentId, principal.userId, expectedVersion)) {
                    throw NotFoundException("Comment not found")
                }
                call.respond(HttpStatusCode.NoContent)
            }

            post("/posts/{id}/reposts") {
                val principal = call.principal<JWTPrincipal>()!!
                val id = call.parameters["id"] ?: throw IllegalArgumentException("Missing post ID")
                val request = call.receive<CreateRepostRequest>()
                call.respond(HttpStatusCode.Created, PostRepository.repostPersonalPost(principal.userId, id, request) ?: throw NotFoundException("Post not found"))
            }

            put("/posts/{id}") {
                val principal = call.principal<JWTPrincipal>()!!
                val id = call.parameters["id"] ?: throw IllegalArgumentException("Missing post ID")
                val request = call.receive<UpdatePostRequest>()
                call.respond(PostRepository.update(id, principal.userId, request) ?: throw NotFoundException("Post not found"))
            }

            delete("/posts/{id}") {
                val principal = call.principal<JWTPrincipal>()!!
                val id = call.parameters["id"] ?: throw IllegalArgumentException("Missing post ID")
                val expectedVersion = call.request.queryParameters["expected_version"]?.toIntOrNull()
                if (!PostRepository.softDelete(id, principal.userId, expectedVersion)) {
                    throw NotFoundException("Post not found")
                }
                call.respond(HttpStatusCode.NoContent)
            }

            put("/sno/{snoId}/posts/{postId}/pin") {
                val principal = call.principal<JWTPrincipal>()!!
                val snoId = call.parameters["snoId"] ?: throw IllegalArgumentException("Missing SNO ID")
                val postId = call.parameters["postId"] ?: throw IllegalArgumentException("Missing post ID")
                SnoRepository.findById(snoId) ?: throw NotFoundException("SNO not found")
                call.respond(
                    PostRepository.pinSnoPost(snoId, postId, principal.userId)
                        ?: throw NotFoundException("Post not found"),
                )
            }

            delete("/sno/{snoId}/posts/{postId}/pin") {
                val principal = call.principal<JWTPrincipal>()!!
                val snoId = call.parameters["snoId"] ?: throw IllegalArgumentException("Missing SNO ID")
                val postId = call.parameters["postId"] ?: throw IllegalArgumentException("Missing post ID")
                SnoRepository.findById(snoId) ?: throw NotFoundException("SNO not found")
                call.respond(
                    PostRepository.unpinSnoPost(snoId, postId, principal.userId)
                        ?: throw NotFoundException("Post not found"),
                )
            }

            put("/posts/{postId}/comments/{commentId}") {
                val principal = call.principal<JWTPrincipal>()!!
                val postId = call.parameters["postId"] ?: throw IllegalArgumentException("Missing post ID")
                val commentId = call.parameters["commentId"] ?: throw IllegalArgumentException("Missing comment ID")
                val request = call.receive<ru.yasno.api.model.UpdatePostCommentRequest>()
                call.respond(
                    PostRepository.updateComment(
                        postId = postId,
                        commentId = commentId,
                        actorUserId = principal.userId,
                        body = request.body,
                        expectedVersion = request.expectedVersion,
                    ) ?: throw NotFoundException("Comment not found"),
                )
            }

            post("/posts/{id}/hide") {
                val principal = call.principal<JWTPrincipal>()!!
                val id = call.parameters["id"] ?: throw IllegalArgumentException("Missing post ID")
                val request = call.receive<ModerationActionRequest>()
                call.respond(PostRepository.hide(id, principal.userId, request.reason, request.expectedVersion) ?: throw NotFoundException("Post not found"))
            }

            post("/posts/{id}/restore") {
                val principal = call.principal<JWTPrincipal>()!!
                val id = call.parameters["id"] ?: throw IllegalArgumentException("Missing post ID")
                val request = call.receive<ModerationActionRequest>()
                call.respond(PostRepository.restore(id, principal.userId, request.reason, request.expectedVersion) ?: throw NotFoundException("Post not found"))
            }

            post("/events/{id}/hide-from-wall") {
                val principal = call.principal<JWTPrincipal>()!!
                val id = call.parameters["id"] ?: throw IllegalArgumentException("Missing event ID")
                val event = EventRepository.findById(id, principal.userId) ?: throw NotFoundException("Event not found")
                if (!SnoRepository.canManageSnoContent(principal.userId, event.snoId)) {
                    throw AuthorizationException()
                }
                val request = call.receive<ModerationActionRequest>()
                call.respond(EventRepository.hideFromWall(id, principal.userId, request.reason, request.expectedVersion) ?: throw NotFoundException("Event not found"))
            }

            post("/events/{id}/restore-to-wall") {
                val principal = call.principal<JWTPrincipal>()!!
                val id = call.parameters["id"] ?: throw IllegalArgumentException("Missing event ID")
                val event = EventRepository.findById(id, principal.userId) ?: throw NotFoundException("Event not found")
                if (!SnoRepository.canManageSnoContent(principal.userId, event.snoId)) {
                    throw AuthorizationException()
                }
                val request = call.receive<ModerationActionRequest>()
                call.respond(EventRepository.restoreToWall(id, principal.userId, request.reason, request.expectedVersion) ?: throw NotFoundException("Event not found"))
            }

            get("/events/{id}/activity") {
                val principal = call.principal<JWTPrincipal>()!!
                val id = call.parameters["id"] ?: throw IllegalArgumentException("Missing event ID")
                val cursor = call.request.queryParameters["cursor"]
                val limit = call.request.queryParameters["limit"]?.toIntOrNull()?.coerceIn(1, 50) ?: 20
                call.respond(activityRepository.findEventHistory(id, principal.userId, cursor, limit))
            }

            get("/{scopeType}/{scopeId}/activity") {
                val principal = call.principal<JWTPrincipal>()!!
                val scopeType = call.parameters["scopeType"] ?: throw IllegalArgumentException("Missing scope type")
                val scopeId = call.parameters["scopeId"] ?: throw IllegalArgumentException("Missing scope ID")
                if (scopeType !in setOf("users", "sno", "events")) {
                    throw NotFoundException("Activity scope not found")
                }
                val normalized = when (scopeType) {
                    "users" -> "USER"
                    "sno" -> "SNO"
                    else -> "EVENT"
                }
                val cursor = call.request.queryParameters["cursor"]
                val limit = call.request.queryParameters["limit"]?.toIntOrNull()?.coerceIn(1, 50) ?: 20
                call.respond(activityRepository.find(normalized, scopeId, principal.userId, cursor, limit))
            }

            post("/moderation/reports/{targetType}/{targetId}") {
                val principal = call.principal<JWTPrincipal>()!!
                val targetType = call.parameters["targetType"] ?: throw IllegalArgumentException("Missing target type")
                val targetId = call.parameters["targetId"] ?: throw IllegalArgumentException("Missing target ID")
                val request = call.receive<ModerationActionRequest>()
                call.respond(HttpStatusCode.Created, ModerationRepository.report(principal.userId, request, targetType, targetId))
            }

            get("/moderation/cases") {
                val principal = call.principal<JWTPrincipal>()!!
                val scopeType = call.request.queryParameters["scope_type"]
                val scopeId = call.request.queryParameters["scope_id"]
                call.respond(ModerationRepository.listCases(scopeType, scopeId, principal.userId))
            }

            get("/moderation/cases/{id}") {
                val principal = call.principal<JWTPrincipal>()!!
                val id = call.parameters["id"] ?: throw IllegalArgumentException("Missing moderation case ID")
                call.respond(ModerationRepository.findCase(id, principal.userId) ?: throw NotFoundException("Moderation case not found"))
            }

            post("/moderation/cases/{id}/hide") {
                val principal = call.principal<JWTPrincipal>()!!
                val id = call.parameters["id"] ?: throw IllegalArgumentException("Missing moderation case ID")
                val request = call.receive<ModerationActionRequest>()
                call.respond(ModerationRepository.hide(id, principal.userId, request) ?: throw NotFoundException("Moderation case not found"))
            }

            post("/moderation/cases/{id}/restore") {
                val principal = call.principal<JWTPrincipal>()!!
                val id = call.parameters["id"] ?: throw IllegalArgumentException("Missing moderation case ID")
                val request = call.receive<ModerationActionRequest>()
                call.respond(ModerationRepository.restore(id, principal.userId, request) ?: throw NotFoundException("Moderation case not found"))
            }

            post("/moderation/cases/{id}/close-no-action") {
                val principal = call.principal<JWTPrincipal>()!!
                val id = call.parameters["id"] ?: throw IllegalArgumentException("Missing moderation case ID")
                val request = call.receive<ModerationActionRequest>()
                call.respond(ModerationRepository.closeNoAction(id, principal.userId, request) ?: throw NotFoundException("Moderation case not found"))
            }
        }
    }
}
