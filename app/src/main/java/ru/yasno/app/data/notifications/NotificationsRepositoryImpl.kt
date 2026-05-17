package ru.yasno.app.data.notifications

import retrofit2.HttpException
import retrofit2.Response
import ru.yasno.app.core.common.toReadableRepositoryError
import ru.yasno.app.data.local.NotificationDao
import ru.yasno.app.data.local.NotificationEntity
import ru.yasno.app.data.remote.YasnoApi
import ru.yasno.app.data.remote.toCursorPage
import ru.yasno.app.data.remote.toNotification
import ru.yasno.app.data.shared.SessionStateStore
import ru.yasno.app.domain.notifications.AppNotification
import ru.yasno.app.domain.notifications.NotificationStatusFilter
import ru.yasno.app.domain.notifications.NotificationsRepository
import ru.yasno.app.domain.social.CursorPage
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NotificationsRepositoryImpl
    @Inject
    constructor(
        private val notificationDao: NotificationDao,
        private val api: YasnoApi,
        private val sessionStateStore: SessionStateStore,
    ) : NotificationsRepository {
        override suspend fun getNotifications(
            cursor: String?,
            limit: Int,
            filter: NotificationStatusFilter,
        ): Result<CursorPage<AppNotification>> {
            sessionStateStore.ensureLoaded()
            val userId = sessionStateStore.currentUserIdOrAnonymous()
            val cached = readCachedNotifications(userId, filter)

            return runCatching {
                api.getNotifications(cursor = cursor, limit = limit, status = filter.queryValue)
                    .toCursorPage { it.toNotification() }
                    .also { page ->
                        val entities = page.items.map { it.toEntity(userId) }
                        if (cursor == null) {
                            notificationDao.replaceForUser(userId = userId, notifications = entities)
                        } else if (entities.isNotEmpty()) {
                            notificationDao.upsertAllPreservingShown(userId, entities)
                        }
                    }
            }.fold(
                onSuccess = { Result.success(it) },
                onFailure = { error ->
                    if (cursor == null && cached.isNotEmpty()) {
                        Result.success(CursorPage(cached, hasMore = false))
                    } else {
                        Result.failure(error.toReadableRepositoryError())
                    }
                },
            )
        }

        override suspend fun getUnreadCount(): Result<Long> {
            sessionStateStore.ensureLoaded()
            val userId = sessionStateStore.currentUserIdOrAnonymous()
            val cached = readCachedNotifications(userId, NotificationStatusFilter.ALL)
            return runCatching {
                api.getUnreadNotificationCount().count
            }.fold(
                onSuccess = { Result.success(it) },
                onFailure = { error ->
                    if (cached.isNotEmpty()) {
                        Result.success(cached.count { !it.isRead }.toLong())
                    } else {
                        Result.failure(error.toReadableRepositoryError())
                    }
                },
            )
        }

        override suspend fun markNotificationRead(id: String): Result<Unit> =
            runCatching {
                sessionStateStore.ensureLoaded()
                api.markNotificationRead(id).requireSuccessful()
                notificationDao.markRead(sessionStateStore.currentUserIdOrAnonymous(), id)
            }.fold(
                onSuccess = { Result.success(Unit) },
                onFailure = { Result.failure(it.toReadableRepositoryError()) },
            )

        override suspend fun markAllNotificationsRead(): Result<Unit> =
            runCatching {
                sessionStateStore.ensureLoaded()
                api.markAllNotificationsRead().requireSuccessful()
                notificationDao.markAllRead(sessionStateStore.currentUserIdOrAnonymous())
            }.fold(
                onSuccess = { Result.success(Unit) },
                onFailure = { Result.failure(it.toReadableRepositoryError()) },
            )

        override suspend fun deleteNotification(id: String): Result<Unit> =
            runCatching {
                sessionStateStore.ensureLoaded()
                api.deleteNotification(id).requireSuccessful()
                notificationDao.delete(sessionStateStore.currentUserIdOrAnonymous(), id)
            }.fold(
                onSuccess = { Result.success(Unit) },
                onFailure = { Result.failure(it.toReadableRepositoryError()) },
            )

        override suspend fun deleteAllNotifications(): Result<Unit> =
            runCatching {
                sessionStateStore.ensureLoaded()
                api.deleteAllNotifications().requireSuccessful()
                notificationDao.deleteAllForUser(sessionStateStore.currentUserIdOrAnonymous())
            }.fold(
                onSuccess = { Result.success(Unit) },
                onFailure = { Result.failure(it.toReadableRepositoryError()) },
            )

        private suspend fun readCachedNotifications(
            userId: String,
            filter: NotificationStatusFilter,
        ): List<AppNotification> =
            try {
                notificationDao.getAllForUser(userId)
                    .map { it.toModel() }
                    .filter { notification ->
                        when (filter) {
                            NotificationStatusFilter.ALL -> true
                            NotificationStatusFilter.UNREAD -> !notification.isRead
                            NotificationStatusFilter.READ -> notification.isRead
                        }
                    }
            } catch (e: Exception) {
                Timber.w(e, "Notification cache read failed")
                emptyList()
            }
    }

private fun Response<Unit>.requireSuccessful() {
    if (!isSuccessful) throw HttpException(this)
}

private fun AppNotification.toEntity(userId: String): NotificationEntity =
    NotificationEntity(
        userId = userId,
        id = id,
        title = title,
        body = body,
        timestamp = timestamp,
        isRead = isRead,
        targetType = targetType,
        targetId = targetId,
        shownAt = shownAt,
    )

private fun NotificationEntity.toModel(): AppNotification =
    AppNotification(
        id = id,
        title = title,
        body = body,
        timestamp = timestamp,
        isRead = isRead,
        targetType = targetType,
        targetId = targetId,
        shownAt = shownAt,
    )
