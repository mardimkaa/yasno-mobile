package app.yasno.core.network.api

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import retrofit2.http.Body
import retrofit2.http.POST

/**
 * Auth endpoints — login, register, token refresh, password operations.
 *
 * These endpoints are called WITHOUT Bearer token (see AuthInterceptor skip list).
 * Token is returned in the response body and saved to TokenStorage by the repository.
 */
interface AuthApi {

    @POST("api/v1/auth/login")
    suspend fun login(@Body body: LoginRequest): AuthResponse

    @POST("api/v1/auth/register")
    suspend fun register(@Body body: RegisterRequest): AuthResponse

    @POST("api/v1/auth/google")
    suspend fun loginWithGoogle(@Body body: GoogleAuthRequest): AuthResponse

    @POST("api/v1/auth/refresh")
    suspend fun refreshToken(@Body body: RefreshTokenRequest): TokenResponse

    @POST("api/v1/auth/password/change")
    suspend fun changePassword(@Body body: ChangePasswordRequest)

    @POST("api/v1/auth/password/reset")
    suspend fun requestPasswordReset(@Body body: PasswordResetRequest)

    @POST("api/v1/auth/logout")
    suspend fun logout()
}

// ── Request DTOs ──────────────────────────────────────────────

@JsonClass(generateAdapter = true)
data class LoginRequest(
    val email: String,
    val password: String,
)

@JsonClass(generateAdapter = true)
data class RegisterRequest(
    val email: String,
    val password: String,
    @Json(name = "first_name") val firstName: String,
    @Json(name = "last_name") val lastName: String,
    @Json(name = "middle_name") val middleName: String? = null,
)

@JsonClass(generateAdapter = true)
data class GoogleAuthRequest(
    @Json(name = "id_token") val idToken: String,
)

@JsonClass(generateAdapter = true)
data class RefreshTokenRequest(
    @Json(name = "refresh_token") val refreshToken: String,
)

@JsonClass(generateAdapter = true)
data class ChangePasswordRequest(
    @Json(name = "current_password") val currentPassword: String,
    @Json(name = "new_password") val newPassword: String,
)

@JsonClass(generateAdapter = true)
data class PasswordResetRequest(
    val email: String,
)

// ── Response DTOs ─────────────────────────────────────────────

@JsonClass(generateAdapter = true)
data class AuthResponse(
    val user: UserDto,
    @Json(name = "access_token") val accessToken: String,
    @Json(name = "refresh_token") val refreshToken: String,
    @Json(name = "expires_in") val expiresIn: Long,
)

@JsonClass(generateAdapter = true)
data class TokenResponse(
    @Json(name = "access_token") val accessToken: String,
    @Json(name = "expires_in") val expiresIn: Long,
)
