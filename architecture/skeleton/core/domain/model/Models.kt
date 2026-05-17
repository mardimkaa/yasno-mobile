package app.yasno.core.domain.model

import java.time.Instant

// ============================================================
// Domain Models — pure Kotlin, no framework dependencies
// Source: Дипл.docx §2.2.1–§2.2.6 (classes), data_model/ddl.sql
// ============================================================

enum class Role { STUDENT, MEMBER, LEADER }

enum class ApplicationStatus { PENDING, APPROVED, REJECTED }

enum class ApprovalStatus { PENDING, APPROVED, REJECTED }

enum class EventStatus { PLANNED, IN_PROGRESS, COMPLETED, CANCELLED }

enum class EventType { OPEN, CLOSED, INTERNAL }

enum class MemberPosition { CHAIRMAN, DEPUTY, SECRETARY, MEMBER }

data class User(
    val id: String,
    val email: String,
    val firstName: String,
    val lastName: String,
    val middleName: String? = null,
    val role: Role = Role.STUDENT,
    val universityId: String? = null,
    val profileDescription: String? = null,
    val profileImageUrl: String? = null,
    val socialLinks: List<SocialLink> = emptyList(),
    val isActive: Boolean = true,
)

data class SocialLink(
    val platform: String,  // telegram, vk, github
    val url: String,
)

data class Event(
    val id: String,
    val title: String,
    val description: String? = null,
    val startDateTime: Instant,
    val endDateTime: Instant,
    val location: String? = null,
    val isOnline: Boolean = false,
    val onlineLink: String? = null,
    val organizerId: String,
    val snoId: String,
    val category: String? = null,
    val tags: List<String> = emptyList(),
    val eventType: EventType = EventType.OPEN,
    val status: EventStatus = EventStatus.PLANNED,
    val approvalStatus: ApprovalStatus = ApprovalStatus.PENDING,
    val isArchived: Boolean = false,
    val registrationDeadline: Instant? = null,
    val bannerImageUrl: String? = null,
)

data class Sno(
    val id: String,
    val fullName: String,
    val description: String? = null,
    val universityId: String,
    val headId: String,
    val profileImageUrl: String? = null,
    val socialLinks: List<SocialLink> = emptyList(),
    val memberCount: Int = 0,   // computed
    val eventCount: Int = 0,    // computed
)

data class EventApplication(
    val id: String,
    val userId: String,
    val eventId: String,
    val status: ApplicationStatus = ApplicationStatus.PENDING,
    val createdAt: Instant,
)

data class AuthState(
    val isAuthenticated: Boolean = false,
    val user: User? = null,
    val accessToken: String? = null,
    val isAdmin: Boolean = false,
) {
    // Prevent accessToken leaking via toString() in logs/crash reports
    override fun toString(): String =
        "AuthState(isAuthenticated=$isAuthenticated, user=${user?.id}, " +
            "hasToken=${accessToken != null}, isAdmin=$isAdmin)"
}

enum class NotificationType {
    EVENT_NEW,
    APPLICATION_STATUS,
    MEMBERSHIP_STATUS,
    SYSTEM,
}

data class Notification(
    val id: String,
    val userId: String,
    val type: NotificationType = NotificationType.SYSTEM,
    val title: String,
    val body: String? = null,
    val payload: Map<String, String> = emptyMap(),
    val isRead: Boolean = false,
    val createdAt: Instant,
)
