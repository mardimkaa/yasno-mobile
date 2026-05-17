package ru.yasno.app.domain.notifications

import ru.yasno.app.domain.social.CursorPage

interface NotificationsRepository {
    suspend fun getNotifications(
        cursor: String? = null,
        limit: Int = 20,
        filter: NotificationStatusFilter = NotificationStatusFilter.ALL,
    ): Result<CursorPage<AppNotification>>

    suspend fun getUnreadCount(): Result<Long>

    suspend fun markNotificationRead(id: String): Result<Unit>

    suspend fun markAllNotificationsRead(): Result<Unit>

    suspend fun deleteNotification(id: String): Result<Unit>

    suspend fun deleteAllNotifications(): Result<Unit>
}
