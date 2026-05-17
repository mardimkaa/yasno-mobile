package app.yasno.core.data.sync

import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import timber.log.Timber
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Schedules delta-sync and pending-operation workers.
 *
 * Enqueue rules:
 *   - Periodic sync: every 15 min, flex 5 min, requires:
 *       ✓ Connected network (WiFi or cellular)
 *       ✓ Battery not low
 *   - One-time immediate sync: on app foreground or connectivity change
 *   - Pending operations replay: chained after each delta sync,
 *     or triggered independently on connectivity restore
 *
 * Backoff: exponential starting at 30s (30s → 60s → 120s → 240s → 480s)
 */
@Singleton
class SyncScheduler @Inject constructor(
    private val workManager: WorkManager,
) {

    private val syncConstraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .setRequiresBatteryNotLow(true)
        .build()

    private val immediateConstraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    /**
     * Schedule periodic delta sync. Call once at app startup.
     * Uses KEEP policy — does not replace existing scheduled work.
     */
    fun schedulePeriodicSync() {
        val periodicSync = PeriodicWorkRequestBuilder<DeltaSyncWorker>(
            repeatInterval = PERIODIC_INTERVAL_MINUTES,
            repeatIntervalTimeUnit = TimeUnit.MINUTES,
            flexTimeInterval = FLEX_INTERVAL_MINUTES,
            flexTimeIntervalUnit = TimeUnit.MINUTES,
        )
            .setConstraints(syncConstraints)
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                BACKOFF_DELAY_SECONDS,
                TimeUnit.SECONDS,
            )
            .addTag(TAG_SYNC)
            .build()

        workManager.enqueueUniquePeriodicWork(
            DeltaSyncWorker.WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            periodicSync,
        )

        Timber.i("Periodic sync scheduled: every ${PERIODIC_INTERVAL_MINUTES}min")
    }

    /**
     * Trigger immediate delta sync (e.g., on pull-to-refresh or app foreground).
     * Chains pending-operation replay after sync completes.
     */
    fun syncNow() {
        val deltaSyncWork = OneTimeWorkRequestBuilder<DeltaSyncWorker>()
            .setConstraints(immediateConstraints)
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                BACKOFF_DELAY_SECONDS,
                TimeUnit.SECONDS,
            )
            .addTag(TAG_SYNC)
            .build()

        val replayWork = OneTimeWorkRequestBuilder<PendingOperationWorker>()
            .setConstraints(immediateConstraints)
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                BACKOFF_DELAY_SECONDS,
                TimeUnit.SECONDS,
            )
            .addTag(TAG_PENDING_OPS)
            .build()

        // Chain: delta sync → replay pending ops
        workManager.beginUniqueWork(
            IMMEDIATE_SYNC_WORK,
            ExistingWorkPolicy.REPLACE,
            deltaSyncWork,
        ).then(replayWork).enqueue()

        Timber.d("Immediate sync + replay enqueued")
    }

    /**
     * Replay pending offline mutations immediately.
     * Called when connectivity is restored (e.g., from ConnectivityManager callback).
     */
    fun replayPendingOperations() {
        val replayWork = OneTimeWorkRequestBuilder<PendingOperationWorker>()
            .setConstraints(immediateConstraints)
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                BACKOFF_DELAY_SECONDS,
                TimeUnit.SECONDS,
            )
            .addTag(TAG_PENDING_OPS)
            .build()

        workManager.enqueueUniqueWork(
            PendingOperationWorker.WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            replayWork,
        )

        Timber.d("Pending operations replay enqueued")
    }

    /** Cancel all sync work (used during logout or feature flag disable). */
    fun cancelAll() {
        workManager.cancelUniqueWork(DeltaSyncWorker.WORK_NAME)
        workManager.cancelUniqueWork(IMMEDIATE_SYNC_WORK)
        workManager.cancelUniqueWork(PendingOperationWorker.WORK_NAME)
        Timber.i("All sync work cancelled")
    }

    companion object {
        const val PERIODIC_INTERVAL_MINUTES = 15L
        const val FLEX_INTERVAL_MINUTES = 5L
        const val BACKOFF_DELAY_SECONDS = 30L
        const val TAG_SYNC = "delta_sync"
        const val TAG_PENDING_OPS = "pending_ops"
        private const val IMMEDIATE_SYNC_WORK = "immediate_sync"
    }
}
