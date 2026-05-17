package app.yasno.core.data.di

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.functions.FirebaseFunctions
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

// ============================================================
// Hilt DI Module — replaces all FirebaseXxx.getInstance() calls
// scattered across Activities in the diploma code.
//
// Diploma problem: §3.2–§3.4 call getInstance() directly in
// Activity — untestable, not injectable, memory leaks.
// ============================================================

@Module
@InstallIn(SingletonComponent::class)
object FirebaseModule {

    @Provides
    @Singleton
    fun provideFirebaseAuth(): FirebaseAuth = FirebaseAuth.getInstance()

    @Provides
    @Singleton
    fun provideFirestore(): FirebaseFirestore = FirebaseFirestore.getInstance()

    @Provides
    @Singleton
    fun provideFunctions(): FirebaseFunctions = FirebaseFunctions.getInstance()

    private const val TAG = "FirebaseModule"
    private const val ENCRYPTED_PREFS_NAME = "yasno_secure_prefs"
    private const val FALLBACK_PREFS_NAME = "yasno_prefs_fallback"

    /**
     * Provides SharedPreferences backed by EncryptedSharedPreferences (AES-256-GCM
     * via Android Keystore). Falls back to regular SharedPreferences if Keystore
     * is broken or unavailable.
     *
     * ## Why fallback?
     * ~5–10% of budget devices (Samsung A-series, Huawei Y-series) have broken
     * Keystore implementations that throw KeyStoreException or
     * InvalidKeyException on MasterKey creation. Without a fallback, these
     * devices crash on every app launch.
     *
     * ## Security trade-off
     * Fallback SharedPreferences are NOT encrypted, but are still protected by
     * Android's app sandbox (file-based encryption since Android 10). Tokens
     * stored here are only accessible to this app's UID. This is an acceptable
     * degradation vs. a hard crash.
     */
    @Provides
    @Singleton
    fun provideEncryptedPrefs(
        @ApplicationContext context: Context,
    ): SharedPreferences {
        return try {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context,
                ENCRYPTED_PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
        } catch (e: Exception) {
            // Keystore broken — fall back to unencrypted prefs.
            // Common on: Samsung A-series (broken TEE), Huawei Y-series,
            // rooted devices, and emulators with corrupted Keystore.
            Log.e(TAG, "EncryptedSharedPreferences failed, using fallback", e)
            context.getSharedPreferences(FALLBACK_PREFS_NAME, Context.MODE_PRIVATE)
        }
    }
}

// Repository bindings moved to RepositoryModule.kt
