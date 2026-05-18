package ru.yasno.api.repository

import java.time.Instant
import java.util.Base64
import java.util.UUID
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.greater
import org.jetbrains.exposed.sql.SqlExpressionBuilder.inList
import org.jetbrains.exposed.sql.SqlExpressionBuilder.less
import org.jetbrains.exposed.sql.SqlExpressionBuilder.neq
import org.jetbrains.exposed.sql.transactions.transaction
import ru.yasno.api.model.ChatAttachmentDto
import ru.yasno.api.model.ChatEventDto
import ru.yasno.api.model.ChatEvents
import ru.yasno.api.model.ChatMessageAttachments
import ru.yasno.api.model.ChatMessageDto
import ru.yasno.api.model.ChatMessages
import ru.yasno.api.model.ChatReadStateDto
import ru.yasno.api.model.ChatReadStates
import ru.yasno.api.model.ChatSummaryDto
import ru.yasno.api.model.Chats
import ru.yasno.api.model.CursorPageDto
import ru.yasno.api.model.MarkChatReadRequest
import ru.yasno.api.model.SendChatMessageRequest
import ru.yasno.api.model.SnoMembers
import ru.yasno.api.model.Snos
import ru.yasno.api.model.UpdateChatMessageRequest
import ru.yasno.api.model.Users
import ru.yasno.api.plugins.AuthorizationException
import ru.yasno.api.plugins.ConflictException
import ru.yasno.api.plugins.NotFoundException
import ru.yasno.api.plugins.VersionConflictException

private const val CHAT_MESSAGE_MAX_LENGTH = 4000
private const val CHAT_PREVIEW_MAX_LENGTH = 120
private const val CHAT_CLIENT_MESSAGE_ID_MAX_LENGTH = 80
private const val CHAT_MAX_ATTACHMENTS = 5
internal const val CHAT_VISIBILITY_VISIBLE = "VISIBLE"
internal const val CHAT_VISIBILITY_HIDDEN = "HIDDEN"
internal const val CHAT_VISIBILITY_DELETED = "DELETED"
private const val CHAT_EVENT_CREATED = "MESSAGE_CREATED"
private const val CHAT_EVENT_UPDATED = "MESSAGE_UPDATED"
private const val CHAT_EVENT_DELETED = "MESSAGE_DELETED"
private const val CHAT_EVENT_READ = "READ"
internal const val CHAT_TYPE_SNO = "SNO"
internal const val CHAT_TYPE_DIRECT = "DIRECT"
internal const val CHAT_TYPE_SNO_CONTACT = "SNO_CONTACT"

interface ChatDataSource {
    fun findChats(userId: String): List<ChatSummaryDto>
    fun createDirectChat(userId: String, peerUserId: String): ChatSummaryDto =
        throw ConflictException("Direct chats are not supported")
    fun findMessages(userId: String, chatId: String, cursor: String?, limit: Int): CursorPageDto<ChatMessageDto>
    fun sendMessage(userId: String, chatId: String, request: SendChatMessageRequest): ChatMessageDto

    fun unreadCount(userId: String): Long = 0
    fun findEvents(userId: String, cursor: String?, limit: Int): CursorPageDto<ChatEventDto> = CursorPageDto(emptyList())
    fun readState(userId: String, chatId: String): ChatReadStateDto = ChatReadStateDto(chatId = chatId, userId = userId)
    fun markRead(userId: String, chatId: String, request: MarkChatReadRequest): ChatReadStateDto =
        ChatReadStateDto(chatId = chatId, userId = userId)
    fun updateMessage(userId: String, chatId: String, messageId: String, request: UpdateChatMessageRequest): ChatMessageDto =
        throw NotFoundException("Message not found")
    fun deleteMessage(userId: String, chatId: String, messageId: String, expectedVersion: Int?): Boolean = false
}

object ChatRepository : ChatDataSource {
    override fun findChats(userId: String): List<ChatSummaryDto> = transaction {
        accessibleChatRows(userId)
            .map { chat -> chat.toChatSummaryProjection(userId) }
            .sortedWith(compareByDescending<ChatSummaryProjection> { it.sortTime }.thenBy { it.summary.title })
            .map { it.summary }
    }

    override fun createDirectChat(userId: String, peerUserId: String): ChatSummaryDto = transaction {
        val normalizedPeerId = peerUserId.trim()
        require(normalizedPeerId.isNotBlank()) { "Peer user is required" }
        require(normalizedPeerId != userId) { "Нельзя написать самому себе" }

        Users.selectAll()
            .where { Users.id eq normalizedPeerId }
            .singleOrNull()
            ?: throw NotFoundException("User not found")

        val (userAId, userBId) = canonicalDirectPair(userId, normalizedPeerId)
        ensureDirectChat(userAId, userBId).toChatSummaryProjection(userId).summary
    }

    override fun findMessages(
        userId: String,
        chatId: String,
        cursor: String?,
        limit: Int,
    ): CursorPageDto<ChatMessageDto> = transaction {
        requireChatAccess(userId, chatId)
        val pageSize = limit.coerceIn(1, 50)
        val cursorValue = decodeCursor(cursor)
        val baseCondition = ChatMessages.chatId eq chatId
        val cursorCondition = cursorValue?.let { (time, id) ->
            (ChatMessages.createdAt less time) or ((ChatMessages.createdAt eq time) and (ChatMessages.id less id))
        }
        val rows = (ChatMessages innerJoin Users)
            .selectAll()
            .where { cursorCondition?.let { baseCondition and it } ?: baseCondition }
            .orderBy(ChatMessages.createdAt, SortOrder.DESC)
            .orderBy(ChatMessages.id, SortOrder.DESC)
            .limit(pageSize + 1)
            .toList()
        val page = rows.take(pageSize)

        CursorPageDto(
            items = page.map { it.toChatMessageDto(userId) },
            nextCursor = page.lastOrNull()
                ?.takeIf { rows.size > pageSize }
                ?.let { encodeCursor(it[ChatMessages.createdAt], it[ChatMessages.id]) },
            hasMore = rows.size > pageSize,
        )
    }

    override fun sendMessage(
        userId: String,
        chatId: String,
        request: SendChatMessageRequest,
    ): ChatMessageDto {
        val draft = requireValidChatMessageDraft(request)
        val result = transaction {
            val chat = requireChatAccess(userId, chatId)
            draft.clientMessageId?.let { clientMessageId ->
                findMessageByClientId(chatId, userId, clientMessageId)?.let { existing ->
                    return@transaction SendMessageResult(
                        message = existing.toChatMessageDto(userId),
                        recipientIds = emptySet(),
                    )
                }
            }
            draft.attachments.forEach { UploadedImageRepository.requireKnownCanonicalPath(it.url) }

            val now = Instant.now()
            val messageId = UUID.randomUUID().toString()
            ChatMessages.insert {
                it[id] = messageId
                it[ChatMessages.chatId] = chatId
                it[authorUserId] = userId
                it[body] = draft.body
                it[clientMessageId] = draft.clientMessageId
                it[version] = 1
                it[updatedAt] = now
                it[visibility] = CHAT_VISIBILITY_VISIBLE
                it[createdAt] = now
            }
            draft.attachments.forEach { attachment ->
                ChatMessageAttachments.insert {
                    it[id] = UUID.randomUUID().toString()
                    it[ChatMessageAttachments.messageId] = messageId
                    it[url] = attachment.url
                    it[mimeType] = attachment.mimeType
                    it[width] = null
                    it[height] = null
                    it[sortOrder] = attachment.sortOrder
                    it[createdAt] = now
                }
            }
            Chats.update({ Chats.id eq chatId }) {
                it[updatedAt] = now
            }
            upsertReadState(chatId, userId, messageId, now)
            appendChatEvent(
                chatId = chatId,
                type = CHAT_EVENT_CREATED,
                actorUserId = userId,
                messageId = messageId,
                payload = chatEventPayload(chat),
                now = now,
            )

            val row = joinedMessage(messageId) ?: throw NotFoundException("Message not found")
            SendMessageResult(
                message = row.toChatMessageDto(userId),
                recipientIds = participantIdsForChat(chat) - userId,
            )
        }

        result.recipientIds.forEach { recipientId ->
            NotificationRepository.createSystem(
                userId = recipientId,
                type = "chat_message",
                title = "Новое сообщение",
                body = result.message.body.takeIf { it.isNotBlank() } ?: "Изображение",
                payload = mapOf(
                    "chatId" to chatId,
                    "messageId" to result.message.id,
                ),
                targetType = "CHAT",
                targetId = chatId,
                actorUserId = userId,
                dedupeKey = "chat_message:${result.message.id}:$recipientId",
            )
        }
        return result.message
    }

    override fun unreadCount(userId: String): Long = transaction {
        accessibleChatRows(userId)
            .sumOf { chat -> unreadCountForChat(userId, chat[Chats.id], readStateRow(chat[Chats.id], userId)?.get(ChatReadStates.lastReadAt)).toLong() }
    }

    override fun findEvents(userId: String, cursor: String?, limit: Int): CursorPageDto<ChatEventDto> = transaction {
        val chatIds = accessibleChatRows(userId).map { it[Chats.id] }
        if (chatIds.isEmpty()) return@transaction CursorPageDto(emptyList())

        val pageSize = limit.coerceIn(1, 100)
        val cursorValue = decodeCursor(cursor)
        val baseCondition = ChatEvents.chatId inList chatIds
        val cursorCondition = cursorValue?.let { (time, id) ->
            (ChatEvents.createdAt greater time) or ((ChatEvents.createdAt eq time) and (ChatEvents.id greater id))
        }
        val rows = ChatEvents.selectAll()
            .where { cursorCondition?.let { baseCondition and it } ?: baseCondition }
            .orderBy(ChatEvents.createdAt, SortOrder.ASC)
            .orderBy(ChatEvents.id, SortOrder.ASC)
            .limit(pageSize + 1)
            .toList()
        val page = rows.take(pageSize)
        CursorPageDto(
            items = page.map { it.toChatEventDto(userId) },
            nextCursor = page.lastOrNull()?.let { encodeCursor(it[ChatEvents.createdAt], it[ChatEvents.id]) },
            hasMore = rows.size > pageSize,
        )
    }

    override fun readState(userId: String, chatId: String): ChatReadStateDto = transaction {
        requireChatAccess(userId, chatId)
        readStateRow(chatId, userId)?.toChatReadStateDto() ?: ChatReadStateDto(chatId = chatId, userId = userId)
    }

    override fun markRead(userId: String, chatId: String, request: MarkChatReadRequest): ChatReadStateDto = transaction {
        requireChatAccess(userId, chatId)
        val now = Instant.now()
        val target = request.lastMessageId
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?.let { messageId ->
                ChatMessages.selectAll()
                    .where { (ChatMessages.id eq messageId) and (ChatMessages.chatId eq chatId) }
                    .singleOrNull()
                    ?: throw NotFoundException("Message not found")
            }
            ?: latestMessageForChat(chatId)
        val lastReadMessageId = target?.get(ChatMessages.id)
        val lastReadAt = target?.get(ChatMessages.createdAt) ?: now
        upsertReadState(chatId, userId, lastReadMessageId, lastReadAt)
        appendChatEvent(
            chatId = chatId,
            type = CHAT_EVENT_READ,
            actorUserId = userId,
            messageId = lastReadMessageId,
            payload = lastReadMessageId?.let { mapOf("lastReadMessageId" to it) }.orEmpty(),
            now = now,
        )
        readStateRow(chatId, userId)?.toChatReadStateDto() ?: ChatReadStateDto(chatId = chatId, userId = userId)
    }

    override fun updateMessage(
        userId: String,
        chatId: String,
        messageId: String,
        request: UpdateChatMessageRequest,
    ): ChatMessageDto = transaction {
        requireChatAccess(userId, chatId)
        val row = ChatMessages.selectAll()
            .where { (ChatMessages.id eq messageId) and (ChatMessages.chatId eq chatId) }
            .singleOrNull()
            ?: throw NotFoundException("Message not found")
        if (row[ChatMessages.authorUserId] != userId) throw ConflictException("Message cannot be edited")
        if (row[ChatMessages.visibility] != CHAT_VISIBILITY_VISIBLE) throw ConflictException("Message cannot be edited")
        requireExpectedVersion("chat_message", messageId, request.expectedVersion, row[ChatMessages.version], row[ChatMessages.updatedAt] ?: row[ChatMessages.createdAt], row[ChatMessages.authorUserId])
        val body = normalizeChatMessageBody(request.body)
        val now = Instant.now()
        ChatMessages.update({ ChatMessages.id eq messageId }) {
            it[ChatMessages.body] = body
            it[version] = row[ChatMessages.version] + 1
            it[updatedAt] = now
        }
        appendChatEvent(chatId, CHAT_EVENT_UPDATED, userId, messageId, now = now)
        joinedMessage(messageId)?.toChatMessageDto(userId) ?: throw NotFoundException("Message not found")
    }

    override fun deleteMessage(userId: String, chatId: String, messageId: String, expectedVersion: Int?): Boolean = transaction {
        val chat = requireChatAccess(userId, chatId)
        val row = ChatMessages.selectAll()
            .where { (ChatMessages.id eq messageId) and (ChatMessages.chatId eq chatId) }
            .singleOrNull()
            ?: return@transaction false
        val canDelete = row[ChatMessages.authorUserId] == userId || canManageChat(userId, chat)
        if (!canDelete) throw ConflictException("Message cannot be deleted")
        if (row[ChatMessages.visibility] == CHAT_VISIBILITY_DELETED) return@transaction false
        requireExpectedVersion("chat_message", messageId, expectedVersion, row[ChatMessages.version], row[ChatMessages.updatedAt] ?: row[ChatMessages.createdAt], row[ChatMessages.authorUserId])
        val now = Instant.now()
        ChatMessages.update({ ChatMessages.id eq messageId }) {
            it[visibility] = CHAT_VISIBILITY_DELETED
            it[body] = ""
            it[version] = row[ChatMessages.version] + 1
            it[updatedAt] = now
            it[deletedAt] = now
            it[deletedBy] = userId
        }
        appendChatEvent(chatId, CHAT_EVENT_DELETED, userId, messageId, now = now)
        true
    }

    fun moderationScopeForMessage(messageId: String, viewerUserId: String): ChatModerationTarget? = transaction {
        val message = ChatMessages.selectAll().where { ChatMessages.id eq messageId }.singleOrNull() ?: return@transaction null
        val chat = Chats.selectAll().where { Chats.id eq message[ChatMessages.chatId] }.singleOrNull() ?: return@transaction null
        if (chat[Chats.type] != CHAT_TYPE_SNO) return@transaction null
        val snoId = chat[Chats.snoId] ?: return@transaction null
        if (!canAccessSno(viewerUserId, snoId)) return@transaction null
        ChatModerationTarget(messageId = messageId, snoId = snoId)
    }

    fun hideMessageForModeration(messageId: String, actorUserId: String, reason: String): ChatMessageDto? = transaction {
        val message = ChatMessages.selectAll().where { ChatMessages.id eq messageId }.singleOrNull() ?: return@transaction null
        val chat = requireChatAccess(actorUserId, message[ChatMessages.chatId])
        val snoId = chat[Chats.snoId] ?: throw ConflictException("Message cannot be moderated")
        if (chat[Chats.type] != CHAT_TYPE_SNO || !SnoRepository.canManageSnoContent(actorUserId, snoId)) {
            throw ConflictException("Message cannot be moderated")
        }
        val now = Instant.now()
        ChatMessages.update({ ChatMessages.id eq messageId }) {
            it[visibility] = CHAT_VISIBILITY_HIDDEN
            it[version] = message[ChatMessages.version] + 1
            it[updatedAt] = now
        }
        appendChatEvent(message[ChatMessages.chatId], CHAT_EVENT_UPDATED, actorUserId, messageId, mapOf("reason" to normalizeReason(reason)), now)
        joinedMessage(messageId)?.toChatMessageDto(actorUserId)
    }

    fun restoreMessageForModeration(messageId: String, actorUserId: String): ChatMessageDto? = transaction {
        val message = ChatMessages.selectAll().where { ChatMessages.id eq messageId }.singleOrNull() ?: return@transaction null
        val chat = requireChatAccess(actorUserId, message[ChatMessages.chatId])
        val snoId = chat[Chats.snoId] ?: throw ConflictException("Message cannot be moderated")
        if (chat[Chats.type] != CHAT_TYPE_SNO || !SnoRepository.canManageSnoContent(actorUserId, snoId)) {
            throw ConflictException("Message cannot be moderated")
        }
        val now = Instant.now()
        ChatMessages.update({ ChatMessages.id eq messageId }) {
            it[visibility] = CHAT_VISIBILITY_VISIBLE
            it[version] = message[ChatMessages.version] + 1
            it[updatedAt] = now
        }
        appendChatEvent(message[ChatMessages.chatId], CHAT_EVENT_UPDATED, actorUserId, messageId, now = now)
        joinedMessage(messageId)?.toChatMessageDto(actorUserId)
    }

    private fun requireChatAccess(userId: String, chatId: String): ResultRow {
        val chat = Chats.selectAll()
            .where { Chats.id eq chatId }
            .singleOrNull()
            ?: throw NotFoundException("Chat not found")
        if (!canAccessChat(userId, chat)) throw AuthorizationException()
        return chat
    }

    private fun accessibleChatRows(userId: String): List<ResultRow> =
        (accessibleSnoRows(userId).map(::ensureChatForSno) +
            accessibleDirectChatRows(userId) +
            accessibleSnoContactRows(userId))
            .distinctBy { it[Chats.id] }

    private fun accessibleSnoRows(userId: String): List<ResultRow> {
        val byId = linkedMapOf<String, ResultRow>()
        Snos.selectAll()
            .where { Snos.headId eq userId }
            .forEach { byId[it[Snos.id]] = it }

        (Snos innerJoin SnoMembers)
            .selectAll()
            .where {
                (SnoMembers.userId eq userId) and
                    (SnoMembers.status.lowerCase() eq MEMBERSHIP_STATUS_APPROVED.lowercase())
            }
            .forEach { byId[it[Snos.id]] = it }

        return byId.values.toList()
    }

    private fun ensureChatForSno(sno: ResultRow): ResultRow {
        val snoId = sno[Snos.id]
        Chats.selectAll()
            .where { (Chats.type eq CHAT_TYPE_SNO) and (Chats.snoId eq snoId) }
            .singleOrNull()
            ?.let { return it }

        val now = Instant.now()
        val chatId = UUID.randomUUID().toString()
        Chats.insert {
            it[id] = chatId
            it[Chats.type] = CHAT_TYPE_SNO
            it[Chats.snoId] = snoId
            it[title] = sno[Snos.fullName]
            it[createdAt] = now
            it[updatedAt] = now
        }
        return Chats.selectAll()
            .where { Chats.id eq chatId }
            .single()
    }

    private fun ensureDirectChat(userAId: String, userBId: String): ResultRow {
        Chats.selectAll()
            .where {
                (Chats.type eq CHAT_TYPE_DIRECT) and
                    (Chats.directUserAId eq userAId) and
                    (Chats.directUserBId eq userBId)
            }
            .singleOrNull()
            ?.let { return it }

        val now = Instant.now()
        val chatId = UUID.randomUUID().toString()
        Chats.insert {
            it[id] = chatId
            it[Chats.type] = CHAT_TYPE_DIRECT
            it[snoId] = null
            it[directUserAId] = userAId
            it[directUserBId] = userBId
            it[title] = ""
            it[createdAt] = now
            it[updatedAt] = now
        }
        return Chats.selectAll()
            .where { Chats.id eq chatId }
            .single()
    }

    private fun accessibleDirectChatRows(userId: String): List<ResultRow> =
        Chats.selectAll()
            .where {
                (Chats.type eq CHAT_TYPE_DIRECT) and
                    ((Chats.directUserAId eq userId) or (Chats.directUserBId eq userId))
            }
            .toList()

    private fun accessibleSnoContactRows(userId: String): List<ResultRow> {
        val ownContacts = Chats.selectAll()
            .where { (Chats.type eq CHAT_TYPE_SNO_CONTACT) and (Chats.contactUserId eq userId) }
            .toList()

        val adminSnoIds = managedSnoIds(userId)
        val adminContacts = if (adminSnoIds.isEmpty()) emptyList() else {
            Chats.selectAll()
                .where { (Chats.type eq CHAT_TYPE_SNO_CONTACT) and (Chats.snoId inList adminSnoIds) }
                .toList()
        }
        return (ownContacts + adminContacts).distinctBy { it[Chats.id] }
    }

    private fun managedSnoIds(userId: String): List<String> {
        val byHead = Snos.selectAll().where { Snos.headId eq userId }.map { it[Snos.id] }
        val byAdmin = SnoMembers.selectAll()
            .where {
                (SnoMembers.userId eq userId) and
                    (SnoMembers.status.lowerCase() eq MEMBERSHIP_STATUS_APPROVED.lowercase()) and
                    (SnoMembers.position.lowerCase() inList listOf("leader", "chairman", "admin", "deputy", "secretary"))
            }
            .map { it[SnoMembers.snoId] }
        return (byHead + byAdmin).distinct()
    }

    fun snoContactChatSummary(userId: String, snoId: String): ChatSummaryDto = transaction {
        val chat = ensureSnoContactChat(userId, snoId)
        chat.toChatSummaryProjection(userId).summary
    }

    fun ensureSnoContactChat(userId: String, snoId: String): ResultRow = transaction {
        val sno = Snos.selectAll().where { Snos.id eq snoId }.singleOrNull()
            ?: throw NotFoundException("СНО не найдено")

        Chats.selectAll()
            .where {
                (Chats.type eq CHAT_TYPE_SNO_CONTACT) and
                    (Chats.snoId eq snoId) and
                    (Chats.contactUserId eq userId)
            }
            .singleOrNull()
            ?.let { return@transaction it }

        val now = Instant.now()
        val chatId = UUID.randomUUID().toString()
        Chats.insert {
            it[id] = chatId
            it[Chats.type] = CHAT_TYPE_SNO_CONTACT
            it[Chats.snoId] = snoId
            it[contactUserId] = userId
            it[title] = sno[Snos.fullName]
            it[createdAt] = now
            it[updatedAt] = now
        }
        Chats.selectAll().where { Chats.id eq chatId }.single()
    }

    fun lastMessageForChat(chatId: String): ResultRow? =
        ChatMessages.selectAll()
            .where { (ChatMessages.chatId eq chatId) and (ChatMessages.visibility neq CHAT_VISIBILITY_DELETED) }
            .orderBy(ChatMessages.createdAt, SortOrder.DESC)
            .orderBy(ChatMessages.id, SortOrder.DESC)
            .limit(1)
            .singleOrNull()

    private fun latestMessageForChat(chatId: String): ResultRow? =
        ChatMessages.selectAll()
            .where { ChatMessages.chatId eq chatId }
            .orderBy(ChatMessages.createdAt, SortOrder.DESC)
            .orderBy(ChatMessages.id, SortOrder.DESC)
            .limit(1)
            .singleOrNull()

    private fun joinedMessage(messageId: String): ResultRow? =
        (ChatMessages innerJoin Users)
            .selectAll()
            .where { ChatMessages.id eq messageId }
            .singleOrNull()

    private fun findMessageByClientId(chatId: String, userId: String, clientMessageId: String): ResultRow? =
        (ChatMessages innerJoin Users)
            .selectAll()
            .where {
                (ChatMessages.chatId eq chatId) and
                    (ChatMessages.authorUserId eq userId) and
                    (ChatMessages.clientMessageId eq clientMessageId)
            }
            .singleOrNull()

    fun readStateRow(chatId: String, userId: String): ResultRow? =
        ChatReadStates.selectAll()
            .where { (ChatReadStates.chatId eq chatId) and (ChatReadStates.userId eq userId) }
            .singleOrNull()

    private fun upsertReadState(chatId: String, userId: String, lastReadMessageId: String?, lastReadAt: Instant) {
        val now = Instant.now()
        val exists = readStateRow(chatId, userId) != null
        if (exists) {
            ChatReadStates.update({ (ChatReadStates.chatId eq chatId) and (ChatReadStates.userId eq userId) }) {
                it[ChatReadStates.lastReadMessageId] = lastReadMessageId
                it[ChatReadStates.lastReadAt] = lastReadAt
                it[updatedAt] = now
            }
        } else {
            ChatReadStates.insert {
                it[ChatReadStates.chatId] = chatId
                it[ChatReadStates.userId] = userId
                it[ChatReadStates.lastReadMessageId] = lastReadMessageId
                it[ChatReadStates.lastReadAt] = lastReadAt
                it[updatedAt] = now
            }
        }
    }

    fun unreadCountForChat(userId: String, chatId: String, lastReadAt: Instant?): Int {
        val base = (ChatMessages.chatId eq chatId) and
            (ChatMessages.visibility eq CHAT_VISIBILITY_VISIBLE) and
            (ChatMessages.authorUserId neq userId)
        val condition = lastReadAt?.let { base and (ChatMessages.createdAt greater it) } ?: base
        return ChatMessages.selectAll()
            .where { condition }
            .count()
            .toInt()
    }

    private fun participantIdsForSno(snoId: String): Set<String> {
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

    fun participantIdsForChat(chat: ResultRow): Set<String> = when (chat[Chats.type]) {
        CHAT_TYPE_DIRECT -> setOfNotNull(chat[Chats.directUserAId], chat[Chats.directUserBId])
        CHAT_TYPE_SNO_CONTACT -> {
            val contactUser = chat[Chats.contactUserId]
            val snoId = chat[Chats.snoId]
            val adminIds = snoId?.let { id ->
                val sno = Snos.selectAll().where { Snos.id eq id }.singleOrNull()
                val head = sno?.get(Snos.headId)
                val admins = SnoMembers.selectAll()
                    .where {
                        (SnoMembers.snoId eq id) and
                            (SnoMembers.status.lowerCase() eq MEMBERSHIP_STATUS_APPROVED.lowercase()) and
                            (SnoMembers.position.lowerCase() inList listOf("leader", "chairman", "admin", "deputy", "secretary"))
                    }
                    .map { it[SnoMembers.userId] }
                (admins + listOfNotNull(head)).toSet()
            }.orEmpty()
            (adminIds + listOfNotNull(contactUser))
        }
        else -> chat[Chats.snoId]?.let(::participantIdsForSno).orEmpty()
    }

    private fun canAccessChat(userId: String, chat: ResultRow): Boolean = when (chat[Chats.type]) {
        CHAT_TYPE_DIRECT -> userId == chat[Chats.directUserAId] || userId == chat[Chats.directUserBId]
        CHAT_TYPE_SNO_CONTACT -> {
            val snoId = chat[Chats.snoId]
            userId == chat[Chats.contactUserId] ||
                (snoId != null && SnoRepository.canManageSnoContent(userId, snoId))
        }
        else -> chat[Chats.snoId]?.let { snoId -> canAccessSno(userId, snoId) } == true
    }

    fun canManageChat(userId: String, chat: ResultRow): Boolean = when (chat[Chats.type]) {
        CHAT_TYPE_DIRECT -> false
        CHAT_TYPE_SNO_CONTACT -> chat[Chats.snoId]?.let { snoId -> SnoRepository.canManageSnoContent(userId, snoId) } == true
        else -> chat[Chats.snoId]?.let { snoId -> SnoRepository.canManageSnoContent(userId, snoId) } == true
    }

    private fun canAccessSno(userId: String, snoId: String): Boolean {
        val sno = Snos.selectAll()
            .where { Snos.id eq snoId }
            .singleOrNull()
            ?: return false
        if (sno[Snos.headId] == userId) return true

        return SnoMembers.selectAll()
            .where {
                (SnoMembers.snoId eq snoId) and
                    (SnoMembers.userId eq userId) and
                    (SnoMembers.status.lowerCase() eq MEMBERSHIP_STATUS_APPROVED.lowercase())
            }
            .count() > 0
    }

    private fun appendChatEvent(
        chatId: String,
        type: String,
        actorUserId: String,
        messageId: String? = null,
        payload: Map<String, String> = emptyMap(),
        now: Instant = Instant.now(),
    ) {
        ChatEvents.insert {
            it[id] = UUID.randomUUID().toString()
            it[ChatEvents.chatId] = chatId
            it[ChatEvents.type] = type
            it[ChatEvents.actorUserId] = actorUserId
            it[ChatEvents.messageId] = messageId
            it[ChatEvents.payload] = encodePayload(payload)
            it[createdAt] = now
        }
    }
}

data class ChatModerationTarget(
    val messageId: String,
    val snoId: String,
)

internal fun normalizeChatMessageBody(raw: String?): String {
    val body = raw.orEmpty().trim()
    require(body.isNotBlank()) { "Message body is required" }
    require(body.length <= CHAT_MESSAGE_MAX_LENGTH) { "Message body is too long" }
    return body
}

private fun requireValidChatMessageDraft(request: SendChatMessageRequest): ChatMessageDraft {
    val body = request.body?.trim().orEmpty()
    require(body.length <= CHAT_MESSAGE_MAX_LENGTH) { "Message body is too long" }
        val attachments = request.attachmentUrls
            .mapIndexed { index, rawUrl ->
                val image = normalizeUploadedImageReference(rawUrl)
                ChatAttachmentDraft(
                    url = image.url,
                    mimeType = image.mimeType,
                    sortOrder = index,
                )
            }
    require(attachments.size <= CHAT_MAX_ATTACHMENTS) { "Message can contain up to 5 images" }
    require(body.isNotBlank() || attachments.isNotEmpty()) { "Message body or attachment is required" }
    val clientMessageId = request.clientMessageId
        ?.trim()
        ?.takeIf { it.isNotBlank() }
        ?.also { require(it.length <= CHAT_CLIENT_MESSAGE_ID_MAX_LENGTH) { "Client message ID is too long" } }
    return ChatMessageDraft(body = body, attachments = attachments, clientMessageId = clientMessageId)
}

private data class ChatMessageDraft(
    val body: String,
    val attachments: List<ChatAttachmentDraft>,
    val clientMessageId: String?,
)

private data class ChatAttachmentDraft(
    val url: String,
    val mimeType: String,
    val sortOrder: Int,
)

private data class SendMessageResult(
    val message: ChatMessageDto,
    val recipientIds: Set<String>,
)

private data class ChatSummaryProjection(
    val summary: ChatSummaryDto,
    val sortTime: Instant,
)

private data class ChatPeer(
    val userId: String,
    val name: String,
    val avatarUrl: String?,
)

private fun ResultRow.toChatMessageDto(viewerUserId: String): ChatMessageDto {
    val messageId = this[ChatMessages.id]
    val chatId = this[ChatMessages.chatId]
    val visibility = this[ChatMessages.visibility]
    val authorUserId = this[ChatMessages.authorUserId]
    val isMine = authorUserId == viewerUserId
    val chat = Chats.selectAll().where { Chats.id eq chatId }.singleOrNull()
    val canManage = chat?.let { ChatRepository.run { canManageChat(viewerUserId, it) } } ?: false
    val isVisible = visibility == CHAT_VISIBILITY_VISIBLE
    val createdAt = this[ChatMessages.createdAt]

    val authorName = resolveAuthorName(chat, authorUserId, this)

    return ChatMessageDto(
        id = messageId,
        chatId = chatId,
        authorUserId = authorUserId,
        authorName = authorName,
        body = this[ChatMessages.body].takeIf { isVisible || isMine || canManage }.orEmpty(),
        attachments = if (isVisible || isMine || canManage) findAttachments(messageId) else emptyList(),
        version = this[ChatMessages.version],
        createdAt = createdAt.toString(),
        updatedAt = (this[ChatMessages.updatedAt] ?: createdAt).toString(),
        visibility = visibility,
        deletedAt = this[ChatMessages.deletedAt]?.toString(),
        canEdit = isMine && isVisible,
        canDelete = (isMine || canManage) && visibility != CHAT_VISIBILITY_DELETED,
        canReport = !isMine && isVisible,
        readByCount = readByCount(chatId, createdAt),
        isMine = isMine,
    )
}

private fun resolveAuthorName(chat: ResultRow?, authorUserId: String, messageRow: ResultRow): String {
    if (chat != null && chat[Chats.type] == CHAT_TYPE_SNO_CONTACT) {
        val snoId = chat[Chats.snoId]
        val contactUserId = chat[Chats.contactUserId]
        if (snoId != null && authorUserId != contactUserId) {
            val sno = Snos.selectAll().where { Snos.id eq snoId }.singleOrNull()
            if (sno != null && SnoRepository.canManageSnoContent(authorUserId, snoId)) {
                return sno[Snos.fullName]
            }
        }
    }
    return "${messageRow[Users.lastName]} ${messageRow[Users.firstName]}".trim()
}

private fun ResultRow.toChatSummaryProjection(viewerUserId: String): ChatSummaryProjection {
    val chatId = this[Chats.id]
    val lastMessage = ChatRepository.run { lastMessageForChat(chatId) }
    val lastReadAt = ChatRepository.run { readStateRow(chatId, viewerUserId) }?.get(ChatReadStates.lastReadAt)
    val type = this[Chats.type]
    val snoId = this[Chats.snoId]
    val sno = snoId?.let { value ->
        Snos.selectAll().where { Snos.id eq value }.singleOrNull()
    }
    val snoName = sno?.get(Snos.fullName)
    val peer = when (type) {
        CHAT_TYPE_DIRECT -> ChatRepository.run { directPeerForViewer(this@toChatSummaryProjection, viewerUserId) }
        CHAT_TYPE_SNO_CONTACT -> {
            val contactUserId = this[Chats.contactUserId]
            if (contactUserId != null && contactUserId != viewerUserId) {
                val user = Users.selectAll().where { Users.id eq contactUserId }.singleOrNull()
                user?.let {
                    ChatPeer(
                        userId = contactUserId,
                        name = "${it[Users.lastName]} ${it[Users.firstName]}".trim(),
                        avatarUrl = it[Users.profileImageUrl],
                    )
                }
            } else null
        }
        else -> null
    }
    val title = when (type) {
        CHAT_TYPE_DIRECT -> peer?.name.orEmpty()
        CHAT_TYPE_SNO_CONTACT -> {
            val contactUserId = this[Chats.contactUserId]
            if (contactUserId == viewerUserId) {
                snoName ?: this[Chats.title]
            } else {
                val user = if (peer != null) peer.name else {
                    contactUserId?.let { id ->
                        val row = Users.selectAll().where { Users.id eq id }.singleOrNull()
                        row?.let { "${it[Users.lastName]} ${it[Users.firstName]}".trim() }
                    }.orEmpty()
                }
                user
            }
        }
        else -> snoName ?: this[Chats.title]
    }
    return ChatSummaryProjection(
        summary = ChatSummaryDto(
            id = chatId,
            chatType = type,
            snoId = snoId,
            snoName = snoName,
            title = title,
            peerUserId = peer?.userId,
            peerName = peer?.name,
            peerAvatarUrl = peer?.avatarUrl ?: sno?.get(Snos.profileImageUrl),
            lastMessagePreview = lastMessage?.toPreview(),
            lastMessageAt = lastMessage?.get(ChatMessages.createdAt)?.toString(),
            unreadCount = ChatRepository.run { unreadCountForChat(viewerUserId, chatId, lastReadAt) },
            lastReadAt = lastReadAt?.toString(),
            participantsCount = ChatRepository.run { participantIdsForChat(this@toChatSummaryProjection).size },
            canRead = true,
            canWrite = true,
        ),
        sortTime = lastMessage?.get(ChatMessages.createdAt) ?: this[Chats.updatedAt],
    )
}

private fun ResultRow.toChatEventDto(viewerUserId: String): ChatEventDto {
    val messageId = this[ChatEvents.messageId]
    return ChatEventDto(
        id = this[ChatEvents.id],
        chatId = this[ChatEvents.chatId],
        type = this[ChatEvents.type],
        actorUserId = this[ChatEvents.actorUserId],
        messageId = messageId,
        message = messageId?.let { ChatRepository.run { joinedMessageForEvent(it, viewerUserId) } },
        readState = if (this[ChatEvents.type] == CHAT_EVENT_READ) {
            ChatReadStateDto(
                chatId = this[ChatEvents.chatId],
                userId = this[ChatEvents.actorUserId],
                lastReadMessageId = messageId,
                lastReadAt = this[ChatEvents.createdAt].toString(),
            )
        } else {
            null
        },
        payload = decodePayload(this[ChatEvents.payload]),
        createdAt = this[ChatEvents.createdAt].toString(),
        cursor = encodeCursor(this[ChatEvents.createdAt], this[ChatEvents.id]),
    )
}

private fun ChatRepository.joinedMessageForEvent(messageId: String, viewerUserId: String): ChatMessageDto? =
    (ChatMessages innerJoin Users)
        .selectAll()
        .where { ChatMessages.id eq messageId }
        .singleOrNull()
        ?.toChatMessageDto(viewerUserId)

private fun ResultRow.toChatReadStateDto(): ChatReadStateDto =
    ChatReadStateDto(
        chatId = this[ChatReadStates.chatId],
        userId = this[ChatReadStates.userId],
        lastReadMessageId = this[ChatReadStates.lastReadMessageId],
        lastReadAt = this[ChatReadStates.lastReadAt]?.toString(),
    )

private fun ResultRow.toPreview(): String {
    if (this[ChatMessages.visibility] == CHAT_VISIBILITY_DELETED) return "Сообщение удалено"
    val body = this[ChatMessages.body]
    if (body.isNotBlank()) return body.toPreview()
    return if (findAttachments(this[ChatMessages.id]).isNotEmpty()) "Изображение" else ""
}

private fun findAttachments(messageId: String): List<ChatAttachmentDto> =
    ChatMessageAttachments.selectAll()
        .where { ChatMessageAttachments.messageId eq messageId }
        .orderBy(ChatMessageAttachments.sortOrder, SortOrder.ASC)
        .map {
            ChatAttachmentDto(
                id = it[ChatMessageAttachments.id],
                url = it[ChatMessageAttachments.url],
                mimeType = it[ChatMessageAttachments.mimeType],
                width = it[ChatMessageAttachments.width],
                height = it[ChatMessageAttachments.height],
                sortOrder = it[ChatMessageAttachments.sortOrder],
            )
        }

private fun readByCount(chatId: String, messageCreatedAt: Instant): Int =
    ChatReadStates.selectAll()
        .where {
            (ChatReadStates.chatId eq chatId) and
                (ChatReadStates.lastReadAt greater messageCreatedAt)
        }
        .count()
        .toInt()

private fun normalizeReason(value: String): String {
    val normalized = value.trim().uppercase().ifBlank { "OTHER" }
    return if (normalized in setOf("SPAM", "OFFENSIVE", "MISLEADING", "IRRELEVANT", "OTHER")) normalized else "OTHER"
}

private fun requireExpectedVersion(
    entityType: String,
    entityId: String,
    expectedVersion: Int?,
    actualVersion: Int,
    updatedAt: Instant,
    updatedBy: String?,
) {
    if (expectedVersion == null || expectedVersion != actualVersion) {
        throw VersionConflictException(
            entityType = entityType,
            entityId = entityId,
            expectedVersion = expectedVersion,
            actualVersion = actualVersion,
            serverUpdatedAt = updatedAt.toString(),
            conflictingFields = listOf("body", "visibility"),
        )
    }
}

private fun String.toPreview(): String =
    if (length <= CHAT_PREVIEW_MAX_LENGTH) this else take(CHAT_PREVIEW_MAX_LENGTH).trimEnd() + "..."

private val PayloadSerializer = MapSerializer(String.serializer(), String.serializer())

private fun encodePayload(value: Map<String, String>): String = Json.encodeToString(PayloadSerializer, value)

private fun decodePayload(value: String): Map<String, String> =
    runCatching { Json.decodeFromString(PayloadSerializer, value) }.getOrDefault(emptyMap())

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

private fun canonicalDirectPair(firstUserId: String, secondUserId: String): Pair<String, String> =
    if (firstUserId <= secondUserId) {
        firstUserId to secondUserId
    } else {
        secondUserId to firstUserId
    }

private fun chatEventPayload(chat: ResultRow): Map<String, String> = buildMap {
    put("chatType", chat[Chats.type])
    chat[Chats.snoId]?.let { put("snoId", it) }
}

private fun ChatRepository.directPeerForViewer(chat: ResultRow, viewerUserId: String): ChatPeer? {
    val peerUserId = when (viewerUserId) {
        chat[Chats.directUserAId] -> chat[Chats.directUserBId]
        chat[Chats.directUserBId] -> chat[Chats.directUserAId]
        else -> null
    } ?: return null
    val peer = Users.selectAll().where { Users.id eq peerUserId }.singleOrNull() ?: return null
    return ChatPeer(
        userId = peerUserId,
        name = "${peer[Users.lastName]} ${peer[Users.firstName]}".trim(),
        avatarUrl = peer[Users.profileImageUrl],
    )
}
