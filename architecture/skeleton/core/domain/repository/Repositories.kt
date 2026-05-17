package app.yasno.core.domain.repository

import app.yasno.core.domain.model.*
import kotlinx.coroutines.flow.Flow

// ============================================================
// Repository interfaces — domain layer contracts
// Implementations live in :core:data (backed by Firestore NOW,
// migrated to Retrofit+Room LATER — that's the whole point of
// the interface boundary).
// ============================================================

interface AuthRepository {
    val authState: Flow<AuthState>

    suspend fun login(email: String, password: String): Result<User>
    suspend fun loginWithGoogle(idToken: String): Result<User>
    suspend fun register(
        email: String,
        password: String,
        firstName: String,
        lastName: String,
        middleName: String?,
    ): Result<User>
    suspend fun logout()
    suspend fun refreshToken(): Result<String>
    suspend fun changePassword(currentPassword: String, newPassword: String): Result<Unit>
    suspend fun getCurrentUser(): User?
    suspend fun isAdmin(): Boolean
}

interface EventRepository {
    fun observeApprovedEvents(): Flow<List<Event>>
    fun observeAllEvents(): Flow<List<Event>>
    fun observeEventsBySno(snoId: String): Flow<List<Event>>
    suspend fun getById(eventId: String): Event?
    suspend fun create(event: Event): Result<String>
    suspend fun update(event: Event): Result<Unit>
    suspend fun updateApprovalStatus(eventId: String, status: ApprovalStatus): Result<Unit>
    suspend fun search(query: String, filters: EventFilters? = null): List<Event>
}

data class EventFilters(
    val category: String? = null,
    val isOnline: Boolean? = null,
    val universityId: String? = null,
)

interface ApplicationRepository {
    fun observeByEvent(eventId: String): Flow<List<EventApplication>>
    fun observeByUser(userId: String): Flow<List<EventApplication>>
    fun observeAll(): Flow<List<EventApplication>>
    suspend fun submit(eventId: String): Result<Unit>
    suspend fun updateStatus(applicationId: String, status: ApplicationStatus): Result<Unit>
}

interface SnoRepository {
    fun observeAll(): Flow<List<Sno>>
    suspend fun getById(snoId: String): Sno?
    suspend fun requestMembership(snoId: String): Result<Unit>
    suspend fun updateMemberStatus(
        membershipId: String,
        status: ApplicationStatus,
    ): Result<Unit>
}

interface UserRepository {
    suspend fun getById(userId: String): User?
    suspend fun updateProfile(user: User): Result<Unit>
    suspend fun uploadAvatar(userId: String, imageBytes: ByteArray): Result<String>
}

interface NotificationRepository {
    fun observeByUser(userId: String): Flow<List<Notification>>
    fun observeUnreadCount(userId: String): Flow<Int>
    suspend fun markAsRead(notificationId: String): Result<Unit>
    suspend fun markAllAsRead(userId: String): Result<Unit>
    suspend fun save(notification: Notification): Result<Unit>
    suspend fun deleteById(notificationId: String): Result<Unit>
}
