package ru.yasno.app.auth

/**
 * Contract for secure access token persistence.
 *
 * Production implementation uses EncryptedSharedPreferences (AES-256 via Android Keystore).
 * During development the stub keeps the token in memory only.
 */
interface TokenStorage {
    fun saveAccessToken(token: String)

    fun saveRefreshToken(token: String)

    fun getAccessToken(): String?

    fun getRefreshToken(): String?

    /**
     * Cached `profile_completed` flag from the last server response — read synchronously by
     * [LaunchViewModel] before any network call so the app can route a returning user with
     * an incomplete OAuth-registered profile to ProfileSetupScreen on cold start.
     * Defaults to true so existing email/password users (no cached flag) are not redirected
     * unnecessarily.
     */
    fun saveProfileCompleted(value: Boolean)

    fun isProfileCompleted(): Boolean

    fun clear()
}
