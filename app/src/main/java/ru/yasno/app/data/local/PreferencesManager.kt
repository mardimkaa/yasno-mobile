package ru.yasno.app.data.local

import android.content.Context
import android.content.SharedPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * App preferences stored in SharedPreferences.
 *
 * Covers non-sensitive settings: onboarding flag, theme mode,
 * notification preferences. For tokens use [EncryptedTokenStorage].
 *
 * Current runtime intentionally keeps these settings in SharedPreferences.
 * DataStore migration is not implemented in the project and remains
 * a future improvement, not an active part of the architecture.
 */
@Singleton
class PreferencesManager
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) {
        private val prefs: SharedPreferences =
            context.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
        private val _themeModeFlow = MutableStateFlow(prefs.getInt(KEY_THEME_MODE, DEFAULT_THEME_MODE))
        val themeModeFlow: StateFlow<Int> = _themeModeFlow.asStateFlow()

        // ── Onboarding ──────────────────────────────────────────

        var isOnboardingCompleted: Boolean
            get() = prefs.getBoolean(KEY_ONBOARDING_COMPLETED, false)
            set(value) {
                prefs.edit().putBoolean(KEY_ONBOARDING_COMPLETED, value).apply()
            }

        // ── Theme ───────────────────────────────────────────────

        /** 0 = system, 1 = light, 2 = dark */
        var themeMode: Int
            get() = prefs.getInt(KEY_THEME_MODE, DEFAULT_THEME_MODE)
            set(value) {
                prefs.edit().putInt(KEY_THEME_MODE, value).apply()
                _themeModeFlow.value = value
            }

        // ── Notifications ───────────────────────────────────────

        var pushNotificationsEnabled: Boolean
            get() = prefs.getBoolean(KEY_PUSH_NOTIFICATIONS, true)
            set(value) {
                prefs.edit().putBoolean(KEY_PUSH_NOTIFICATIONS, value).apply()
            }

        var emailNotificationsEnabled: Boolean
            get() = prefs.getBoolean(KEY_EMAIL_NOTIFICATIONS, false)
            set(value) {
                prefs.edit().putBoolean(KEY_EMAIL_NOTIFICATIONS, value).apply()
            }

        fun getSubscribedSnoIds(userId: String): Set<String> = prefs.getStringSet(subscriptionKey(userId), emptySet()).orEmpty()

        fun setSubscribedSnoIds(
            userId: String,
            snoIds: Set<String>,
        ) {
            prefs.edit().putStringSet(subscriptionKey(userId), snoIds).apply()
        }

        /** Clear session-specific preferences on logout.
         *
         * [isOnboardingCompleted] is intentionally preserved: the user should
         * not see the onboarding flow again after logging out and back in.
         * Theme is also preserved so appearance stays stable across sessions.
         * Notification settings are reset together with auth.
         */
        fun clear() {
            val onboardingDone = isOnboardingCompleted
            val selectedThemeMode = themeMode
            val subscribedSnoEntries =
                prefs.all
                    .filterKeys { key -> key.startsWith(KEY_SUBSCRIBED_SNO_IDS_PREFIX) }
                    .mapValues { entry ->
                        @Suppress("UNCHECKED_CAST")
                        (entry.value as? Set<String>)?.toSet().orEmpty()
                    }
            prefs.edit().clear().apply()
            if (onboardingDone) isOnboardingCompleted = true
            themeMode = selectedThemeMode
            if (subscribedSnoEntries.isNotEmpty()) {
                val editor = prefs.edit()
                subscribedSnoEntries.forEach { (key, value) ->
                    editor.putStringSet(key, value)
                }
                editor.apply()
            }
        }

        private fun subscriptionKey(userId: String): String = "$KEY_SUBSCRIBED_SNO_IDS_PREFIX$userId"

        companion object {
            private const val PREFS_FILE = "yasno_prefs"
            private const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
            private const val KEY_THEME_MODE = "theme_mode"
            private const val KEY_PUSH_NOTIFICATIONS = "push_notifications"
            private const val KEY_EMAIL_NOTIFICATIONS = "email_notifications"
            private const val KEY_SUBSCRIBED_SNO_IDS_PREFIX = "subscribed_sno_ids_"
            private const val DEFAULT_THEME_MODE = 0
        }
    }
