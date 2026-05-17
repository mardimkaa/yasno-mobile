package app.yasno.core.data.repository

import app.yasno.core.common.DispatcherProvider
import app.yasno.core.database.dao.SnoDao
import app.yasno.core.database.entity.SnoMembershipEntity
import app.yasno.core.database.mapper.toDomain
import app.yasno.core.domain.model.ApplicationStatus
import app.yasno.core.domain.model.Sno
import app.yasno.core.domain.repository.SnoRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Offline-first SnoRepository backed by Room.
 *
 * TODO: Wire up EventsApi (SNO endpoints) for network sync.
 */
@Singleton
class SnoRepositoryImpl @Inject constructor(
    private val snoDao: SnoDao,
    private val dispatchers: DispatcherProvider,
) : SnoRepository {

    override fun observeAll(): Flow<List<Sno>> =
        snoDao.observeAll().map { entities ->
            entities.map { entity ->
                val links = snoDao.getSocialLinks(entity.id)
                entity.toDomain(links)
            }
        }

    override suspend fun getById(snoId: String): Sno? = withContext(dispatchers.io) {
        snoDao.getById(snoId)?.let { entity ->
            val links = snoDao.getSocialLinks(entity.id)
            entity.toDomain(links)
        }
    }

    override suspend fun requestMembership(snoId: String): Result<Unit> = withContext(dispatchers.io) {
        runCatching {
            // TODO: Call EventsApi.requestMembership() first
            val membership = SnoMembershipEntity(
                id = UUID.randomUUID().toString(),
                snoId = snoId,
                userId = "", // TODO: inject current user ID
                status = "pending",
            )
            snoDao.upsertMembership(membership)
        }
    }

    override suspend fun updateMemberStatus(
        membershipId: String,
        status: ApplicationStatus,
    ): Result<Unit> = withContext(dispatchers.io) {
        runCatching {
            // TODO: Call EventsApi.updateMembershipStatus() first
            val existing = snoDao.getMembership(membershipId)
                ?: throw IllegalStateException("Membership not found: $membershipId")
            val updated = existing.copy(
                status = status.name.lowercase(),
                joinedAt = if (status == ApplicationStatus.APPROVED) System.currentTimeMillis() else existing.joinedAt,
                updatedAt = System.currentTimeMillis(),
            )
            snoDao.upsertMembership(updated)
        }
    }
}
