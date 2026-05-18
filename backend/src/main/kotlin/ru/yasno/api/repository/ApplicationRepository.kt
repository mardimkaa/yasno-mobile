package ru.yasno.api.repository

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.transactions.transaction
import ru.yasno.api.model.*
import ru.yasno.api.plugins.ConflictException
import ru.yasno.api.plugins.NotFoundException
import java.time.Instant
import java.util.*

object ApplicationRepository {
    private val activeApplicationStatuses = listOf("PENDING", "APPROVED")
    private const val STATUS_PENDING = "PENDING"
    private const val STATUS_APPROVED = "APPROVED"
    private const val STATUS_REJECTED = "REJECTED"

    fun findById(id: String): ApplicationDto? = transaction {
        EventApplications.selectAll()
            .where { EventApplications.id eq id }
            .singleOrNull()
            ?.toApplicationDto()
    }

    fun findByEvent(eventId: String): List<ApplicationDto> = transaction {
        EventApplications.selectAll()
            .where { EventApplications.eventId eq eventId }
            .orderBy(EventApplications.createdAt, SortOrder.DESC)
            .map { it.toApplicationDto() }
    }

    fun findExportEventInfo(eventId: String): EventExportInfoDto? = transaction {
        Events
            .join(Snos, JoinType.LEFT, additionalConstraint = { Events.snoId eq Snos.id })
            .join(Users, JoinType.LEFT, additionalConstraint = { Events.organizerId eq Users.id })
            .select(
                Events.id,
                Events.title,
                Events.startDateTime,
                Snos.fullName,
                Users.firstName,
                Users.lastName,
                Users.middleName,
            )
            .where { Events.id eq eventId }
            .singleOrNull()
            ?.let { row ->
                EventExportInfoDto(
                    eventId = row[Events.id],
                    eventTitle = row[Events.title],
                    eventDateTime = row[Events.startDateTime].toString(),
                    snoName = row.getOrNull(Snos.fullName),
                    organizerName = row.userDisplayName(),
                )
            }
    }

    fun findExportPage(
        eventId: String,
        status: String?,
        cursor: String?,
        limit: Int,
        includeSensitive: Boolean,
    ): ExportApplicationsPage = transaction {
        val offset = cursor?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        val conditions = mutableListOf<Op<Boolean>>(EventApplications.eventId eq eventId)
        status?.trim()?.uppercase()?.takeIf { it.isNotBlank() }?.let { normalized ->
            conditions += EventApplications.status eq normalized
        }
        val where = conditions.reduce { acc, op -> acc and op }
        val requestedColumns =
            buildList {
                addAll(
                    listOf(
                        EventApplications.id,
                        EventApplications.status,
                        EventApplications.createdAt,
                        EventApplications.fullName,
                        EventApplications.email,
                        EventApplications.contact,
                        EventApplications.universityName,
                        EventApplications.groupOrCourse,
                        EventApplications.comment,
                        EventApplications.personalDataConsent,
                        Users.firstName,
                        Users.lastName,
                        Users.middleName,
                        Users.email,
                        Users.universityId,
                        Universities.name,
                    ),
                )
                if (includeSensitive) {
                    add(EventApplications.passportData)
                    add(EventApplications.snils)
                }
            }
        val rows =
            EventApplications
                .join(Users, JoinType.INNER, additionalConstraint = { EventApplications.userId eq Users.id })
                .join(Universities, JoinType.LEFT, additionalConstraint = { Users.universityId eq Universities.id })
                .select(requestedColumns)
                .where { where }
                .orderBy(EventApplications.createdAt, SortOrder.ASC)
                .limit(limit + 1)
                .offset(offset)
                .toList()

        val pageRows = rows.take(limit)
        val hasMore = rows.size > limit
        ExportApplicationsPage(
            applications =
                pageRows.mapIndexed { index, row ->
                    row.toExportRow(
                        rowNumber = (offset + index + 1).toInt(),
                        includeSensitive = includeSensitive,
                    )
                },
            nextCursor = if (hasMore) (offset + pageRows.size).toString() else null,
            hasMore = hasMore,
        )
    }

    fun findByUser(userId: String): List<ApplicationDto> = transaction {
        EventApplications.selectAll()
            .where { EventApplications.userId eq userId }
            .orderBy(EventApplications.createdAt, SortOrder.DESC)
            .map { it.toApplicationDto() }
    }

    fun create(
        userId: String,
        eventId: String,
        request: EventApplicationRequest = EventApplicationRequest(),
    ): ApplicationDto = transaction {
        val event = Events.selectAll()
            .where { Events.id eq eventId }
            .forUpdate()
            .singleOrNull()
            ?: throw NotFoundException("Event not found")
        if (existsByUserAndEventInternal(userId, eventId)) {
            throw ConflictException("Already applied")
        }
        requireEventCapacity(event, eventId)
        validateRequiredFields(event, request)

        val id = UUID.randomUUID().toString()
        val now = Instant.now()

        EventApplications.insert {
            it[EventApplications.id] = id
            it[EventApplications.userId] = userId
            it[EventApplications.eventId] = eventId
            it[fullName] = request.fullName.cleanOrNull()
            it[universityId] = request.universityId.cleanOrNull()
            it[universityName] = request.universityName.cleanOrNull()
            it[groupOrCourse] = request.groupOrCourse.cleanOrNull()
            it[email] = request.email.cleanOrNull()
            it[contact] = request.contact.cleanOrNull()
            it[snoId] = request.snoId.cleanOrNull()
            it[comment] = request.comment.cleanOrNull()
            it[passportData] = request.passportData.cleanOrNull()
            it[snils] = request.snils.cleanOrNull()
            it[personalDataConsent] = request.personalDataConsent ?: false
            it[createdAt] = now
        }

        EventApplications.selectAll()
            .where { EventApplications.id eq id }
            .single()
            .toApplicationDto()
    }

    fun updateStatus(id: String, status: String): ApplicationDto? = transaction {
        val normalizedStatus = requireReviewApplicationStatus(status)
        val current = EventApplications.selectAll()
            .where { EventApplications.id eq id }
            .singleOrNull()
            ?: return@transaction null
        val currentStatus = current[EventApplications.status]
        val eventId = current[EventApplications.eventId]
        if (normalizedStatus in activeApplicationStatuses && currentStatus !in activeApplicationStatuses) {
            val event = Events.selectAll()
                .where { Events.id eq eventId }
                .forUpdate()
                .singleOrNull()
                ?: throw NotFoundException("Event not found")
            requireEventCapacity(event, eventId)
        }

        val updated = EventApplications.update({ EventApplications.id eq id }) {
            it[EventApplications.status] = normalizedStatus
        }
        if (updated > 0) {
            EventApplications.selectAll()
                .where { EventApplications.id eq id }
                .singleOrNull()
                ?.toApplicationDto()
        } else {
            null
        }
    }

    fun existsByUserAndEvent(userId: String, eventId: String): Boolean = transaction {
        existsByUserAndEventInternal(userId, eventId)
    }

    fun deleteByUserAndEvent(userId: String, eventId: String): Boolean = transaction {
        EventApplications.deleteWhere {
            (EventApplications.userId eq userId) and (EventApplications.eventId eq eventId)
        } > 0
    }

    fun activeCountByEvent(eventId: String): Int = transaction {
        activeCountByEventInternal(eventId)
    }

    fun approvedCountByEvent(eventId: String): Int = transaction {
        countByEventAndStatusInternal(eventId, STATUS_APPROVED)
    }

    fun pendingCountByEvent(eventId: String): Int = transaction {
        countByEventAndStatusInternal(eventId, STATUS_PENDING)
    }

    fun findByUserAndEvent(userId: String, eventId: String): ApplicationDto? = transaction {
        findByUserAndEventInternal(userId, eventId)?.toApplicationDto()
    }

    private fun existsByUserAndEventInternal(userId: String, eventId: String): Boolean =
        EventApplications.selectAll()
            .where { (EventApplications.userId eq userId) and (EventApplications.eventId eq eventId) }
            .count() > 0

    private fun activeCountByEventInternal(eventId: String): Int =
        EventApplications.selectAll()
            .where {
                (EventApplications.eventId eq eventId) and
                    (EventApplications.status inList activeApplicationStatuses)
            }
            .count()
            .toInt()

    private fun countByEventAndStatusInternal(eventId: String, status: String): Int =
        EventApplications.selectAll()
            .where { (EventApplications.eventId eq eventId) and (EventApplications.status eq status) }
            .count()
            .toInt()

    private fun findByUserAndEventInternal(userId: String, eventId: String): ResultRow? =
        EventApplications.selectAll()
            .where { (EventApplications.userId eq userId) and (EventApplications.eventId eq eventId) }
            .singleOrNull()

    private fun requireEventCapacity(event: ResultRow, eventId: String) {
        val maxParticipants = event[Events.maxParticipants]
        if (maxParticipants > 0 && activeCountByEventInternal(eventId) >= maxParticipants) {
            throw ConflictException("Event is full")
        }
    }

    private fun validateRequiredFields(event: ResultRow, request: EventApplicationRequest) {
        val fieldsJson = event[Events.registrationFields]
        val configs = try {
            Json.decodeFromString(RegistrationFieldListSerializer, fieldsJson)
        } catch (_: Exception) {
            emptyList()
        }
        val missing = configs
            .filter { it.required }
            .filter { config ->
                when (config.key) {
                    RegistrationFieldKey.FULL_NAME.name -> request.fullName.isNullOrBlank()
                    RegistrationFieldKey.GROUP_NUMBER.name -> request.groupOrCourse.isNullOrBlank()
                    RegistrationFieldKey.UNIVERSITY_ID.name -> request.universityId.isNullOrBlank()
                    RegistrationFieldKey.EMAIL.name -> request.email.isNullOrBlank()
                    RegistrationFieldKey.CONTACT.name -> request.contact.isNullOrBlank()
                    RegistrationFieldKey.PASSPORT_DATA.name -> request.passportData.isNullOrBlank()
                    RegistrationFieldKey.SNILS.name -> request.snils.isNullOrBlank()
                    RegistrationFieldKey.COMMENT.name -> request.comment.isNullOrBlank()
                    RegistrationFieldKey.SNO_AFFILIATION.name -> request.snoId.isNullOrBlank()
                    RegistrationFieldKey.PERSONAL_DATA_CONSENT.name -> request.personalDataConsent != true
                    else -> false
                }
            }
            .map { it.key }
        require(missing.isEmpty()) { "Missing required fields: ${missing.joinToString()}" }
    }
}

data class ExportApplicationsPage(
    val applications: List<EventApplicationExportRowDto>,
    val nextCursor: String?,
    val hasMore: Boolean,
)

private val RegistrationFieldListSerializer = ListSerializer(RegistrationFieldConfig.serializer())

internal fun requireReviewApplicationStatus(status: String): String {
    val normalized = status.trim().uppercase()
    require(normalized == "APPROVED" || normalized == "REJECTED") {
        "Invalid review status"
    }
    return normalized
}

private fun ResultRow.toApplicationDto(): ApplicationDto {
    val userId = this[EventApplications.userId]
    val user = Users.selectAll()
        .where { Users.id eq userId }
        .singleOrNull()
    val firstName = user?.get(Users.firstName)
    val lastName = user?.get(Users.lastName)
    val middleName = user?.get(Users.middleName)
    val displayName = listOfNotNull(lastName, firstName, middleName)
        .joinToString(" ")
        .ifBlank { null }
    val profileUniversityId = user?.get(Users.universityId)
    val profileUniversityName = profileUniversityId
        ?.let { id ->
            Universities.selectAll()
                .where { Universities.id eq id }
                .singleOrNull()
                ?.get(Universities.name)
        }

    return ApplicationDto(
        id = this[EventApplications.id],
        userId = userId,
        userName = displayName,
        fullName = this[EventApplications.fullName] ?: displayName,
        firstName = firstName,
        lastName = lastName,
        middleName = middleName,
        profileImageUrl = user?.get(Users.profileImageUrl),
        universityId = this[EventApplications.universityId] ?: profileUniversityId,
        universityName = this[EventApplications.universityName] ?: profileUniversityName,
        groupOrCourse = this[EventApplications.groupOrCourse],
        email = this[EventApplications.email] ?: user?.get(Users.email),
        contact = this[EventApplications.contact],
        snoId = this[EventApplications.snoId],
        comment = this[EventApplications.comment],
        passportData = this[EventApplications.passportData],
        snils = this[EventApplications.snils],
        personalDataConsent = this[EventApplications.personalDataConsent],
        eventId = this[EventApplications.eventId],
        status = this[EventApplications.status],
        createdAt = this[EventApplications.createdAt].toString(),
    )
}

private fun ResultRow.toExportRow(
    rowNumber: Int,
    includeSensitive: Boolean,
): EventApplicationExportRowDto {
    val explicitFullName = this[EventApplications.fullName]
    val userFullName = explicitFullName?.takeIf { it.isNotBlank() } ?: userDisplayName().orEmpty().ifBlank { "Пользователь" }
    val profileUniversityName =
        this.getOrNull(Universities.name)
            ?: this.getOrNull(Users.universityId)

    return EventApplicationExportRowDto(
        rowNumber = rowNumber,
        applicationId = this[EventApplications.id],
        status = this[EventApplications.status],
        createdAt = this[EventApplications.createdAt].toString(),
        updatedAt = this[EventApplications.createdAt].toString(),
        userFullName = userFullName,
        email = this[EventApplications.email] ?: this[Users.email],
        phone = this[EventApplications.contact],
        universityName = this[EventApplications.universityName] ?: profileUniversityName,
        groupOrCourse = this[EventApplications.groupOrCourse],
        comment = this[EventApplications.comment],
        personalDataConsent = this[EventApplications.personalDataConsent],
        passportData = if (includeSensitive) this[EventApplications.passportData] else null,
        snils = if (includeSensitive) this[EventApplications.snils] else null,
    )
}

private fun ResultRow.userDisplayName(): String? =
    listOfNotNull(
        getOrNull(Users.lastName),
        getOrNull(Users.firstName),
        getOrNull(Users.middleName),
    ).joinToString(" ").ifBlank { null }

private fun String?.cleanOrNull(): String? = this?.trim()?.takeIf { it.isNotBlank() }
