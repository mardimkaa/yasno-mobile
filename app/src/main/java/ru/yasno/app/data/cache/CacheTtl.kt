package ru.yasno.app.data.cache

import java.util.concurrent.TimeUnit

/**
 * TTL constants in milliseconds. Mirrors the backend [CacheTtl] table; both ends must agree.
 * Used by [StaleWhileRevalidate] to decide whether a cached value is still considered fresh
 * enough to be emitted as [Resource.Fresh] without a network round-trip.
 */
object CacheTtl {
    val FEED_MS = TimeUnit.SECONDS.toMillis(30)
    val WALL_MS = TimeUnit.SECONDS.toMillis(30)
    val PROFILE_MS = TimeUnit.MINUTES.toMillis(5)
    val SNO_DETAIL_MS = TimeUnit.MINUTES.toMillis(5)
    val SNO_LIST_MS = TimeUnit.MINUTES.toMillis(5)
    val EVENT_MS = TimeUnit.MINUTES.toMillis(1)
    val EVENT_CATALOG_MS = TimeUnit.MINUTES.toMillis(1)
    val UNIVERSITY_MS = TimeUnit.HOURS.toMillis(1)
    val COMMENTS_MS = TimeUnit.SECONDS.toMillis(30)
}
