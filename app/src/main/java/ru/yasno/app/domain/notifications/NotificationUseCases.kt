package ru.yasno.app.domain.notifications

import ru.yasno.app.domain.social.CursorPage
import javax.inject.Inject

class LoadNotificationsPageUseCase
    @Inject
    constructor(
        private val notificationsRepository: NotificationsRepository,
    ) {
        suspend operator fun invoke(
            cursor: String? = null,
            filter: NotificationStatusFilter = NotificationStatusFilter.ALL,
            limit: Int = 20,
        ): Result<CursorPage<AppNotification>> = notificationsRepository.getNotifications(cursor = cursor, limit = limit, filter = filter)
    }

class LoadUnreadNotificationCountUseCase
    @Inject
    constructor(
        private val notificationsRepository: NotificationsRepository,
    ) {
        suspend operator fun invoke(): Result<Long> = notificationsRepository.getUnreadCount()
    }

class MarkNotificationReadUseCase
    @Inject
    constructor(
        private val notificationsRepository: NotificationsRepository,
    ) {
        suspend operator fun invoke(id: String): Result<Unit> = notificationsRepository.markNotificationRead(id)
    }

class MarkAllNotificationsReadUseCase
    @Inject
    constructor(
        private val notificationsRepository: NotificationsRepository,
    ) {
        suspend operator fun invoke(): Result<Unit> = notificationsRepository.markAllNotificationsRead()
    }

class DeleteNotificationUseCase
    @Inject
    constructor(
        private val notificationsRepository: NotificationsRepository,
    ) {
        suspend operator fun invoke(id: String): Result<Unit> = notificationsRepository.deleteNotification(id)
    }

class DeleteAllNotificationsUseCase
    @Inject
    constructor(
        private val notificationsRepository: NotificationsRepository,
    ) {
        suspend operator fun invoke(): Result<Unit> = notificationsRepository.deleteAllNotifications()
    }
