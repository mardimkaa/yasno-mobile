package ru.yasno.app.data.shared

private const val MINUTE_MS = 60_000L

object CachePolicy {
    const val EVENTS_LIST_TTL_MS = 5 * MINUTE_MS
    const val EVENT_DETAIL_TTL_MS = 5 * MINUTE_MS
    const val SNO_LIST_TTL_MS = 10 * MINUTE_MS
    const val SNO_DETAIL_TTL_MS = 10 * MINUTE_MS
}

fun isCacheFresh(
    cachedAt: Long,
    ttlMs: Long,
    nowMs: Long = System.currentTimeMillis(),
): Boolean = cachedAt > 0 && nowMs - cachedAt <= ttlMs

fun Iterable<Long>.isCacheWindowFresh(
    ttlMs: Long,
    nowMs: Long = System.currentTimeMillis(),
): Boolean = minOrNull()?.let { isCacheFresh(it, ttlMs, nowMs) } ?: false
