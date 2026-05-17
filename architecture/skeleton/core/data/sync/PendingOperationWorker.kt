package app.yasno.core.data.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import app.yasno.core.database.dao.SyncDao
import app.yasno.core.network.api.EventsApi
import app.yasno.core.network.api.CreateEventRequest
import app.yasno.core.network.api.UpdateEventRequest
import com.squareup.moshi.Moshi
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import timber.log.Timber

/**
 * Replays queued offline mutations to the server.
 *
 * Per RUNBOOK.md §4.3:
 *   - Processes pending_operations in FIFO order
 *   - Each operation carries an idempotency_key to prevent duplicates
 *   - On 409 Conflict: discard (server has newer version, LWW)
 *   - On 5xx: increment retry_count, re-queue
 *   - After MAX_RETRIES: discard (dead letter)
 *
 * Triggered by:
 *   - OneTimeWorkRequest when connectivity restored
 *   - After DeltaSyncWorker completes (chained)
 */
@HiltWorker
class PendingOperationWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val syncDao: SyncDao,
    private val eventsApi: EventsApi,
    private val moshi: Moshi,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        Timber.d("PendingOperationWorker started")

        val operations = syncDao.getPendingOperations(limit = BATCH_SIZE)
        if (operations.isEmpty()) {
            Timber.d("No pending operations")
            return Result.success()
        }

        var processed = 0
        var failed = 0

        for (op in operations) {
            try {
                val success = when (op.entityType) {
                    "event" -> replayEventOperation(op.operation, op.entityId, op.payload)
                    else -> {
                        Timber.w("Unknown entity type: ${op.entityType}")
                        true // Discard unknown types
                    }
                }

                if (success) {
                    syncDao.deletePendingOperation(op.id)
                    processed++
                } else {
                    syncDao.incrementRetryCount(op.id)
                    failed++
                }
            } catch (e: retrofit2.HttpException) {
                when (e.code()) {
                    // 409 Conflict: server has newer version → discard (LWW: server wins)
                    409 -> {
                        Timber.w("Conflict for ${op.entityType}/${op.entityId} — server wins, discarding")
                        syncDao.deletePendingOperation(op.id)
                        processed++
                    }
                    // 4xx client errors: unrecoverable → discard
                    in 400..499 -> {
                        Timber.w("Client error ${e.code()} for ${op.entityType}/${op.entityId} — discarding")
                        syncDao.deletePendingOperation(op.id)
                    }
                    // 5xx: server error → retry
                    else -> {
                        Timber.w(e, "Server error for ${op.entityType}/${op.entityId}")
                        syncDao.incrementRetryCount(op.id)
                        failed++
                    }
                }
            } catch (e: Exception) {
                Timber.e(e, "Failed to replay operation ${op.id}")
                syncDao.incrementRetryCount(op.id)
                failed++
            }
        }

        // Garbage-collect permanently failed operations
        syncDao.deleteFailedOperations(maxRetries = MAX_RETRIES)

        Timber.i("PendingOps: processed=$processed, failed=$failed")
        return if (failed > 0 && runAttemptCount < MAX_RETRIES) {
            Result.retry()
        } else {
            Result.success()
        }
    }

    private suspend fun replayEventOperation(
        operation: String,
        entityId: String?,
        payload: String,
    ): Boolean {
        return when (operation) {
            "CREATE" -> {
                val request = moshi.adapter(CreateEventRequest::class.java)
                    .fromJson(payload) ?: return false
                eventsApi.createEvent(request)
                true
            }
            "UPDATE" -> {
                requireNotNull(entityId) { "entity_id required for UPDATE" }
                val request = moshi.adapter(UpdateEventRequest::class.java)
                    .fromJson(payload) ?: return false
                eventsApi.updateEvent(entityId, request)
                true
            }
            "DELETE" -> {
                requireNotNull(entityId) { "entity_id required for DELETE" }
                eventsApi.deleteEvent(entityId)
                true
            }
            else -> {
                Timber.w("Unknown operation: $operation")
                true // Discard unknown operations
            }
        }
    }

    companion object {
        const val WORK_NAME = "pending_operations_replay"
        const val BATCH_SIZE = 50
        const val MAX_RETRIES = 5
    }
}
