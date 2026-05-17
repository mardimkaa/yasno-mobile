package ru.yasno.app.logging

import android.util.Log
import io.sentry.Sentry
import io.sentry.SentryLevel
import timber.log.Timber

/**
 * Timber tree that routes WARN/ERROR/ASSERT logs to Sentry.
 *
 * Plant in non-DEBUG builds only:
 *   if (!BuildConfig.DEBUG) Timber.plant(SentryTimberTree())
 *
 * Requires Sentry to be initialized before planting (done in YasnoApp.onCreate).
 */
class SentryTimberTree : Timber.Tree() {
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
        val sentryLevel =
            when (priority) {
                Log.WARN -> SentryLevel.WARNING
                Log.ERROR -> SentryLevel.ERROR
                Log.ASSERT -> SentryLevel.FATAL
                else -> return
            }

        if (t != null) {
            Sentry.withScope { scope ->
                scope.level = sentryLevel
                tag?.let { scope.setTag("timber_tag", it) }
                Sentry.captureException(t)
            }
        } else {
            Sentry.withScope { scope ->
                scope.level = sentryLevel
                tag?.let { scope.setTag("timber_tag", it) }
                Sentry.captureMessage(message)
            }
        }
    }
}
