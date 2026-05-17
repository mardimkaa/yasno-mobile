package app.yasno.core.database.mapper

import app.yasno.core.database.entity.EventApplicationEntity
import app.yasno.core.database.entity.EventEntity
import app.yasno.core.database.entity.NotificationEntity
import app.yasno.core.database.entity.SnoEntity
import app.yasno.core.database.entity.SnoSocialLinkEntity
import app.yasno.core.database.entity.UserEntity
import app.yasno.core.database.entity.UserSocialLinkEntity
import app.yasno.core.domain.model.ApplicationStatus
import app.yasno.core.domain.model.ApprovalStatus
import app.yasno.core.domain.model.Event
import app.yasno.core.domain.model.EventApplication
import app.yasno.core.domain.model.EventStatus
import app.yasno.core.domain.model.EventType
import app.yasno.core.domain.model.Notification
import app.yasno.core.domain.model.NotificationType
import app.yasno.core.domain.model.Role
import app.yasno.core.domain.model.Sno
import app.yasno.core.domain.model.SocialLink
import app.yasno.core.domain.model.User
import org.json.JSONObject
import java.time.Instant

/**
 * Entity ↔ Domain mappers.
 * Keeps Room entities decoupled from domain models.
 */

// ── User ──────────────────────────────────────────────────────

fun UserEntity.toDomain(socialLinks: List<UserSocialLinkEntity> = emptyList()): User = User(
    id = id,
    email = email,
    firstName = firstName,
    lastName = lastName,
    middleName = middleName,
    role = role.toRole(),
    universityId = universityId,
    profileDescription = profileDescription,
    profileImageUrl = profileImageUrl,
    socialLinks = socialLinks.map { it.toDomain() },
    isActive = isActive,
)

fun User.toEntity(): UserEntity = UserEntity(
    id = id,
    email = email,
    firstName = firstName,
    lastName = lastName,
    middleName = middleName,
    role = role.name.lowercase(),
    universityId = universityId,
    profileDescription = profileDescription,
    profileImageUrl = profileImageUrl,
    isActive = isActive,
    updatedAt = System.currentTimeMillis(),
    lastSyncedAt = System.currentTimeMillis(),
)

fun UserSocialLinkEntity.toDomain(): SocialLink = SocialLink(
    platform = platform,
    url = url,
)

// ── Event ─────────────────────────────────────────────────────

fun EventEntity.toDomain(tags: List<String> = emptyList()): Event = Event(
    id = id,
    title = title,
    description = description,
    startDateTime = Instant.ofEpochMilli(startDateTime),
    endDateTime = Instant.ofEpochMilli(endDateTime),
    location = location,
    isOnline = isOnline,
    onlineLink = onlineLink,
    organizerId = organizerId,
    snoId = snoId,
    category = category,
    tags = tags,
    eventType = eventType.toEventType(),
    status = status.toEventStatus(),
    approvalStatus = approvalStatus.toApprovalStatus(),
    isArchived = isArchived,
    registrationDeadline = registrationDeadline?.let { Instant.ofEpochMilli(it) },
    bannerImageUrl = bannerImageUrl,
)

fun Event.toEntity(): EventEntity = EventEntity(
    id = id,
    title = title,
    description = description,
    startDateTime = startDateTime.toEpochMilli(),
    endDateTime = endDateTime.toEpochMilli(),
    location = location,
    isOnline = isOnline,
    onlineLink = onlineLink,
    organizerId = organizerId,
    snoId = snoId,
    category = category,
    eventType = eventType.name.lowercase(),
    status = status.name.lowercase(),
    approvalStatus = approvalStatus.name.lowercase(),
    isArchived = isArchived,
    registrationDeadline = registrationDeadline?.toEpochMilli(),
    bannerImageUrl = bannerImageUrl,
    updatedAt = System.currentTimeMillis(),
    lastSyncedAt = System.currentTimeMillis(),
)

// ── Sno ───────────────────────────────────────────────────────

fun SnoEntity.toDomain(socialLinks: List<SnoSocialLinkEntity> = emptyList()): Sno = Sno(
    id = id,
    fullName = fullName,
    description = description,
    universityId = universityId,
    headId = headId,
    profileImageUrl = profileImageUrl,
    socialLinks = socialLinks.map { SocialLink(it.platform, it.url) },
    memberCount = memberCount,
    eventCount = eventCount,
)

fun Sno.toEntity(): SnoEntity = SnoEntity(
    id = id,
    fullName = fullName,
    description = description,
    universityId = universityId,
    headId = headId,
    profileImageUrl = profileImageUrl,
    memberCount = memberCount,
    eventCount = eventCount,
    updatedAt = System.currentTimeMillis(),
    lastSyncedAt = System.currentTimeMillis(),
)

// ── EventApplication ──────────────────────────────────────────

fun EventApplicationEntity.toDomain(): EventApplication = EventApplication(
    id = id,
    userId = userId,
    eventId = eventId,
    status = status.toApplicationStatus(),
    createdAt = Instant.ofEpochMilli(createdAt),
)

fun EventApplication.toEntity(): EventApplicationEntity = EventApplicationEntity(
    id = id,
    userId = userId,
    eventId = eventId,
    status = status.name.lowercase(),
    createdAt = createdAt.toEpochMilli(),
    updatedAt = System.currentTimeMillis(),
    lastSyncedAt = System.currentTimeMillis(),
)

// ── Notification ─────────────────────────────────────────────

fun NotificationEntity.toDomain(): Notification = Notification(
    id = id,
    userId = userId,
    type = type.toNotificationType(),
    title = title,
    body = body,
    payload = payload?.toPayloadMap() ?: emptyMap(),
    isRead = isRead,
    createdAt = Instant.ofEpochMilli(createdAt),
)

fun Notification.toEntity(): NotificationEntity = NotificationEntity(
    id = id,
    userId = userId,
    type = type.name.lowercase(),
    title = title,
    body = body,
    payload = if (payload.isEmpty()) null else JSONObject(payload).toString(),
    isRead = isRead,
    createdAt = createdAt.toEpochMilli(),
    lastSyncedAt = System.currentTimeMillis(),
)

private fun String.toPayloadMap(): Map<String, String> = runCatching {
    val json = JSONObject(this)
    json.keys().asSequence().associateWith { json.getString(it) }
}.getOrDefault(emptyMap())

// ── Enum converters ───────────────────────────────────────────

private fun String.toRole(): Role = when (this) {
    "leader" -> Role.LEADER
    "member" -> Role.MEMBER
    else -> Role.STUDENT
}

private fun String.toEventStatus(): EventStatus = when (this) {
    "in_progress" -> EventStatus.IN_PROGRESS
    "completed" -> EventStatus.COMPLETED
    "cancelled" -> EventStatus.CANCELLED
    else -> EventStatus.PLANNED
}

private fun String.toEventType(): EventType = when (this) {
    "closed" -> EventType.CLOSED
    "internal" -> EventType.INTERNAL
    else -> EventType.OPEN
}

private fun String.toApprovalStatus(): ApprovalStatus = when (this) {
    "approved" -> ApprovalStatus.APPROVED
    "rejected" -> ApprovalStatus.REJECTED
    else -> ApprovalStatus.PENDING
}

private fun String.toApplicationStatus(): ApplicationStatus = when (this) {
    "approved" -> ApplicationStatus.APPROVED
    "rejected" -> ApplicationStatus.REJECTED
    else -> ApplicationStatus.PENDING
}

private fun String.toNotificationType(): NotificationType = when (this) {
    "event_new" -> NotificationType.EVENT_NEW
    "application_status" -> NotificationType.APPLICATION_STATUS
    "membership_status" -> NotificationType.MEMBERSHIP_STATUS
    else -> NotificationType.SYSTEM
}
