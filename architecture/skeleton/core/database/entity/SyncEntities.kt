package app.yasno.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Local cache of events for offline-first access.
 * Populated via delta sync from GET /api/v1/events/sync.
 *
 * [serverUpdatedAt] is the LWW timestamp — server always wins.
 * The MAX(server_updated_at) across all rows is the sync token
 * sent to the server on the next delta pull.
 */
@Entity(
    tableName = "events_cache",
    indices = [
        Index("sno_id"),
        Index("status"),
        Index("server_updated_at"),
    ],
)
data class EventCacheEntity(
    @PrimaryKey val id: String,
    val title: String,
    val description: String? = null,
    @ColumnInfo(name = "start_date_time") val startDateTime: String,
    @ColumnInfo(name = "end_date_time") val endDateTime: String,
    val location: String? = null,
    @ColumnInfo(name = "is_online") val isOnline: Boolean = false,
    @ColumnInfo(name = "online_link") val onlineLink: String? = null,
    @ColumnInfo(name = "organizer_id") val organizerId: String,
    @ColumnInfo(name = "sno_id") val snoId: String,
    val category: String? = null,
    val tags: String = "[]",
    @ColumnInfo(name = "event_type") val eventType: String = "OPEN",
    val status: String = "PLANNED",
    @ColumnInfo(name = "approval_status") val approvalStatus: String = "PENDING",
    @ColumnInfo(name = "is_archived") val isArchived: Boolean = false,
    @ColumnInfo(name = "registration_deadline") val registrationDeadline: String? = null,
    @ColumnInfo(name = "banner_image_url") val bannerImageUrl: String? = null,
    @ColumnInfo(name = "server_updated_at") val serverUpdatedAt: String,
)

/**
 * Queue for offline mutations.
 * When the device is offline, writes (create/update/delete) are
 * enqueued here and replayed by [PendingOperationWorker] on
 * connectivity restore.
 *
 * [idempotencyKey] prevents duplicate server-side execution.
 */
@Entity(
    tableName = "pending_operations",
    indices = [
        Index("idempotency_key", unique = true),
        Index("created_at"),
    ],
)
data class PendingOperationEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "entity_type") val entityType: String,   // event, application, sno
    @ColumnInfo(name = "entity_id") val entityId: String? = null,
    val operation: String,      // CREATE, UPDATE, DELETE
    val payload: String,        // JSON serialized request body
    @ColumnInfo(name = "idempotency_key") val idempotencyKey: String,
    @ColumnInfo(name = "retry_count") val retryCount: Int = 0,
    @ColumnInfo(name = "created_at") val createdAt: Long, // epoch millis
)

/**
 * Tracks sync metadata per entity type.
 * Stores the last sync token so we can resume from where we left off.
 */
@Entity(tableName = "sync_metadata")
data class SyncMetadataEntity(
    @PrimaryKey @ColumnInfo(name = "entity_type") val entityType: String,
    @ColumnInfo(name = "last_sync_token") val lastSyncToken: String,
    @ColumnInfo(name = "last_synced_at") val lastSyncedAt: Long, // epoch millis
)
