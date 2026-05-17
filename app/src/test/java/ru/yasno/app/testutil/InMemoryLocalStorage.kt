package ru.yasno.app.testutil

import ru.yasno.app.data.local.EventCacheDao
import ru.yasno.app.data.local.EventCacheEntity
import ru.yasno.app.data.local.EventRegistrationDao
import ru.yasno.app.data.local.EventRegistrationEntity
import ru.yasno.app.data.local.EventReminderDao
import ru.yasno.app.data.local.EventReminderEntity
import ru.yasno.app.data.local.NotificationDao
import ru.yasno.app.data.local.NotificationEntity
import ru.yasno.app.data.local.SnoCacheDao
import ru.yasno.app.data.local.SnoCacheEntity
import ru.yasno.app.data.local.SnoMembershipDao
import ru.yasno.app.data.local.SnoMembershipEntity

class InMemoryEventCacheDao : EventCacheDao {
    private val items = linkedMapOf<String, EventCacheEntity>()

    override suspend fun getAll(): List<EventCacheEntity> = items.values.toList()

    override suspend fun getById(eventId: String): EventCacheEntity? = items[eventId]

    override suspend fun search(query: String): List<EventCacheEntity> =
        items.values.filter { entity ->
            val haystack =
                listOf(entity.title, entity.description, entity.snoName, entity.tags)
                    .joinToString(" ")
                    .lowercase()
            haystack.contains(query.lowercase())
        }

    override suspend fun upsertAll(events: List<EventCacheEntity>) {
        events.forEach { items[it.id] = it }
    }

    override suspend fun deleteById(eventId: String) {
        items.remove(eventId)
    }

    override suspend fun deleteAll() {
        items.clear()
    }
}

class InMemorySnoCacheDao : SnoCacheDao {
    private val items = linkedMapOf<String, SnoCacheEntity>()

    override suspend fun getAll(): List<SnoCacheEntity> = items.values.toList()

    override suspend fun getById(snoId: String): SnoCacheEntity? = items[snoId]

    override suspend fun upsertAll(snoList: List<SnoCacheEntity>) {
        snoList.forEach { items[it.id] = it }
    }

    override suspend fun deleteAll() {
        items.clear()
    }
}

class InMemoryEventRegistrationDao : EventRegistrationDao {
    private val items = linkedMapOf<Pair<String, String>, EventRegistrationEntity>()

    override suspend fun getAllForUser(userId: String): List<EventRegistrationEntity> = items.values.filter { it.userId == userId }

    override suspend fun upsert(entity: EventRegistrationEntity) {
        items[entity.userId to entity.eventId] = entity
    }

    override suspend fun upsertAll(entities: List<EventRegistrationEntity>) {
        entities.forEach { items[it.userId to it.eventId] = it }
    }

    override suspend fun delete(
        userId: String,
        eventId: String,
    ) {
        items.remove(userId to eventId)
    }

    override suspend fun deleteAllForUser(userId: String) {
        items.entries.removeIf { it.value.userId == userId }
    }
}

class InMemorySnoMembershipDao : SnoMembershipDao {
    private val items = linkedMapOf<Pair<String, String>, SnoMembershipEntity>()

    override suspend fun getAllForUser(userId: String): List<SnoMembershipEntity> = items.values.filter { it.userId == userId }

    override suspend fun upsert(entity: SnoMembershipEntity) {
        items[entity.userId to entity.snoId] = entity
    }

    override suspend fun upsertAll(entities: List<SnoMembershipEntity>) {
        entities.forEach { items[it.userId to it.snoId] = it }
    }

    override suspend fun delete(
        userId: String,
        snoId: String,
    ) {
        items.remove(userId to snoId)
    }

    override suspend fun deleteAllForUser(userId: String) {
        items.entries.removeIf { it.value.userId == userId }
    }
}

class InMemoryEventReminderDao : EventReminderDao {
    private val items = linkedMapOf<Pair<String, String>, EventReminderEntity>()

    override suspend fun getAllForUser(userId: String): List<EventReminderEntity> = items.values.filter { it.userId == userId }

    override suspend fun upsert(entity: EventReminderEntity) {
        items[entity.userId to entity.eventId] = entity
    }

    override suspend fun delete(
        userId: String,
        eventId: String,
    ) {
        items.remove(userId to eventId)
    }
}

class InMemoryNotificationDao : NotificationDao {
    private val items = linkedMapOf<Pair<String, String>, NotificationEntity>()

    override suspend fun getAllForUser(userId: String): List<NotificationEntity> =
        items.values
            .filter { it.userId == userId }
            .sortedByDescending { it.timestamp }

    override suspend fun getByIds(
        userId: String,
        ids: List<String>,
    ): List<NotificationEntity> = ids.mapNotNull { id -> items[userId to id] }

    override suspend fun getUnshownUnread(userId: String): List<NotificationEntity> =
        items.values
            .filter { it.userId == userId && !it.isRead && it.shownAt == null }
            .sortedByDescending { it.timestamp }

    override suspend fun upsert(entity: NotificationEntity) {
        items[entity.userId to entity.id] = entity
    }

    override suspend fun upsertAll(entities: List<NotificationEntity>) {
        entities.forEach { items[it.userId to it.id] = it }
    }

    override suspend fun markRead(
        userId: String,
        notificationId: String,
    ) {
        val key = userId to notificationId
        val current = items[key] ?: return
        items[key] = current.copy(isRead = true)
    }

    override suspend fun markAllRead(userId: String) {
        items.entries
            .filter { it.value.userId == userId }
            .forEach { (key, value) ->
                items[key] = value.copy(isRead = true)
            }
    }

    override suspend fun markShown(
        userId: String,
        notificationIds: List<String>,
        shownAt: Long,
    ) {
        notificationIds.forEach { id ->
            val key = userId to id
            val current = items[key] ?: return@forEach
            items[key] = current.copy(shownAt = shownAt)
        }
    }

    override suspend fun delete(
        userId: String,
        notificationId: String,
    ) {
        items.remove(userId to notificationId)
    }

    override suspend fun deleteAllForUser(userId: String) {
        items.entries.removeIf { it.value.userId == userId }
    }
}
