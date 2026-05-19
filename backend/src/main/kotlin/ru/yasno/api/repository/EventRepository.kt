package ru.yasno.api.repository

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.like
import org.jetbrains.exposed.sql.SqlExpressionBuilder.neq
import org.jetbrains.exposed.sql.transactions.transaction
import ru.yasno.api.model.*
import java.time.Instant
import java.util.*

interface EventDataSource {
    fun findAll(
        status: String? = null,
        category: String? = null,
        isOnline: Boolean? = null,
        snoId: String? = null,
        query: String? = null,
        page: Int = 0,
        size: Int = 20,
        viewerUserId: String? = null,
    ): PaginatedResponse<EventDto>

    fun findRecommendations(
        page: Int = 0,
        size: Int = 20,
        viewerUserId: String,
    ): PaginatedResponse<EventDto>
}

object EventRepository : EventDataSource {

    override fun findAll(
        status: String?,
        category: String?,
        isOnline: Boolean?,
        snoId: String?,
        query: String?,
        page: Int,
        size: Int,
        viewerUserId: String?,
    ): PaginatedResponse<EventDto> = transaction {
        val conditions = mutableListOf<Op<Boolean>>()

        conditions.add(Events.visibility eq "VISIBLE")
        conditions.add(Events.approvalStatus neq EVENT_APPROVAL_REJECTED)
        conditions.add(Events.isArchived eq false)
        conditions.add(Events.eventType eq "OPEN")
        conditions.add(Events.status neq "CANCELLED")
        status?.let { conditions.add(Events.status eq it) }
        category?.let { rawCategory ->
            requireCanonicalEventCategory(rawCategory)?.let { normalizedCategory ->
                conditions.add(Events.category eq normalizedCategory)
            }
        }
        isOnline?.let { conditions.add(Events.isOnline eq it) }
        snoId?.let { conditions.add(Events.snoId eq it) }
        query?.let {
            val normalizedQuery = it.trim().lowercase()
            val pattern = "%${escapeLike(normalizedQuery)}%"
            conditions.add(
                (Events.title.lowerCase() like pattern) or
                    (Events.description.lowerCase() like pattern),
            )
        }

        val where: Op<Boolean> = if (conditions.isEmpty()) {
            Op.TRUE
        } else {
            conditions.reduce { acc, op -> acc and op }
        }

        val total = Events.selectAll().where { where }.count()
        val items = Events.selectAll()
            .where { where }
            .orderBy(Events.startDateTime, SortOrder.DESC)
            .limit(size)
            .offset((page * size).toLong())
            .map { it.toEventDto(viewerUserId) }

        PaginatedResponse(
            content = items,
            page = page,
            size = size,
            totalElements = total,
            totalPages = ((total + size - 1) / size).toInt(),
        )
    }

    override fun findRecommendations(
        page: Int,
        size: Int,
        viewerUserId: String,
    ): PaginatedResponse<EventDto> =
        EventRecommendationService.findRecommendations(
            page = page,
            size = size,
            viewerUserId = viewerUserId,
        )

    fun findById(id: String, viewerUserId: String? = null): EventDto? = transaction {
        Events.selectAll().where { Events.id eq id }
            .singleOrNull()
            ?.toEventDto(viewerUserId)
    }

    fun findOrganizerId(id: String): String? = transaction {
        Events.select(Events.organizerId)
            .where { Events.id eq id }
            .singleOrNull()
            ?.get(Events.organizerId)
    }

    fun create(request: CreateEventRequest, organizerId: String): EventDto = transaction {
        val id = UUID.randomUUID().toString()
        val now = Instant.now()
        val bannerImageUrl = normalizeOptionalUploadedImageReference(request.bannerImageUrl)
        bannerImageUrl?.let { UploadedImageRepository.requireKnownCanonicalPath(it) }

        Events.insert {
            it[Events.id] = id
            it[title] = request.title
            it[description] = request.description
            it[startDateTime] = Instant.parse(request.startDateTime)
            it[endDateTime] = Instant.parse(request.endDateTime)
            it[location] = request.location
            it[isOnline] = request.isOnline
            it[onlineLink] = request.onlineLink
            it[Events.organizerId] = organizerId
            it[snoId] = request.snoId
            it[category] = requireCanonicalEventCategory(request.category)
            it[tags] = Json.encodeToString(TagListSerializer, request.tags)
            it[Events.bannerImageUrl] = bannerImageUrl
            it[eventType] = request.eventType
            it[maxParticipants] = request.maxParticipants?.coerceAtLeast(0) ?: 0
            it[registrationFields] = Json.encodeToString(RegistrationFieldListSerializer, request.registrationFields)
            it[createdAt] = now
            it[updatedAt] = now
        }
        EventResponsibilities.insert {
            it[EventResponsibilities.id] = UUID.randomUUID().toString()
            it[EventResponsibilities.eventId] = id
            it[EventResponsibilities.snoId] = request.snoId
            it[EventResponsibilities.userId] = organizerId
            it[EventResponsibilities.contributionOrder] = 0
            it[EventResponsibilities.createdAt] = now
        }
        val row = Events.selectAll().where { Events.id eq id }.single()
        ActivityRepository.appendForEvent("EVENT_CREATED", organizerId, row)
        FeedRepository.upsertEventFeedItems(row, "EVENT_CREATED", organizerId, "Создано мероприятие")

        findById(id, organizerId)!!
    }

    fun update(id: String, request: UpdateEventRequest, actorUserId: String? = null): EventDto? = transaction {
        val current = Events.selectAll().where { Events.id eq id }.singleOrNull()
            ?: return@transaction null
        requireExpectedVersion(
            entityType = "event",
            entityId = id,
            expectedVersion = request.expectedVersion,
            actualVersion = current[Events.version],
            updatedAt = current[Events.updatedAt],
            updatedBy = current[Events.updatedBy],
            fields = listOf("title", "description", "date", "location", "capacity", "category", "status"),
        )
        val hasBannerImageUrl = request.bannerImageUrl != null
        val bannerImageUrl = if (hasBannerImageUrl) normalizeOptionalUploadedImageReference(request.bannerImageUrl) else null
        bannerImageUrl?.let { UploadedImageRepository.requireKnownCanonicalPath(it) }
        val updated = Events.update({ Events.id eq id }) {
            request.title?.let { v -> it[title] = v }
            request.description?.let { v -> it[description] = v }
            request.startDateTime?.let { v -> it[startDateTime] = Instant.parse(v) }
            request.endDateTime?.let { v -> it[endDateTime] = Instant.parse(v) }
            request.location?.let { v -> it[location] = v }
            request.isOnline?.let { v -> it[isOnline] = v }
            request.onlineLink?.let { v -> it[onlineLink] = v }
            request.category?.let { v -> it[category] = requireCanonicalEventCategory(v) }
            request.tags?.let { v -> it[tags] = Json.encodeToString(TagListSerializer, v) }
            if (hasBannerImageUrl) it[Events.bannerImageUrl] = bannerImageUrl
            request.eventType?.let { v -> it[eventType] = v }
            request.status?.let { v -> it[status] = v }
            request.maxParticipants?.let { v -> it[maxParticipants] = v.coerceAtLeast(0) }
            request.registrationFields?.let { v -> it[registrationFields] = Json.encodeToString(RegistrationFieldListSerializer, v) }
            it[version] = current[Events.version] + 1
            it[updatedAt] = Instant.now()
            it[updatedBy] = actorUserId
        }
        if (updated > 0) {
            val row = Events.selectAll().where { Events.id eq id }.single()
            ActivityRepository.appendForEvent("EVENT_UPDATED", actorUserId, row)
            FeedRepository.upsertEventFeedItems(row, "EVENT_UPDATED", actorUserId, "Мероприятие обновлено")
            notifyEventAudience(row, actorUserId, "event_updated", "Мероприятие обновлено")
            findById(id, actorUserId)
        } else {
            null
        }
    }

    fun delete(id: String): Boolean = transaction {
        EventResponsibilityRepository.deleteForEvent(id)
        Events.deleteWhere { Events.id eq id } > 0
    }

    fun hideFromWall(id: String, actorUserId: String, reason: String, expectedVersion: Int?): EventDto? = transaction {
        val current = Events.selectAll().where { Events.id eq id }.singleOrNull()
            ?: return@transaction null
        requireExpectedVersion("event", id, expectedVersion, current[Events.version], current[Events.updatedAt], current[Events.updatedBy])
        val now = Instant.now()
        Events.update({ Events.id eq id }) {
            it[visibility] = "HIDDEN"
            it[hiddenAt] = now
            it[hiddenBy] = actorUserId
            it[hiddenReason] = reason.trim().uppercase().ifBlank { "OTHER" }
            it[version] = current[Events.version] + 1
            it[updatedAt] = now
            it[updatedBy] = actorUserId
        }
        FeedRepository.hideTarget("EVENT", id)
        val row = Events.selectAll().where { Events.id eq id }.single()
        ActivityRepository.appendForEvent("EVENT_HIDDEN", actorUserId, row, "MANAGER")
        AuditRepository.append(actorUserId, "EVENT_HIDDEN", "EVENT", id)
        findById(id, actorUserId)
    }

    fun restoreToWall(id: String, actorUserId: String, reason: String, expectedVersion: Int?): EventDto? = transaction {
        val current = Events.selectAll().where { Events.id eq id }.singleOrNull()
            ?: return@transaction null
        requireExpectedVersion("event", id, expectedVersion, current[Events.version], current[Events.updatedAt], current[Events.updatedBy])
        val now = Instant.now()
        Events.update({ Events.id eq id }) {
            it[visibility] = "VISIBLE"
            it[hiddenAt] = null
            it[hiddenBy] = null
            it[hiddenReason] = null
            it[version] = current[Events.version] + 1
            it[updatedAt] = now
            it[updatedBy] = actorUserId
        }
        val row = Events.selectAll().where { Events.id eq id }.single()
        ActivityRepository.appendForEvent("EVENT_RESTORED", actorUserId, row, "MANAGER")
        FeedRepository.upsertEventFeedItems(row, "EVENT_RESTORED", actorUserId, "Мероприятие восстановлено")
        AuditRepository.append(actorUserId, "EVENT_RESTORED", "EVENT", id)
        findById(id, actorUserId)
    }

    private fun notifyEventAudience(row: ResultRow, actorUserId: String?, type: String, title: String) {
        val eventId = row[Events.id]
        val recipients = (
            EventResponsibilities.selectAll()
                .where { EventResponsibilities.eventId eq eventId }
                .map { it[EventResponsibilities.userId] } +
                EventApplications.selectAll()
                    .where { (EventApplications.eventId eq eventId) and (EventApplications.status neq "REJECTED") }
                    .map { it[EventApplications.userId] }
            ).toSet()
            .filterNot { it == actorUserId }
        recipients.forEach { userId ->
            NotificationRepository.createSystem(
                userId = userId,
                type = type,
                title = title,
                body = row[Events.title],
                targetType = "EVENT",
                targetId = eventId,
                actorUserId = actorUserId,
                dedupeKey = "$type:$eventId:${row[Events.version]}:$userId",
            )
        }
    }
}

internal const val EVENT_APPROVAL_REJECTED = "REJECTED"

internal fun isCatalogEventApprovalVisible(status: String): Boolean =
    status.trim().uppercase() != EVENT_APPROVAL_REJECTED

private val TagListSerializer = ListSerializer(String.serializer())
private val RegistrationFieldListSerializer = ListSerializer(RegistrationFieldConfig.serializer())
private fun escapeLike(value: String): String =
    value
        .replace("\\", "\\\\")
        .replace("%", "\\%")
        .replace("_", "\\_")

fun ResultRow.toEventDto(viewerUserId: String? = null): EventDto {
    val eventId = this[Events.id]
    val organizerId = this[Events.organizerId]
    val snoId = this[Events.snoId]
    val tagsJson = this[Events.tags]
    val tagsList = try {
        Json.decodeFromString(TagListSerializer, tagsJson)
    } catch (_: Exception) {
        emptyList<String>()
    }
    val registrationFieldsList = try {
        Json.decodeFromString(RegistrationFieldListSerializer, this[Events.registrationFields])
    } catch (_: Exception) {
        emptyList<RegistrationFieldConfig>()
    }

    val organizer = Users.selectAll()
        .where { Users.id eq organizerId }
        .singleOrNull()
    val sno = Snos.selectAll()
        .where { Snos.id eq snoId }
        .singleOrNull()
    val participantCount = ApplicationRepository.activeCountByEvent(eventId)
    val approvedParticipantCount = ApplicationRepository.approvedCountByEvent(eventId)
    val pendingApplicationCount = ApplicationRepository.pendingCountByEvent(eventId)
    val viewerApplication = viewerUserId?.let { ApplicationRepository.findByUserAndEvent(it, eventId) }

    return EventDto(
        id = eventId,
        title = this[Events.title],
        description = this[Events.description],
        startDateTime = this[Events.startDateTime].toString(),
        endDateTime = this[Events.endDateTime].toString(),
        location = this[Events.location],
        isOnline = this[Events.isOnline],
        onlineLink = this[Events.onlineLink],
        organizerId = organizerId,
        organizerName = organizer?.let { row: ResultRow -> "${row[Users.lastName]} ${row[Users.firstName]}" },
        snoId = snoId,
        snoName = sno?.let { row: ResultRow -> row[Snos.fullName] },
        category = canonicalEventCategoryOrNull(this[Events.category]),
        tags = tagsList,
        eventType = this[Events.eventType],
        status = this[Events.status],
        approvalStatus = this[Events.approvalStatus],
        isArchived = this[Events.isArchived],
        registrationDeadline = this[Events.registrationDeadline]?.toString(),
        bannerImageUrl = this[Events.bannerImageUrl],
        participantCount = participantCount,
        approvedParticipantCount = approvedParticipantCount,
        pendingApplicationCount = pendingApplicationCount,
        maxParticipants = this[Events.maxParticipants],
        responsibles = EventResponsibilityRepository.findResponsibles(eventId),
        version = this[Events.version],
        responsibilitiesVersion = this[Events.responsibilitiesVersion],
        visibility = this[Events.visibility],
        updatedAt = this[Events.updatedAt].toString(),
        isRegistered = viewerApplication?.status == "APPROVED",
        applicationId = viewerApplication?.id,
        applicationStatus = viewerApplication?.status,
        canViewHistory = canViewEventHistory(this, viewerUserId),
        registrationFields = registrationFieldsList,
    )
}

private fun canViewEventHistory(row: ResultRow, viewerUserId: String?): Boolean {
    if (viewerUserId.isNullOrBlank()) return false
    val eventId = row[Events.id]
    return row[Events.organizerId] == viewerUserId ||
        EventResponsibilityRepository.canEditEvent(viewerUserId, eventId, globalRole = "")
}
