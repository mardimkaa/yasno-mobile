package app.yasno.core.data.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import app.yasno.core.data.sync.EventMapper.toCacheEntity
import app.yasno.core.database.dao.SyncDao
import app.yasno.core.network.api.SyncApi
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import timber.log.Timber
import java.time.Instant

/**
 * Periodic delta-sync worker that pulls changed events from the server.
 *
 * Implements the protocol from RUNBOOK.md §4.2:
 *   1. Read last sync token from Room (MAX server_updated_at)
 *   2. GET /api/v1/events/sync?since={token}&limit=100
 *   3. Resolve conflicts via LWW (server wins if newer)
 *   4. Upsert accepted events, delete removed IDs
 *   5. Page through if has_more=true
 *   6. Return Result.success() or Result.retry()
 *
 * Enqueued by [SyncScheduler] with:
 *   - Periodic: every 15 minutes (with flex)
 *   - Constraints: connected network + not low battery
 *   - Backoff: exponential, starting at 30 seconds
 */
@HiltWorker
class DeltaSyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val syncApi: SyncApi,
    private val syncDao: SyncDao,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        Timber.d("DeltaSyncWorker started (attempt #$runAttemptCount)")

        return try {
            var since = syncDao.getSyncToken(ENTITY_TYPE)
                ?: Instant.EPOCH.toString()
            var totalUpserted = 0
            var totalDeleted = 0

            // Page through all changes
            do {
                val response = syncApi.syncEvents(since = since, limit = PAGE_SIZE)
                if (!response.isSuccessful) {
                    Timber.w("Sync API returned ${response.code()}")
                    return if (response.code() in 500..599) Result.retry() else Result.failure()
                }

                val body = response.body() ?: return Result.failure()

                // Resolve conflicts via LWW
                val resolution = ConflictResolver.resolveBatch(
                    serverEvents = body.data,
                    syncToken = body.syncToken,
                    localLookup = { id -> syncDao.getEventById(id) },
                )

                // Apply to Room in a single transaction
                val entities = resolution.accepted.map { (dto, token) ->
                    dto.toCacheEntity(token)
                }

                syncDao.applyEventSync(
                    upserts = entities,
                    deleteIds = body.deletedIds,
                    syncToken = body.syncToken,
                )

                totalUpserted += entities.size
                totalDeleted += body.deletedIds.size
                since = body.syncToken

                if (resolution.skippedIds.isNotEmpty()) {
                    Timber.d("Skipped ${resolution.skippedIds.size} events (local newer)")
                }
            } while (body.hasMore)

            Timber.i("DeltaSync complete: upserted=$totalUpserted, deleted=$totalDeleted")
            Result.success()
        } catch (e: Exception) {
            Timber.e(e, "DeltaSyncWorker failed")
            if (runAttemptCount < MAX_RETRIES) Result.retry() else Result.failure()
        }
    }

    companion object {
        const val WORK_NAME = "delta_sync_events"
        const val ENTITY_TYPE = "events"
        const val PAGE_SIZE = 100
        const val MAX_RETRIES = 5
    }
}
