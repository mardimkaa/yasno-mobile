package ru.yasno.app.data.local

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Provides a per-installation random SQLCipher passphrase stored in
 * EncryptedSharedPreferences (Android Keystore AES-256-GCM).
 *
 * On first run a 32-byte random key is generated and persisted encrypted.
 * Subsequent runs read back the same key. Falls back to unencrypted
 * SharedPreferences on emulators without hardware keystore, which still
 * provides app-sandbox isolation.
 */
@Singleton
class DatabasePassphraseProvider
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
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
                Timber.w(e, "EncryptedSharedPreferences unavailable for DB passphrase, using plain prefs")
                context.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
            }

        fun getPassphrase(): ByteArray {
            val stored = prefs.getString(KEY_PASSPHRASE, null)
            if (stored != null) return Base64.decode(stored, Base64.NO_WRAP)

            val passphrase = ByteArray(32).also { SecureRandom().nextBytes(it) }
            prefs.edit()
                .putString(KEY_PASSPHRASE, Base64.encodeToString(passphrase, Base64.NO_WRAP))
                .apply()
            return passphrase
        }

        companion object {
            private const val PREFS_FILE = "yasno_db_prefs"
            private const val KEY_PASSPHRASE = "db_passphrase"
        }
    }
