package ru.yasno.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction

@Dao
interface NotificationDao {
    @Query("SELECT * FROM notifications WHERE userId = :userId ORDER BY timestamp DESC")
    suspend fun getAllForUser(userId: String): List<NotificationEntity>

    @Query("SELECT * FROM notifications WHERE userId = :userId AND id IN (:ids)")
    suspend fun getByIds(
        userId: String,
        ids: List<String>,
    ): List<NotificationEntity>

    @Query("SELECT * FROM notifications WHERE userId = :userId AND isRead = 0 AND shownAt IS NULL ORDER BY timestamp DESC")
    suspend fun getUnshownUnread(userId: String): List<NotificationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: NotificationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<NotificationEntity>)

    @Query("UPDATE notifications SET isRead = 1 WHERE userId = :userId AND id = :notificationId")
    suspend fun markRead(
        userId: String,
        notificationId: String,
    )

    @Query("UPDATE notifications SET isRead = 1 WHERE userId = :userId")
    suspend fun markAllRead(userId: String)

    @Query("UPDATE notifications SET shownAt = :shownAt WHERE userId = :userId AND id IN (:notificationIds)")
    suspend fun markShown(
        userId: String,
        notificationIds: List<String>,
        shownAt: Long = System.currentTimeMillis(),
    )

    @Query("DELETE FROM notifications WHERE userId = :userId AND id = :notificationId")
    suspend fun delete(
        userId: String,
        notificationId: String,
    )

    @Query("DELETE FROM notifications WHERE userId = :userId")
    suspend fun deleteAllForUser(userId: String)

    @Transaction
    suspend fun replaceForUser(
        userId: String,
        notifications: Collection<NotificationEntity>,
    ) {
        val shownById =
            notifications
                .map { it.id }
                .takeIf { it.isNotEmpty() }
                ?.let { ids -> getByIds(userId, ids).associate { it.id to it.shownAt } }
                .orEmpty()
        deleteAllForUser(userId)
        if (notifications.isNotEmpty()) {
            upsertAll(notifications.map { it.copy(shownAt = shownById[it.id]) })
        }
    }

    @Transaction
    suspend fun upsertAllPreservingShown(
        userId: String,
        notifications: Collection<NotificationEntity>,
    ) {
        val shownById =
            notifications
                .map { it.id }
                .takeIf { it.isNotEmpty() }
                ?.let { ids -> getByIds(userId, ids).associate { it.id to it.shownAt } }
                .orEmpty()
        if (notifications.isNotEmpty()) {
            upsertAll(notifications.map { it.copy(shownAt = shownById[it.id]) })
        }
    }
}
