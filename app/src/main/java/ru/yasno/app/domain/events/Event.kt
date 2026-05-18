package ru.yasno.app.domain.events

import java.util.Locale

// ── Registration field configuration ─────────────────────────

enum class RegistrationFieldKey {
    FULL_NAME,
    GROUP_NUMBER,
    UNIVERSITY_ID,
    EMAIL,
    CONTACT,
    PASSPORT_DATA,
    SNILS,
    COMMENT,
    SNO_AFFILIATION,
    PERSONAL_DATA_CONSENT,
}

data class RegistrationFieldConfig(
    val key: RegistrationFieldKey,
    val required: Boolean = true,
)

data class Event(
    val id: String,
    val title: String,
    val shortDescription: String = "",
    val description: String,
    val date: String,
    val time: String,
    val endDate: String = "",
    val endTime: String = "",
    val location: String,
    val isOnline: Boolean,
    val format: EventFormat = if (isOnline) EventFormat.ONLINE else EventFormat.OFFLINE,
    val onlineLink: String = "",
    val universityId: String = "",
    val universityName: String = "",
    val organizerUserId: String = "",
    val organizerName: String,
    val snoName: String,
    val snoId: String = "",
    val category: String,
    val tags: List<String> = emptyList(),
    val status: EventStatus = EventStatus.PLANNED,
    val registrationStatus: RegistrationStatus = RegistrationStatus.OPEN,
    val approvalStatus: ApprovalStatus = ApprovalStatus.PENDING,
    val registrationDeadline: String = "",
    val participantsCount: Int = 0,
    val maxParticipants: Int = 0,
    val isFeatured: Boolean = false,
    val isRecommended: Boolean = false,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val bannerUrl: String = "",
    val organizerEmail: String = "",
    val organizerPhone: String = "",
    val contactName: String = "",
    val contactEmail: String = "",
    val contactTelegram: String = "",
    val participantRequirements: String = "",
    val program: String = "",
    val certificateInfo: String = "",
    val participantNames: List<String> = emptyList(),
    val isPast: Boolean = false,
    val responsibles: List<EventResponsible> = emptyList(),
    val version: Int = 1,
    val responsibilitiesVersion: Int = 1,
    val visibility: String = "VISIBLE",
    val applicationId: String? = null,
    val applicationStatus: ApplicationStatus? = null,
    val pendingApplicationsCount: Int = 0,
    val isRegistered: Boolean = false,
    val canViewHistory: Boolean = false,
    val registrationFields: List<RegistrationFieldConfig> = emptyList(),
)

enum class EventStatus {
    PLANNED,
    IN_PROGRESS,
    COMPLETED,
    CANCELLED,
    UNKNOWN,
}

enum class EventFormat {
    OFFLINE,
    ONLINE,
    HYBRID,
}

enum class RegistrationStatus {
    OPEN,
    CLOSED,
    FINISHED,
    UNKNOWN,
}

enum class ApprovalStatus {
    PENDING,
    APPROVED,
    REJECTED,
    UNKNOWN,
}

fun String.toEventStatus(): EventStatus =
    when (trim().uppercase(Locale.ROOT)) {
        "PLANNED", "PUBLISHED", "ACTIVE", "ЗАПЛАНИРОВАНО" -> EventStatus.PLANNED
        "IN_PROGRESS", "IN PROGRESS", "ИДЕТ", "ИДЁТ", "ИДЕТ СЕЙЧАС", "ИДЁТ СЕЙЧАС" -> EventStatus.IN_PROGRESS
        "COMPLETED", "PAST", "FINISHED", "ЗАВЕРШЕНО" -> EventStatus.COMPLETED
        "CANCELLED", "CANCELED", "ОТМЕНЕНО" -> EventStatus.CANCELLED
        else -> EventStatus.UNKNOWN
    }

enum class ApplicationStatus {
    NOT_APPLIED,
    PENDING,
    APPROVED,
    REJECTED,
    WITHDRAWN,
    UNKNOWN,
}

data class EventApplication(
    val id: String,
    val eventId: String,
    val userId: String,
    val userName: String,
    val fullName: String = userName,
    val universityId: String = "",
    val universityName: String = "",
    val groupOrCourse: String = "",
    val email: String = "",
    val contact: String = "",
    val snoId: String = "",
    val comment: String = "",
    val passportData: String = "",
    val snils: String = "",
    val personalDataConsent: Boolean = false,
    val status: ApplicationStatus,
    val reviewedBy: String = "",
    val reviewComment: String = "",
    val createdAt: String,
    val updatedAt: String = createdAt,
    val profileImageUrl: String = "",
)

data class EventApplicationInput(
    val fullName: String = "",
    val universityId: String = "",
    val universityName: String = "",
    val groupOrCourse: String = "",
    val email: String = "",
    val contact: String = "",
    val snoId: String = "",
    val comment: String = "",
    val passportData: String = "",
    val snils: String = "",
    val personalDataConsent: Boolean = false,
)

data class EventResponsible(
    val userId: String,
    val firstName: String,
    val lastName: String,
    val middleName: String = "",
    val profileImageUrl: String = "",
    val displayName: String,
    val contributionOrder: Int,
    val isPrimary: Boolean,
)

data class EventResponsibilityInvite(
    val id: String,
    val eventId: String,
    val eventTitle: String,
    val snoId: String,
    val snoName: String,
    val inviterUserId: String,
    val inviterName: String,
    val inviteeUserId: String,
    val inviteeName: String,
    val status: String,
    val message: String = "",
    val createdAt: String,
    val resolvedAt: String = "",
)

data class MyEvents(
    val responsiblePlanned: List<Event> = emptyList(),
    val responsibleCompleted: List<Event> = emptyList(),
    val registeredEvents: List<Event> = emptyList(),
    val pendingResponsibilityInvites: List<EventResponsibilityInvite> = emptyList(),
)
