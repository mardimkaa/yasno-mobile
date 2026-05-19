package ru.yasno.app.auth

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Token storage backed by EncryptedSharedPreferences.
 *
 * Uses AES-256 GCM (keys) and AES-256 SIV (values) via Android Keystore.
 * Falls back to app-sandboxed SharedPreferences if crypto setup fails
 * (e.g. on old emulators without hardware keystore).
 */
@Singleton
class EncryptedTokenStorage
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : TokenStorage {
        private val prefs: SharedPreferences =
            try {
                val masterKey =
                    MasterKey.Builder(context)
                        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                        .build()

                EncryptedSharedPreferences.create(
                    context,
                    PREFS_FILE,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
                )
            } catch (e: Exception) {
                Timber.w(e, "EncryptedSharedPreferences unavailable, falling back to plain prefs")
                context.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
            }

        override fun saveAccessToken(token: String) {
            prefs.edit().putString(KEY_ACCESS_TOKEN, token).apply()
        }

        override fun saveRefreshToken(token: String) {
            prefs.edit().putString(KEY_REFRESH_TOKEN, token).apply()
        }

        override fun getAccessToken(): String? = prefs.getString(KEY_ACCESS_TOKEN, null)

        override fun getRefreshToken(): String? = prefs.getString(KEY_REFRESH_TOKEN, null)

        override fun saveProfileCompleted(value: Boolean) {
            prefs.edit().putBoolean(KEY_PROFILE_COMPLETED, value).apply()
        }

        override fun isProfileCompleted(): Boolean = prefs.getBoolean(KEY_PROFILE_COMPLETED, true)

        override fun clear() {
            prefs.edit().clear().apply()
        }

        companion object {
            private const val PREFS_FILE = "yasno_auth_prefs"
            private const val KEY_ACCESS_TOKEN = "access_token"
            private const val KEY_REFRESH_TOKEN = "refresh_token"
            private const val KEY_PROFILE_COMPLETED = "profile_completed"
        }
    }
