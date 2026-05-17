package ru.yasno.api.repository

import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.less
import org.jetbrains.exposed.sql.transactions.transaction
import ru.yasno.api.model.*
import java.time.Instant
import java.util.*

interface NotificationDataSource {
    fun findByUser(
        userId: String,
        cursor: String? = null,
        limit: Int = 20,
        status: String = NOTIFICATION_STATUS_ALL,
    ): CursorPageDto<NotificationDto>

    fun markAsRead(id: String): Boolean
    fun markAllAsRead(userId: String): Boolean
    fun unreadCount(userId: String): Long
    fun deleteById(id: String): Boolean
    fun deleteAllByUser(userId: String): Boolean
    fun belongsToUser(id: String, userId: String): Boolean
}

object NotificationRepository : NotificationDataSource {

    override fun findByUser(
        userId: String,
        cursor: String?,
        limit: Int,
        status: String,
    ): CursorPageDto<NotificationDto> = transaction {
        val pageSize = limit.coerceIn(1, 50)
        val normalizedStatus = requireNotificationStatus(status)
        val cursorValue = decodeNotificationCursor(cursor)
        val statusCondition = when (normalizedStatus) {
            NOTIFICATION_STATUS_UNREAD -> Notifications.isRead eq false
            NOTIFICATION_STATUS_READ -> Notifications.isRead eq true
            else -> Op.TRUE
        }
        val baseCondition = (Notifications.userId eq userId) and statusCondition
        val cursorCondition = cursorValue?.let { (time, id) ->
            (Notifications.createdAt less time) or ((Notifications.createdAt eq time) and (Notifications.id less id))
        }
        val rows = Notifications.selectAll()
            .where { cursorCondition?.let { baseCondition and it } ?: baseCondition }
            .orderBy(Notifications.createdAt, SortOrder.DESC)
            .orderBy(Notifications.id, SortOrder.DESC)
            .limit(pageSize + 1)
            .toList()
        val page = rows.take(pageSize)
        CursorPageDto(
            items = page.map { it.toNotificationDto() },
            nextCursor = page.lastOrNull()
                ?.takeIf { rows.size > pageSize }
                ?.let { encodeNotificationCursor(it[Notifications.createdAt], it[Notifications.id]) },
            hasMore = rows.size > pageSize,
        )
    }

    override fun markAsRead(id: String): Boolean = transaction {
        val now = Instant.now()
        Notifications.update({ Notifications.id eq id }) {
            it[isRead] = true
            it[readAt] = now
        } > 0
    }

    override fun markAllAsRead(userId: String): Boolean = transaction {
        val now = Instant.now()
        Notifications.update({ (Notifications.userId eq userId) and (Notifications.isRead eq false) }) {
            it[isRead] = true
            it[readAt] = now
        } > 0
    }

    override fun unreadCount(userId: String): Long = transaction {
        Notifications.selectAll()
            .where { (Notifications.userId eq userId) and (Notifications.isRead eq false) }
            .count()
    }

    override fun deleteById(id: String): Boolean = transaction {
        Notifications.deleteWhere { Notifications.id eq id } > 0
    }

    override fun deleteAllByUser(userId: String): Boolean = transaction {
        Notifications.deleteWhere { Notifications.userId eq userId } > 0
    }

    override fun belongsToUser(id: String, userId: String): Boolean = transaction {
        Notifications.selectAll()
            .where { (Notifications.id eq id) and (Notifications.userId eq userId) }
            .count() > 0
    }

    fun create(userId: String, type: String, title: String, body: String? = null): NotificationDto = transaction {
        createSystem(userId, type, title, body)
    }

    fun createSystem(
        userId: String,
        type: String,
        title: String,
        body: String? = null,
        payload: Map<String, String> = emptyMap(),
        targetType: String? = null,
        targetId: String? = null,
        actorUserId: String? = null,
        dedupeKey: String? = null,
    ): NotificationDto = transaction {
        dedupeKey?.let { key ->
            Notifications.selectAll()
                .where { Notifications.dedupeKey eq key }
                .singleOrNull()
                ?.let { return@transaction it.toNotificationDto() }
        }
        val id = UUID.randomUUID().toString()
        val now = Instant.now()

        Notifications.insert {
            it[Notifications.id] = id
            it[Notifications.userId] = userId
            it[Notifications.type] = type
            it[Notifications.title] = title
            it[Notifications.body] = body
            it[Notifications.payload] = Json.encodeToString(PayloadSerializer, payload)
            it[Notifications.targetType] = targetType
            it[Notifications.targetId] = targetId
            it[Notifications.actorUserId] = actorUserId
            it[Notifications.dedupeKey] = dedupeKey
            it[createdAt] = now
        }

        NotificationDto(
            id = id,
            userId = userId,
            type = type,
            title = title,
            body = body,
            payload = payload,
            targetType = targetType,
            targetId = targetId,
            actorUserId = actorUserId,
            createdAt = now.toString(),
        )
    }
}

const val NOTIFICATION_STATUS_ALL = "all"
const val NOTIFICATION_STATUS_UNREAD = "unread"
const val NOTIFICATION_STATUS_READ = "read"

fun requireNotificationStatus(value: String?): String {
    val normalized = value?.trim()?.lowercase().takeUnless { it.isNullOrBlank() } ?: NOTIFICATION_STATUS_ALL
    require(normalized in setOf(NOTIFICATION_STATUS_ALL, NOTIFICATION_STATUS_UNREAD, NOTIFICATION_STATUS_READ)) {
        "Invalid notification status"
    }
    return normalized
}

private val PayloadSerializer = MapSerializer(
    String.serializer(),
    String.serializer(),
)

private fun ResultRow.toNotificationDto(): NotificationDto {
    val payloadJson = this[Notifications.payload]
    val payloadMap = try {
        Json.decodeFromString(PayloadSerializer, payloadJson)
    } catch (_: Exception) {
        emptyMap<String, String>()
    }

    return NotificationDto(
        id = this[Notifications.id],
        userId = this[Notifications.userId],
        type = this[Notifications.type],
        title = this[Notifications.title],
        body = this[Notifications.body],
        payload = payloadMap,
        isRead = this[Notifications.isRead],
        readAt = this[Notifications.readAt]?.toString(),
        targetType = this[Notifications.targetType],
        targetId = this[Notifications.targetId],
        actorUserId = this[Notifications.actorUserId],
        createdAt = this[Notifications.createdAt].toString(),
    )
}

private fun encodeNotificationCursor(time: Instant, id: String): String =
    Base64.getUrlEncoder().withoutPadding().encodeToString("${time.toEpochMilli()}|$id".toByteArray())

private fun decodeNotificationCursor(cursor: String?): Pair<Instant, String>? {
    if (cursor.isNullOrBlank()) return null
    return runCatching {
        val decoded = String(Base64.getUrlDecoder().decode(cursor))
        val parts = decoded.split("|", limit = 2)
        Instant.ofEpochMilli(parts[0].toLong()) to parts[1]
    }.getOrNull()
}
