package ru.yasno.app.data.cache

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Result returned by a network fetcher used inside [staleWhileRevalidate].
 *
 * - [Updated]: server returned 200 with a fresh body and (optional) new ETag.
 * - [NotModified]: server returned 304 — cache is still fresh, only the freshness timestamp moves.
 */
sealed interface RevalidationOutcome<out V> {
    data class Updated<V>(val value: V, val etag: String?) : RevalidationOutcome<V>

    data object NotModified : RevalidationOutcome<Nothing>
}

data class CacheRecord<V>(val value: V, val etag: String?, val fetchedAt: Long)

/**
 * Standard read flow for any backed-by-cache resource.
 *
 * 1. Emit current cache value (Cached, with stale=true if older than [ttlMs], stale=false otherwise).
 *    If there is no cache yet, emit Loading.
 * 2. Fetch from network. If [ttlMs] is non-zero and cache is fresh, callers may pass the stored
 *    ETag in their fetcher to short-circuit (see [RevalidationOutcome.NotModified]).
 * 3. On Updated: write to cache, emit Fresh.
 * 4. On NotModified: extend cache freshness via [touchCache], emit Fresh with the existing value.
 * 5. On error: emit Error keeping the cached value if any.
 *
 * Callers provide concrete `loadCache`, `saveCache`, `fetch`, and `touchCache` functions —
 * this helper is intentionally storage-agnostic so each repository can use its own DAOs/JSON
 * (Moshi/kotlinx) without forcing a shared serializer.
 */
fun <V> staleWhileRevalidate(
    ttlMs: Long,
    loadCache: suspend () -> CacheRecord<V>?,
    fetch: suspend (etag: String?) -> RevalidationOutcome<V>,
    saveCache: suspend (value: V, etag: String?, fetchedAt: Long) -> Unit,
    touchCache: suspend (fetchedAt: Long) -> Unit,
    nowMillis: () -> Long = { System.currentTimeMillis() },
): Flow<Resource<V>> =
    flow {
        val cached = loadCache()
        val now = nowMillis()
        if (cached != null) {
            val isStale = (now - cached.fetchedAt) > ttlMs
            emit(Resource.Cached(cached.value, stale = isStale, fetchedAt = cached.fetchedAt))
        } else {
            emit(Resource.Loading)
        }
        try {
            when (val outcome = fetch(cached?.etag)) {
                is RevalidationOutcome.Updated -> {
                    val fetchedAt = nowMillis()
                    saveCache(outcome.value, outcome.etag, fetchedAt)
                    emit(Resource.Fresh(outcome.value, fetchedAt))
                }
                RevalidationOutcome.NotModified -> {
                    if (cached != null) {
                        val fetchedAt = nowMillis()
                        touchCache(fetchedAt)
                        emit(Resource.Fresh(cached.value, fetchedAt))
                    }
                }
            }
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            emit(Resource.Error(t, cached?.value))
        }
    }
