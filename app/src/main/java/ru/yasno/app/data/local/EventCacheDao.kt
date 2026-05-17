package ru.yasno.app.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert

@Dao
interface EventCacheDao {
    @Query("SELECT * FROM events ORDER BY date ASC")
    suspend fun getAll(): List<EventCacheEntity>

    @Query("SELECT * FROM events WHERE id = :eventId")
    suspend fun getById(eventId: String): EventCacheEntity?

    @Query(
        """
        SELECT * FROM events
        WHERE (title LIKE '%' || :query || '%' OR description LIKE '%' || :query || '%' OR snoName LIKE '%' || :query || '%' OR tags LIKE '%' || :query || '%')
        ORDER BY date ASC
    """,
    )
    suspend fun search(query: String): List<EventCacheEntity>

    @Upsert
    suspend fun upsertAll(events: List<EventCacheEntity>)

    @Query("DELETE FROM events WHERE id = :eventId")
    suspend fun deleteById(eventId: String)

    @Query("DELETE FROM events")
    suspend fun deleteAll()
}
