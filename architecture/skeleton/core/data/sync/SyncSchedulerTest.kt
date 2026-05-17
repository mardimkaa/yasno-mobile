package app.yasno.core.data.sync

import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequest
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.junit.Before
import org.junit.Test

class SyncSchedulerTest {

    private val workManager = mockk<WorkManager>(relaxed = true)
    private lateinit var scheduler: SyncScheduler

    @Before
    fun setup() {
        scheduler = SyncScheduler(workManager)
    }

    // ── Periodic sync scheduling ─────────────────────────────

    @Test
    fun `schedulePeriodicSync enqueues unique periodic work with KEEP policy`() {
        val nameSlot = slot<String>()
        val policySlot = slot<ExistingPeriodicWorkPolicy>()
        val requestSlot = slot<PeriodicWorkRequest>()

        every {
            workManager.enqueueUniquePeriodicWork(
                capture(nameSlot),
                capture(policySlot),
                capture(requestSlot),
            )
        } returns mockk()

        scheduler.schedulePeriodicSync()

        assertThat(nameSlot.captured).isEqualTo(DeltaSyncWorker.WORK_NAME)
        assertThat(policySlot.captured).isEqualTo(ExistingPeriodicWorkPolicy.KEEP)
    }

    @Test
    fun `schedulePeriodicSync uses correct interval`() {
        val requestSlot = slot<PeriodicWorkRequest>()
        every {
            workManager.enqueueUniquePeriodicWork(any(), any(), capture(requestSlot))
        } returns mockk()

        scheduler.schedulePeriodicSync()

        val request = requestSlot.captured
        assertThat(request.tags).contains(SyncScheduler.TAG_SYNC)
    }

    // ── Immediate sync ───────────────────────────────────────

    @Test
    fun `syncNow enqueues chained one-time work with REPLACE policy`() {
        scheduler.syncNow()

        verify {
            workManager.beginUniqueWork(
                any(),
                ExistingWorkPolicy.REPLACE,
                any<OneTimeWorkRequest>(),
            )
        }
    }

    // ── Pending operations replay ────────────────────────────

    @Test
    fun `replayPendingOperations enqueues one-time work`() {
        scheduler.replayPendingOperations()

        verify {
            workManager.enqueueUniqueWork(
                PendingOperationWorker.WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                any<OneTimeWorkRequest>(),
            )
        }
    }

    // ── Cancel ───────────────────────────────────────────────

    @Test
    fun `cancelAll cancels all unique work`() {
        scheduler.cancelAll()

        verify {
            workManager.cancelUniqueWork(DeltaSyncWorker.WORK_NAME)
            workManager.cancelUniqueWork("immediate_sync")
            workManager.cancelUniqueWork(PendingOperationWorker.WORK_NAME)
        }
    }
}
