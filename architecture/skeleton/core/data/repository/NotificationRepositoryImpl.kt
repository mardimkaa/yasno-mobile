package app.yasno.core.data.repository

import app.yasno.core.common.DispatcherProvider
import app.yasno.core.database.dao.NotificationDao
import app.yasno.core.database.mapper.toDomain
import app.yasno.core.database.mapper.toEntity
import app.yasno.core.domain.model.Notification
import app.yasno.core.domain.repository.NotificationRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Offline-first NotificationRepository backed by Room.
 *
 * TODO: Wire up NotificationsApi for network sync when backend is ready.
 */
@Singleton
class NotificationRepositoryImpl @Inject constructor(
    private val notificationDao: NotificationDao,
    private val dispatchers: DispatcherProvider,
) : NotificationRepository {

    override fun observeByUser(userId: String): Flow<List<Notification>> =
        notificationDao.observeByUser(userId).map { entities ->
            entities.map { it.toDomain() }
        }

    override fun observeUnreadCount(userId: String): Flow<Int> =
        notificationDao.observeUnreadCount(userId)

    override suspend fun markAsRead(notificationId: String): Result<Unit> =
        withContext(dispatchers.io) {
            runCatching {
                notificationDao.markAsRead(notificationId)
            }
        }

    override suspend fun markAllAsRead(userId: String): Result<Unit> =
        withContext(dispatchers.io) {
            runCatching {
                notificationDao.markAllAsRead(userId)
            }
        }

    override suspend fun save(notification: Notification): Result<Unit> =
        withContext(dispatchers.io) {
            runCatching {
                notificationDao.upsert(notification.toEntity())
            }
        }

    override suspend fun deleteById(notificationId: String): Result<Unit> =
        withContext(dispatchers.io) {
            runCatching {
                notificationDao.deleteById(notificationId)
            }
        }
}
