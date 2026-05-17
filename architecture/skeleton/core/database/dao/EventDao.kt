package app.yasno.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import app.yasno.core.database.entity.EventEntity
import app.yasno.core.database.entity.EventTagEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface EventDao {

    // ── Feed queries (matching ddl.sql idx_events_feed) ───────

    @Query("""
        SELECT * FROM events
        WHERE approvalStatus = 'approved' AND isArchived = 0
        ORDER BY startDateTime ASC
    """)
    fun observeApproved(): Flow<List<EventEntity>>

    @Query("SELECT * FROM events WHERE isArchived = 0 ORDER BY startDateTime ASC")
    fun observeAll(): Flow<List<EventEntity>>

    @Query("SELECT * FROM events WHERE snoId = :snoId ORDER BY startDateTime ASC")
    fun observeBySno(snoId: String): Flow<List<EventEntity>>

    @Query("SELECT * FROM events WHERE organizerId = :userId ORDER BY startDateTime DESC")
    fun observeByOrganizer(userId: String): Flow<List<EventEntity>>

    @Query("SELECT * FROM events WHERE id = :eventId")
    suspend fun getById(eventId: String): EventEntity?

    @Query("""
        SELECT * FROM events
        WHERE (title LIKE '%' || :query || '%' OR description LIKE '%' || :query || '%')
          AND (:status IS NULL OR status = :status)
          AND (:isOnline IS NULL OR isOnline = :isOnline)
          AND (:snoId IS NULL OR snoId = :snoId)
        ORDER BY startDateTime DESC
    """)
    suspend fun search(
        query: String,
        status: String? = null,
        isOnline: Boolean? = null,
        snoId: String? = null,
    ): List<EventEntity>

    @Upsert
    suspend fun upsert(event: EventEntity)

    @Upsert
    suspend fun upsertAll(events: List<EventEntity>)

    @Query("DELETE FROM events WHERE id = :eventId")
    suspend fun deleteById(eventId: String)

    @Query("DELETE FROM events")
    suspend fun deleteAll()

    // ── Tags ──────────────────────────────────────────────────

    @Query("SELECT tagName FROM event_tags WHERE eventId = :eventId")
    suspend fun getTagNames(eventId: String): List<String>

    @Query("SELECT tagName FROM event_tags WHERE eventId = :eventId")
    fun observeTagNames(eventId: String): Flow<List<String>>

    @Upsert
    suspend fun upsertTags(tags: List<EventTagEntity>)

    @Query("DELETE FROM event_tags WHERE eventId = :eventId")
    suspend fun deleteTags(eventId: String)

    @Transaction
    suspend fun upsertWithTags(event: EventEntity, tags: List<String>) {
        upsert(event)
        deleteTags(event.id)
        if (tags.isNotEmpty()) {
            upsertTags(tags.map { EventTagEntity(eventId = event.id, tagName = it) })
        }
    }
}
