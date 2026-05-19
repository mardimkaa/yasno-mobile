package ru.yasno.api.repository

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.greaterEq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.inList
import org.jetbrains.exposed.sql.SqlExpressionBuilder.less
import org.jetbrains.exposed.sql.SqlExpressionBuilder.like
import org.jetbrains.exposed.sql.SqlExpressionBuilder.neq
import org.jetbrains.exposed.sql.transactions.transaction
import ru.yasno.api.model.*
import ru.yasno.api.plugins.AuthorizationException
import ru.yasno.api.plugins.ConflictException
import ru.yasno.api.plugins.NotFoundException
import ru.yasno.api.plugins.VersionConflictException
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Base64
import java.util.UUID
import java.util.zip.CRC32
import kotlin.math.ln

private const val VISIBILITY_VISIBLE = "VISIBLE"
private const val VISIBILITY_HIDDEN = "HIDDEN"
private const val VISIBILITY_DELETED = "DELETED"
private const val ACTIVITY_PUBLIC = "PUBLIC"
private const val ACTIVITY_MANAGER = "MANAGER"
private const val POST_REACTION_LIKE = "LIKE"

internal val PUBLIC_FEED_ITEM_TYPES = setOf("POST_CREATED", "EVENT_CREATED")

internal fun isPublicFeedItemType(itemType: String): Boolean = itemType in PUBLIC_FEED_ITEM_TYPES

internal fun isPublicWallItemType(itemType: String): Boolean = itemType == "POST" || itemType == "EVENT"

object PostRepository {
    fun createPersonalPost(authorUserId: String, request: CreatePostRequest): PostDto = transaction {
        val repostOfPostId = request.repostOfPostId?.trim()?.takeIf { it.isNotBlank() }
        repostOfPostId?.let {
            requireRepostSourceVisible(it, authorUserId) ?: throw NotFoundException("Post not found")
        }
        createPostInternal(
            authorUserId = authorUserId,
            snoId = null,
            request = request,
            viewerUserId = authorUserId,
            repostOfPostId = repostOfPostId,
        )
    }

    fun createSnoPost(authorUserId: String, snoId: String, request: CreatePostRequest): PostDto = transaction {
        val repostOfPostId = request.repostOfPostId?.trim()?.takeIf { it.isNotBlank() }
        repostOfPostId?.let {
            requireRepostSourceVisible(it, authorUserId) ?: throw NotFoundException("Post not found")
        }
        createPostInternal(
            authorUserId = authorUserId,
            snoId = snoId,
            request = request,
            viewerUserId = authorUserId,
            repostOfPostId = repostOfPostId,
        )
    }

    fun repostPersonalPost(authorUserId: String, sourcePostId: String, request: CreateRepostRequest): PostDto? = transaction {
        requireRepostSourceVisible(sourcePostId, authorUserId) ?: return@transaction null
        createPostInternal(
            authorUserId = authorUserId,
            snoId = null,
            request = CreatePostRequest(body = request.body),
            viewerUserId = authorUserId,
            repostOfPostId = sourcePostId,
        )
    }

    fun findById(id: String, viewerUserId: String): PostDto? = transaction {
        val row = Posts.selectAll().where { Posts.id eq id }.singleOrNull() ?: return@transaction null
        if (!canViewPost(row, viewerUserId)) return@transaction null
        row.toPostDto(viewerUserId)
    }

    fun setReaction(id: String, actorUserId: String, type: String): PostDto? = transaction {
        val normalizedType = requirePostReactionType(type)
        val row = Posts.selectAll().where { Posts.id eq id }.singleOrNull() ?: return@transaction null
        if (!canViewPost(row, actorUserId) || row[Posts.visibility] != VISIBILITY_VISIBLE) {
            throw ConflictException("Post cannot be reacted")
        }
        val now = Instant.now()
        val existing = PostReactions.selectAll()
            .where { (PostReactions.postId eq id) and (PostReactions.userId eq actorUserId) }
            .singleOrNull()
        if (existing == null) {
            PostReactions.insert {
                it[PostReactions.id] = UUID.randomUUID().toString()
                it[postId] = id
                it[userId] = actorUserId
                it[PostReactions.type] = normalizedType
                it[createdAt] = now
                it[updatedAt] = now
            }
        } else {
            PostReactions.update({ PostReactions.id eq existing[PostReactions.id] }) {
                it[PostReactions.type] = normalizedType
                it[updatedAt] = now
            }
        }
        row.toPostDto(actorUserId)
    }

    fun clearReaction(id: String, actorUserId: String): PostDto? = transaction {
        val row = Posts.selectAll().where { Posts.id eq id }.singleOrNull() ?: return@transaction null
        if (!canViewPost(row, actorUserId)) return@transaction null
        PostReactions.deleteWhere {
            (PostReactions.postId eq id) and (PostReactions.userId eq actorUserId)
        }
        row.toPostDto(actorUserId)
    }

    fun findReactions(postId: String, viewerUserId: String, cursor: String?, limit: Int): CursorPageDto<ReactionActorDto>? =
        transaction {
            val post = Posts.selectAll().where { Posts.id eq postId }.singleOrNull() ?: return@transaction null
            if (!canViewPost(post, viewerUserId)) return@transaction null
            val pageSize = limit.coerceIn(1, 50)
            val cursorValue = decodeCursor(cursor)
            val baseCondition = PostReactions.postId eq postId
            val cursorCondition = cursorValue?.let { (time, id) ->
                (PostReactions.createdAt less time) or ((PostReactions.createdAt eq time) and (PostReactions.id less id))
            }
            val rows = (PostReactions innerJoin Users)
                .selectAll()
                .where { cursorCondition?.let { baseCondition and it } ?: baseCondition }
                .orderBy(PostReactions.createdAt, SortOrder.DESC)
                .orderBy(PostReactions.id, SortOrder.DESC)
                .limit(pageSize + 1)
                .toList()
            val page = rows.take(pageSize)
            CursorPageDto(
                items = page.map { it.toReactionActorDto() },
                nextCursor = page.lastOrNull()
                    ?.takeIf { rows.size > pageSize }
                    ?.let { encodeCursor(it[PostReactions.createdAt], it[PostReactions.id]) },
                hasMore = rows.size > pageSize,
            )
        }

    fun findComments(postId: String, viewerUserId: String, cursor: String?, limit: Int): CursorPageDto<PostCommentDto>? =
        transaction {
            val post = Posts.selectAll().where { Posts.id eq postId }.singleOrNull() ?: return@transaction null
            if (!canViewPost(post, viewerUserId)) return@transaction null
            val pageSize = limit.coerceIn(1, 50)
            val cursorValue = decodeCursor(cursor)
            val baseCondition = (PostComments.postId eq postId) and (PostComments.visibility eq VISIBILITY_VISIBLE)
            val cursorCondition = cursorValue?.let { (time, id) ->
                (PostComments.createdAt less time) or ((PostComments.createdAt eq time) and (PostComments.id less id))
            }
            val rows = PostComments.selectAll()
                .where { cursorCondition?.let { baseCondition and it } ?: baseCondition }
                .orderBy(PostComments.createdAt, SortOrder.DESC)
                .orderBy(PostComments.id, SortOrder.DESC)
                .limit(pageSize + 1)
                .toList()
            val page = rows.take(pageSize)
            CursorPageDto(
                items = page.map { it.toPostCommentDto(viewerUserId, post) },
                nextCursor = page.lastOrNull()
                    ?.takeIf { rows.size > pageSize }
                    ?.let { encodeCursor(it[PostComments.createdAt], it[PostComments.id]) },
                hasMore = rows.size > pageSize,
            )
        }

    fun createComment(postId: String, authorUserId: String, request: CreatePostCommentRequest): PostCommentDto? = transaction {
        val post = Posts.selectAll().where { Posts.id eq postId }.singleOrNull() ?: return@transaction null
        if (!canViewPost(post, authorUserId) || post[Posts.visibility] != VISIBILITY_VISIBLE) {
            throw ConflictException("Post cannot be commented")
        }
        val body = requirePostCommentBody(request.body)
        val now = Instant.now()
        val id = UUID.randomUUID().toString()
        PostComments.insert {
            it[PostComments.id] = id
            it[PostComments.postId] = postId
            it[PostComments.authorUserId] = authorUserId
            it[PostComments.body] = body
            it[createdAt] = now
            it[updatedAt] = now
        }
        PostComments.selectAll()
            .where { PostComments.id eq id }
            .single()
            .toPostCommentDto(authorUserId, post)
    }

    fun toggleCommentReaction(commentId: String, actorUserId: String, type: String): PostCommentDto? = transaction {
        val normalizedType = requirePostReactionType(type)
        val comment = PostComments.selectAll().where { PostComments.id eq commentId }.singleOrNull()
            ?: return@transaction null
        if (comment[PostComments.visibility] == VISIBILITY_DELETED) return@transaction null
        val post = Posts.selectAll().where { Posts.id eq comment[PostComments.postId] }.singleOrNull()
            ?: return@transaction null
        if (!canViewPost(post, actorUserId) || post[Posts.visibility] != VISIBILITY_VISIBLE) {
            throw ConflictException("Comment cannot be reacted")
        }
        val existing = PostCommentReactions.selectAll()
            .where { (PostCommentReactions.commentId eq commentId) and (PostCommentReactions.userId eq actorUserId) }
            .singleOrNull()
        if (existing == null) {
            val now = Instant.now()
            PostCommentReactions.insert {
                it[PostCommentReactions.id] = UUID.randomUUID().toString()
                it[PostCommentReactions.commentId] = commentId
                it[userId] = actorUserId
                it[PostCommentReactions.type] = normalizedType
                it[createdAt] = now
                it[updatedAt] = now
            }
        } else {
            PostCommentReactions.deleteWhere { PostCommentReactions.id eq existing[PostCommentReactions.id] }
        }
        PostComments.selectAll()
            .where { PostComments.id eq commentId }
            .single()
            .toPostCommentDto(actorUserId, post)
    }

    fun updateComment(
        postId: String,
        commentId: String,
        actorUserId: String,
        body: String,
        expectedVersion: Int?,
    ): PostCommentDto? = transaction {
        val post = Posts.selectAll().where { Posts.id eq postId }.singleOrNull() ?: return@transaction null
        if (!canViewPost(post, actorUserId)) return@transaction null
        val comment = PostComments.selectAll()
            .where { (PostComments.id eq commentId) and (PostComments.postId eq postId) }
            .singleOrNull()
            ?: return@transaction null
        if (comment[PostComments.visibility] == VISIBILITY_DELETED) return@transaction null
        if (comment[PostComments.authorUserId] != actorUserId) {
            throw ConflictException("Comment cannot be edited")
        }
        requireExpectedVersion(
            entityType = "post_comment",
            entityId = commentId,
            expectedVersion = expectedVersion,
            actualVersion = comment[PostComments.version],
            updatedAt = comment[PostComments.updatedAt],
            updatedBy = null,
            fields = listOf("body"),
        )
        val newBody = requirePostCommentBody(body)
        val now = Instant.now()
        PostComments.update({ PostComments.id eq commentId }) {
            it[PostComments.body] = newBody
            it[version] = comment[PostComments.version] + 1
            it[updatedAt] = now
        }
        PostComments.selectAll()
            .where { PostComments.id eq commentId }
            .single()
            .toPostCommentDto(actorUserId, post)
    }

    fun pinSnoPost(snoId: String, postId: String, actorUserId: String): PostDto? = transaction {
        if (!SnoRepository.canManageSnoContent(actorUserId, snoId)) {
            throw AuthorizationException()
        }
        val row = Posts.selectAll().where { Posts.id eq postId }.singleOrNull() ?: return@transaction null
        if (row[Posts.snoId] != snoId) throw ConflictException("Post does not belong to this SNO")
        if (row[Posts.visibility] != VISIBILITY_VISIBLE) throw ConflictException("Hidden post cannot be pinned")
        val now = Instant.now()
        Snos.selectAll().where { Snos.id eq snoId }.singleOrNull()?.get(Snos.pinnedPostId)?.let { previousId ->
            if (previousId != postId) {
                Posts.update({ Posts.id eq previousId }) {
                    it[Posts.pinnedAt] = null
                }
            }
        }
        Snos.update({ Snos.id eq snoId }) {
            it[Snos.pinnedPostId] = postId
            it[Snos.updatedAt] = now
        }
        Posts.update({ Posts.id eq postId }) {
            it[Posts.pinnedAt] = now
        }
        ActivityRepository.appendForPost("POST_PINNED", actorUserId, row, ACTIVITY_MANAGER)
        AuditRepository.append(actorUserId, "POST_PINNED", "POST", postId, metadata = mapOf("sno_id" to snoId))
        Posts.selectAll().where { Posts.id eq postId }.single().toPostDto(actorUserId)
    }

    fun unpinSnoPost(snoId: String, postId: String, actorUserId: String): PostDto? = transaction {
        if (!SnoRepository.canManageSnoContent(actorUserId, snoId)) {
            throw AuthorizationException()
        }
        val current = Snos.selectAll().where { Snos.id eq snoId }.singleOrNull()?.get(Snos.pinnedPostId)
        if (current == postId) {
            val now = Instant.now()
            Snos.update({ Snos.id eq snoId }) {
                it[Snos.pinnedPostId] = null
                it[Snos.updatedAt] = now
            }
            Posts.update({ Posts.id eq postId }) {
                it[Posts.pinnedAt] = null
            }
            Posts.selectAll().where { Posts.id eq postId }.singleOrNull()?.let { row ->
                ActivityRepository.appendForPost("POST_UNPINNED", actorUserId, row, ACTIVITY_MANAGER)
            }
            AuditRepository.append(actorUserId, "POST_UNPINNED", "POST", postId, metadata = mapOf("sno_id" to snoId))
        }
        Posts.selectAll().where { Posts.id eq postId }.singleOrNull()?.toPostDto(actorUserId)
    }

    fun pinnedPostId(snoId: String): String? = transaction {
        Snos.selectAll().where { Snos.id eq snoId }.singleOrNull()?.get(Snos.pinnedPostId)
    }

    fun deleteComment(postId: String, commentId: String, actorUserId: String, expectedVersion: Int?): Boolean = transaction {
        val post = Posts.selectAll().where { Posts.id eq postId }.singleOrNull() ?: return@transaction false
        if (!canViewPost(post, actorUserId)) return@transaction false
        val comment = PostComments.selectAll()
            .where { (PostComments.id eq commentId) and (PostComments.postId eq postId) }
            .singleOrNull()
            ?: return@transaction false
        if (comment[PostComments.visibility] == VISIBILITY_DELETED) return@transaction false
        if (comment[PostComments.authorUserId] != actorUserId && !canModeratePost(post, actorUserId)) {
            throw ConflictException("Comment cannot be deleted")
        }
        requireExpectedVersion(
            entityType = "post_comment",
            entityId = commentId,
            expectedVersion = expectedVersion,
            actualVersion = comment[PostComments.version],
            updatedAt = comment[PostComments.updatedAt],
            updatedBy = null,
            fields = listOf("body", "visibility"),
        )
        val now = Instant.now()
        PostComments.update({ PostComments.id eq commentId }) {
            it[visibility] = VISIBILITY_DELETED
            it[version] = comment[PostComments.version] + 1
            it[updatedAt] = now
            it[deletedAt] = now
            it[deletedBy] = actorUserId
        }
        if (comment[PostComments.authorUserId] != actorUserId) {
            post[Posts.snoId]?.let { snoId ->
                AuditRepository.append(
                    actorUserId,
                    "POST_COMMENT_DELETED",
                    "POST_COMMENT",
                    commentId,
                    metadata = mapOf("sno_id" to snoId, "post_id" to postId),
                )
            }
        }
        true
    }

    fun findByUser(userId: String, viewerUserId: String, limit: Int = 30): List<PostDto> = transaction {
        Posts.selectAll()
            .where {
                (Posts.authorUserId eq userId) and
                    Posts.snoId.isNull() and
                    (Posts.visibility neq VISIBILITY_DELETED)
            }
            .orderBy(Posts.createdAt, SortOrder.DESC)
            .limit(limit)
            .filter { canViewPost(it, viewerUserId) }
            .map { it.toPostDto(viewerUserId) }
    }

    fun findBySno(snoId: String, viewerUserId: String, limit: Int = 30): List<PostDto> = transaction {
        Posts.selectAll()
            .where {
                (Posts.snoId eq snoId) and
                    (Posts.visibility neq VISIBILITY_DELETED)
            }
            .orderBy(Posts.createdAt, SortOrder.DESC)
            .limit(limit)
            .filter { canViewPost(it, viewerUserId) }
            .map { it.toPostDto(viewerUserId) }
    }

    fun update(id: String, actorUserId: String, request: UpdatePostRequest): PostDto? = transaction {
        val row = Posts.selectAll().where { Posts.id eq id }.singleOrNull() ?: return@transaction null
        if (!canEditPost(row, actorUserId)) throw ConflictException("Post cannot be edited")
        if (row[Posts.visibility] != VISIBILITY_VISIBLE) {
            throw ConflictException("Hidden or deleted post cannot be edited")
        }
        requireExpectedVersion(
            entityType = "post",
            entityId = id,
            expectedVersion = request.expectedVersion,
            actualVersion = row[Posts.version],
            updatedAt = row[Posts.updatedAt],
            updatedBy = row[Posts.updatedBy],
            fields = listOf("body", "media", "attached_event_id", "visibility"),
        )
        val oldMedia = findPostMediaDrafts(id)
        val oldAttachedEventId = row[Posts.attachedEventId]
        val body = request.body?.trim() ?: row[Posts.body]
        require(body.length <= 4000) { "Post body must be no more than 4000 characters" }
        val media = request.media?.let(::normalizePostMediaInputs) ?: oldMedia
        val attachedEventId = when {
            request.attachedEventId == null -> oldAttachedEventId
            request.attachedEventId.isBlank() -> null
            else -> request.attachedEventId.trim()
        }
        validateAttachedEventForScope(attachedEventId, row[Posts.snoId])
        if (row[Posts.repostOfPostId] != null) {
            require(media.isEmpty()) { "Repost cannot contain direct media" }
            require(attachedEventId == null) { "Repost cannot contain attached event" }
        }
        require(body.isNotBlank() || media.isNotEmpty() || attachedEventId != null || row[Posts.repostOfPostId] != null) {
            "Post must contain text, media, attached event, or repost"
        }
        if (request.media != null) {
            requireKnownPostMediaReferences(media)
        }

        val now = Instant.now()
        Posts.update({ Posts.id eq id }) {
            it[Posts.body] = body
            it[Posts.attachedEventId] = attachedEventId
            it[version] = row[Posts.version] + 1
            it[updatedAt] = now
            it[updatedBy] = actorUserId
        }
        if (request.media != null) {
            PostMedia.deleteWhere { PostMedia.postId eq id }
            media.forEach { item ->
                insertPostMedia(postId = id, media = item, now = now)
            }
        }
        val updated = Posts.selectAll().where { Posts.id eq id }.single()
        ActivityRepository.appendForPost("POST_UPDATED", actorUserId, updated, ACTIVITY_PUBLIC)
        FeedRepository.upsertPostFeedItems(updated, "POST_UPDATED")
        updated[Posts.snoId]?.let { snoId ->
            AuditRepository.append(actorUserId, "POST_UPDATED", "POST", id, metadata = mapOf("sno_id" to snoId))
        }
        updated.toPostDto(actorUserId)
    }

    fun softDelete(id: String, actorUserId: String, expectedVersion: Int?): Boolean = transaction {
        val row = Posts.selectAll().where { Posts.id eq id }.singleOrNull() ?: return@transaction false
        if (!canEditPost(row, actorUserId)) throw ConflictException("Post cannot be deleted")
        requireExpectedVersion("post", id, expectedVersion, row[Posts.version], row[Posts.updatedAt], row[Posts.updatedBy])
        val now = Instant.now()
        Posts.update({ Posts.id eq id }) {
            it[visibility] = VISIBILITY_DELETED
            it[deletedAt] = now
            it[deletedBy] = actorUserId
            it[pinnedAt] = null
            it[version] = row[Posts.version] + 1
            it[updatedAt] = now
            it[updatedBy] = actorUserId
        }
        row[Posts.snoId]?.let { snoId ->
            Snos.update({ (Snos.id eq snoId) and (Snos.pinnedPostId eq id) }) {
                it[Snos.pinnedPostId] = null
                it[Snos.updatedAt] = now
            }
        }
        FeedRepository.hideTarget("POST", id)
        ActivityRepository.appendForPost("POST_DELETED", actorUserId, row, ACTIVITY_PUBLIC)
        row[Posts.snoId]?.let { snoId ->
            AuditRepository.append(actorUserId, "POST_DELETED", "POST", id, metadata = mapOf("sno_id" to snoId))
        }
        true
    }

    fun hide(id: String, actorUserId: String, reason: String, expectedVersion: Int?): PostDto? = transaction {
        val row = Posts.selectAll().where { Posts.id eq id }.singleOrNull() ?: return@transaction null
        if (!canModeratePost(row, actorUserId)) throw ConflictException("Post cannot be moderated")
        requireExpectedVersion("post", id, expectedVersion, row[Posts.version], row[Posts.updatedAt], row[Posts.updatedBy])
        val now = Instant.now()
        Posts.update({ Posts.id eq id }) {
            it[visibility] = VISIBILITY_HIDDEN
            it[hiddenAt] = now
            it[hiddenBy] = actorUserId
            it[hiddenReason] = normalizeReason(reason)
            it[version] = row[Posts.version] + 1
            it[updatedAt] = now
            it[updatedBy] = actorUserId
        }
        FeedRepository.hideTarget("POST", id)
        NotificationRepository.createSystem(
            userId = row[Posts.authorUserId],
            type = "post_hidden",
            title = "Публикация скрыта",
            body = "Публикация скрыта модератором.",
            targetType = "POST",
            targetId = id,
            actorUserId = actorUserId,
            dedupeKey = "post_hidden:$id:${row[Posts.version] + 1}:${row[Posts.authorUserId]}",
        )
        ActivityRepository.appendForPost("POST_HIDDEN", actorUserId, row, ACTIVITY_MANAGER)
        AuditRepository.append(actorUserId, "POST_HIDDEN", "POST", id, metadata = mapOf("reason" to normalizeReason(reason)))
        Posts.selectAll().where { Posts.id eq id }.single().toPostDto(actorUserId)
    }

    fun restore(id: String, actorUserId: String, reason: String, expectedVersion: Int?): PostDto? = transaction {
        val row = Posts.selectAll().where { Posts.id eq id }.singleOrNull() ?: return@transaction null
        if (!canModeratePost(row, actorUserId)) throw ConflictException("Post cannot be restored")
        requireExpectedVersion("post", id, expectedVersion, row[Posts.version], row[Posts.updatedAt], row[Posts.updatedBy])
        val now = Instant.now()
        Posts.update({ Posts.id eq id }) {
            it[visibility] = VISIBILITY_VISIBLE
            it[hiddenAt] = null
            it[hiddenBy] = null
            it[hiddenReason] = null
            it[version] = row[Posts.version] + 1
            it[updatedAt] = now
            it[updatedBy] = actorUserId
        }
        val updated = Posts.selectAll().where { Posts.id eq id }.single()
        FeedRepository.upsertPostFeedItems(updated, "POST_RESTORED")
        NotificationRepository.createSystem(
            userId = row[Posts.authorUserId],
            type = "post_restored",
            title = "Публикация восстановлена",
            body = "Публикация снова доступна.",
            targetType = "POST",
            targetId = id,
            actorUserId = actorUserId,
            dedupeKey = "post_restored:$id:${updated[Posts.version]}:${row[Posts.authorUserId]}",
        )
        ActivityRepository.appendForPost("POST_RESTORED", actorUserId, updated, ACTIVITY_MANAGER)
        AuditRepository.append(actorUserId, "POST_RESTORED", "POST", id, metadata = mapOf("reason" to normalizeReason(reason)))
        updated.toPostDto(actorUserId)
    }

    fun canCreateSnoPost(userId: String, snoId: String): Boolean = SnoRepository.canManageSnoContent(userId, snoId)

    private fun createPostInternal(
        authorUserId: String,
        snoId: String?,
        request: CreatePostRequest,
        viewerUserId: String,
        repostOfPostId: String? = null,
    ): PostDto {
        val draft = if (repostOfPostId == null) {
            requireValidPostDraft(request, snoId)
        } else {
            normalizeRepostDraftShape(request)
        }
        requireKnownPostMediaReferences(draft.media)
        val id = UUID.randomUUID().toString()
        val now = Instant.now()
        Posts.insert {
            it[Posts.id] = id
            it[Posts.authorUserId] = authorUserId
            it[Posts.snoId] = snoId
            it[Posts.body] = draft.body
            it[Posts.attachedEventId] = draft.attachedEventId
            it[Posts.repostOfPostId] = repostOfPostId
            it[createdAt] = now
            it[updatedAt] = now
            it[updatedBy] = authorUserId
        }
        draft.media.forEach { media ->
            insertPostMedia(postId = id, media = media, now = now)
        }
        val row = Posts.selectAll().where { Posts.id eq id }.single()
        ActivityRepository.appendForPost("POST_CREATED", authorUserId, row, ACTIVITY_PUBLIC)
        FeedRepository.upsertPostFeedItems(row, "POST_CREATED")
        snoId?.let {
            AuditRepository.append(authorUserId, "POST_CREATED", "POST", id, metadata = mapOf("sno_id" to it))
        }
        return row.toPostDto(viewerUserId)
    }

    private fun requireValidPostDraft(request: CreatePostRequest, snoId: String?): PostDraftShape {
        val draft = normalizePostDraftShape(request)
        validateAttachedEventForScope(draft.attachedEventId, snoId)
        return draft
    }
}

object FeedRepository {
    fun findForUser(userId: String, cursor: String?, limit: Int): CursorPageDto<FeedItemDto> = transaction {
        val pageSize = limit.coerceIn(1, 50)
        val cursorValue = decodeMixedFeedCursor(cursor)
        val seedDate = cursorValue?.seedDate ?: LocalDate.now(ZoneOffset.UTC).toString()
        val offset = cursorValue?.offset ?: 0
        val now = Instant.now()
        val candidateLimit = mixedFeedCandidateLimit(offset, pageSize)
        val signals = loadMixedFeedSignals(userId)
        val candidates =
            loadPublicPostFeedCandidates(candidateLimit) +
                loadPublicEventFeedCandidates(candidateLimit, now)
        val ranked =
            antiClusterMixedFeedCandidates(
                rankMixedFeedCandidates(
                    candidates = candidates,
                    signals = signals,
                    viewerUserId = userId,
                    seedDate = seedDate,
                    now = now,
                ),
            )
        val page = ranked.drop(offset).take(pageSize)
        val hasMore = ranked.size > offset + pageSize
        CursorPageDto(
            items = page.mapNotNull { it.toFeedItemDto(userId) },
            nextCursor = if (hasMore) encodeMixedFeedCursor(offset + pageSize, seedDate) else null,
            hasMore = hasMore,
        )
    }

    fun upsertPostFeedItems(post: ResultRow, itemType: String) {
        if (!isPublicFeedItemType(itemType)) return
        val postId = post[Posts.id]
        val snoId = post[Posts.snoId]
        val recipients = if (snoId == null) setOf(post[Posts.authorUserId]) else audienceForSno(snoId)
        val summary = "Новая публикация"
        recipients.forEach { recipientId ->
            upsertFeedItem(
                recipientUserId = recipientId,
                itemType = itemType,
                sourceType = snoId?.let { "SNO" } ?: "USER",
                sourceId = snoId ?: post[Posts.authorUserId],
                targetType = "POST",
                targetId = postId,
                actorUserId = post[Posts.authorUserId],
                snoId = snoId,
                postId = postId,
                eventId = post[Posts.attachedEventId],
                summary = summary,
                rankTime = post[Posts.updatedAt],
                dedupeKey = "post:$postId:$itemType",
            )
        }
    }

    fun upsertEventFeedItems(event: ResultRow, itemType: String, actorUserId: String?, summary: String) {
        if (!isPublicFeedItemType(itemType)) return
        val eventId = event[Events.id]
        val snoId = event[Events.snoId]
        audienceForEvent(eventId, snoId).forEach { recipientId ->
            upsertFeedItem(
                recipientUserId = recipientId,
                itemType = itemType,
                sourceType = "SNO",
                sourceId = snoId,
                targetType = "EVENT",
                targetId = eventId,
                actorUserId = actorUserId,
                snoId = snoId,
                postId = null,
                eventId = eventId,
                summary = summary,
                rankTime = event[Events.updatedAt],
                dedupeKey = "event:$eventId:$itemType:${event[Events.version]}",
            )
        }
    }

    fun hideTarget(targetType: String, targetId: String) {
        FeedItems.update({
            (FeedItems.targetType eq targetType) and (FeedItems.targetId eq targetId)
        }) {
            it[visibility] = VISIBILITY_HIDDEN
        }
    }

    private fun upsertFeedItem(
        recipientUserId: String,
        itemType: String,
        sourceType: String,
        sourceId: String,
        targetType: String,
        targetId: String,
        actorUserId: String?,
        snoId: String?,
        postId: String?,
        eventId: String?,
        summary: String,
        rankTime: Instant,
        dedupeKey: String,
    ) {
        FeedItems.deleteWhere {
            (FeedItems.recipientUserId eq recipientUserId) and (FeedItems.dedupeKey eq dedupeKey)
        }
        val now = Instant.now()
        FeedItems.insert {
            it[id] = UUID.randomUUID().toString()
            it[FeedItems.recipientUserId] = recipientUserId
            it[FeedItems.itemType] = itemType
            it[FeedItems.sourceType] = sourceType
            it[FeedItems.sourceId] = sourceId
            it[FeedItems.targetType] = targetType
            it[FeedItems.targetId] = targetId
            it[FeedItems.actorUserId] = actorUserId
            it[FeedItems.snoId] = snoId
            it[FeedItems.postId] = postId
            it[FeedItems.eventId] = eventId
            it[FeedItems.summary] = summary
            it[createdAt] = now
            it[FeedItems.rankTime] = rankTime
            it[FeedItems.dedupeKey] = dedupeKey
        }
    }
}

internal data class MixedFeedCursor(
    val offset: Int,
    val seedDate: String,
)

internal data class MixedFeedSignals(
    val preferredSnoIds: Set<String> = emptySet(),
    val preferredCategories: Set<String> = emptySet(),
    val preferredTags: Set<String> = emptySet(),
)

internal data class MixedFeedCandidate(
    val id: String,
    val itemType: String,
    val sourceType: String,
    val sourceId: String,
    val targetType: String,
    val targetId: String,
    val actorUserId: String? = null,
    val snoId: String? = null,
    val postId: String? = null,
    val eventId: String? = null,
    val summary: String,
    val createdAt: Instant,
    val rankTime: Instant,
    val category: String? = null,
    val tags: Set<String> = emptySet(),
    val likesCount: Int = 0,
    val commentsCount: Int = 0,
    val registrationsCount: Int = 0,
    val startAt: Instant? = null,
    val endAt: Instant? = null,
)

private data class ScoredMixedFeedCandidate(
    val candidate: MixedFeedCandidate,
    val score: Double,
)

private data class EventTopicSignal(
    val category: String?,
    val tags: Set<String>,
)

private fun mixedFeedCandidateLimit(
    offset: Int,
    pageSize: Int,
): Int = ((offset + pageSize + 1) * 4).coerceIn(80, 320)

private fun loadPublicPostFeedCandidates(limit: Int): List<MixedFeedCandidate> {
    val rows =
        Posts.selectAll()
            .where { Posts.visibility eq VISIBILITY_VISIBLE }
            .orderBy(Posts.createdAt, SortOrder.DESC)
            .orderBy(Posts.id, SortOrder.DESC)
            .limit(limit)
            .toList()
    if (rows.isEmpty()) return emptyList()

    val postIds = rows.map { it[Posts.id] }
    val likesByPost = countPostLikes(postIds)
    val commentsByPost = countVisiblePostComments(postIds)
    val eventTopicById =
        loadEventTopicSignals(
            rows.mapNotNull { it[Posts.attachedEventId] }.distinct(),
        )

    return rows.map { row ->
        val postId = row[Posts.id]
        val attachedEvent = row[Posts.attachedEventId]?.let(eventTopicById::get)
        val snoId = row[Posts.snoId]
        MixedFeedCandidate(
            id = "post_$postId",
            itemType = "POST_CREATED",
            sourceType = if (snoId == null) "USER" else "SNO",
            sourceId = snoId ?: row[Posts.authorUserId],
            targetType = "POST",
            targetId = postId,
            actorUserId = row[Posts.authorUserId],
            snoId = snoId,
            postId = postId,
            eventId = row[Posts.attachedEventId],
            summary = "Публикация",
            createdAt = row[Posts.createdAt],
            rankTime = row[Posts.createdAt],
            category = attachedEvent?.category,
            tags = attachedEvent?.tags.orEmpty(),
            likesCount = likesByPost[postId] ?: 0,
            commentsCount = commentsByPost[postId] ?: 0,
        )
    }
}

private fun loadPublicEventFeedCandidates(
    limit: Int,
    now: Instant,
): List<MixedFeedCandidate> {
    val rows =
        Events.selectAll()
            .where {
                (Events.visibility eq VISIBILITY_VISIBLE) and
                    (Events.approvalStatus neq EVENT_APPROVAL_REJECTED) and
                    (Events.isArchived eq false) and
                    (Events.eventType eq "OPEN") and
                    (Events.status neq "CANCELLED") and
                    (Events.endDateTime greaterEq now)
            }
            .orderBy(Events.startDateTime, SortOrder.ASC)
            .orderBy(Events.id, SortOrder.ASC)
            .limit(limit)
            .toList()
    if (rows.isEmpty()) return emptyList()

    val eventIds = rows.map { it[Events.id] }
    val registrationsByEvent = countActiveEventApplications(eventIds)

    return rows.map { row ->
        val eventId = row[Events.id]
        MixedFeedCandidate(
            id = "event_$eventId",
            itemType = "EVENT_CREATED",
            sourceType = "SNO",
            sourceId = row[Events.snoId],
            targetType = "EVENT",
            targetId = eventId,
            actorUserId = row[Events.organizerId],
            snoId = row[Events.snoId],
            eventId = eventId,
            summary = "Мероприятие",
            createdAt = row[Events.createdAt],
            rankTime = row[Events.startDateTime],
            category = row[Events.category],
            tags = decodeTags(row[Events.tags]).toSet(),
            registrationsCount = registrationsByEvent[eventId] ?: 0,
            startAt = row[Events.startDateTime],
            endAt = row[Events.endDateTime],
        )
    }
}

private fun loadMixedFeedSignals(userId: String): MixedFeedSignals {
    val preferredSnoIds = mutableSetOf<String>()
    val preferredCategories = mutableSetOf<String>()
    val preferredTags = mutableSetOf<String>()

    SnoMembers.selectAll()
        .where {
            (SnoMembers.userId eq userId) and
                (SnoMembers.status neq MEMBERSHIP_STATUS_REJECTED)
        }
        .forEach { row -> preferredSnoIds += row[SnoMembers.snoId] }

    SnoSubscriptions.selectAll()
        .where { SnoSubscriptions.userId eq userId }
        .forEach { row -> preferredSnoIds += row[SnoSubscriptions.snoId] }

    EventResponsibilities.selectAll()
        .where { EventResponsibilities.userId eq userId }
        .forEach { row -> preferredSnoIds += row[EventResponsibilities.snoId] }

    val historicalEventIds =
        EventApplications.selectAll()
            .where {
                (EventApplications.userId eq userId) and
                    (EventApplications.status neq "REJECTED")
            }
            .map { it[EventApplications.eventId] }
            .distinct()

    if (historicalEventIds.isNotEmpty()) {
        Events.selectAll()
            .where { Events.id inList historicalEventIds }
            .forEach { row ->
                preferredSnoIds += row[Events.snoId]
                row[Events.category]?.let { preferredCategories += it }
                preferredTags += decodeTags(row[Events.tags])
            }
    }

    return MixedFeedSignals(
        preferredSnoIds = preferredSnoIds,
        preferredCategories = preferredCategories,
        preferredTags = preferredTags,
    )
}

private fun countPostLikes(postIds: List<String>): Map<String, Int> {
    if (postIds.isEmpty()) return emptyMap()
    val counts = mutableMapOf<String, Int>()
    PostReactions.selectAll()
        .where {
            (PostReactions.postId inList postIds) and
                (PostReactions.type eq POST_REACTION_LIKE)
        }
        .forEach { row ->
            val postId = row[PostReactions.postId]
            counts[postId] = (counts[postId] ?: 0) + 1
        }
    return counts
}

private fun countVisiblePostComments(postIds: List<String>): Map<String, Int> {
    if (postIds.isEmpty()) return emptyMap()
    val counts = mutableMapOf<String, Int>()
    PostComments.selectAll()
        .where {
            (PostComments.postId inList postIds) and
                (PostComments.visibility eq VISIBILITY_VISIBLE)
        }
        .forEach { row ->
            val postId = row[PostComments.postId]
            counts[postId] = (counts[postId] ?: 0) + 1
        }
    return counts
}

private fun countActiveEventApplications(eventIds: List<String>): Map<String, Int> {
    if (eventIds.isEmpty()) return emptyMap()
    val counts = mutableMapOf<String, Int>()
    EventApplications.selectAll()
        .where {
            (EventApplications.eventId inList eventIds) and
                (EventApplications.status neq "REJECTED")
        }
        .forEach { row ->
            val eventId = row[EventApplications.eventId]
            counts[eventId] = (counts[eventId] ?: 0) + 1
        }
    return counts
}

private fun loadEventTopicSignals(eventIds: List<String>): Map<String, EventTopicSignal> {
    if (eventIds.isEmpty()) return emptyMap()
    return Events.selectAll()
        .where { Events.id inList eventIds }
        .associate { row ->
            row[Events.id] to
                EventTopicSignal(
                    category = row[Events.category],
                    tags = decodeTags(row[Events.tags]).toSet(),
                )
        }
}

internal fun rankMixedFeedCandidates(
    candidates: List<MixedFeedCandidate>,
    signals: MixedFeedSignals,
    viewerUserId: String,
    seedDate: String,
    now: Instant,
): List<MixedFeedCandidate> =
    candidates
        .map { candidate ->
            ScoredMixedFeedCandidate(
                candidate = candidate,
                score = mixedFeedScore(candidate, signals, viewerUserId, seedDate, now),
            )
        }
        .sortedWith(
            compareByDescending<ScoredMixedFeedCandidate> { it.score }
                .thenByDescending { it.candidate.rankTime }
                .thenBy { it.candidate.id },
        )
        .map { it.candidate }

internal fun antiClusterMixedFeedCandidates(
    candidates: List<MixedFeedCandidate>,
    maxSourceRun: Int = 2,
): List<MixedFeedCandidate> {
    if (candidates.size <= 2) return candidates
    val remaining = candidates.toMutableList()
    val result = mutableListOf<MixedFeedCandidate>()

    while (remaining.isNotEmpty()) {
        val last = result.lastOrNull()
        val currentSourceRun =
            if (last == null) {
                0
            } else {
                result.asReversed().takeWhile { it.sourceClusterKey() == last.sourceClusterKey() }.size
            }
        val preferredIndex = remaining.indexOfFirst { candidate ->
            val sourceAllowed = last == null ||
                candidate.sourceClusterKey() != last.sourceClusterKey() ||
                currentSourceRun < maxSourceRun
            val typeAlternates = last == null || candidate.targetType != last.targetType
            sourceAllowed && typeAlternates
        }
        val sourceSafeIndex =
            if (preferredIndex >= 0) {
                preferredIndex
            } else {
                remaining.indexOfFirst { candidate ->
                    last == null ||
                        candidate.sourceClusterKey() != last.sourceClusterKey() ||
                        currentSourceRun < maxSourceRun
                }
            }
        val index = if (sourceSafeIndex >= 0) sourceSafeIndex else 0
        result += remaining.removeAt(index)
    }

    return result
}

private fun mixedFeedScore(
    candidate: MixedFeedCandidate,
    signals: MixedFeedSignals,
    viewerUserId: String,
    seedDate: String,
    now: Instant,
): Double {
    val recencyScore =
        if (candidate.targetType == "EVENT") {
            eventTimingScore(candidate.startAt ?: candidate.rankTime, now)
        } else {
            postRecencyScore(candidate.createdAt, now)
        }
    val engagementScore =
        if (candidate.targetType == "EVENT") {
            normalizedEngagement(candidate.registrationsCount)
        } else {
            normalizedEngagement(candidate.likesCount + candidate.commentsCount)
        }
    val topicScore = topicAffinityScore(candidate, signals)
    val eventRelevanceScore =
        if (candidate.targetType == "EVENT") {
            eventTimingScore(candidate.startAt ?: candidate.rankTime, now)
        } else {
            0.5
        }
    val randomScore = deterministicFeedRandomScore(viewerUserId, candidate.id, seedDate)
    return 0.25 * recencyScore +
        0.25 * engagementScore +
        0.20 * topicScore +
        0.15 * eventRelevanceScore +
        0.15 * randomScore
}

private fun postRecencyScore(createdAt: Instant, now: Instant): Double {
    val ageHours = Duration.between(createdAt, now).toHours().coerceAtLeast(0).toDouble()
    return (1.0 / (1.0 + ageHours / 72.0)).coerceIn(0.0, 1.0)
}

private fun eventTimingScore(startAt: Instant, now: Instant): Double {
    val daysUntil = Duration.between(now, startAt).toHours().toDouble() / 24.0
    if (daysUntil < 0.0) return 0.0
    return (1.0 / (1.0 + daysUntil / 14.0)).coerceIn(0.0, 1.0)
}

private fun normalizedEngagement(count: Int): Double =
    (ln(1.0 + count.coerceAtLeast(0).toDouble()) / ln(50.0)).coerceIn(0.0, 1.0)

private fun topicAffinityScore(
    candidate: MixedFeedCandidate,
    signals: MixedFeedSignals,
): Double {
    val snoMatch = candidate.snoId != null && candidate.snoId in signals.preferredSnoIds
    val categoryMatch = candidate.category != null && candidate.category in signals.preferredCategories
    val tagMatch = candidate.tags.any { it in signals.preferredTags }
    return when {
        snoMatch -> 1.0
        categoryMatch -> 0.8
        tagMatch -> 0.7
        else -> 0.5
    }
}

internal fun deterministicFeedRandomScore(
    viewerUserId: String,
    itemId: String,
    seedDate: String,
): Double {
    val crc = CRC32()
    crc.update("$viewerUserId|$itemId|$seedDate".toByteArray())
    return crc.value.toDouble() / 0xffffffffL.toDouble()
}

private fun MixedFeedCandidate.sourceClusterKey(): String =
    snoId ?: actorUserId ?: sourceId

private fun MixedFeedCandidate.toFeedItemDto(viewerUserId: String): FeedItemDto? {
    val post = postId?.let { PostRepository.findById(it, viewerUserId) }
    val event = eventId?.let { EventRepository.findById(it, viewerUserId) }
    if (postId != null && post == null) return null
    if (eventId != null && event == null) return null
    val actor = actorUserId?.let { userId ->
        Users.selectAll().where { Users.id eq userId }.singleOrNull()
    }
    val sno = snoId?.let { id ->
        Snos.selectAll().where { Snos.id eq id }.singleOrNull()
    }
    return FeedItemDto(
        id = id,
        itemType = itemType,
        sourceType = sourceType,
        sourceId = sourceId,
        sourceName = if (sourceType == "SNO") sno?.get(Snos.fullName) else actor?.displayName(),
        targetType = targetType,
        targetId = targetId,
        actorUserId = actorUserId,
        actorName = actor?.displayName(),
        snoId = snoId,
        snoName = sno?.get(Snos.fullName),
        eventId = eventId,
        postId = postId,
        summary = summary,
        createdAt = createdAt.toString(),
        rankTime = rankTime.toString(),
        post = post,
        event = event,
    )
}

private fun encodeMixedFeedCursor(offset: Int, seedDate: String): String =
    Base64.getUrlEncoder().withoutPadding().encodeToString("mixed|$seedDate|$offset".toByteArray())

private fun decodeMixedFeedCursor(cursor: String?): MixedFeedCursor? {
    if (cursor.isNullOrBlank()) return null
    return runCatching {
        val decoded = String(Base64.getUrlDecoder().decode(cursor))
        val parts = decoded.split("|")
        if (parts.size == 3 && parts[0] == "mixed") {
            MixedFeedCursor(
                seedDate = parts[1],
                offset = parts[2].toInt().coerceAtLeast(0),
            )
        } else {
            null
        }
    }.getOrNull()
}

object WallRepository {
    fun findUserWall(userId: String, viewerUserId: String, cursor: String?, limit: Int): CursorPageDto<WallItemDto> =
        transaction {
            val sourceLimit = wallSourceLimit(limit)
            val posts = Posts.selectAll()
                .where {
                    (Posts.authorUserId eq userId) and
                        Posts.snoId.isNull() and
                        (Posts.visibility neq VISIBILITY_DELETED)
                }
                .orderBy(Posts.createdAt, SortOrder.DESC)
                .limit(sourceLimit)
                .filter { canViewPost(it, viewerUserId) }
                .map { it.toPostWallItem(viewerUserId) }

            val responsibleEventIds = EventResponsibilities.select(EventResponsibilities.eventId)
                .where { EventResponsibilities.userId eq userId }
                .map { it[EventResponsibilities.eventId] }

            val events = if (responsibleEventIds.isEmpty()) {
                emptyList()
            } else {
                Events.selectAll()
                    .where {
                        (Events.id inList responsibleEventIds) and
                            (Events.visibility neq VISIBILITY_DELETED)
                    }
                    .orderBy(Events.createdAt, SortOrder.DESC)
                    .limit(sourceLimit)
                    .filter { canViewEventOnWall(it, viewerUserId) }
                    .map { it.toEventWallItem(viewerUserId) }
            }

            pageWallItems(posts + events, cursor, limit, viewerUserId)
        }

    fun findSnoWall(snoId: String, viewerUserId: String, cursor: String?, limit: Int): CursorPageDto<WallItemDto> =
        transaction {
            val sourceLimit = wallSourceLimit(limit)
            val posts = Posts.selectAll()
                .where {
                    (Posts.snoId eq snoId) and
                        (Posts.visibility neq VISIBILITY_DELETED)
                }
                .orderBy(Posts.createdAt, SortOrder.DESC)
                .limit(sourceLimit)
                .filter { canViewPost(it, viewerUserId) }
                .map { it.toPostWallItem(viewerUserId) }

            val events = Events.selectAll()
                .where {
                    (Events.snoId eq snoId) and
                        (Events.visibility neq VISIBILITY_DELETED)
                }
                .orderBy(Events.createdAt, SortOrder.DESC)
                .limit(sourceLimit)
                .filter { canViewEventOnWall(it, viewerUserId) }
                .map { it.toEventWallItem(viewerUserId) }

            pageWallItems(posts + events, cursor, limit, viewerUserId)
        }
}

interface ActivityDataSource {
    fun find(scopeType: String, scopeId: String, viewerUserId: String, cursor: String?, limit: Int): CursorPageDto<ActivityEntryDto>
    fun findPostHistory(postId: String, viewerUserId: String, cursor: String?, limit: Int): CursorPageDto<ActivityEntryDto>
    fun findEventHistory(eventId: String, viewerUserId: String, cursor: String?, limit: Int): CursorPageDto<ActivityEntryDto>
}

object ActivityRepository : ActivityDataSource {
    fun appendForPost(type: String, actorUserId: String?, post: ResultRow, visibility: String) {
        val snoId = post[Posts.snoId]
        append(
            scopeType = snoId?.let { "SNO" } ?: "USER",
            scopeId = snoId ?: post[Posts.authorUserId],
            actorUserId = actorUserId,
            type = type,
            targetType = "POST",
            targetId = post[Posts.id],
            visibility = visibility,
            summary = when (type) {
                "POST_HIDDEN" -> "Публикация скрыта"
                "POST_RESTORED" -> "Публикация восстановлена"
                "POST_DELETED" -> "Публикация удалена"
                "POST_UPDATED" -> "Публикация обновлена"
                "POST_PINNED" -> "Публикация закреплена"
                "POST_UNPINNED" -> "Публикация откреплена"
                else -> "Опубликован пост"
            },
        )
    }

    fun appendForEvent(type: String, actorUserId: String?, event: ResultRow, visibility: String = ACTIVITY_PUBLIC) {
        append(
            scopeType = "EVENT",
            scopeId = event[Events.id],
            actorUserId = actorUserId,
            type = type,
            targetType = "EVENT",
            targetId = event[Events.id],
            visibility = visibility,
            summary = eventActivitySummary(type),
        )
        append(
            scopeType = "SNO",
            scopeId = event[Events.snoId],
            actorUserId = actorUserId,
            type = type,
            targetType = "EVENT",
            targetId = event[Events.id],
            visibility = visibility,
            summary = eventActivitySummary(type),
        )
    }

    override fun find(scopeType: String, scopeId: String, viewerUserId: String, cursor: String?, limit: Int): CursorPageDto<ActivityEntryDto> =
        transaction {
            val normalizedScope = scopeType.uppercase()
            val canSeeManager = when (normalizedScope) {
                "SNO" -> SnoRepository.canManageSnoContent(viewerUserId, scopeId)
                "EVENT" -> EventResponsibilityRepository.canEditEvent(viewerUserId, scopeId, globalRole = "")
                "USER" -> viewerUserId == scopeId
                else -> false
            }
            val cursorValue = decodeCursor(cursor)
            val base = (ActivityEntries.scopeType eq normalizedScope) and (ActivityEntries.scopeId eq scopeId)
            val visibility = if (canSeeManager) Op.TRUE else (ActivityEntries.visibility eq ACTIVITY_PUBLIC)
            val cursorCondition = cursorValue?.let { (time, id) ->
                (ActivityEntries.createdAt less time) or ((ActivityEntries.createdAt eq time) and (ActivityEntries.id less id))
            }
            val rows = ActivityEntries.selectAll()
                .where { cursorCondition?.let { base and visibility and it } ?: (base and visibility) }
                .orderBy(ActivityEntries.createdAt, SortOrder.DESC)
                .orderBy(ActivityEntries.id, SortOrder.DESC)
                .limit(limit + 1)
                .toList()
            val page = rows.take(limit)
            CursorPageDto(
                items = page.map { it.toActivityDto() },
                nextCursor = page.lastOrNull()
                    ?.takeIf { rows.size > limit }
                    ?.let { encodeCursor(it[ActivityEntries.createdAt], it[ActivityEntries.id]) },
                hasMore = rows.size > limit,
            )
        }

    override fun findPostHistory(postId: String, viewerUserId: String, cursor: String?, limit: Int): CursorPageDto<ActivityEntryDto> =
        transaction {
            val post = Posts.selectAll().where { Posts.id eq postId }.singleOrNull()
                ?: throw NotFoundException("Post not found")
            if (!canEditPost(post, viewerUserId)) {
                throw AuthorizationException()
            }
            entityHistoryPage(
                baseCondition = (ActivityEntries.targetType eq "POST") and (ActivityEntries.targetId eq postId),
                cursor = cursor,
                limit = limit,
            )
        }

    override fun findEventHistory(eventId: String, viewerUserId: String, cursor: String?, limit: Int): CursorPageDto<ActivityEntryDto> =
        transaction {
            val event = Events.selectAll().where { Events.id eq eventId }.singleOrNull()
                ?: throw NotFoundException("Event not found")
            val canView = event[Events.organizerId] == viewerUserId ||
                EventResponsibilityRepository.canEditEvent(viewerUserId, eventId, globalRole = "")
            if (!canView) {
                throw AuthorizationException()
            }
            entityHistoryPage(
                baseCondition = (ActivityEntries.scopeType eq "EVENT") and (ActivityEntries.scopeId eq eventId),
                cursor = cursor,
                limit = limit,
            )
        }

    private fun append(
        scopeType: String,
        scopeId: String,
        actorUserId: String?,
        type: String,
        targetType: String,
        targetId: String,
        visibility: String,
        summary: String,
    ) {
        ActivityEntries.insert {
            it[id] = UUID.randomUUID().toString()
            it[ActivityEntries.scopeType] = scopeType
            it[ActivityEntries.scopeId] = scopeId
            it[ActivityEntries.actorUserId] = actorUserId
            it[ActivityEntries.type] = type
            it[ActivityEntries.targetType] = targetType
            it[ActivityEntries.targetId] = targetId
            it[ActivityEntries.visibility] = visibility
            it[payload] = encodeMap(mapOf("summary" to summary))
            it[createdAt] = Instant.now()
        }
    }

    private fun entityHistoryPage(
        baseCondition: Op<Boolean>,
        cursor: String?,
        limit: Int,
    ): CursorPageDto<ActivityEntryDto> {
        val pageSize = limit.coerceIn(1, 50)
        val cursorValue = decodeCursor(cursor)
        val cursorCondition = cursorValue?.let { (time, id) ->
            (ActivityEntries.createdAt less time) or
                ((ActivityEntries.createdAt eq time) and (ActivityEntries.id less id))
        }
        val rows = ActivityEntries.selectAll()
            .where { cursorCondition?.let { baseCondition and it } ?: baseCondition }
            .orderBy(ActivityEntries.createdAt, SortOrder.DESC)
            .orderBy(ActivityEntries.id, SortOrder.DESC)
            .limit(pageSize + 1)
            .toList()
        val page = rows.take(pageSize)
        return CursorPageDto(
            items = page.map { it.toActivityDto() },
            nextCursor = page.lastOrNull()
                ?.takeIf { rows.size > pageSize }
                ?.let { encodeCursor(it[ActivityEntries.createdAt], it[ActivityEntries.id]) },
            hasMore = rows.size > pageSize,
        )
    }
}

object AuditRepository {
    fun append(
        actorUserId: String?,
        action: String,
        targetType: String,
        targetId: String,
        before: Map<String, String> = emptyMap(),
        after: Map<String, String> = emptyMap(),
        metadata: Map<String, String> = emptyMap(),
    ) {
        AuditEntries.insert {
            it[id] = UUID.randomUUID().toString()
            it[AuditEntries.actorUserId] = actorUserId
            it[AuditEntries.action] = action
            it[AuditEntries.targetType] = targetType
            it[AuditEntries.targetId] = targetId
            it[beforeJson] = encodeMap(before)
            it[afterJson] = encodeMap(after)
            it[metadataJson] = encodeMap(metadata)
            it[createdAt] = Instant.now()
        }
    }

    fun findForSno(snoId: String, cursor: String?, limit: Int): CursorPageDto<AuditEntryDto> {
        val pageSize = limit.coerceIn(1, 50)
        val cursorValue = decodeCursor(cursor)
        val baseCondition = (AuditEntries.targetType eq "SNO") and (AuditEntries.targetId eq snoId)
        val snoMetadataCondition = AuditEntries.metadataJson like "%\"sno_id\":\"$snoId\"%"
        val condition = baseCondition or snoMetadataCondition
        val cursorCondition = cursorValue?.let { (time, id) ->
            (AuditEntries.createdAt less time) or ((AuditEntries.createdAt eq time) and (AuditEntries.id less id))
        }
        val rows = AuditEntries.selectAll()
            .where { cursorCondition?.let { condition and it } ?: condition }
            .orderBy(AuditEntries.createdAt, SortOrder.DESC)
            .orderBy(AuditEntries.id, SortOrder.DESC)
            .limit(pageSize + 1)
            .toList()
        val page = rows.take(pageSize)
        return CursorPageDto(
            items = page.map { it.toAuditEntryDto() },
            nextCursor = page.lastOrNull()
                ?.takeIf { rows.size > pageSize }
                ?.let { encodeCursor(it[AuditEntries.createdAt], it[AuditEntries.id]) },
            hasMore = rows.size > pageSize,
        )
    }
}

object ModerationRepository {
    fun report(actorUserId: String, request: ModerationActionRequest, targetType: String, targetId: String): ModerationCaseDto =
        transaction {
            val target = resolveModerationTarget(targetType, targetId, actorUserId)
                ?: throw NotFoundException("Target not found")
            val reason = normalizeReason(request.reason)
            val now = Instant.now()
            val existing = ModerationCases.selectAll()
                .where {
                    (ModerationCases.targetType eq target.type) and
                        (ModerationCases.targetId eq target.id) and
                        (ModerationCases.status inList listOf("OPEN", "REVIEWING"))
                }
                .singleOrNull()
            val caseId = existing?.get(ModerationCases.id) ?: UUID.randomUUID().toString()
            if (existing == null) {
                ModerationCases.insert {
                    it[id] = caseId
                    it[ModerationCases.targetType] = target.type
                    it[ModerationCases.targetId] = target.id
                    it[scopeType] = target.scopeType
                    it[scopeId] = target.scopeId
                    it[status] = "OPEN"
                    it[ModerationCases.reason] = reason
                    it[createdBy] = actorUserId
                    it[createdAt] = now
                    it[updatedAt] = now
                }
            }
            addAction(caseId, actorUserId, "REPORT", reason, request.comment)
            AuditRepository.append(actorUserId, "REPORT_${target.type}", target.type, target.id, metadata = mapOf("reason" to reason))
            notifyScopeManagersAboutReport(
                caseId = caseId,
                reporterUserId = actorUserId,
                target = target,
                reason = reason,
            )
            findByIdInternal(caseId)!!
        }

    fun listCases(scopeType: String?, scopeId: String?, viewerUserId: String): List<ModerationCaseDto> = transaction {
        val normalizedScope = scopeType?.uppercase()
        if (normalizedScope != null && scopeId != null && !canModerateScope(viewerUserId, normalizedScope, scopeId)) {
            return@transaction emptyList()
        }
        val base = if (normalizedScope != null && scopeId != null) {
            (ModerationCases.scopeType eq normalizedScope) and (ModerationCases.scopeId eq scopeId)
        } else {
            Op.TRUE
        }
        ModerationCases.selectAll()
            .where { base }
            .orderBy(ModerationCases.updatedAt, SortOrder.DESC)
            .mapNotNull { row ->
                if (canModerateScope(viewerUserId, row[ModerationCases.scopeType], row[ModerationCases.scopeId])) {
                    findByIdInternal(row[ModerationCases.id])
                } else {
                    null
                }
            }
    }

    fun findCase(caseId: String, viewerUserId: String): ModerationCaseDto? = transaction {
        val row = ModerationCases.selectAll().where { ModerationCases.id eq caseId }.singleOrNull()
            ?: return@transaction null
        if (!canModerateScope(viewerUserId, row[ModerationCases.scopeType], row[ModerationCases.scopeId])) {
            throw AuthorizationException()
        }
        findByIdInternal(caseId)
    }

    fun hide(caseId: String, actorUserId: String, request: ModerationActionRequest): ModerationCaseDto? =
        transition(caseId, actorUserId, request, "HIDE", "RESOLVED_HIDDEN") { case ->
            when (case[ModerationCases.targetType]) {
                "POST" -> PostRepository.hide(case[ModerationCases.targetId], actorUserId, request.reason, null)
                "EVENT" -> EventRepository.hideFromWall(case[ModerationCases.targetId], actorUserId, request.reason, null)
                "CHAT_MESSAGE" -> ChatRepository.hideMessageForModeration(case[ModerationCases.targetId], actorUserId, request.reason)
            }
        }

    fun restore(caseId: String, actorUserId: String, request: ModerationActionRequest): ModerationCaseDto? =
        transition(caseId, actorUserId, request, "RESTORE", "RESOLVED_RESTORED") { case ->
            when (case[ModerationCases.targetType]) {
                "POST" -> PostRepository.restore(case[ModerationCases.targetId], actorUserId, request.reason, null)
                "EVENT" -> EventRepository.restoreToWall(case[ModerationCases.targetId], actorUserId, request.reason, null)
                "CHAT_MESSAGE" -> ChatRepository.restoreMessageForModeration(case[ModerationCases.targetId], actorUserId)
            }
        }

    fun closeNoAction(caseId: String, actorUserId: String, request: ModerationActionRequest): ModerationCaseDto? =
        transition(caseId, actorUserId, request, "CLOSE_NO_ACTION", "RESOLVED_NO_ACTION") { }

    private fun transition(
        caseId: String,
        actorUserId: String,
        request: ModerationActionRequest,
        action: String,
        nextStatus: String,
        sideEffect: (ResultRow) -> Unit,
    ): ModerationCaseDto? = transaction {
        val case = ModerationCases.selectAll().where { ModerationCases.id eq caseId }.singleOrNull()
            ?: return@transaction null
        if (!canModerateScope(actorUserId, case[ModerationCases.scopeType], case[ModerationCases.scopeId])) {
            throw ConflictException("Moderation action is not allowed")
        }
        requireExpectedVersion(
            "moderation_case",
            caseId,
            request.expectedVersion,
            case[ModerationCases.version],
            case[ModerationCases.updatedAt],
            case[ModerationCases.createdBy],
        )
        if (case[ModerationCases.status].startsWith("RESOLVED")) {
            throw ConflictException("Moderation case is already resolved")
        }
        sideEffect(case)
        val now = Instant.now()
        ModerationCases.update({ ModerationCases.id eq caseId }) {
            it[status] = nextStatus
            it[version] = case[ModerationCases.version] + 1
            it[updatedAt] = now
            it[closedAt] = now
        }
        addAction(caseId, actorUserId, action, request.reason, request.comment)
        AuditRepository.append(actorUserId, action, case[ModerationCases.targetType], case[ModerationCases.targetId])
        findByIdInternal(caseId)
    }

    private fun addAction(caseId: String, actorUserId: String, action: String, reason: String?, comment: String?) {
        ModerationActions.insert {
            it[id] = UUID.randomUUID().toString()
            it[ModerationActions.caseId] = caseId
            it[ModerationActions.actorUserId] = actorUserId
            it[actionType] = action
            it[ModerationActions.reason] = reason?.let(::normalizeReason)
            it[ModerationActions.comment] = comment?.trim()?.takeIf { value -> value.isNotBlank() }?.take(500)
            it[createdAt] = Instant.now()
        }
    }

    private fun notifyScopeManagersAboutReport(
        caseId: String,
        reporterUserId: String,
        target: ModerationTarget,
        reason: String,
    ) {
        if (target.scopeType != "SNO") return
        val title = when (target.type) {
            "POST" -> "Жалоба на публикацию СНО"
            "EVENT" -> "Жалоба на мероприятие СНО"
            "CHAT_MESSAGE" -> "Жалоба на сообщение в чате СНО"
            else -> "Новая жалоба"
        }
        SnoRepository.managerUserIds(target.scopeId).forEach { managerUserId ->
            if (managerUserId != reporterUserId) {
                NotificationRepository.createSystem(
                    userId = managerUserId,
                    type = "moderation_case",
                    title = title,
                    body = "Причина: $reason",
                    payload = mapOf(
                        "caseId" to caseId,
                        "scopeType" to target.scopeType,
                        "scopeId" to target.scopeId,
                        "targetType" to target.type,
                        "targetId" to target.id,
                    ),
                    targetType = "MODERATION_CASE",
                    targetId = caseId,
                    actorUserId = reporterUserId,
                    dedupeKey = "moderation_case:$caseId:$managerUserId",
                )
            }
        }
    }

    private fun findByIdInternal(caseId: String): ModerationCaseDto? {
        val row = ModerationCases.selectAll().where { ModerationCases.id eq caseId }.singleOrNull() ?: return null
        val actions = ModerationActions.selectAll()
            .where { ModerationActions.caseId eq caseId }
            .orderBy(ModerationActions.createdAt, SortOrder.ASC)
            .map { it.toModerationActionDto() }
        return row.toModerationCaseDto(actions)
    }
}

private data class WallSourceItem(
    val id: String,
    val itemType: String,
    val targetType: String,
    val targetId: String,
    val actorUserId: String?,
    val snoId: String?,
    val eventId: String?,
    val postId: String?,
    val summary: String,
    val createdAt: Instant,
    val rankTime: Instant,
    val isPinned: Boolean = false,
    val post: PostDto? = null,
    val event: EventDto? = null,
)

private fun wallSourceLimit(limit: Int): Int = (limit.coerceIn(1, 50) + 1) * 3

private fun pageWallItems(
    items: List<WallSourceItem>,
    cursor: String?,
    limit: Int,
    viewerUserId: String,
): CursorPageDto<WallItemDto> {
    val pageSize = limit.coerceIn(1, 50)
    val cursorValue = decodeCursor(cursor)
    val pageCandidates = items
        .asSequence()
        .filter { item -> isPublicWallItemType(item.itemType) }
        .filter { item ->
            cursorValue?.let { (time, id) ->
                item.rankTime < time || (item.rankTime == time && item.id < id)
            } ?: true
        }
        .sortedWith(
            compareByDescending<WallSourceItem> { cursorValue == null && it.isPinned }
                .thenByDescending { it.rankTime }
                .thenByDescending { it.id },
        )
        .take(pageSize + 1)
        .toList()
    val page = pageCandidates.take(pageSize)
    return CursorPageDto(
        items = page.map { it.toWallItemDto(viewerUserId) },
        nextCursor = page.lastOrNull()
            ?.takeIf { pageCandidates.size > pageSize }
            ?.let { encodeCursor(it.rankTime, it.id) },
        hasMore = pageCandidates.size > pageSize,
    )
}

private fun ResultRow.toPostWallItem(viewerUserId: String): WallSourceItem {
    val postId = this[Posts.id]
    val snoId = this[Posts.snoId]
    return WallSourceItem(
        id = "post:$postId",
        itemType = "POST",
        targetType = "POST",
        targetId = postId,
        actorUserId = this[Posts.authorUserId],
        snoId = snoId,
        eventId = this[Posts.attachedEventId],
        postId = postId,
        summary = "Публикация",
        createdAt = this[Posts.createdAt],
        rankTime = this[Posts.createdAt],
        isPinned = this[Posts.snoId]?.let { snoId ->
            Snos.selectAll().where { Snos.id eq snoId }.singleOrNull()?.get(Snos.pinnedPostId) == postId
        } == true,
        post = this.toPostDto(viewerUserId),
    )
}

private fun ResultRow.toEventWallItem(viewerUserId: String): WallSourceItem {
    val eventId = this[Events.id]
    return WallSourceItem(
        id = "event:$eventId",
        itemType = "EVENT",
        targetType = "EVENT",
        targetId = eventId,
        actorUserId = this[Events.organizerId],
        snoId = this[Events.snoId],
        eventId = eventId,
        postId = null,
        summary = "Мероприятие",
        createdAt = this[Events.createdAt],
        rankTime = this[Events.createdAt],
        event = this.toEventDto(viewerUserId),
    )
}

private fun WallSourceItem.toWallItemDto(viewerUserId: String): WallItemDto {
    val actor = actorUserId?.let { userId ->
        Users.selectAll().where { Users.id eq userId }.singleOrNull()
    }
    val sno = snoId?.let { value ->
        Snos.selectAll().where { Snos.id eq value }.singleOrNull()
    }
    return WallItemDto(
        id = id,
        itemType = itemType,
        targetType = targetType,
        targetId = targetId,
        actorUserId = actorUserId,
        actorName = actor?.displayName(),
        snoId = snoId,
        snoName = sno?.get(Snos.fullName),
        eventId = eventId,
        postId = postId,
        summary = summary,
        createdAt = createdAt.toString(),
        rankTime = rankTime.toString(),
        post = post,
        event = event,
        activity = null,
    )
}

private fun canViewEventOnWall(row: ResultRow, viewerUserId: String): Boolean {
    return when (row[Events.visibility]) {
        VISIBILITY_VISIBLE -> row[Events.deletedAt] == null
        VISIBILITY_HIDDEN -> SnoRepository.canManageSnoContent(viewerUserId, row[Events.snoId])
        else -> false
    }
}

private data class ModerationTarget(
    val type: String,
    val id: String,
    val scopeType: String,
    val scopeId: String,
)

private fun resolveModerationTarget(targetType: String, targetId: String, viewerUserId: String): ModerationTarget? {
    return when (targetType.uppercase()) {
        "POST" -> {
            val row = Posts.selectAll().where { Posts.id eq targetId }.singleOrNull() ?: return null
            if (!canViewPost(row, viewerUserId)) return null
            val snoId = row[Posts.snoId]
            ModerationTarget("POST", targetId, snoId?.let { "SNO" } ?: "USER", snoId ?: row[Posts.authorUserId])
        }
        "EVENT" -> {
            val row = Events.selectAll().where { Events.id eq targetId }.singleOrNull() ?: return null
            ModerationTarget("EVENT", targetId, "SNO", row[Events.snoId])
        }
        "CHAT_MESSAGE" -> {
            val target = ChatRepository.moderationScopeForMessage(targetId, viewerUserId) ?: return null
            ModerationTarget("CHAT_MESSAGE", target.messageId, "SNO", target.snoId)
        }
        else -> null
    }
}

private fun canModerateScope(userId: String, scopeType: String, scopeId: String): Boolean =
    when (scopeType.uppercase()) {
        "SNO" -> SnoRepository.canManageSnoContent(userId, scopeId)
        "USER" -> userId == scopeId
        "EVENT" -> {
            val event = Events.selectAll().where { Events.id eq scopeId }.singleOrNull()
            event != null && SnoRepository.canManageSnoContent(userId, event[Events.snoId])
        }
        else -> false
    }

private fun canViewPost(row: ResultRow, viewerUserId: String): Boolean {
    val visibility = row[Posts.visibility]
    if (visibility == VISIBILITY_VISIBLE) return true
    if (row[Posts.authorUserId] == viewerUserId) return true
    return row[Posts.snoId]?.let { SnoRepository.canManageSnoContent(viewerUserId, it) } ?: false
}

private fun canEditPost(row: ResultRow, userId: String): Boolean {
    val snoId = row[Posts.snoId]
    return if (snoId == null) {
        row[Posts.authorUserId] == userId
    } else {
        SnoRepository.canManageSnoContent(userId, snoId)
    }
}

private fun canModeratePost(row: ResultRow, userId: String): Boolean {
    val snoId = row[Posts.snoId]
    return if (snoId == null) {
        row[Posts.authorUserId] == userId
    } else {
        SnoRepository.canManageSnoContent(userId, snoId)
    }
}

private fun audienceForSno(snoId: String): Set<String> {
    val sno = Snos.selectAll().where { Snos.id eq snoId }.singleOrNull()
    val owner = sno?.get(Snos.headId)
    val members = SnoMembers.selectAll()
        .where {
            (SnoMembers.snoId eq snoId) and
                (SnoMembers.status.lowerCase() eq MEMBERSHIP_STATUS_APPROVED.lowercase())
        }
        .map { it[SnoMembers.userId] }
    return (members + listOfNotNull(owner)).toSet()
}

private fun audienceForEvent(eventId: String, snoId: String): Set<String> {
    val responsibles = EventResponsibilities.selectAll()
        .where { EventResponsibilities.eventId eq eventId }
        .map { it[EventResponsibilities.userId] }
    val registered = EventApplications.selectAll()
        .where {
            (EventApplications.eventId eq eventId) and
                (EventApplications.status neq "REJECTED")
        }
        .map { it[EventApplications.userId] }
    return (audienceForSno(snoId) + responsibles + registered).toSet()
}

private fun ResultRow.toPostDto(viewerUserId: String): PostDto {
    val authorUserId = this[Posts.authorUserId]
    val postId = this[Posts.id]
    val author = Users.selectAll().where { Users.id eq authorUserId }.singleOrNull()
    val sno = this[Posts.snoId]?.let { snoId ->
        Snos.selectAll().where { Snos.id eq snoId }.singleOrNull()
    }
    val isVisible = this[Posts.visibility] == VISIBILITY_VISIBLE
    val repostPreview = this[Posts.repostOfPostId]?.let { sourcePostId ->
        Posts.selectAll()
            .where { Posts.id eq sourcePostId }
            .singleOrNull()
            ?.takeIf { canViewPost(it, viewerUserId) }
            ?.toRepostedPostPreviewDto(viewerUserId)
    }
    return PostDto(
        id = postId,
        authorUserId = authorUserId,
        authorName = author?.displayName().orEmpty(),
        authorProfileImageUrl = author?.get(Users.profileImageUrl),
        snoId = this[Posts.snoId],
        snoName = sno?.get(Snos.fullName),
        snoProfileImageUrl = sno?.get(Snos.profileImageUrl),
        body = this[Posts.body].takeIf { body -> body.isNotBlank() },
        media = findPostMedia(postId),
        attachedEvent = this[Posts.attachedEventId]?.let { EventRepository.findById(it, viewerUserId) },
        reactionSummary = findPostReactionSummary(postId),
        viewerReaction = findViewerReaction(postId, viewerUserId),
        commentsCount = countPostComments(postId),
        commentsPreview = findPostCommentsPreview(postId, viewerUserId, this),
        repostsCount = countPostReposts(postId),
        repostOf = repostPreview,
        originalPost = repostPreview,
        visibility = this[Posts.visibility],
        version = this[Posts.version],
        pinnedAt = this[Posts.pinnedAt]?.toString(),
        createdAt = this[Posts.createdAt].toString(),
        updatedAt = this[Posts.updatedAt].toString(),
        canEdit = canEditPost(this, viewerUserId),
        canDelete = canEditPost(this, viewerUserId) && this[Posts.visibility] != VISIBILITY_DELETED,
        canHide = canModeratePost(this, viewerUserId) && isVisible,
        canRestore = canModeratePost(this, viewerUserId) && this[Posts.visibility] == VISIBILITY_HIDDEN,
        canComment = isVisible,
        canRepost = isVisible,
        canViewHistory = canEditPost(this, viewerUserId),
        isPinned = this[Posts.snoId]?.let { snoId -> sno?.get(Snos.pinnedPostId) == postId } == true,
        canPin = this[Posts.snoId]?.let { snoId -> SnoRepository.canManageSnoContent(viewerUserId, snoId) } == true && isVisible,
    )
}

private fun findPostMedia(postId: String): List<PostMediaDto> =
    PostMedia.selectAll()
        .where { PostMedia.postId eq postId }
        .orderBy(PostMedia.sortOrder, SortOrder.ASC)
        .map { it.toPostMediaDto() }

private fun ResultRow.toPostMediaDto(): PostMediaDto =
    PostMediaDto(
        id = this[PostMedia.id],
        url = this[PostMedia.url],
        mimeType = this[PostMedia.mimeType],
        sha256 = this[PostMedia.sha256],
        sizeBytes = this[PostMedia.sizeBytes],
        width = this[PostMedia.width],
        height = this[PostMedia.height],
        sortOrder = this[PostMedia.sortOrder],
    )

private fun ResultRow.toRepostedPostPreviewDto(viewerUserId: String): RepostedPostPreviewDto {
    val authorUserId = this[Posts.authorUserId]
    val author = Users.selectAll().where { Users.id eq authorUserId }.singleOrNull()
    val sno = this[Posts.snoId]?.let { snoId ->
        Snos.selectAll().where { Snos.id eq snoId }.singleOrNull()
    }
    return RepostedPostPreviewDto(
        id = this[Posts.id],
        authorUserId = authorUserId,
        authorName = author?.displayName().orEmpty(),
        authorProfileImageUrl = author?.get(Users.profileImageUrl),
        snoId = this[Posts.snoId],
        snoName = sno?.get(Snos.fullName),
        snoProfileImageUrl = sno?.get(Snos.profileImageUrl),
        body = this[Posts.body].takeIf { body -> body.isNotBlank() },
        media = findPostMedia(this[Posts.id]),
        attachedEvent = this[Posts.attachedEventId]?.let { EventRepository.findById(it, viewerUserId) },
        createdAt = this[Posts.createdAt].toString(),
        canViewHistory = canEditPost(this, viewerUserId),
    )
}

private fun findPostReactionSummary(postId: String): PostReactionSummaryDto =
    PostReactionSummaryDto(
        likesCount = PostReactions.selectAll()
            .where { (PostReactions.postId eq postId) and (PostReactions.type eq POST_REACTION_LIKE) }
            .count()
            .toInt(),
    )

private fun findViewerReaction(postId: String, viewerUserId: String): String? =
    PostReactions.selectAll()
        .where { (PostReactions.postId eq postId) and (PostReactions.userId eq viewerUserId) }
        .singleOrNull()
        ?.get(PostReactions.type)

private fun countPostComments(postId: String): Int =
    PostComments.selectAll()
        .where { (PostComments.postId eq postId) and (PostComments.visibility eq VISIBILITY_VISIBLE) }
        .count()
        .toInt()

private fun findPostCommentsPreview(postId: String, viewerUserId: String, post: ResultRow): List<PostCommentDto> =
    PostComments.selectAll()
        .where { (PostComments.postId eq postId) and (PostComments.visibility eq VISIBILITY_VISIBLE) }
        .orderBy(PostComments.createdAt, SortOrder.DESC)
        .orderBy(PostComments.id, SortOrder.DESC)
        .limit(3)
        .map { it.toPostCommentDto(viewerUserId, post) }
        .asReversed()

private fun findCommentReactionSummary(commentId: String): PostReactionSummaryDto =
    PostReactionSummaryDto(
        likesCount = PostCommentReactions.selectAll()
            .where { (PostCommentReactions.commentId eq commentId) and (PostCommentReactions.type eq POST_REACTION_LIKE) }
            .count()
            .toInt(),
    )

private fun findViewerCommentReaction(commentId: String, viewerUserId: String): String? =
    PostCommentReactions.selectAll()
        .where { (PostCommentReactions.commentId eq commentId) and (PostCommentReactions.userId eq viewerUserId) }
        .singleOrNull()
        ?.get(PostCommentReactions.type)

private fun countPostReposts(postId: String): Int =
    Posts.selectAll()
        .where { (Posts.repostOfPostId eq postId) and (Posts.visibility neq VISIBILITY_DELETED) }
        .count()
        .toInt()

private fun ResultRow.toPostCommentDto(viewerUserId: String, post: ResultRow): PostCommentDto {
    val authorUserId = this[PostComments.authorUserId]
    val author = Users.selectAll().where { Users.id eq authorUserId }.singleOrNull()
    return PostCommentDto(
        id = this[PostComments.id],
        postId = this[PostComments.postId],
        authorUserId = authorUserId,
        authorName = author?.displayName().orEmpty(),
        authorProfileImageUrl = author?.get(Users.profileImageUrl),
        body = this[PostComments.body],
        version = this[PostComments.version],
        createdAt = this[PostComments.createdAt].toString(),
        updatedAt = this[PostComments.updatedAt].toString(),
        reactionSummary = findCommentReactionSummary(this[PostComments.id]),
        viewerReaction = findViewerCommentReaction(this[PostComments.id], viewerUserId),
        canDelete = authorUserId == viewerUserId || canModeratePost(post, viewerUserId),
        canEdit = authorUserId == viewerUserId,
    )
}

private fun ResultRow.toReactionActorDto(): ReactionActorDto =
    ReactionActorDto(
        userId = this[Users.id],
        userName = this.displayName(),
        profileImageUrl = this[Users.profileImageUrl],
        type = this[PostReactions.type],
        createdAt = this[PostReactions.createdAt].toString(),
    )

private fun ResultRow.toFeedItemDto(viewerUserId: String): FeedItemDto {
    val post = this[FeedItems.postId]?.let { PostRepository.findById(it, viewerUserId) }
    val event = this[FeedItems.eventId]?.let { EventRepository.findById(it, viewerUserId) }
    val actor = this[FeedItems.actorUserId]?.let { userId ->
        Users.selectAll().where { Users.id eq userId }.singleOrNull()
    }
    val sno = this[FeedItems.snoId]?.let { snoId ->
        Snos.selectAll().where { Snos.id eq snoId }.singleOrNull()
    }
    return FeedItemDto(
        id = this[FeedItems.id],
        itemType = this[FeedItems.itemType],
        sourceType = this[FeedItems.sourceType],
        sourceId = this[FeedItems.sourceId],
        sourceName = if (this[FeedItems.sourceType] == "SNO") sno?.get(Snos.fullName) else actor?.displayName(),
        targetType = this[FeedItems.targetType],
        targetId = this[FeedItems.targetId],
        actorUserId = this[FeedItems.actorUserId],
        actorName = actor?.displayName(),
        snoId = this[FeedItems.snoId],
        snoName = sno?.get(Snos.fullName),
        eventId = this[FeedItems.eventId],
        postId = this[FeedItems.postId],
        summary = this[FeedItems.summary],
        createdAt = this[FeedItems.createdAt].toString(),
        rankTime = this[FeedItems.rankTime].toString(),
        post = post,
        event = event,
    )
}

private fun ResultRow.toActivityDto(): ActivityEntryDto {
    val actor = this[ActivityEntries.actorUserId]?.let { userId ->
        Users.selectAll().where { Users.id eq userId }.singleOrNull()
    }
    val payload = decodeMap(this[ActivityEntries.payload])
    return ActivityEntryDto(
        id = this[ActivityEntries.id],
        scopeType = this[ActivityEntries.scopeType],
        scopeId = this[ActivityEntries.scopeId],
        actorUserId = this[ActivityEntries.actorUserId],
        actorName = actor?.displayName(),
        type = this[ActivityEntries.type],
        targetType = this[ActivityEntries.targetType],
        targetId = this[ActivityEntries.targetId],
        summary = payload["summary"].orEmpty(),
        visibility = this[ActivityEntries.visibility],
        createdAt = this[ActivityEntries.createdAt].toString(),
    )
}

private fun ResultRow.toAuditEntryDto(): AuditEntryDto {
    val actor = this[AuditEntries.actorUserId]?.let { userId ->
        Users.selectAll().where { Users.id eq userId }.singleOrNull()
    }
    return AuditEntryDto(
        id = this[AuditEntries.id],
        actorUserId = this[AuditEntries.actorUserId],
        actorName = actor?.displayName(),
        action = this[AuditEntries.action],
        targetType = this[AuditEntries.targetType],
        targetId = this[AuditEntries.targetId],
        before = this[AuditEntries.beforeJson]?.let(::decodeMap).orEmpty(),
        after = this[AuditEntries.afterJson]?.let(::decodeMap).orEmpty(),
        metadata = decodeMap(this[AuditEntries.metadataJson]),
        createdAt = this[AuditEntries.createdAt].toString(),
    )
}

private fun ResultRow.toModerationCaseDto(actions: List<ModerationActionDto>) = ModerationCaseDto(
    id = this[ModerationCases.id],
    targetType = this[ModerationCases.targetType],
    targetId = this[ModerationCases.targetId],
    scopeType = this[ModerationCases.scopeType],
    scopeId = this[ModerationCases.scopeId],
    status = this[ModerationCases.status],
    reason = this[ModerationCases.reason],
    createdBy = this[ModerationCases.createdBy],
    version = this[ModerationCases.version],
    createdAt = this[ModerationCases.createdAt].toString(),
    updatedAt = this[ModerationCases.updatedAt].toString(),
    closedAt = this[ModerationCases.closedAt]?.toString(),
    actions = actions,
)

private fun ResultRow.toModerationActionDto(): ModerationActionDto {
    val actorUserId = this[ModerationActions.actorUserId]
    val actor = Users.selectAll().where { Users.id eq actorUserId }.singleOrNull()
    return ModerationActionDto(
        id = this[ModerationActions.id],
        caseId = this[ModerationActions.caseId],
        actorUserId = actorUserId,
        actorName = actor?.displayName(),
        actionType = this[ModerationActions.actionType],
        reason = this[ModerationActions.reason],
        comment = this[ModerationActions.comment],
        createdAt = this[ModerationActions.createdAt].toString(),
    )
}

private fun ResultRow.displayName(): String = "${this[Users.lastName]} ${this[Users.firstName]}".trim()

private fun requirePostBody(value: String) {
    require(value.trim().length in 1..4000) { "Post body must be 1..4000 characters" }
}

internal data class PostDraftShape(
    val body: String,
    val media: List<PostMediaDraft>,
    val attachedEventId: String?,
)

internal data class PostMediaDraft(
    val url: String,
    val mimeType: String,
    val sha256: String? = null,
    val sizeBytes: Long? = null,
    val width: Int? = null,
    val height: Int? = null,
    val sortOrder: Int,
)

internal fun normalizePostDraftShape(request: CreatePostRequest): PostDraftShape {
    val body = request.body?.trim().orEmpty()
    require(body.length <= 4000) { "Post body must be no more than 4000 characters" }

    val media = normalizePostMediaInputs(request.media) + normalizeLegacyPostMediaUrls(request.mediaUrls, request.media.size)
    require(media.size <= 10) { "Post can contain up to 10 images" }

    val attachedEventId = request.attachedEventId?.trim()?.takeIf { it.isNotBlank() }
    require(body.isNotBlank() || media.isNotEmpty() || attachedEventId != null) {
        "Post must contain text, media, or attached event"
    }

    return PostDraftShape(
        body = body,
        media = media,
        attachedEventId = attachedEventId,
    )
}

internal fun normalizeRepostDraftShape(request: CreatePostRequest): PostDraftShape {
    val body = request.body?.trim().orEmpty()
    require(body.length <= 4000) { "Post body must be no more than 4000 characters" }
    require(request.media.isEmpty()) { "Repost cannot contain direct media" }
    require(request.mediaUrls.isEmpty()) { "Repost cannot contain direct media" }
    require(request.attachedEventId.isNullOrBlank()) { "Repost cannot contain attached event" }
    return PostDraftShape(
        body = body,
        media = emptyList(),
        attachedEventId = null,
    )
}

private fun normalizePostMediaInputs(media: List<PostMediaInput>): List<PostMediaDraft> =
    media.mapIndexed { index, input ->
        val image = normalizeUploadedImageReference(input.url)
        input.sha256?.let { sha ->
            require(sha.matches(Regex("^[a-fA-F0-9]{64}$"))) { "Malformed media sha256" }
        }
        input.sizeBytes?.let { size ->
            require(size in 1..(10L * 1024L * 1024L)) { "Media file is too large" }
        }
        input.width?.let { width ->
            require(width in 1..2560) { "Media width is too large" }
        }
        input.height?.let { height ->
            require(height in 1..2560) { "Media height is too large" }
        }
        PostMediaDraft(
            url = image.url,
            mimeType = requireSupportedImageMimeType(
                input.mimeType?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
                    ?: image.mimeType,
            ),
            sha256 = input.sha256?.lowercase(),
            sizeBytes = input.sizeBytes,
            width = input.width,
            height = input.height,
            sortOrder = index,
        )
    }

private fun normalizeLegacyPostMediaUrls(mediaUrls: List<String>, offset: Int): List<PostMediaDraft> =
    mediaUrls.mapIndexed { index, rawUrl ->
        val image = normalizeUploadedImageReference(rawUrl)
        PostMediaDraft(
            url = image.url,
            mimeType = image.mimeType,
            sortOrder = offset + index,
        )
    }

private fun findPostMediaDrafts(postId: String): List<PostMediaDraft> =
    PostMedia.selectAll()
        .where { PostMedia.postId eq postId }
        .orderBy(PostMedia.sortOrder, SortOrder.ASC)
        .map {
            PostMediaDraft(
                url = it[PostMedia.url],
                mimeType = it[PostMedia.mimeType],
                sha256 = it[PostMedia.sha256],
                sizeBytes = it[PostMedia.sizeBytes],
                width = it[PostMedia.width],
                height = it[PostMedia.height],
                sortOrder = it[PostMedia.sortOrder],
            )
        }

private fun insertPostMedia(postId: String, media: PostMediaDraft, now: Instant) {
    PostMedia.insert {
        it[PostMedia.id] = UUID.randomUUID().toString()
        it[PostMedia.postId] = postId
        it[PostMedia.url] = media.url
        it[PostMedia.mimeType] = media.mimeType
        it[PostMedia.sha256] = media.sha256
        it[PostMedia.sizeBytes] = media.sizeBytes
        it[PostMedia.width] = media.width
        it[PostMedia.height] = media.height
        it[PostMedia.sortOrder] = media.sortOrder
        it[PostMedia.createdAt] = now
    }
}

private fun requireKnownPostMediaReferences(media: List<PostMediaDraft>) {
    media.forEach { UploadedImageRepository.requireKnownCanonicalPath(it.url) }
}

private fun validateAttachedEventForScope(attachedEventId: String?, snoId: String?) {
    attachedEventId?.let { eventId ->
        val event = Events.selectAll()
            .where { (Events.id eq eventId) and (Events.visibility neq VISIBILITY_DELETED) }
            .singleOrNull()
            ?: throw IllegalArgumentException("Attached event not found")
        if (snoId != null && event[Events.snoId] != snoId) {
            throw IllegalArgumentException("Attached event belongs to another SNO")
        }
    }
}

private fun requireRepostSourceVisible(sourcePostId: String, viewerUserId: String): ResultRow? {
    val source = Posts.selectAll().where { Posts.id eq sourcePostId }.singleOrNull() ?: return null
    if (!canViewPost(source, viewerUserId) || source[Posts.visibility] != VISIBILITY_VISIBLE) {
        throw ConflictException("Post cannot be reposted")
    }
    return source
}

internal fun requirePostReactionType(type: String): String {
    val normalized = type.trim().uppercase()
    require(normalized == POST_REACTION_LIKE) { "Unsupported reaction type" }
    return normalized
}

internal fun requirePostCommentBody(value: String): String {
    val normalized = value.trim()
    require(normalized.length in 1..1000) { "Comment body must be 1..1000 characters" }
    return normalized
}

private fun requireSupportedImageMimeType(mimeType: String): String {
    val normalized = mimeType.trim().lowercase()
    require(normalized in setOf("image/jpeg", "image/png", "image/webp", "image/gif")) {
        "Unsupported image type"
    }
    return normalized
}

private fun normalizeReason(value: String): String {
    val normalized = value.trim().uppercase().ifBlank { "OTHER" }
    return if (normalized in setOf("SPAM", "OFFENSIVE", "MISLEADING", "IRRELEVANT", "OTHER")) normalized else "OTHER"
}

internal fun requireExpectedVersion(
    entityType: String,
    entityId: String,
    expectedVersion: Int?,
    actualVersion: Int,
    updatedAt: Instant,
    updatedBy: String?,
    fields: List<String> = emptyList(),
) {
    if (expectedVersion == null || expectedVersion != actualVersion) {
        val updatedBySummary = updatedBy?.let { userId ->
            Users.selectAll().where { Users.id eq userId }.singleOrNull()?.let {
                UserSummaryDto(id = userId, name = it.displayName())
            }
        }
        throw VersionConflictException(
            entityType = entityType,
            entityId = entityId,
            expectedVersion = expectedVersion,
            actualVersion = actualVersion,
            serverUpdatedAt = updatedAt.toString(),
            serverUpdatedBy = updatedBySummary,
            conflictingFields = fields,
        )
    }
}

private fun eventActivitySummary(type: String): String = when (type) {
    "EVENT_CREATED" -> "Создано мероприятие"
    "EVENT_UPDATED" -> "Мероприятие обновлено"
    "EVENT_RESPONSIBLES_CHANGED" -> "Изменены ответственные"
    "EVENT_HIDDEN" -> "Мероприятие скрыто из ленты"
    "EVENT_RESTORED" -> "Мероприятие восстановлено в ленте"
    else -> "Активность мероприятия"
}

private val MapStringSerializer = MapSerializer(String.serializer(), String.serializer())
private val StringListSerializer = ListSerializer(String.serializer())

private fun encodeMap(value: Map<String, String>): String = Json.encodeToString(MapStringSerializer, value)

private fun decodeMap(value: String): Map<String, String> = runCatching {
    Json.decodeFromString(MapStringSerializer, value)
}.getOrDefault(emptyMap())

private fun decodeTags(value: String): List<String> = runCatching {
    Json.decodeFromString(StringListSerializer, value)
}.getOrDefault(emptyList())

private fun encodeCursor(time: Instant, id: String): String =
    Base64.getUrlEncoder().withoutPadding().encodeToString("${time.toEpochMilli()}|$id".toByteArray())

private fun decodeCursor(cursor: String?): Pair<Instant, String>? {
    if (cursor.isNullOrBlank()) return null
    return runCatching {
        val decoded = String(Base64.getUrlDecoder().decode(cursor))
        val parts = decoded.split("|", limit = 2)
        Instant.ofEpochMilli(parts[0].toLong()) to parts[1]
    }.getOrNull()
}
