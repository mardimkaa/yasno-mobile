package ru.yasno.app.data.remote

internal object AuthRequestPolicy {
    private val unauthenticatedPaths =
        setOf(
            "/api/v1/auth/login",
            "/api/v1/auth/register",
            "/api/v1/auth/refresh",
            "/api/v1/auth/password/reset",
            "/api/v1/auth/password/reset/validate",
            "/api/v1/auth/password/reset/confirm",
            "/api/v1/auth/google",
            "/api/v1/auth/vk",
        )

    fun requiresAuthorization(path: String): Boolean = path !in unauthenticatedPaths
}
