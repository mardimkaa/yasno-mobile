package ru.yasno.app.testutil

import ru.yasno.app.auth.TokenStorage

class TestTokenStorage(
    private var accessToken: String? = null,
    private var refreshToken: String? = null,
    private var profileCompleted: Boolean = true,
) : TokenStorage {
    override fun saveAccessToken(token: String) {
        accessToken = token
    }

    override fun saveRefreshToken(token: String) {
        refreshToken = token
    }

    override fun getAccessToken(): String? = accessToken

    override fun getRefreshToken(): String? = refreshToken

    override fun saveProfileCompleted(value: Boolean) {
        profileCompleted = value
    }

    override fun isProfileCompleted(): Boolean = profileCompleted

    override fun clear() {
        accessToken = null
        refreshToken = null
        profileCompleted = true
    }
}
