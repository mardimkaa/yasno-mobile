package app.yasno.core.data.sync

import app.yasno.core.database.entity.EventCacheEntity
import app.yasno.core.network.api.EventDto
import java.time.Instant

/**
 * Last-Write-Wins (LWW) conflict resolver for delta sync.
 *
 * Strategy (per RUNBOOK.md §4.3):
 *   - Server is single source of truth
 *   - Server `updated_at` (via sync_token) is the vector timestamp
 *   - If server version is newer → server wins (overwrite local)
 *   - If local version is newer → local wins (skip server update)
 *   - On exact tie → server wins (deterministic tiebreaker)
 *
 * CRDT was considered but rejected because:
 *   - Events have non-mergeable fields (title, status, dates)
 *   - LWW is simpler, auditable, and sufficient for this domain
 *   - Server-authoritative model matches the existing approval workflow
 */
object ConflictResolver {

    /**
     * Resolve conflict between a server event and the local cache.
     *
     * @param serverEvent The event from the server delta sync response
     * @param serverTimestamp The server's sync_token timestamp for this event
     * @param localEvent The locally cached version (null if not cached)
     * @return [Resolution.Accept] to upsert the server version,
     *         [Resolution.Skip] to keep the local version
     */
    fun resolve(
        serverEvent: EventDto,
        serverTimestamp: String,
        localEvent: EventCacheEntity?,
    ): Resolution {
        // No local version → always accept server
        if (localEvent == null) return Resolution.Accept(serverEvent, serverTimestamp)

        val serverInstant = parseTimestamp(serverTimestamp)
        val localInstant = parseTimestamp(localEvent.serverUpdatedAt)

        // Server newer or equal → server wins
        return if (serverInstant >= localInstant) {
            Resolution.Accept(serverEvent, serverTimestamp)
        } else {
            Resolution.Skip(reason = "Local version is newer: local=$localInstant > server=$serverInstant")
        }
    }

    /**
     * Batch resolve: filter a sync response to only accepted events.
     *
     * @param serverEvents Events from the sync response
     * @param syncToken The sync_token from the response
     * @param localLookup Function to fetch local cache by ID
     * @return Pair of (events to upsert, skipped event IDs)
     */
    suspend fun resolveBatch(
        serverEvents: List<EventDto>,
        syncToken: String,
        localLookup: suspend (String) -> EventCacheEntity?,
    ): BatchResolution {
        val accepted = mutableListOf<Pair<EventDto, String>>()
        val skipped = mutableListOf<String>()

        for (event in serverEvents) {
            val local = localLookup(event.id)
            when (val resolution = resolve(event, syncToken, local)) {
                is Resolution.Accept -> accepted.add(resolution.event to resolution.timestamp)
                is Resolution.Skip -> skipped.add(event.id)
            }
        }

        return BatchResolution(accepted = accepted, skippedIds = skipped)
    }

    private fun parseTimestamp(value: String): Instant = try {
        Instant.parse(value)
    } catch (_: Exception) {
        Instant.EPOCH
    }

    sealed interface Resolution {
        data class Accept(val event: EventDto, val timestamp: String) : Resolution
        data class Skip(val reason: String) : Resolution
    }

    data class BatchResolution(
        val accepted: List<Pair<EventDto, String>>,
        val skippedIds: List<String>,
    )
}
