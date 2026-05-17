package ru.yasno.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction

@Dao
interface EventRegistrationDao {
    @Query("SELECT * FROM event_registrations WHERE userId = :userId")
    suspend fun getAllForUser(userId: String): List<EventRegistrationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: EventRegistrationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<EventRegistrationEntity>)

    @Query("DELETE FROM event_registrations WHERE userId = :userId AND eventId = :eventId")
    suspend fun delete(
        userId: String,
        eventId: String,
    )

    @Query("DELETE FROM event_registrations WHERE userId = :userId")
    suspend fun deleteAllForUser(userId: String)

    @Transaction
    suspend fun replaceForUser(
        userId: String,
        eventIds: Collection<String>,
    ) {
        deleteAllForUser(userId)
        if (eventIds.isNotEmpty()) {
            upsertAll(eventIds.map { eventId -> EventRegistrationEntity(userId = userId, eventId = eventId) })
        }
    }
}
