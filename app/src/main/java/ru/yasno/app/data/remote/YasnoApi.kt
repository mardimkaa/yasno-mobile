package ru.yasno.app.data.remote

import com.squareup.moshi.Json
import okhttp3.MultipartBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

interface YasnoApi {
    @POST("api/v1/auth/login")
    suspend fun login(
        @Body body: LoginRequest,
    ): AuthResponse

    @POST("api/v1/auth/register")
    suspend fun register(
        @Body body: RegisterRequest,
    ): AuthResponse

    @POST("api/v1/auth/google")
    suspend fun loginWithGoogle(
        @Body body: GoogleAuthRequest,
    ): AuthResponse

    @POST("api/v1/auth/vk")
    suspend fun loginWithVk(
        @Body body: VkAuthRequest,
    ): AuthResponse

    @GET("api/v1/users/me/auth-links")
    suspend fun getAuthLinks(): AuthLinksResponse

    @POST("api/v1/users/me/auth-links/vk")
    suspend fun linkVk(
        @Body body: VkAuthRequest,
    ): AuthLinksResponse

    // ASSUMPTION (confirm with backend): linking Google by re-validating an idToken,
    // analogous to /auth/google but in linking mode (does not issue access/refresh tokens).
    @POST("api/v1/users/me/auth-links/google")
    suspend fun linkGoogle(
        @Body body: GoogleAuthRequest,
    ): AuthLinksResponse

    // ASSUMPTION (confirm with backend): provider = "google" | "vk"; returns updated link state.
    // Backend MUST refuse if it would leave the user without any way to log in.
    @DELETE("api/v1/users/me/auth-links/{provider}")
    suspend fun unlinkAuthProvider(
        @Path("provider") provider: String,
    ): AuthLinksResponse

    @POST("api/v1/auth/refresh")
    suspend fun refresh(
        @Body body: RefreshTokenRequest,
    ): TokenResponse

    @POST("api/v1/auth/password/change")
    suspend fun changePassword(
        @Body body: ChangePasswordRequest,
    )

    @POST("api/v1/auth/password/reset")
    suspend fun resetPassword(
        @Body body: PasswordResetRequest,
    )

    @GET("api/v1/auth/password/reset/validate")
    suspend fun validatePasswordResetToken(
        @Query("token") token: String,
    )

    @POST("api/v1/auth/password/reset/confirm")
    suspend fun confirmPasswordReset(
        @Body body: PasswordResetConfirmRequest,
    )

    @POST("api/v1/auth/logout")
    suspend fun logout()

    @GET("api/v1/users/me")
    suspend fun getCurrentUser(): UserResponse

    @PUT("api/v1/users/{id}")
    suspend fun updateUser(
        @Path("id") userId: String,
        @Body body: UpdateProfileRequest,
    ): UserResponse

    @GET("api/v1/users/me/applications")
    suspend fun getMyApplications(): List<ApplicationResponse>

    @GET("api/v1/users/me/events")
    suspend fun getMyEvents(): MyEventsResponse

    @GET("api/v1/users/search")
    suspend fun searchUsers(
        @Query("q") query: String? = null,
        @Query("limit") limit: Int = 20,
    ): List<PublicUserSearchResponse>

    @GET("api/v1/users/{id}/public")
    suspend fun getPublicUserProfile(
        @Path("id") userId: String,
    ): PublicUserProfileResponse

    @GET("api/v1/users/{id}/posts")
    suspend fun getUserPosts(
        @Path("id") userId: String,
    ): List<PostResponse>

    @GET("api/v1/users/{id}/wall")
    suspend fun getUserWall(
        @Path("id") userId: String,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int = 20,
    ): CursorPageResponse<WallItemResponse>

    @POST("api/v1/users/me/posts")
    suspend fun createPersonalPost(
        @Body body: CreatePostRequest,
    ): PostResponse

    @GET("api/v1/users/me/memberships")
    suspend fun getMyMemberships(): List<SnoMembershipResponse>

    @GET("api/v1/users/me/sno-subscriptions")
    suspend fun getMySnoSubscriptions(): List<SnoResponse>

    @GET("api/v1/universities")
    suspend fun getUniversities(
        @Query("q") query: String? = null,
    ): List<UniversityResponse>

    @POST("api/v1/universities")
    suspend fun createUniversity(
        @Body body: CreateUniversityRequest,
    ): UniversityResponse

    @GET("api/v1/events")
    suspend fun getEvents(
        @Query("status") status: String? = null,
        @Query("category") category: String? = null,
        @Query("is_online") isOnline: Boolean? = null,
        @Query("sno_id") snoId: String? = null,
        @Query("q") query: String? = null,
        @Query("page") page: Int = 0,
        @Query("size") size: Int = 20,
    ): PaginatedResponse<EventResponse>

    @GET("api/v1/events/recommendations")
    suspend fun getRecommendedEvents(
        @Query("page") page: Int = 0,
        @Query("size") size: Int = 20,
    ): PaginatedResponse<EventResponse>

    @GET("api/v1/events/{id}")
    suspend fun getEvent(
        @Path("id") eventId: String,
    ): EventResponse

    @POST("api/v1/events")
    suspend fun createEvent(
        @Body body: CreateEventRequest,
    ): EventResponse

    @PUT("api/v1/events/{id}")
    suspend fun updateEvent(
        @Path("id") eventId: String,
        @Body body: UpdateEventRequest,
    ): EventResponse

    @GET("api/v1/events/{id}/responsible-candidates")
    suspend fun getEventResponsibleCandidates(
        @Path("id") eventId: String,
    ): List<SnoMembershipRosterEntryResponse>

    @POST("api/v1/events/{id}/responsibility-invites")
    suspend fun inviteEventResponsible(
        @Path("id") eventId: String,
        @Body body: CreateEventResponsibilityInviteRequest,
    ): EventResponsibilityInviteResponse

    @POST("api/v1/events/{eventId}/responsibility-invites/{inviteId}/accept")
    suspend fun acceptEventResponsibilityInvite(
        @Path("eventId") eventId: String,
        @Path("inviteId") inviteId: String,
    ): EventResponsibilityInviteResponse

    @POST("api/v1/events/{eventId}/responsibility-invites/{inviteId}/decline")
    suspend fun declineEventResponsibilityInvite(
        @Path("eventId") eventId: String,
        @Path("inviteId") inviteId: String,
    ): EventResponsibilityInviteResponse

    @POST("api/v1/events/{id}/responsibles/reorder")
    suspend fun reorderEventResponsibles(
        @Path("id") eventId: String,
        @Body body: ReorderEventResponsiblesRequest,
    ): List<EventResponsibleResponse>

    @GET("api/v1/feed")
    suspend fun getFeed(
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int = 20,
    ): CursorPageResponse<FeedItemResponse>

    @POST("api/v1/posts/{id}/reaction")
    suspend fun setPostReaction(
        @Path("id") postId: String,
        @Body body: PostReactionRequest,
    ): PostResponse

    @DELETE("api/v1/posts/{id}/reaction")
    suspend fun clearPostReaction(
        @Path("id") postId: String,
    ): PostResponse

    @GET("api/v1/posts/{id}/reactions")
    suspend fun getPostReactions(
        @Path("id") postId: String,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int = 20,
    ): CursorPageResponse<ReactionActorResponse>

    @GET("api/v1/posts/{id}/comments")
    suspend fun getPostComments(
        @Path("id") postId: String,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int = 20,
    ): CursorPageResponse<PostCommentResponse>

    @POST("api/v1/posts/{id}/comments")
    suspend fun createPostComment(
        @Path("id") postId: String,
        @Body body: CreatePostCommentRequest,
    ): PostCommentResponse

    @POST("api/v1/comments/{commentId}/reaction")
    suspend fun togglePostCommentReaction(
        @Path("commentId") commentId: String,
        @Body body: PostReactionRequest,
    ): PostCommentResponse

    @DELETE("api/v1/posts/{postId}/comments/{commentId}")
    suspend fun deletePostComment(
        @Path("postId") postId: String,
        @Path("commentId") commentId: String,
        @Query("expected_version") expectedVersion: Int,
    )

    @POST("api/v1/posts/{id}/reposts")
    suspend fun repostPost(
        @Path("id") postId: String,
        @Body body: CreateRepostRequest,
    ): PostResponse

    @GET("api/v1/chats")
    suspend fun getChats(): List<ChatSummaryResponse>

    @POST("api/v1/chats/direct")
    suspend fun createDirectChat(
        @Body body: CreateDirectChatRequest,
    ): ChatSummaryResponse

    @POST("api/v1/chats/sno/{snoId}")
    suspend fun createSnoContactChat(
        @Path("snoId") snoId: String,
    ): ChatSummaryResponse

    @GET("api/v1/chats/{id}/messages")
    suspend fun getChatMessages(
        @Path("id") chatId: String,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int = 30,
    ): CursorPageResponse<ChatMessageResponse>

    @GET("api/v1/chats/events")
    suspend fun getChatEvents(
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int = 50,
    ): CursorPageResponse<ChatEventResponse>

    @GET("api/v1/chats/unread-count")
    suspend fun getUnreadChatCount(): CountResponse

    @GET("api/v1/chats/{id}/read-state")
    suspend fun getChatReadState(
        @Path("id") chatId: String,
    ): ChatReadStateResponse

    @POST("api/v1/chats/{id}/messages")
    suspend fun sendChatMessage(
        @Path("id") chatId: String,
        @Body body: SendChatMessageRequest,
    ): ChatMessageResponse

    @PUT("api/v1/chats/{chatId}/messages/{messageId}")
    suspend fun updateChatMessage(
        @Path("chatId") chatId: String,
        @Path("messageId") messageId: String,
        @Body body: UpdateChatMessageRequest,
    ): ChatMessageResponse

    @DELETE("api/v1/chats/{chatId}/messages/{messageId}")
    suspend fun deleteChatMessage(
        @Path("chatId") chatId: String,
        @Path("messageId") messageId: String,
        @Query("expected_version") expectedVersion: Int,
    ): Response<Unit>

    @PUT("api/v1/chats/{id}/read")
    suspend fun markChatRead(
        @Path("id") chatId: String,
        @Body body: MarkChatReadRequest = MarkChatReadRequest(),
    ): ChatReadStateResponse

    @Multipart
    @POST("api/v1/uploads/images")
    suspend fun uploadImage(
        @Part file: MultipartBody.Part,
        @Part("sha256") sha256: okhttp3.RequestBody? = null,
    ): ImageUploadResponse

    /** Idempotent dedup probe — 200 with metadata if server already has this hash, 404 otherwise. */
    @GET("api/v1/uploads/images/{sha256}")
    suspend fun probeUploadedImage(
        @Path("sha256") sha256: String,
    ): Response<ImageUploadResponse>

    @POST("api/v1/events/{id}/applications")
    suspend fun registerForEvent(
        @Path("id") eventId: String,
        @Body body: EventApplicationRequest = EventApplicationRequest(),
    ): ApplicationResponse

    @GET("api/v1/events/{id}/applications")
    suspend fun getEventApplications(
        @Path("id") eventId: String,
    ): List<ApplicationResponse>

    @GET("api/v1/events/{id}/applications/export-data")
    suspend fun getEventApplicationsExportData(
        @Path("id") eventId: String,
        @Query("status") status: String? = null,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int = 100,
        @Query("includeSensitive") includeSensitive: Boolean = false,
    ): EventApplicationsExportPageResponse

    @PUT("api/v1/applications/{id}/status")
    suspend fun updateApplicationStatus(
        @Path("id") applicationId: String,
        @Body body: UpdateStatusRequest,
    ): ApplicationResponse

    @DELETE("api/v1/events/{id}/applications/me")
    suspend fun unregisterFromEvent(
        @Path("id") eventId: String,
    )

    @GET("api/v1/sno")
    suspend fun getSnoList(): List<SnoResponse>

    @GET("api/v1/sno/{id}")
    suspend fun getSno(
        @Path("id") snoId: String,
    ): SnoResponse

    @PUT("api/v1/sno/{id}")
    suspend fun updateSno(
        @Path("id") snoId: String,
        @Body body: UpdateSnoRequest,
    ): SnoResponse

    @GET("api/v1/sno/{id}/upcoming-events")
    suspend fun getSnoUpcomingEvents(
        @Path("id") snoId: String,
        @Query("limit") limit: Int = 10,
    ): List<EventResponse>

    @GET("api/v1/sno/{id}/cabinet/summary")
    suspend fun getSnoCabinetSummary(
        @Path("id") snoId: String,
    ): SnoCabinetSummaryResponse

    @GET("api/v1/sno/{id}/audit")
    suspend fun getSnoAudit(
        @Path("id") snoId: String,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int = 20,
    ): CursorPageResponse<AuditEntryResponse>

    @GET("api/v1/sno/{id}/posts")
    suspend fun getSnoPosts(
        @Path("id") snoId: String,
    ): List<PostResponse>

    @GET("api/v1/sno/{id}/wall")
    suspend fun getSnoWall(
        @Path("id") snoId: String,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int = 20,
    ): CursorPageResponse<WallItemResponse>

    @POST("api/v1/sno/{id}/posts")
    suspend fun createSnoPost(
        @Path("id") snoId: String,
        @Body body: CreatePostRequest,
    ): PostResponse

    @POST("api/v1/sno")
    suspend fun createSno(
        @Body body: CreateSnoRequest,
    ): SnoResponse

    @POST("api/v1/sno/{id}/membership")
    suspend fun joinSno(
        @Path("id") snoId: String,
    ): Response<Unit>

    @DELETE("api/v1/sno/{id}/membership")
    suspend fun leaveSno(
        @Path("id") snoId: String,
    ): Response<Unit>

    @POST("api/v1/sno/{id}/subscription")
    suspend fun subscribeToSno(
        @Path("id") snoId: String,
    ): Response<Unit>

    @DELETE("api/v1/sno/{id}/subscription")
    suspend fun unsubscribeFromSno(
        @Path("id") snoId: String,
    ): Response<Unit>

    @GET("api/v1/sno/{id}/subscribers")
    suspend fun getSnoSubscribers(
        @Path("id") snoId: String,
    ): List<SnoSubscriberResponse>

    @GET("api/v1/sno/{id}/members")
    suspend fun getPublicSnoMembers(
        @Path("id") snoId: String,
    ): List<PublicSnoMemberResponse>

    @GET("api/v1/sno/check")
    suspend fun checkSnoExists(
        @Query("name") name: String,
    ): SnoExistsResponse

    @GET("api/v1/sno/{id}/memberships")
    suspend fun getSnoMemberships(
        @Path("id") snoId: String,
        @Query("status") status: String? = null,
    ): List<SnoMembershipRosterEntryResponse>

    @PUT("api/v1/sno/membership/{id}/status")
    suspend fun updateSnoMembershipStatus(
        @Path("id") membershipId: String,
        @Body body: UpdateMembershipStatusRequest,
    )

    @PUT("api/v1/sno/membership/{id}/role")
    suspend fun updateSnoMemberRole(
        @Path("id") membershipId: String,
        @Body body: UpdateSnoMemberRoleRequest,
    )

    @DELETE("api/v1/sno/membership/{id}")
    suspend fun removeSnoMember(
        @Path("id") membershipId: String,
    )

    @PUT("api/v1/sno/{snoId}/members/{userId}/status")
    suspend fun updateSnoMemberStatusByUser(
        @Path("snoId") snoId: String,
        @Path("userId") userId: String,
        @Body body: UpdateMembershipStatusRequest,
    )

    @PUT("api/v1/sno/{snoId}/members/{userId}/role")
    suspend fun updateSnoMemberRoleByUser(
        @Path("snoId") snoId: String,
        @Path("userId") userId: String,
        @Body body: UpdateSnoMemberRoleRequest,
    )

    @DELETE("api/v1/sno/{snoId}/members/{userId}")
    suspend fun removeSnoMemberByUser(
        @Path("snoId") snoId: String,
        @Path("userId") userId: String,
    )

    @POST("api/v1/sno/{id}/transfer-ownership")
    suspend fun transferSnoOwnership(
        @Path("id") snoId: String,
        @Body body: TransferSnoOwnershipRequest,
    ): SnoResponse

    @PUT("api/v1/sno/{snoId}/owner")
    suspend fun transferSnoOwnershipByUser(
        @Path("snoId") snoId: String,
        @Body body: TransferSnoOwnershipRequest,
    ): SnoResponse

    @GET("api/v1/notifications")
    suspend fun getNotifications(
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int = 20,
        @Query("status") status: String = "all",
    ): CursorPageResponse<NotificationResponse>

    @PUT("api/v1/notifications/{id}/read")
    suspend fun markNotificationRead(
        @Path("id") id: String,
    ): Response<Unit>

    @PUT("api/v1/notifications/read-all")
    suspend fun markAllNotificationsRead(): Response<Unit>

    @DELETE("api/v1/notifications/{id}")
    suspend fun deleteNotification(
        @Path("id") id: String,
    ): Response<Unit>

    @DELETE("api/v1/notifications")
    suspend fun deleteAllNotifications(): Response<Unit>

    @GET("api/v1/notifications/unread-count")
    suspend fun getUnreadNotificationCount(): CountResponse

    @GET("api/v1/posts/{id}")
    suspend fun getPost(
        @Path("id") postId: String,
    ): PostResponse

    @PUT("api/v1/posts/{id}")
    suspend fun updatePost(
        @Path("id") postId: String,
        @Body body: UpdatePostRequest,
    ): PostResponse

    @DELETE("api/v1/posts/{id}")
    suspend fun deletePost(
        @Path("id") postId: String,
        @Query("expected_version") expectedVersion: Int,
    )

    @PUT("api/v1/sno/{snoId}/posts/{postId}/pin")
    suspend fun pinSnoPost(
        @Path("snoId") snoId: String,
        @Path("postId") postId: String,
    ): PostResponse

    @DELETE("api/v1/sno/{snoId}/posts/{postId}/pin")
    suspend fun unpinSnoPost(
        @Path("snoId") snoId: String,
        @Path("postId") postId: String,
    ): PostResponse

    @PUT("api/v1/posts/{postId}/comments/{commentId}")
    suspend fun updatePostComment(
        @Path("postId") postId: String,
        @Path("commentId") commentId: String,
        @Body body: UpdatePostCommentRequest,
    ): PostCommentResponse

    @POST("api/v1/posts/{id}/hide")
    suspend fun hidePost(
        @Path("id") postId: String,
        @Body body: ModerationActionRequest,
    ): PostResponse

    @POST("api/v1/posts/{id}/restore")
    suspend fun restorePost(
        @Path("id") postId: String,
        @Body body: ModerationActionRequest,
    ): PostResponse

    @POST("api/v1/events/{id}/hide-from-wall")
    suspend fun hideEventFromWall(
        @Path("id") eventId: String,
        @Body body: ModerationActionRequest,
    ): EventResponse

    @POST("api/v1/events/{id}/restore-to-wall")
    suspend fun restoreEventToWall(
        @Path("id") eventId: String,
        @Body body: ModerationActionRequest,
    ): EventResponse

    @DELETE("api/v1/events/{id}")
    suspend fun deleteEvent(
        @Path("id") eventId: String,
    )

    @POST("api/v1/moderation/reports/{targetType}/{targetId}")
    suspend fun reportTarget(
        @Path("targetType") targetType: String,
        @Path("targetId") targetId: String,
        @Body body: ModerationActionRequest,
    ): ModerationCaseResponse

    @GET("api/v1/moderation/cases")
    suspend fun getModerationCases(
        @Query("scope_type") scopeType: String? = null,
        @Query("scope_id") scopeId: String? = null,
    ): List<ModerationCaseResponse>

    @GET("api/v1/moderation/cases/{id}")
    suspend fun getModerationCase(
        @Path("id") caseId: String,
    ): ModerationCaseResponse

    @POST("api/v1/moderation/cases/{id}/hide")
    suspend fun hideModerationCase(
        @Path("id") caseId: String,
        @Body body: ModerationActionRequest,
    ): ModerationCaseResponse

    @POST("api/v1/moderation/cases/{id}/restore")
    suspend fun restoreModerationCase(
        @Path("id") caseId: String,
        @Body body: ModerationActionRequest,
    ): ModerationCaseResponse

    @POST("api/v1/moderation/cases/{id}/close-no-action")
    suspend fun closeModerationCaseNoAction(
        @Path("id") caseId: String,
        @Body body: ModerationActionRequest,
    ): ModerationCaseResponse

    @GET("api/v1/{scopeType}/{scopeId}/activity")
    suspend fun getActivity(
        @Path("scopeType") scopeType: String,
        @Path("scopeId") scopeId: String,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int = 20,
    ): CursorPageResponse<ActivityEntryResponse>

    @GET("api/v1/posts/{id}/activity")
    suspend fun getPostActivity(
        @Path("id") postId: String,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int = 20,
    ): CursorPageResponse<ActivityEntryResponse>

    @GET("api/v1/events/{id}/activity")
    suspend fun getEventActivity(
        @Path("id") eventId: String,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int = 20,
    ): CursorPageResponse<ActivityEntryResponse>
}

data class LoginRequest(
    val email: String,
    val password: String,
)

data class RegisterRequest(
    val email: String,
    val password: String,
    @Json(name = "first_name")
    val firstName: String,
    @Json(name = "last_name")
    val lastName: String,
    @Json(name = "middle_name")
    val middleName: String? = null,
)

data class GoogleAuthRequest(
    @Json(name = "id_token")
    val idToken: String,
    /**
     * "login" or "register". Null is treated as "login" by older clients/backend.
     * Distinguishes the two flows so backend can reject creation in login mode
     * (account_not_found_register_required) or reject login when the email is
     * known but Google is not yet linked (existing_email_requires_password_login).
     */
    val mode: String? = null,
)

data class VkAuthRequest(
    val code: String,
    @Json(name = "device_id")
    val deviceId: String,
    @Json(name = "code_verifier")
    val codeVerifier: String,
    /** See [GoogleAuthRequest.mode]. */
    val mode: String? = null,
)

data class AuthLinksResponse(
    @Json(name = "vk_linked")
    val vkLinked: Boolean,
    @Json(name = "google_linked")
    val googleLinked: Boolean = false,
    /**
     * Whether the user has a real password set. Drives the client-side "you cannot
     * unlink the last login method" guard. Older backends default to true.
     */
    @Json(name = "has_password")
    val hasPassword: Boolean = true,
)

data class RefreshTokenRequest(
    @Json(name = "refresh_token")
    val refreshToken: String,
)

data class ChangePasswordRequest(
    @Json(name = "current_password")
    val currentPassword: String,
    @Json(name = "new_password")
    val newPassword: String,
)

data class PasswordResetRequest(
    val email: String,
)

data class PasswordResetConfirmRequest(
    val token: String,
    @Json(name = "new_password")
    val newPassword: String,
)

data class UpdateProfileRequest(
    @Json(name = "first_name")
    val firstName: String? = null,
    @Json(name = "last_name")
    val lastName: String? = null,
    @Json(name = "middle_name")
    val middleName: String? = null,
    // ASSUMPTION (confirm with backend): the existing PUT /api/v1/users/{id} accepts
    // university_id when set on the user. Required for the profile-setup screen on new
    // OAuth registrations. If backend uses a separate endpoint, we'll switch later —
    // contract change is local to this DTO.
    @Json(name = "university_id")
    val universityId: String? = null,
    @Json(name = "profile_description")
    val profileDescription: String? = null,
    @Json(name = "profile_image_url")
    val profileImageUrl: String? = null,
    @Json(name = "social_links")
    val socialLinks: List<SocialLinkRequest>? = null,
)

data class AuthResponse(
    val user: UserResponse,
    @Json(name = "access_token")
    val accessToken: String,
    @Json(name = "refresh_token")
    val refreshToken: String,
    @Json(name = "expires_in")
    val expiresIn: Long,
    // ASSUMPTION (confirm with backend): is_new_user = true on the first /auth/google or
    // /auth/vk call when backend created a new user from the OAuth identity. Used by the
    // client to redirect new OAuth users to the profile-setup screen.
    // Defaulted to false so missing field falls back to "existing user" behavior.
    @Json(name = "is_new_user")
    val isNewUser: Boolean = false,
)

data class TokenResponse(
    @Json(name = "access_token")
    val accessToken: String,
    @Json(name = "refresh_token")
    val refreshToken: String? = null,
    @Json(name = "expires_in")
    val expiresIn: Long,
)

data class UserResponse(
    val id: String,
    val email: String,
    @Json(name = "first_name")
    val firstName: String,
    @Json(name = "last_name")
    val lastName: String,
    @Json(name = "middle_name")
    val middleName: String? = null,
    val role: String = "student",
    @Json(name = "university_id")
    val universityId: String? = null,
    @Json(name = "university_name")
    val universityName: String? = null,
    @Json(name = "profile_description")
    val profileDescription: String? = null,
    @Json(name = "profile_image_url")
    val profileImageUrl: String? = null,
    @Json(name = "social_links")
    val socialLinks: List<SocialLinkResponse> = emptyList(),
    /** TRUE when first/last name and university are filled in. New OAuth registrations start with FALSE. */
    @Json(name = "profile_completed")
    val profileCompleted: Boolean = true,
    /** Mirrors users.has_password on the server. Older backends default to true. */
    @Json(name = "has_password")
    val hasPassword: Boolean = true,
)

data class PublicUserSearchResponse(
    val id: String,
    @Json(name = "first_name")
    val firstName: String,
    @Json(name = "last_name")
    val lastName: String,
    @Json(name = "middle_name")
    val middleName: String? = null,
    @Json(name = "university_id")
    val universityId: String? = null,
    @Json(name = "university_name")
    val universityName: String? = null,
    @Json(name = "profile_description")
    val profileDescription: String? = null,
    @Json(name = "profile_image_url")
    val profileImageUrl: String? = null,
)

data class PublicUserProfileResponse(
    val id: String,
    @Json(name = "first_name")
    val firstName: String,
    @Json(name = "last_name")
    val lastName: String,
    @Json(name = "middle_name")
    val middleName: String? = null,
    @Json(name = "university_id")
    val universityId: String? = null,
    @Json(name = "university_name")
    val universityName: String? = null,
    @Json(name = "profile_description")
    val profileDescription: String? = null,
    @Json(name = "profile_image_url")
    val profileImageUrl: String? = null,
    @Json(name = "social_links")
    val socialLinks: List<SocialLinkResponse> = emptyList(),
    @Json(name = "responsible_events")
    val responsibleEvents: List<EventResponse> = emptyList(),
    val posts: List<PostResponse> = emptyList(),
)

data class UniversityResponse(
    val id: String,
    val name: String,
    val city: String? = null,
    val status: String = "ACTIVE",
    @Json(name = "created_at")
    val createdAt: String,
)

data class CreateUniversityRequest(
    val name: String,
)

data class PaginatedResponse<T>(
    val content: List<T>,
    val page: Int,
    val size: Int,
    @Json(name = "total_elements")
    val totalElements: Long,
    @Json(name = "total_pages")
    val totalPages: Int,
)

data class EventResponse(
    val id: String,
    val title: String,
    @Json(name = "short_description")
    val shortDescription: String? = null,
    val description: String? = null,
    @Json(name = "start_date_time")
    val startDateTime: String,
    @Json(name = "end_date_time")
    val endDateTime: String,
    val location: String? = null,
    @Json(name = "is_online")
    val isOnline: Boolean,
    val format: String? = null,
    @Json(name = "online_link")
    val onlineLink: String? = null,
    @Json(name = "university_id")
    val universityId: String? = null,
    @Json(name = "university_name")
    val universityName: String? = null,
    @Json(name = "organizer_id")
    val organizerId: String,
    @Json(name = "organizer_name")
    val organizerName: String? = null,
    @Json(name = "sno_id")
    val snoId: String,
    @Json(name = "sno_name")
    val snoName: String? = null,
    val category: String? = null,
    val tags: List<String> = emptyList(),
    @Json(name = "event_type")
    val eventType: String = "OPEN",
    val status: String = "PLANNED",
    @Json(name = "approval_status")
    val approvalStatus: String = "PENDING",
    @Json(name = "registration_status")
    val registrationStatus: String? = null,
    @Json(name = "is_archived")
    val isArchived: Boolean = false,
    @Json(name = "registration_deadline")
    val registrationDeadline: String? = null,
    @Json(name = "banner_image_url")
    val bannerImageUrl: String? = null,
    @Json(name = "participant_count")
    val participantCount: Int = 0,
    @Json(name = "approved_participant_count")
    val approvedParticipantCount: Int? = null,
    @Json(name = "pending_application_count")
    val pendingApplicationCount: Int = 0,
    @Json(name = "max_participants")
    val maxParticipants: Int = 0,
    @Json(name = "contact_name")
    val contactName: String? = null,
    @Json(name = "contact_email")
    val contactEmail: String? = null,
    @Json(name = "contact_telegram")
    val contactTelegram: String? = null,
    @Json(name = "participant_requirements")
    val participantRequirements: String? = null,
    val program: String? = null,
    @Json(name = "certificate_info")
    val certificateInfo: String? = null,
    val responsibles: List<EventResponsibleResponse> = emptyList(),
    val version: Int = 1,
    @Json(name = "responsibilities_version")
    val responsibilitiesVersion: Int = 1,
    val visibility: String = "VISIBLE",
    @Json(name = "updated_at")
    val updatedAt: String? = null,
    @Json(name = "is_registered")
    val isRegistered: Boolean = false,
    @Json(name = "application_id")
    val applicationId: String? = null,
    @Json(name = "application_status")
    val applicationStatus: String? = null,
    @Json(name = "can_view_history")
    val canViewHistory: Boolean = false,
    @Json(name = "registration_fields")
    val registrationFields: List<RegistrationFieldConfigResponse> = emptyList(),
)

data class RegistrationFieldConfigResponse(
    val key: String,
    val required: Boolean = true,
)

data class EventResponsibleResponse(
    @Json(name = "user_id")
    val userId: String,
    @Json(name = "first_name")
    val firstName: String,
    @Json(name = "last_name")
    val lastName: String,
    @Json(name = "middle_name")
    val middleName: String? = null,
    @Json(name = "display_name")
    val displayName: String,
    @Json(name = "contribution_order")
    val contributionOrder: Int,
    @Json(name = "is_primary")
    val isPrimary: Boolean,
)

data class EventResponsibilityInviteResponse(
    val id: String,
    @Json(name = "event_id")
    val eventId: String,
    @Json(name = "event_title")
    val eventTitle: String,
    @Json(name = "sno_id")
    val snoId: String,
    @Json(name = "sno_name")
    val snoName: String,
    @Json(name = "inviter_user_id")
    val inviterUserId: String,
    @Json(name = "inviter_name")
    val inviterName: String,
    @Json(name = "invitee_user_id")
    val inviteeUserId: String,
    @Json(name = "invitee_name")
    val inviteeName: String,
    val status: String,
    val message: String? = null,
    @Json(name = "created_at")
    val createdAt: String,
    @Json(name = "resolved_at")
    val resolvedAt: String? = null,
)

data class MyEventsResponse(
    @Json(name = "responsible_planned")
    val responsiblePlanned: List<EventResponse> = emptyList(),
    @Json(name = "responsible_completed")
    val responsibleCompleted: List<EventResponse> = emptyList(),
    @Json(name = "registered_events")
    val registeredEvents: List<EventResponse> = emptyList(),
    @Json(name = "pending_responsibility_invites")
    val pendingResponsibilityInvites: List<EventResponsibilityInviteResponse> = emptyList(),
)

data class CreateEventRequest(
    val title: String,
    @Json(name = "short_description")
    val shortDescription: String? = null,
    val description: String? = null,
    @Json(name = "start_date_time")
    val startDateTime: String,
    @Json(name = "end_date_time")
    val endDateTime: String,
    val location: String? = null,
    @Json(name = "is_online")
    val isOnline: Boolean,
    val format: String? = null,
    @Json(name = "online_link")
    val onlineLink: String? = null,
    @Json(name = "university_id")
    val universityId: String? = null,
    @Json(name = "sno_id")
    val snoId: String,
    val category: String? = null,
    val tags: List<String> = emptyList(),
    @Json(name = "banner_image_url")
    val bannerImageUrl: String? = null,
    @Json(name = "max_participants")
    val maxParticipants: Int? = null,
    @Json(name = "registration_deadline")
    val registrationDeadline: String? = null,
    @Json(name = "contact_name")
    val contactName: String? = null,
    @Json(name = "contact_email")
    val contactEmail: String? = null,
    @Json(name = "contact_telegram")
    val contactTelegram: String? = null,
    @Json(name = "participant_requirements")
    val participantRequirements: String? = null,
    val program: String? = null,
    @Json(name = "certificate_info")
    val certificateInfo: String? = null,
    @Json(name = "registration_fields")
    val registrationFields: List<RegistrationFieldConfigResponse> = emptyList(),
)

data class UpdateEventRequest(
    val title: String? = null,
    @Json(name = "short_description")
    val shortDescription: String? = null,
    val description: String? = null,
    @Json(name = "start_date_time")
    val startDateTime: String? = null,
    @Json(name = "end_date_time")
    val endDateTime: String? = null,
    val location: String? = null,
    @Json(name = "is_online")
    val isOnline: Boolean? = null,
    val format: String? = null,
    @Json(name = "online_link")
    val onlineLink: String? = null,
    @Json(name = "university_id")
    val universityId: String? = null,
    val category: String? = null,
    val tags: List<String>? = null,
    @Json(name = "banner_image_url")
    val bannerImageUrl: String? = null,
    @Json(name = "max_participants")
    val maxParticipants: Int? = null,
    @Json(name = "registration_deadline")
    val registrationDeadline: String? = null,
    @Json(name = "contact_name")
    val contactName: String? = null,
    @Json(name = "contact_email")
    val contactEmail: String? = null,
    @Json(name = "contact_telegram")
    val contactTelegram: String? = null,
    @Json(name = "participant_requirements")
    val participantRequirements: String? = null,
    val program: String? = null,
    @Json(name = "certificate_info")
    val certificateInfo: String? = null,
    @Json(name = "expected_version")
    val expectedVersion: Int? = null,
    @Json(name = "registration_fields")
    val registrationFields: List<RegistrationFieldConfigResponse>? = null,
)

data class CreateEventResponsibilityInviteRequest(
    @Json(name = "invitee_user_id")
    val inviteeUserId: String,
    val message: String? = null,
)

data class ReorderEventResponsiblesRequest(
    @Json(name = "user_ids")
    val userIds: List<String>,
    @Json(name = "expected_responsibilities_version")
    val expectedResponsibilitiesVersion: Int? = null,
)

data class PostResponse(
    val id: String,
    @Json(name = "author_user_id")
    val authorUserId: String,
    @Json(name = "author_name")
    val authorName: String,
    @Json(name = "author_profile_image_url")
    val authorProfileImageUrl: String? = null,
    @Json(name = "sno_id")
    val snoId: String? = null,
    @Json(name = "sno_name")
    val snoName: String? = null,
    val body: String? = null,
    val media: List<PostMediaResponse> = emptyList(),
    @Json(name = "attached_event")
    val attachedEvent: EventResponse? = null,
    @Json(name = "reaction_summary")
    val reactionSummary: PostReactionSummaryResponse = PostReactionSummaryResponse(),
    @Json(name = "viewer_reaction")
    val viewerReaction: String? = null,
    @Json(name = "comments_count")
    val commentsCount: Int = 0,
    @Json(name = "comments_preview")
    val commentsPreview: List<PostCommentResponse> = emptyList(),
    @Json(name = "reposts_count")
    val repostsCount: Int = 0,
    @Json(name = "repost_of")
    val repostOf: RepostedPostPreviewResponse? = null,
    @Json(name = "original_post")
    val originalPost: RepostedPostPreviewResponse? = null,
    val visibility: String = "VISIBLE",
    val version: Int = 1,
    @Json(name = "pinned_at")
    val pinnedAt: String? = null,
    @Json(name = "created_at")
    val createdAt: String,
    @Json(name = "updated_at")
    val updatedAt: String,
    @Json(name = "can_edit")
    val canEdit: Boolean = false,
    @Json(name = "can_delete")
    val canDelete: Boolean = false,
    @Json(name = "can_hide")
    val canHide: Boolean = false,
    @Json(name = "can_restore")
    val canRestore: Boolean = false,
    @Json(name = "can_comment")
    val canComment: Boolean = true,
    @Json(name = "can_repost")
    val canRepost: Boolean = true,
    @Json(name = "can_view_history")
    val canViewHistory: Boolean = false,
    @Json(name = "is_pinned")
    val isPinned: Boolean = false,
    @Json(name = "can_pin")
    val canPin: Boolean = false,
)

data class PostMediaResponse(
    val id: String,
    val url: String,
    @Json(name = "mime_type")
    val mimeType: String,
    val sha256: String? = null,
    @Json(name = "size_bytes")
    val sizeBytes: Long? = null,
    val width: Int? = null,
    val height: Int? = null,
    @Json(name = "sort_order")
    val sortOrder: Int = 0,
)

data class PostReactionSummaryResponse(
    @Json(name = "likes_count")
    val likesCount: Int = 0,
)

data class PostMediaInputRequest(
    val url: String,
    val sha256: String? = null,
    @Json(name = "mime_type")
    val mimeType: String? = null,
    @Json(name = "size_bytes")
    val sizeBytes: Long? = null,
    val width: Int? = null,
    val height: Int? = null,
)

data class ReactionActorResponse(
    @Json(name = "user_id")
    val userId: String,
    @Json(name = "user_name")
    val userName: String,
    @Json(name = "profile_image_url")
    val profileImageUrl: String? = null,
    val type: String,
    @Json(name = "created_at")
    val createdAt: String,
)

data class RepostedPostPreviewResponse(
    val id: String,
    @Json(name = "author_user_id")
    val authorUserId: String,
    @Json(name = "author_name")
    val authorName: String,
    @Json(name = "author_profile_image_url")
    val authorProfileImageUrl: String? = null,
    @Json(name = "sno_id")
    val snoId: String? = null,
    @Json(name = "sno_name")
    val snoName: String? = null,
    val body: String? = null,
    val media: List<PostMediaResponse> = emptyList(),
    @Json(name = "attached_event")
    val attachedEvent: EventResponse? = null,
    @Json(name = "created_at")
    val createdAt: String,
    @Json(name = "can_view_history")
    val canViewHistory: Boolean = false,
)

data class PostReactionRequest(
    val type: String,
)

data class PostCommentResponse(
    val id: String,
    @Json(name = "post_id")
    val postId: String,
    @Json(name = "author_user_id")
    val authorUserId: String,
    @Json(name = "author_name")
    val authorName: String,
    val body: String,
    val version: Int = 1,
    @Json(name = "created_at")
    val createdAt: String,
    @Json(name = "updated_at")
    val updatedAt: String,
    @Json(name = "reaction_summary")
    val reactionSummary: PostReactionSummaryResponse = PostReactionSummaryResponse(),
    @Json(name = "viewer_reaction")
    val viewerReaction: String? = null,
    @Json(name = "can_delete")
    val canDelete: Boolean = false,
    @Json(name = "can_edit")
    val canEdit: Boolean = false,
)

data class UpdatePostCommentRequest(
    val body: String,
    @Json(name = "expected_version")
    val expectedVersion: Int? = null,
)

data class CreatePostCommentRequest(
    val body: String,
)

data class CreateRepostRequest(
    val body: String? = null,
)

data class CreatePostRequest(
    val body: String? = null,
    val media: List<PostMediaInputRequest> = emptyList(),
    @Json(name = "media_urls")
    val mediaUrls: List<String> = emptyList(),
    @Json(name = "attached_event_id")
    val attachedEventId: String? = null,
    @Json(name = "repost_of_post_id")
    val repostOfPostId: String? = null,
)

data class UpdatePostRequest(
    val body: String? = null,
    val media: List<PostMediaInputRequest>? = null,
    @Json(name = "attached_event_id")
    val attachedEventId: String? = null,
    @Json(name = "expected_version")
    val expectedVersion: Int? = null,
)

data class ChatSummaryResponse(
    val id: String,
    @Json(name = "chat_type")
    val chatType: String = "SNO",
    @Json(name = "sno_id")
    val snoId: String? = null,
    @Json(name = "sno_name")
    val snoName: String? = null,
    val title: String,
    @Json(name = "peer_user_id")
    val peerUserId: String? = null,
    @Json(name = "peer_name")
    val peerName: String? = null,
    @Json(name = "peer_avatar_url")
    val peerAvatarUrl: String? = null,
    @Json(name = "last_message_preview")
    val lastMessagePreview: String? = null,
    @Json(name = "last_message_at")
    val lastMessageAt: String? = null,
    @Json(name = "unread_count")
    val unreadCount: Int = 0,
    @Json(name = "last_read_at")
    val lastReadAt: String? = null,
    @Json(name = "participants_count")
    val participantsCount: Int = 0,
    @Json(name = "can_read")
    val canRead: Boolean = true,
    @Json(name = "can_write")
    val canWrite: Boolean = true,
)

data class ChatAttachmentResponse(
    val id: String,
    val url: String,
    @Json(name = "mime_type")
    val mimeType: String,
    val width: Int? = null,
    val height: Int? = null,
    @Json(name = "sort_order")
    val sortOrder: Int = 0,
)

data class ChatMessageResponse(
    val id: String,
    @Json(name = "chat_id")
    val chatId: String,
    @Json(name = "author_user_id")
    val authorUserId: String,
    @Json(name = "author_name")
    val authorName: String? = null,
    val body: String,
    val attachments: List<ChatAttachmentResponse> = emptyList(),
    val version: Int = 1,
    @Json(name = "created_at")
    val createdAt: String,
    @Json(name = "updated_at")
    val updatedAt: String? = null,
    val visibility: String = "VISIBLE",
    @Json(name = "deleted_at")
    val deletedAt: String? = null,
    @Json(name = "can_edit")
    val canEdit: Boolean = false,
    @Json(name = "can_delete")
    val canDelete: Boolean = false,
    @Json(name = "can_report")
    val canReport: Boolean = false,
    @Json(name = "read_by_count")
    val readByCount: Int = 0,
    @Json(name = "is_mine")
    val isMine: Boolean = false,
)

data class SendChatMessageRequest(
    val body: String? = null,
    @Json(name = "attachment_urls")
    val attachmentUrls: List<String> = emptyList(),
    @Json(name = "client_message_id")
    val clientMessageId: String? = null,
)

data class CreateDirectChatRequest(
    @Json(name = "peer_user_id")
    val peerUserId: String,
)

data class UpdateChatMessageRequest(
    val body: String,
    @Json(name = "expected_version")
    val expectedVersion: Int,
)

data class MarkChatReadRequest(
    @Json(name = "last_message_id")
    val lastMessageId: String? = null,
)

data class ChatReadStateResponse(
    @Json(name = "chat_id")
    val chatId: String,
    @Json(name = "user_id")
    val userId: String,
    @Json(name = "last_read_message_id")
    val lastReadMessageId: String? = null,
    @Json(name = "last_read_at")
    val lastReadAt: String? = null,
)

data class ChatEventResponse(
    val id: String,
    @Json(name = "chat_id")
    val chatId: String,
    val type: String,
    @Json(name = "actor_user_id")
    val actorUserId: String,
    @Json(name = "message_id")
    val messageId: String? = null,
    val message: ChatMessageResponse? = null,
    @Json(name = "read_state")
    val readState: ChatReadStateResponse? = null,
    val payload: Map<String, String> = emptyMap(),
    @Json(name = "created_at")
    val createdAt: String,
    val cursor: String? = null,
)

data class ModerationActionRequest(
    val reason: String,
    val comment: String? = null,
    @Json(name = "expected_version")
    val expectedVersion: Int? = null,
)

data class FeedItemResponse(
    val id: String,
    @Json(name = "item_type")
    val itemType: String,
    @Json(name = "source_type")
    val sourceType: String,
    @Json(name = "source_id")
    val sourceId: String,
    @Json(name = "source_name")
    val sourceName: String? = null,
    @Json(name = "target_type")
    val targetType: String,
    @Json(name = "target_id")
    val targetId: String,
    @Json(name = "actor_user_id")
    val actorUserId: String? = null,
    @Json(name = "actor_name")
    val actorName: String? = null,
    @Json(name = "sno_id")
    val snoId: String? = null,
    @Json(name = "sno_name")
    val snoName: String? = null,
    @Json(name = "event_id")
    val eventId: String? = null,
    @Json(name = "post_id")
    val postId: String? = null,
    val summary: String,
    @Json(name = "created_at")
    val createdAt: String,
    val post: PostResponse? = null,
    val event: EventResponse? = null,
)

data class WallItemResponse(
    val id: String,
    @Json(name = "item_type")
    val itemType: String,
    @Json(name = "target_type")
    val targetType: String,
    @Json(name = "target_id")
    val targetId: String,
    @Json(name = "actor_user_id")
    val actorUserId: String? = null,
    @Json(name = "actor_name")
    val actorName: String? = null,
    @Json(name = "sno_id")
    val snoId: String? = null,
    @Json(name = "sno_name")
    val snoName: String? = null,
    @Json(name = "event_id")
    val eventId: String? = null,
    @Json(name = "post_id")
    val postId: String? = null,
    val summary: String,
    @Json(name = "created_at")
    val createdAt: String,
    @Json(name = "rank_time")
    val rankTime: String,
    val post: PostResponse? = null,
    val event: EventResponse? = null,
    val activity: ActivityEntryResponse? = null,
)

data class ActivityEntryResponse(
    val id: String,
    @Json(name = "scope_type")
    val scopeType: String,
    @Json(name = "scope_id")
    val scopeId: String,
    @Json(name = "actor_user_id")
    val actorUserId: String? = null,
    @Json(name = "actor_name")
    val actorName: String? = null,
    val type: String,
    @Json(name = "target_type")
    val targetType: String,
    @Json(name = "target_id")
    val targetId: String,
    val summary: String,
    val visibility: String,
    @Json(name = "created_at")
    val createdAt: String,
)

data class AuditEntryResponse(
    val id: String,
    @Json(name = "actor_user_id")
    val actorUserId: String? = null,
    @Json(name = "actor_name")
    val actorName: String? = null,
    val action: String,
    @Json(name = "target_type")
    val targetType: String,
    @Json(name = "target_id")
    val targetId: String,
    val before: Map<String, String> = emptyMap(),
    val after: Map<String, String> = emptyMap(),
    val metadata: Map<String, String> = emptyMap(),
    @Json(name = "created_at")
    val createdAt: String,
)

data class ModerationCaseResponse(
    val id: String,
    @Json(name = "target_type")
    val targetType: String,
    @Json(name = "target_id")
    val targetId: String,
    @Json(name = "scope_type")
    val scopeType: String,
    @Json(name = "scope_id")
    val scopeId: String,
    val status: String,
    val reason: String,
    val version: Int,
)

data class CursorPageResponse<T>(
    val items: List<T>,
    @Json(name = "next_cursor")
    val nextCursor: String? = null,
    @Json(name = "has_more")
    val hasMore: Boolean = false,
)

data class CountResponse(
    val count: Long,
)

data class ImageUploadResponse(
    @Json(name = "image_url")
    val imageUrl: String,
    val sha256: String? = null,
    @Json(name = "mime_type")
    val mimeType: String? = null,
    @Json(name = "size_bytes")
    val sizeBytes: Long? = null,
    val width: Int? = null,
    val height: Int? = null,
    val deduplicated: Boolean = false,
)

data class ApplicationResponse(
    val id: String,
    @Json(name = "user_id")
    val userId: String,
    @Json(name = "user_name")
    val userName: String? = null,
    @Json(name = "full_name")
    val fullName: String? = null,
    @Json(name = "first_name")
    val firstName: String? = null,
    @Json(name = "last_name")
    val lastName: String? = null,
    @Json(name = "middle_name")
    val middleName: String? = null,
    @Json(name = "profile_image_url")
    val profileImageUrl: String? = null,
    @Json(name = "university_id")
    val universityId: String? = null,
    @Json(name = "university_name")
    val universityName: String? = null,
    @Json(name = "group_or_course")
    val groupOrCourse: String? = null,
    val email: String? = null,
    val contact: String? = null,
    @Json(name = "sno_id")
    val snoId: String? = null,
    val comment: String? = null,
    @Json(name = "passport_data")
    val passportData: String? = null,
    val snils: String? = null,
    @Json(name = "personal_data_consent")
    val personalDataConsent: Boolean = false,
    @Json(name = "event_id")
    val eventId: String,
    val status: String,
    @Json(name = "reviewed_by")
    val reviewedBy: String? = null,
    @Json(name = "review_comment")
    val reviewComment: String? = null,
    @Json(name = "created_at")
    val createdAt: String,
    @Json(name = "updated_at")
    val updatedAt: String? = null,
)

data class EventApplicationsExportPageResponse(
    val event: EventExportInfoResponse,
    val applications: List<EventApplicationExportRowResponse>,
    @Json(name = "next_cursor")
    val nextCursor: String? = null,
    @Json(name = "has_more")
    val hasMore: Boolean = false,
    @Json(name = "generated_at")
    val generatedAt: String,
    @Json(name = "generated_by")
    val generatedBy: String? = null,
)

data class EventExportInfoResponse(
    @Json(name = "event_id")
    val eventId: String,
    @Json(name = "event_title")
    val eventTitle: String,
    @Json(name = "event_date_time")
    val eventDateTime: String,
    @Json(name = "sno_name")
    val snoName: String? = null,
    @Json(name = "organizer_name")
    val organizerName: String? = null,
)

data class EventApplicationExportRowResponse(
    @Json(name = "row_number")
    val rowNumber: Int,
    @Json(name = "application_id")
    val applicationId: String,
    val status: String,
    @Json(name = "created_at")
    val createdAt: String,
    @Json(name = "updated_at")
    val updatedAt: String? = null,
    @Json(name = "user_full_name")
    val userFullName: String,
    val email: String? = null,
    val phone: String? = null,
    @Json(name = "university_name")
    val universityName: String? = null,
    @Json(name = "group_or_course")
    val groupOrCourse: String? = null,
    val comment: String? = null,
    @Json(name = "personal_data_consent")
    val personalDataConsent: Boolean = false,
    @Json(name = "passport_data")
    val passportData: String? = null,
    val snils: String? = null,
)

data class EventApplicationRequest(
    @Json(name = "full_name")
    val fullName: String? = null,
    @Json(name = "university_id")
    val universityId: String? = null,
    @Json(name = "university_name")
    val universityName: String? = null,
    @Json(name = "group_or_course")
    val groupOrCourse: String? = null,
    val email: String? = null,
    val contact: String? = null,
    @Json(name = "sno_id")
    val snoId: String? = null,
    val comment: String? = null,
    @Json(name = "passport_data")
    val passportData: String? = null,
    val snils: String? = null,
    @Json(name = "personal_data_consent")
    val personalDataConsent: Boolean? = null,
)

data class UpdateStatusRequest(
    val status: String,
)

data class SnoResponse(
    val id: String,
    @Json(name = "full_name")
    val fullName: String,
    val description: String? = null,
    @Json(name = "university_id")
    val universityId: String,
    @Json(name = "university_name")
    val universityName: String? = null,
    @Json(name = "head_id")
    val headId: String,
    @Json(name = "head_name")
    val headName: String? = null,
    @Json(name = "profile_image_url")
    val profileImageUrl: String? = null,
    @Json(name = "social_links")
    val socialLinks: List<SocialLinkResponse> = emptyList(),
    val category: String? = null,
    val tags: List<String> = emptyList(),
    @Json(name = "member_count")
    val memberCount: Int,
    @Json(name = "event_count")
    val eventCount: Int,
    @Json(name = "subscribers_count")
    val subscribersCount: Int = 0,
    @Json(name = "viewer_is_subscribed")
    val viewerIsSubscribed: Boolean = false,
)

data class PublicSnoMemberResponse(
    @Json(name = "user_id")
    val userId: String,
    @Json(name = "first_name")
    val firstName: String,
    @Json(name = "last_name")
    val lastName: String,
    @Json(name = "middle_name")
    val middleName: String? = null,
    @Json(name = "profile_image_url")
    val profileImageUrl: String? = null,
    val role: String? = null,
    @Json(name = "is_owner")
    val isOwner: Boolean = false,
    @Json(name = "created_at")
    val createdAt: String,
)

data class SnoSubscriberResponse(
    @Json(name = "user_id")
    val userId: String,
    @Json(name = "first_name")
    val firstName: String,
    @Json(name = "last_name")
    val lastName: String,
    @Json(name = "middle_name")
    val middleName: String? = null,
    @Json(name = "profile_image_url")
    val profileImageUrl: String? = null,
    @Json(name = "created_at")
    val createdAt: String,
)

data class CreateSnoRequest(
    @Json(name = "full_name")
    val fullName: String,
    val description: String? = null,
    @Json(name = "university_id")
    val universityId: String,
    @Json(name = "profile_image_url")
    val profileImageUrl: String? = null,
    val category: String? = null,
    val tags: List<String> = emptyList(),
)

data class UpdateSnoRequest(
    val description: String? = null,
    @Json(name = "profile_image_url")
    val profileImageUrl: String? = null,
    @Json(name = "social_links")
    val socialLinks: List<SocialLinkRequest>? = null,
)

data class SnoCabinetSummaryResponse(
    @Json(name = "members_count")
    val membersCount: Int,
    @Json(name = "pending_count")
    val pendingCount: Int,
    @Json(name = "upcoming_events_count")
    val upcomingEventsCount: Int,
    @Json(name = "posts_week_count")
    val postsWeekCount: Int,
    @Json(name = "latest_posts")
    val latestPosts: List<PostResponse> = emptyList(),
    @Json(name = "upcoming_events")
    val upcomingEvents: List<EventResponse> = emptyList(),
)

data class SnoExistsResponse(
    val exists: Boolean,
)

data class SnoMembershipResponse(
    val id: String,
    @Json(name = "sno_id")
    val snoId: String,
    @Json(name = "user_id")
    val userId: String,
    val status: String,
    val position: String,
    val role: String = "",
    @Json(name = "created_at")
    val createdAt: String,
)

data class SnoMembershipRosterEntryResponse(
    @Json(name = "membership_id")
    val membershipId: String? = null,
    @Json(name = "sno_id")
    val snoId: String,
    @Json(name = "user_id")
    val userId: String,
    val email: String,
    @Json(name = "first_name")
    val firstName: String,
    @Json(name = "last_name")
    val lastName: String,
    @Json(name = "middle_name")
    val middleName: String? = null,
    val status: String,
    val position: String,
    val role: String = "",
    @Json(name = "is_owner")
    val isOwner: Boolean = false,
    @Json(name = "created_at")
    val createdAt: String,
)

data class UpdateMembershipStatusRequest(
    val status: String,
)

data class UpdateSnoMemberRoleRequest(
    val role: String,
)

data class TransferSnoOwnershipRequest(
    @Json(name = "user_id")
    val userId: String,
)

data class SocialLinkRequest(
    val platform: String,
    val url: String,
)

data class SocialLinkResponse(
    val platform: String,
    val url: String,
)

data class NotificationResponse(
    val id: String,
    @Json(name = "user_id")
    val userId: String,
    val type: String,
    val title: String,
    val body: String? = null,
    val payload: Map<String, String> = emptyMap(),
    @Json(name = "is_read")
    val isRead: Boolean,
    @Json(name = "target_type")
    val targetType: String? = null,
    @Json(name = "target_id")
    val targetId: String? = null,
    @Json(name = "created_at")
    val createdAt: String,
)
