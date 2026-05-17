package app.yasno.core.database.di

import android.content.Context
import android.content.SharedPreferences
import androidx.room.Room
import app.yasno.core.database.YasnoDatabase
import app.yasno.core.database.dao.AuditLogDao
import app.yasno.core.database.dao.EventApplicationDao
import app.yasno.core.database.dao.EventDao
import app.yasno.core.database.dao.NotificationDao
import app.yasno.core.database.dao.SnoDao
import app.yasno.core.database.dao.UserDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import java.security.SecureRandom
import javax.inject.Singleton

/**
 * Hilt module providing Room database encrypted with SQLCipher.
 *
 * ## Encryption Key Strategy
 * The DB passphrase is a random 32-byte key generated once on first launch
 * and persisted in SharedPreferences (encrypted when Keystore is available,
 * unencrypted fallback otherwise — see [app.yasno.core.data.di.FirebaseModule]).
 * It never leaves the device and survives app updates.
 *
 * ## SQLCipher Details
 * - Uses AES-256-CBC for page encryption
 * - HMAC-SHA512 for page integrity
 * - 256k KDF iterations (PBKDF2-HMAC-SHA512)
 *
 * ## Migration Strategy
 * - Development: fallbackToDestructiveMigration (cache-only, no user data loss)
 * - Production: addMigrations(*YasnoDatabase.ALL_MIGRATIONS)
 */
@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    private const val PASSPHRASE_KEY = "db_passphrase"
    private const val PASSPHRASE_LENGTH = 32

    @Provides
    @Singleton
    fun provideDatabase(
        @ApplicationContext context: Context,
        encryptedPrefs: SharedPreferences,
    ): YasnoDatabase {
        System.loadLibrary("sqlcipher")

        val passphrase = getOrCreatePassphrase(encryptedPrefs)
        val factory = SupportOpenHelperFactory(passphrase)

        return Room.databaseBuilder(
            context,
            YasnoDatabase::class.java,
            YasnoDatabase.DATABASE_NAME,
        )
            .openHelperFactory(factory)
            // Development: destructive migration (cache-only DB, no user data loss)
            // Production:  replace with .addMigrations(*YasnoDatabase.ALL_MIGRATIONS)
            .fallbackToDestructiveMigration()
            .build()
    }

    /**
     * Retrieves existing passphrase or generates a new one.
     * Stored in EncryptedSharedPreferences → backed by Android Keystore.
     */
    private fun getOrCreatePassphrase(prefs: SharedPreferences): ByteArray {
        val existing = prefs.getString(PASSPHRASE_KEY, null)
        if (existing != null) {
            return existing.toByteArray(Charsets.ISO_8859_1)
        }

        val random = SecureRandom()
        val passphrase = ByteArray(PASSPHRASE_LENGTH)
        random.nextBytes(passphrase)

        // Store as ISO-8859-1 to preserve raw bytes through String conversion.
        // MUST use commit() (synchronous) — apply() risks losing the passphrase
        // if the process is killed before the async write completes, which would
        // make the encrypted database permanently unreadable.
        prefs.edit()
            .putString(PASSPHRASE_KEY, String(passphrase, Charsets.ISO_8859_1))
            .commit()

        return passphrase
    }

    // ── DAO providers ─────────────────────────────────────────

    @Provides fun provideUserDao(db: YasnoDatabase): UserDao = db.userDao()
    @Provides fun provideEventDao(db: YasnoDatabase): EventDao = db.eventDao()
    @Provides fun provideSnoDao(db: YasnoDatabase): SnoDao = db.snoDao()
    @Provides fun provideEventApplicationDao(db: YasnoDatabase): EventApplicationDao = db.eventApplicationDao()
    @Provides fun provideNotificationDao(db: YasnoDatabase): NotificationDao = db.notificationDao()
    @Provides fun provideAuditLogDao(db: YasnoDatabase): AuditLogDao = db.auditLogDao()
}
