package app.yasno.core.data.sync

import app.yasno.core.database.entity.EventCacheEntity
import app.yasno.core.domain.model.Event
import app.yasno.core.domain.model.EventStatus
import app.yasno.core.domain.model.EventType
import app.yasno.core.domain.model.ApprovalStatus
import app.yasno.core.network.api.EventDto
import java.time.Instant

/**
 * Bidirectional mapper between network DTOs, cache entities, and domain models.
 */
object EventMapper {

    fun EventDto.toCacheEntity(syncToken: String) = EventCacheEntity(
        id = id,
        title = title,
        description = description,
        startDateTime = startDateTime,
        endDateTime = endDateTime,
        location = location,
        isOnline = isOnline,
        onlineLink = onlineLink,
        organizerId = organizerId,
        snoId = snoId,
        category = category,
        tags = tags.joinToString(","),
        eventType = eventType,
        status = status,
        approvalStatus = approvalStatus,
        isArchived = isArchived,
        registrationDeadline = registrationDeadline,
        bannerImageUrl = bannerImageUrl,
        serverUpdatedAt = syncToken,
    )

    fun EventCacheEntity.toDomain() = Event(
        id = id,
        title = title,
        description = description,
        startDateTime = Instant.parse(startDateTime),
        endDateTime = Instant.parse(endDateTime),
        location = location,
        isOnline = isOnline,
        onlineLink = onlineLink,
        organizerId = organizerId,
        snoId = snoId,
        category = category,
        tags = tags.split(",").filter { it.isNotBlank() },
        eventType = EventType.entries.find { it.name == eventType } ?: EventType.OPEN,
        status = EventStatus.entries.find { it.name == status } ?: EventStatus.PLANNED,
        approvalStatus = ApprovalStatus.entries.find { it.name == approvalStatus } ?: ApprovalStatus.PENDING,
        isArchived = isArchived,
        registrationDeadline = registrationDeadline?.let { Instant.parse(it) },
        bannerImageUrl = bannerImageUrl,
    )
}
