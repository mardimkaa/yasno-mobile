package app.yasno.core.data.repository

import app.yasno.core.common.DispatcherProvider
import app.yasno.core.database.dao.EventApplicationDao
import app.yasno.core.database.entity.EventApplicationEntity
import app.yasno.core.database.mapper.toDomain
import app.yasno.core.domain.model.ApplicationStatus
import app.yasno.core.domain.model.EventApplication
import app.yasno.core.domain.repository.ApplicationRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Offline-first ApplicationRepository backed by Room.
 *
 * TODO: Wire up EventsApi for network sync.
 */
@Singleton
class ApplicationRepositoryImpl @Inject constructor(
    private val applicationDao: EventApplicationDao,
    private val dispatchers: DispatcherProvider,
) : ApplicationRepository {

    override fun observeByEvent(eventId: String): Flow<List<EventApplication>> =
        applicationDao.observeByEvent(eventId).map { list ->
            list.map { it.toDomain() }
        }

    override fun observeByUser(userId: String): Flow<List<EventApplication>> =
        applicationDao.observeByUser(userId).map { list ->
            list.map { it.toDomain() }
        }

    override fun observeAll(): Flow<List<EventApplication>> =
        applicationDao.observeAll().map { list ->
            list.map { it.toDomain() }
        }

    override suspend fun submit(eventId: String): Result<Unit> = withContext(dispatchers.io) {
        runCatching {
            // TODO: Call EventsApi.applyToEvent() first, then cache
            val application = EventApplicationEntity(
                id = UUID.randomUUID().toString(),
                userId = "", // TODO: inject current user ID
                eventId = eventId,
                status = "pending",
                createdAt = System.currentTimeMillis(),
            )
            applicationDao.upsert(application)
        }
    }

    override suspend fun updateStatus(
        applicationId: String,
        status: ApplicationStatus,
    ): Result<Unit> = withContext(dispatchers.io) {
        runCatching {
            // TODO: Call EventsApi.updateApplicationStatus() first
            val existing = applicationDao.getById(applicationId)
                ?: throw IllegalStateException("Application not found: $applicationId")
            val updated = existing.copy(
                status = status.name.lowercase(),
                updatedAt = System.currentTimeMillis(),
            )
            applicationDao.upsert(updated)
        }
    }
}
