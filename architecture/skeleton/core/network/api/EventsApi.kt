package app.yasno.core.network.api

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Events, SNO, and application endpoints.
 * All endpoints require Bearer token (injected by AuthInterceptor).
 */
interface EventsApi {

    // ── Events ────────────────────────────────────────────────

    @GET("api/v1/events")
    suspend fun getEvents(
        @Query("status") status: String? = null,
        @Query("category") category: String? = null,
        @Query("is_online") isOnline: Boolean? = null,
        @Query("sno_id") snoId: String? = null,
        @Query("q") searchQuery: String? = null,
        @Query("page") page: Int = 0,
        @Query("size") size: Int = 20,
    ): PaginatedResponse<EventDto>

    @GET("api/v1/events/{id}")
    suspend fun getEvent(@Path("id") eventId: String): EventDto

    @POST("api/v1/events")
    suspend fun createEvent(@Body body: CreateEventRequest): EventDto

    @PUT("api/v1/events/{id}")
    suspend fun updateEvent(
        @Path("id") eventId: String,
        @Body body: UpdateEventRequest,
    ): EventDto

    @DELETE("api/v1/events/{id}")
    suspend fun deleteEvent(@Path("id") eventId: String)

    // ── Event Applications ────────────────────────────────────

    @POST("api/v1/events/{eventId}/applications")
    suspend fun applyToEvent(@Path("eventId") eventId: String): ApplicationDto

    @GET("api/v1/events/{eventId}/applications")
    suspend fun getEventApplications(
        @Path("eventId") eventId: String,
    ): List<ApplicationDto>

    @GET("api/v1/users/me/applications")
    suspend fun getMyApplications(): List<ApplicationDto>

    @PUT("api/v1/applications/{id}/status")
    suspend fun updateApplicationStatus(
        @Path("id") applicationId: String,
        @Body body: UpdateStatusRequest,
    ): ApplicationDto

    // ── SNO ───────────────────────────────────────────────────

    @GET("api/v1/sno")
    suspend fun getSnoList(): List<SnoDto>

    @GET("api/v1/sno/{id}")
    suspend fun getSno(@Path("id") snoId: String): SnoDto

    @POST("api/v1/sno/{id}/membership")
    suspend fun requestMembership(@Path("id") snoId: String)

    @PUT("api/v1/sno/membership/{id}/status")
    suspend fun updateMembershipStatus(
        @Path("id") membershipId: String,
        @Body body: UpdateStatusRequest,
    )
}

// ── Generic paginated response ────────────────────────────────

@JsonClass(generateAdapter = true)
data class PaginatedResponse<T>(
    val content: List<T>,
    val page: Int,
    val size: Int,
    @Json(name = "total_elements") val totalElements: Long,
    @Json(name = "total_pages") val totalPages: Int,
)

// ── Event DTOs ────────────────────────────────────────────────

@JsonClass(generateAdapter = true)
data class EventDto(
    val id: String,
    val title: String,
    val description: String? = null,
    @Json(name = "start_date_time") val startDateTime: String,  // ISO-8601
    @Json(name = "end_date_time") val endDateTime: String,
    val location: String? = null,
    @Json(name = "is_online") val isOnline: Boolean = false,
    @Json(name = "online_link") val onlineLink: String? = null,
    @Json(name = "organizer_id") val organizerId: String,
    @Json(name = "sno_id") val snoId: String,
    val category: String? = null,
    val tags: List<String> = emptyList(),
    @Json(name = "event_type") val eventType: String = "OPEN",
    val status: String = "PLANNED",
    @Json(name = "approval_status") val approvalStatus: String = "PENDING",
    @Json(name = "is_archived") val isArchived: Boolean = false,
    @Json(name = "registration_deadline") val registrationDeadline: String? = null,
    @Json(name = "banner_image_url") val bannerImageUrl: String? = null,
)

@JsonClass(generateAdapter = true)
data class CreateEventRequest(
    val title: String,
    val description: String? = null,
    @Json(name = "start_date_time") val startDateTime: String,
    @Json(name = "end_date_time") val endDateTime: String,
    val location: String? = null,
    @Json(name = "is_online") val isOnline: Boolean = false,
    @Json(name = "online_link") val onlineLink: String? = null,
    @Json(name = "sno_id") val snoId: String,
    val category: String? = null,
    val tags: List<String> = emptyList(),
    @Json(name = "event_type") val eventType: String = "OPEN",
)

@JsonClass(generateAdapter = true)
data class UpdateEventRequest(
    val title: String? = null,
    val description: String? = null,
    @Json(name = "start_date_time") val startDateTime: String? = null,
    @Json(name = "end_date_time") val endDateTime: String? = null,
    val location: String? = null,
    @Json(name = "is_online") val isOnline: Boolean? = null,
    @Json(name = "online_link") val onlineLink: String? = null,
    val category: String? = null,
    val tags: List<String>? = null,
    @Json(name = "event_type") val eventType: String? = null,
    val status: String? = null,
)

// ── Application DTOs ──────────────────────────────────────────

@JsonClass(generateAdapter = true)
data class ApplicationDto(
    val id: String,
    @Json(name = "user_id") val userId: String,
    @Json(name = "event_id") val eventId: String,
    val status: String = "PENDING",
    @Json(name = "created_at") val createdAt: String,
)

@JsonClass(generateAdapter = true)
data class UpdateStatusRequest(val status: String)

// ── SNO DTOs ──────────────────────────────────────────────────

@JsonClass(generateAdapter = true)
data class SnoDto(
    val id: String,
    @Json(name = "full_name") val fullName: String,
    val description: String? = null,
    @Json(name = "university_id") val universityId: String,
    @Json(name = "head_id") val headId: String,
    @Json(name = "profile_image_url") val profileImageUrl: String? = null,
    @Json(name = "social_links") val socialLinks: List<SocialLinkDto> = emptyList(),
    @Json(name = "member_count") val memberCount: Int = 0,
    @Json(name = "event_count") val eventCount: Int = 0,
)
