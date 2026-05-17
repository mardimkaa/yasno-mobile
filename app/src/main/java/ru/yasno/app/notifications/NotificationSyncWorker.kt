package ru.yasno.app.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import ru.yasno.app.R
import ru.yasno.app.data.local.NotificationDao
import ru.yasno.app.data.local.NotificationEntity
import ru.yasno.app.data.remote.NotificationResponse
import ru.yasno.app.data.remote.YasnoApi
import ru.yasno.app.data.shared.SessionStateStore
import ru.yasno.app.domain.settings.SettingsRepository
import timber.log.Timber
import java.time.Instant
import androidx.work.ListenableWorker.Result as WorkResult

private const val CHANNEL_ID = "yasno_system_notifications"
private const val CHAT_TARGET_TYPE = "CHAT"

@HiltWorker
class NotificationSyncWorker
    @AssistedInject
    constructor(
        @Assisted appContext: Context,
        @Assisted workerParams: WorkerParameters,
        private val api: YasnoApi,
        private val notificationDao: NotificationDao,
        private val sessionStateStore: SessionStateStore,
        private val settingsRepository: SettingsRepository,
    ) : CoroutineWorker(appContext, workerParams) {
        override suspend fun doWork(): WorkResult {
            if (!settingsRepository.pushNotificationsEnabled) return WorkResult.success()

            return runCatching { syncUnreadNotifications() }.fold(
                onSuccess = { WorkResult.success() },
                onFailure = { error ->
                    Timber.w(error, "Notification sync failed")
                    WorkResult.retry()
                },
            )
        }

        private suspend fun syncUnreadNotifications() {
            sessionStateStore.ensureLoaded()
            val userId = sessionStateStore.currentUserIdOrAnonymous()
            if (userId == "anonymous") return

            val unread =
                api.getNotifications(status = "unread", limit = 20)
                    .items
                    .map { it.toEntity(userId) }

            notificationDao.upsertAllPreservingShown(userId, unread)
            val unshown = notificationDao.getUnshownUnread(userId)
            if (unshown.isEmpty() || !canShowNotifications()) return

            ensureNotificationChannel()
            unshown.forEach { showLocalNotification(it) }
            notificationDao.markShown(userId, unshown.map { it.id })
        }

        private fun canShowNotifications(): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
            return ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        }

        private fun ensureNotificationChannel() {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val manager = applicationContext.getSystemService(NotificationManager::class.java)
            val channel =
                NotificationChannel(
                    CHANNEL_ID,
                    applicationContext.getString(R.string.notifications_title),
                    NotificationManager.IMPORTANCE_DEFAULT,
                )
            manager.createNotificationChannel(channel)
        }

        private fun showLocalNotification(notification: NotificationEntity) {
            if (!canShowNotifications()) return

            val pendingIntent =
                PendingIntent.getActivity(
                    applicationContext,
                    notification.id.hashCode(),
                    Intent(Intent.ACTION_VIEW, notification.deepLinkUri()).apply {
                        setPackage(applicationContext.packageName)
                        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            val body = notification.body.ifBlank { notification.title }
            val builder =
                NotificationCompat.Builder(applicationContext, CHANNEL_ID)
                    .setSmallIcon(R.mipmap.ic_launcher)
                    .setContentTitle(notification.title.ifBlank { applicationContext.getString(R.string.app_name) })
                    .setContentText(body)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                    .setContentIntent(pendingIntent)
                    .setAutoCancel(true)
                    .setOnlyAlertOnce(true)
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)

            if (notification.targetType.uppercase() == CHAT_TARGET_TYPE) {
                builder.setCategory(NotificationCompat.CATEGORY_MESSAGE)
            }

            try {
                NotificationManagerCompat.from(applicationContext)
                    .notify(notification.id.hashCode(), builder.build())
            } catch (error: SecurityException) {
                Timber.w(error, "Notification permission was revoked before notify")
            }
        }
    }

private fun NotificationEntity.deepLinkUri(): Uri {
    val encodedTargetId = Uri.encode(targetId)
    return when (targetType.uppercase()) {
        CHAT_TARGET_TYPE -> Uri.parse("yasno://chat/$encodedTargetId")
        "EVENT" -> Uri.parse("yasno://event/$encodedTargetId")
        "SNO" -> Uri.parse("yasno://sno/$encodedTargetId")
        "PROFILE", "USER" -> Uri.parse("yasno://profile")
        else -> Uri.parse("yasno://profile")
    }
}

private fun NotificationResponse.toEntity(userId: String): NotificationEntity =
    NotificationEntity(
        userId = userId,
        id = id,
        title = title,
        body = body.orEmpty(),
        timestamp = createdAt.toEpochMillis(),
        isRead = isRead,
        targetType = targetType.orEmpty(),
        targetId = targetId.orEmpty(),
    )

private fun String.toEpochMillis(): Long =
    runCatching { Instant.parse(this).toEpochMilli() }
        .getOrDefault(System.currentTimeMillis())
