package ru.yasno.app.data.cache

/**
 * Generic envelope for cached + revalidating data sources.
 *
 * UI consumers render [Loading] only when there is genuinely nothing to show.
 * [Cached] is emitted from disk first; [Fresh] replaces it once the network confirms.
 * [Error] keeps the most recent cache around so screens can degrade gracefully.
 */
sealed interface Resource<out T> {
    data object Loading : Resource<Nothing>

    data class Cached<T>(val value: T, val stale: Boolean, val fetchedAt: Long) : Resource<T>

    data class Fresh<T>(val value: T, val fetchedAt: Long) : Resource<T>

    data class Error<T>(val throwable: Throwable, val cached: T?) : Resource<T>

    val valueOrNull: T?
        get() =
            when (this) {
                is Cached -> value
                is Fresh -> value
                is Error -> cached
                Loading -> null
            }
}
