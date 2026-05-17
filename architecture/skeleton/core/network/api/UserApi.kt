package app.yasno.core.network.api

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import okhttp3.MultipartBody
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path

/**
 * User profile endpoints — CRUD, avatar upload.
 * All endpoints require Bearer token (injected by AuthInterceptor).
 */
interface UserApi {

    @GET("api/v1/users/me")
    suspend fun getCurrentUser(): UserDto

    @GET("api/v1/users/{id}")
    suspend fun getUser(@Path("id") userId: String): UserDto

    @PUT("api/v1/users/{id}")
    suspend fun updateUser(
        @Path("id") userId: String,
        @Body body: UpdateUserRequest,
    ): UserDto

    @Multipart
    @PUT("api/v1/users/{id}/avatar")
    suspend fun uploadAvatar(
        @Path("id") userId: String,
        @Part image: MultipartBody.Part,
    ): AvatarResponse

    @DELETE("api/v1/users/{id}/avatar")
    suspend fun deleteAvatar(@Path("id") userId: String)
}

// ── DTOs ──────────────────────────────────────────────────────

@JsonClass(generateAdapter = true)
data class UserDto(
    val id: String,
    val email: String,
    @Json(name = "first_name") val firstName: String,
    @Json(name = "last_name") val lastName: String,
    @Json(name = "middle_name") val middleName: String? = null,
    val role: String = "student",
    @Json(name = "university_id") val universityId: String? = null,
    @Json(name = "profile_description") val profileDescription: String? = null,
    @Json(name = "profile_image_url") val profileImageUrl: String? = null,
    @Json(name = "social_links") val socialLinks: List<SocialLinkDto> = emptyList(),
    @Json(name = "is_active") val isActive: Boolean = true,
)

@JsonClass(generateAdapter = true)
data class SocialLinkDto(
    val platform: String,
    val url: String,
)

@JsonClass(generateAdapter = true)
data class UpdateUserRequest(
    @Json(name = "first_name") val firstName: String? = null,
    @Json(name = "last_name") val lastName: String? = null,
    @Json(name = "middle_name") val middleName: String? = null,
    @Json(name = "profile_description") val profileDescription: String? = null,
    @Json(name = "social_links") val socialLinks: List<SocialLinkDto>? = null,
)

@JsonClass(generateAdapter = true)
data class AvatarResponse(
    @Json(name = "image_url") val imageUrl: String,
)
