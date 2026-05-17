package ru.yasno.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface EventReminderDao {
    @Query("SELECT * FROM event_reminders WHERE userId = :userId")
    suspend fun getAllForUser(userId: String): List<EventReminderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: EventReminderEntity)

    @Query("DELETE FROM event_reminders WHERE userId = :userId AND eventId = :eventId")
    suspend fun delete(
        userId: String,
        eventId: String,
    )
}
