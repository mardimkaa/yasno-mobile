package app.yasno.core.data.repository

import app.yasno.core.common.DispatcherProvider
import app.yasno.core.database.dao.EventDao
import app.yasno.core.database.mapper.toDomain
import app.yasno.core.database.mapper.toEntity
import app.yasno.core.domain.model.ApprovalStatus
import app.yasno.core.domain.model.Event
import app.yasno.core.domain.repository.EventFilters
import app.yasno.core.domain.repository.EventRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Offline-first EventRepository backed by Room.
 *
 * Read path: Room → Flow (instant, offline)
 * Write path: API call → on success → upsert to Room cache
 *
 * TODO: Wire up EventsApi for network sync when backend is ready.
 */
@Singleton
class EventRepositoryImpl @Inject constructor(
    private val eventDao: EventDao,
    private val dispatchers: DispatcherProvider,
) : EventRepository {

    override fun observeApprovedEvents(): Flow<List<Event>> =
        eventDao.observeApproved().map { entities ->
            entities.map { entity ->
                val tags = eventDao.getTagNames(entity.id)
                entity.toDomain(tags)
            }
        }

    override fun observeAllEvents(): Flow<List<Event>> =
        eventDao.observeAll().map { entities ->
            entities.map { entity ->
                val tags = eventDao.getTagNames(entity.id)
                entity.toDomain(tags)
            }
        }

    override fun observeEventsBySno(snoId: String): Flow<List<Event>> =
        eventDao.observeBySno(snoId).map { entities ->
            entities.map { entity ->
                val tags = eventDao.getTagNames(entity.id)
                entity.toDomain(tags)
            }
        }

    override suspend fun getById(eventId: String): Event? = withContext(dispatchers.io) {
        eventDao.getById(eventId)?.let { entity ->
            val tags = eventDao.getTagNames(entity.id)
            entity.toDomain(tags)
        }
    }

    override suspend fun create(event: Event): Result<String> = withContext(dispatchers.io) {
        runCatching {
            // TODO: Call EventsApi.createEvent() first, then cache
            eventDao.upsertWithTags(event.toEntity(), event.tags)
            event.id
        }
    }

    override suspend fun update(event: Event): Result<Unit> = withContext(dispatchers.io) {
        runCatching {
            // TODO: Call EventsApi.updateEvent() first, then cache
            eventDao.upsertWithTags(event.toEntity(), event.tags)
        }
    }

    override suspend fun updateApprovalStatus(
        eventId: String,
        status: ApprovalStatus,
    ): Result<Unit> = withContext(dispatchers.io) {
        runCatching {
            val existing = eventDao.getById(eventId)
                ?: throw IllegalStateException("Event not found: $eventId")
            val updated = existing.copy(
                approvalStatus = status.name.lowercase(),
                updatedAt = System.currentTimeMillis(),
            )
            eventDao.upsert(updated)
        }
    }

    override suspend fun search(
        query: String,
        filters: EventFilters?,
    ): List<Event> = withContext(dispatchers.io) {
        eventDao.search(
            query = query,
            status = filters?.let { /* map if needed */ null },
            isOnline = filters?.isOnline,
            snoId = null,
        ).map { entity ->
            val tags = eventDao.getTagNames(entity.id)
            entity.toDomain(tags)
        }
    }
}
