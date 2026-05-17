package ru.yasno.app.data.cache

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import ru.yasno.app.data.local.UploadedImageCacheDao
import timber.log.Timber
import java.util.concurrent.TimeUnit

private const val UPLOAD_CACHE_PRUNE_WORK = "yasno.upload_cache_prune"
private val PRUNE_OLDER_THAN_MS = TimeUnit.DAYS.toMillis(30)

@HiltWorker
class UploadCachePruneWorker
    @AssistedInject
    constructor(
        @Assisted appContext: Context,
        @Assisted workerParams: WorkerParameters,
        private val dao: UploadedImageCacheDao,
    ) : CoroutineWorker(appContext, workerParams) {
        override suspend fun doWork(): Result {
            return runCatching {
                val cutoff = System.currentTimeMillis() - PRUNE_OLDER_THAN_MS
                dao.pruneOlderThan(cutoff)
            }.fold(
                onSuccess = { Result.success() },
                onFailure = { error ->
                    Timber.w(error, "Upload cache prune failed")
                    Result.retry()
                },
            )
        }
    }

object UploadCachePruneScheduler {
    fun schedule(context: Context) {
        val request =
            PeriodicWorkRequestBuilder<UploadCachePruneWorker>(1, TimeUnit.DAYS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.NOT_REQUIRED)
                        .setRequiresBatteryNotLow(true)
                        .build(),
                )
                .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            UPLOAD_CACHE_PRUNE_WORK,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }
}
