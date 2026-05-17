package ru.yasno.app.logging

import android.util.Log
import timber.log.Timber

/**
 * Minimal release tree: passes WARN/ERROR/ASSERT to logcat.
 * Used when no Sentry DSN is configured.
 */
class ReleaseTree : Timber.Tree() {
    override fun isLoggable(
        tag: String?,
        priority: Int,
    ): Boolean = priority >= Log.WARN

    override fun log(
        priority: Int,
        tag: String?,
        message: String,
        t: Throwable?,
    ) {
        Log.println(priority, tag ?: "YASNO", message)
        t?.let { Log.e(tag ?: "YASNO", "Exception", it) }
    }
}
