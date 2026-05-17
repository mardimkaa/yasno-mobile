package app.yasno.core.data.sync

import app.yasno.core.database.entity.EventCacheEntity
import app.yasno.core.network.api.EventDto
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Test

class ConflictResolverTest {

    private val baseDto = EventDto(
        id = "e-1",
        title = "Server Event",
        startDateTime = "2026-04-01T10:00:00Z",
        endDateTime = "2026-04-01T12:00:00Z",
        organizerId = "u-1",
        snoId = "s-1",
    )

    private val baseEntity = EventCacheEntity(
        id = "e-1",
        title = "Local Event",
        startDateTime = "2026-04-01T10:00:00Z",
        endDateTime = "2026-04-01T12:00:00Z",
        organizerId = "u-1",
        snoId = "s-1",
        serverUpdatedAt = "2026-03-15T10:00:00Z",
    )

    // ── No local version → always accept ─────────────────────

    @Test
    fun `accept server event when no local version exists`() {
        val result = ConflictResolver.resolve(
            serverEvent = baseDto,
            serverTimestamp = "2026-03-16T14:00:00Z",
            localEvent = null,
        )

        assertThat(result).isInstanceOf(ConflictResolver.Resolution.Accept::class.java)
    }

    // ── Server newer → server wins (LWW) ─────────────────────

    @Test
    fun `server wins when server timestamp is newer than local`() {
        val result = ConflictResolver.resolve(
            serverEvent = baseDto,
            serverTimestamp = "2026-03-16T14:00:00Z", // newer
            localEvent = baseEntity.copy(serverUpdatedAt = "2026-03-15T10:00:00Z"), // older
        )

        assertThat(result).isInstanceOf(ConflictResolver.Resolution.Accept::class.java)
        val accept = result as ConflictResolver.Resolution.Accept
        assertThat(accept.event.title).isEqualTo("Server Event")
    }

    // ── Local newer → skip server version ────────────────────

    @Test
    fun `skip server event when local version is newer`() {
        val result = ConflictResolver.resolve(
            serverEvent = baseDto,
            serverTimestamp = "2026-03-14T08:00:00Z", // older
            localEvent = baseEntity.copy(serverUpdatedAt = "2026-03-15T10:00:00Z"), // newer
        )

        assertThat(result).isInstanceOf(ConflictResolver.Resolution.Skip::class.java)
    }

    // ── Exact tie → server wins (deterministic) ──────────────

    @Test
    fun `server wins on exact timestamp tie`() {
        val sameTimestamp = "2026-03-15T10:00:00Z"
        val result = ConflictResolver.resolve(
            serverEvent = baseDto,
            serverTimestamp = sameTimestamp,
            localEvent = baseEntity.copy(serverUpdatedAt = sameTimestamp),
        )

        assertThat(result).isInstanceOf(ConflictResolver.Resolution.Accept::class.java)
    }

    // ── Malformed timestamp → treated as EPOCH ───────────────

    @Test
    fun `malformed server timestamp treated as epoch — local wins`() {
        val result = ConflictResolver.resolve(
            serverEvent = baseDto,
            serverTimestamp = "not-a-timestamp",
            localEvent = baseEntity.copy(serverUpdatedAt = "2026-03-15T10:00:00Z"),
        )

        assertThat(result).isInstanceOf(ConflictResolver.Resolution.Skip::class.java)
    }

    @Test
    fun `malformed local timestamp treated as epoch — server wins`() {
        val result = ConflictResolver.resolve(
            serverEvent = baseDto,
            serverTimestamp = "2026-03-16T14:00:00Z",
            localEvent = baseEntity.copy(serverUpdatedAt = "garbage"),
        )

        assertThat(result).isInstanceOf(ConflictResolver.Resolution.Accept::class.java)
    }

    // ── Batch resolution ─────────────────────────────────────

    @Test
    fun `batch resolve separates accepted and skipped`() = runTest {
        val events = listOf(
            baseDto.copy(id = "e-1", title = "Event 1"),
            baseDto.copy(id = "e-2", title = "Event 2"),
            baseDto.copy(id = "e-3", title = "New Event"),
        )
        val syncToken = "2026-03-16T14:00:00Z"

        val localCache = mapOf(
            "e-1" to baseEntity.copy(id = "e-1", serverUpdatedAt = "2026-03-10T00:00:00Z"), // older → accept
            "e-2" to baseEntity.copy(id = "e-2", serverUpdatedAt = "2026-03-20T00:00:00Z"), // newer → skip
            // e-3 not in cache → accept
        )

        val result = ConflictResolver.resolveBatch(
            serverEvents = events,
            syncToken = syncToken,
            localLookup = { id -> localCache[id] },
        )

        assertThat(result.accepted.map { it.first.id }).containsExactly("e-1", "e-3")
        assertThat(result.skippedIds).containsExactly("e-2")
    }

    @Test
    fun `batch resolve with empty server response`() = runTest {
        val result = ConflictResolver.resolveBatch(
            serverEvents = emptyList(),
            syncToken = "2026-03-16T14:00:00Z",
            localLookup = { null },
        )

        assertThat(result.accepted).isEmpty()
        assertThat(result.skippedIds).isEmpty()
    }
}
