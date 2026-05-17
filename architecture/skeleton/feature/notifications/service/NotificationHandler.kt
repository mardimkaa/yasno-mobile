package app.yasno.feature.notifications.service

import app.yasno.core.domain.model.Notification
import app.yasno.core.domain.model.NotificationType
import app.yasno.core.domain.repository.AuthRepository
import app.yasno.core.domain.repository.NotificationRepository
import timber.log.Timber
import java.time.Clock
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Processes incoming FCM data payloads and persists them to local DB
 * via NotificationRepository. Decoupled from FirebaseMessagingService
 * for testability — the service delegates to this handler.
 */
@Singleton
class NotificationHandler @Inject constructor(
    private val notificationRepository: NotificationRepository,
    private val authRepository: AuthRepository,
    private val clock: Clock,
) {

    /**
     * Parses FCM data map and saves a [Notification] to local storage.
     *
     * Expected FCM data keys:
     * - `type` — notification type (event_new|application_status|membership_status|system)
     * - `title` — display title (required)
     * - `body` — display body (optional)
     * - `user_id` — recipient user ID (required)
     * - Any other keys are stored in [Notification.payload]
     *
     * @return the saved [Notification], or null if required fields are missing.
     */
    suspend fun handleFcmData(data: Map<String, String>): Notification? {
        val title = data["title"] ?: return null
        val userId = data["user_id"] ?: return null

        // Security: verify FCM user_id matches authenticated user to prevent spoofing
        val currentUser = authRepository.getCurrentUser()
        if (currentUser == null || currentUser.id != userId) {
            Timber.w("FCM user_id mismatch: expected=%s, got=%s", currentUser?.id, userId)
            return null
        }

        val type = parseNotificationType(data["type"])

        val payload = data.filterKeys { it !in RESERVED_KEYS }

        val notification = Notification(
            id = data["notification_id"] ?: UUID.randomUUID().toString(),
            userId = userId,
            type = type,
            title = title.take(MAX_TITLE_LENGTH),
            body = data["body"]?.take(MAX_BODY_LENGTH),
            payload = payload,
            isRead = false,
            createdAt = Instant.now(clock),
        )

        notificationRepository.save(notification)
            .onFailure { return null }

        return notification
    }

    companion object {
        private const val MAX_TITLE_LENGTH = 200
        private const val MAX_BODY_LENGTH = 2000
        private val RESERVED_KEYS = setOf("type", "title", "body", "user_id", "notification_id")

        fun parseNotificationType(raw: String?): NotificationType = when (raw) {
            "event_new" -> NotificationType.EVENT_NEW
            "application_status" -> NotificationType.APPLICATION_STATUS
            "membership_status" -> NotificationType.MEMBERSHIP_STATUS
            "system" -> NotificationType.SYSTEM
            else -> NotificationType.SYSTEM
        }
    }
}
