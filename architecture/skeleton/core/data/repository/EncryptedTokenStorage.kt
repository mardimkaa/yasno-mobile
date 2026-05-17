package app.yasno.core.data.repository

import android.content.SharedPreferences
import javax.inject.Inject
import javax.inject.Singleton

// ============================================================
// Token storage using SharedPreferences injected by Hilt.
// Normally backed by EncryptedSharedPreferences (AES-256-GCM,
// Android Keystore). On devices with broken Keystore, falls
// back to regular SharedPreferences (still app-sandboxed).
// See FirebaseModule.provideEncryptedPrefs() for fallback logic.
//
// Replaces: diploma stores no tokens at all — on restart, user
// must re-login. This adds persistent session with security.
// ============================================================

@Singleton
class EncryptedTokenStorage @Inject constructor(
    private val prefs: SharedPreferences,
) : TokenStorage {

    override fun saveAccessToken(token: String) {
        prefs.edit().putString(KEY_ACCESS_TOKEN, token).apply()
    }

    override fun getAccessToken(): String? =
        prefs.getString(KEY_ACCESS_TOKEN, null)

    override fun clear() {
        prefs.edit().clear().apply()
    }

    private companion object {
        const val KEY_ACCESS_TOKEN = "access_token"
    }
}
