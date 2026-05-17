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

    fun clear()
}
