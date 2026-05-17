package app.yasno.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import app.yasno.core.database.entity.EventCacheEntity
import app.yasno.core.database.entity.PendingOperationEntity
import app.yasno.core.database.entity.SyncMetadataEntity
import kotlinx.coroutines.flow.Flow

/**
 * DAO for delta sync operations.
 * See: migration/RUNBOOK.md §4.2
 */
@Dao
interface SyncDao {

    // ── Event cache ──────────────────────────────────────────

    @Query("SELECT MAX(server_updated_at) FROM events_cache")
    suspend fun getLastEventSyncToken(): String?

    @Upsert
    suspend fun upsertEvents(events: List<EventCacheEntity>)

    @Query("DELETE FROM events_cache WHERE id IN (:ids)")
    suspend fun deleteEventsByIds(ids: List<String>)

    @Query("SELECT * FROM events_cache WHERE is_archived = 0 ORDER BY start_date_time DESC")
    fun observeActiveEvents(): Flow<List<EventCacheEntity>>

    @Query("SELECT * FROM events_cache WHERE sno_id = :snoId ORDER BY start_date_time DESC")
    fun observeEventsBySno(snoId: String): Flow<List<EventCacheEntity>>

    @Query("SELECT * FROM events_cache WHERE id = :id")
    suspend fun getEventById(id: String): EventCacheEntity?

    @Transaction
    suspend fun applyEventSync(
        upserts: List<EventCacheEntity>,
        deleteIds: List<String>,
        syncToken: String,
    ) {
        if (upserts.isNotEmpty()) upsertEvents(upserts)
        if (deleteIds.isNotEmpty()) deleteEventsByIds(deleteIds)
        upsertSyncMetadata(
            SyncMetadataEntity(
                entityType = "events",
                lastSyncToken = syncToken,
                lastSyncedAt = System.currentTimeMillis(),
            ),
        )
    }

    // ── Sync metadata ────────────────────────────────────────

    @Upsert
    suspend fun upsertSyncMetadata(metadata: SyncMetadataEntity)

    @Query("SELECT last_sync_token FROM sync_metadata WHERE entity_type = :entityType")
    suspend fun getSyncToken(entityType: String): String?

    // ── Pending operations (offline queue) ───────────────────

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun enqueueOperation(operation: PendingOperationEntity): Long

    @Query("SELECT * FROM pending_operations ORDER BY created_at ASC LIMIT :limit")
    suspend fun getPendingOperations(limit: Int = 50): List<PendingOperationEntity>

    @Query("SELECT COUNT(*) FROM pending_operations")
    suspend fun getPendingOperationCount(): Int

    @Query("SELECT COUNT(*) FROM pending_operations")
    fun observePendingCount(): Flow<Int>

    @Query("DELETE FROM pending_operations WHERE id = :id")
    suspend fun deletePendingOperation(id: String)

    @Query("UPDATE pending_operations SET retry_count = retry_count + 1 WHERE id = :id")
    suspend fun incrementRetryCount(id: String)

    @Query("DELETE FROM pending_operations WHERE retry_count >= :maxRetries")
    suspend fun deleteFailedOperations(maxRetries: Int = 5)
}
