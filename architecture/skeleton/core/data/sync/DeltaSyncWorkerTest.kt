package app.yasno.core.data.sync

import android.content.Context
import androidx.work.ListenableWorker.Result
import androidx.work.testing.TestListenableWorkerBuilder
import app.yasno.core.database.dao.SyncDao
import app.yasno.core.database.entity.EventCacheEntity
import app.yasno.core.database.entity.SyncMetadataEntity
import app.yasno.core.network.api.EventDto
import app.yasno.core.network.api.SyncApi
import app.yasno.core.network.api.SyncResponse
import com.google.common.truth.Truth.assertThat
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import retrofit2.Response
import java.time.Instant

class DeltaSyncWorkerTest {

    private val syncApi = mockk<SyncApi>()
    private val syncDao = mockk<SyncDao>(relaxed = true)

    private val sampleEvent = EventDto(
        id = "e-1",
        title = "Test Event",
        startDateTime = "2026-04-01T10:00:00Z",
        endDateTime = "2026-04-01T12:00:00Z",
        organizerId = "u-1",
        snoId = "s-1",
    )

    // ── Success: single page ─────────────────────────────────

    @Test
    fun `doWork success with single page sync`() = runTest {
        coEvery { syncDao.getSyncToken("events") } returns null
        coEvery { syncDao.getEventById(any()) } returns null
        coEvery {
            syncApi.syncEvents(since = Instant.EPOCH.toString(), limit = 100)
        } returns Response.success(
            SyncResponse(
                data = listOf(sampleEvent),
                deletedIds = listOf("e-deleted"),
                syncToken = "2026-03-16T14:00:00Z",
                hasMore = false,
            ),
        )

        val worker = createWorker()
        val result = worker.doWork()

        assertThat(result).isEqualTo(Result.success())
        coVerify {
            syncDao.applyEventSync(
                upserts = match { it.size == 1 && it[0].id == "e-1" },
                deleteIds = listOf("e-deleted"),
                syncToken = "2026-03-16T14:00:00Z",
            )
        }
    }

    // ── Success: multi-page ──────────────────────────────────

    @Test
    fun `doWork pages through when has_more is true`() = runTest {
        coEvery { syncDao.getSyncToken("events") } returns "2026-03-10T00:00:00Z"
        coEvery { syncDao.getEventById(any()) } returns null

        // Page 1: has_more = true
        coEvery {
            syncApi.syncEvents(since = "2026-03-10T00:00:00Z", limit = 100)
        } returns Response.success(
            SyncResponse(
                data = listOf(sampleEvent.copy(id = "e-1")),
                deletedIds = emptyList(),
                syncToken = "2026-03-15T00:00:00Z",
                hasMore = true,
            ),
        )

        // Page 2: has_more = false
        coEvery {
            syncApi.syncEvents(since = "2026-03-15T00:00:00Z", limit = 100)
        } returns Response.success(
            SyncResponse(
                data = listOf(sampleEvent.copy(id = "e-2")),
                deletedIds = emptyList(),
                syncToken = "2026-03-16T14:00:00Z",
                hasMore = false,
            ),
        )

        val worker = createWorker()
        val result = worker.doWork()

        assertThat(result).isEqualTo(Result.success())
        coVerify(exactly = 2) { syncDao.applyEventSync(any(), any(), any()) }
    }

    // ── Retry on 5xx ─────────────────────────────────────────

    @Test
    fun `doWork retries on 500 server error`() = runTest {
        coEvery { syncDao.getSyncToken("events") } returns null
        coEvery {
            syncApi.syncEvents(any(), any())
        } returns Response.error(500, okhttp3.ResponseBody.create(null, ""))

        val worker = createWorker()
        val result = worker.doWork()

        assertThat(result).isEqualTo(Result.retry())
    }

    // ── Failure on 4xx ───────────────────────────────────────

    @Test
    fun `doWork fails on 401 client error`() = runTest {
        coEvery { syncDao.getSyncToken("events") } returns null
        coEvery {
            syncApi.syncEvents(any(), any())
        } returns Response.error(401, okhttp3.ResponseBody.create(null, ""))

        val worker = createWorker()
        val result = worker.doWork()

        assertThat(result).isEqualTo(Result.failure())
    }

    // ── Retry on exception ───────────────────────────────────

    @Test
    fun `doWork retries on network exception`() = runTest {
        coEvery { syncDao.getSyncToken("events") } returns null
        coEvery {
            syncApi.syncEvents(any(), any())
        } throws java.io.IOException("Network unreachable")

        val worker = createWorker()
        val result = worker.doWork()

        assertThat(result).isEqualTo(Result.retry())
    }

    // ── Conflict resolution integration ──────────────────────

    @Test
    fun `doWork skips events where local is newer`() = runTest {
        coEvery { syncDao.getSyncToken("events") } returns null
        coEvery { syncDao.getEventById("e-1") } returns EventCacheEntity(
            id = "e-1",
            title = "Local Newer",
            startDateTime = "2026-04-01T10:00:00Z",
            endDateTime = "2026-04-01T12:00:00Z",
            organizerId = "u-1",
            snoId = "s-1",
            serverUpdatedAt = "2026-03-20T00:00:00Z", // newer than sync token
        )

        coEvery {
            syncApi.syncEvents(any(), any())
        } returns Response.success(
            SyncResponse(
                data = listOf(sampleEvent),
                deletedIds = emptyList(),
                syncToken = "2026-03-16T14:00:00Z", // older than local
                hasMore = false,
            ),
        )

        val worker = createWorker()
        val result = worker.doWork()

        assertThat(result).isEqualTo(Result.success())
        coVerify {
            syncDao.applyEventSync(
                upserts = match { it.isEmpty() },
                deleteIds = emptyList(),
                syncToken = "2026-03-16T14:00:00Z",
            )
        }
    }

    private fun createWorker(): DeltaSyncWorker {
        // Direct instantiation for unit tests — no Android context needed
        return DeltaSyncWorker(
            context = mockk(relaxed = true),
            params = mockk(relaxed = true),
            syncApi = syncApi,
            syncDao = syncDao,
        )
    }
}
