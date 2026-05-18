package ru.yasno.api.repository

import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.neq
import org.jetbrains.exposed.sql.transactions.transaction
import org.jetbrains.exposed.sql.update
import ru.yasno.api.model.EventResponsibilities
import ru.yasno.api.model.EventResponsibilityInviteDto
import ru.yasno.api.model.EventResponsibilityInvites
import ru.yasno.api.model.EventResponsibleDto
import ru.yasno.api.model.Events
import ru.yasno.api.model.MyEventsResponse
import ru.yasno.api.model.SnoMembershipRosterEntryDto
import ru.yasno.api.model.Snos
import ru.yasno.api.model.Users
import java.time.Instant
import java.util.UUID

object EventResponsibilityRepository {
    private const val INVITE_PENDING = "PENDING"
    private const val INVITE_ACCEPTED = "ACCEPTED"
    private const val INVITE_DECLINED = "DECLINED"

    fun ensurePrimaryResponsibilities(): Unit = transaction {
        Events.selectAll().forEach { event ->
            val eventId = event[Events.id]
            val hasResponsibles = EventResponsibilities.selectAll()
                .where { EventResponsibilities.eventId eq eventId }
                .count() > 0
            if (!hasResponsibles) {
                insertPrimaryResponsibility(
                    eventId = eventId,
                    snoId = event[Events.snoId],
                    userId = event[Events.organizerId],
                    now = event[Events.createdAt],
                )
            }
        }
    }

    fun findResponsibles(eventId: String): List<EventResponsibleDto> = transaction {
        findResponsiblesInternal(eventId)
    }

    fun findCandidates(eventId: String): List<SnoMembershipRosterEntryDto> = transaction {
        val event = Events.selectAll()
            .where { Events.id eq eventId }
            .singleOrNull()
            ?: return@transaction emptyList()
        val responsibleUserIds = findResponsiblesInternal(eventId).map { it.userId }.toSet()
        val pendingInviteeIds = EventResponsibilityInvites.selectAll()
            .where {
                (EventResponsibilityInvites.eventId eq eventId) and
                    (EventResponsibilityInvites.status eq INVITE_PENDING)
            }
            .map { it[EventResponsibilityInvites.inviteeUserId] }
            .toSet()

        SnoRepository.findMembershipsBySno(event[Events.snoId], MEMBERSHIP_STATUS_APPROVED)
            .filterNot { it.userId in responsibleUserIds || it.userId in pendingInviteeIds }
    }

    fun getMyEvents(userId: String): MyEventsResponse = transaction {
        val now = Instant.now()
        val responsibleEventIds = EventResponsibilities.selectAll()
            .where { EventResponsibilities.userId eq userId }
            .map { it[EventResponsibilities.eventId] }

        val responsibleEvents = findEventsByIdsInternal(responsibleEventIds)
        val responsibleCompleted = responsibleEvents.filter { event ->
            event.status == "COMPLETED" || runCatching {
                Instant.parse(event.endDateTime).isBefore(now)
            }.getOrDefault(false)
        }
        val responsibleCompletedIds = responsibleCompleted.map { it.id }.toSet()
        val responsiblePlanned = responsibleEvents.filterNot { it.id in responsibleCompletedIds }

        val registeredEventIds = ru.yasno.api.model.EventApplications.selectAll()
            .where {
                (ru.yasno.api.model.EventApplications.userId eq userId) and
                    (ru.yasno.api.model.EventApplications.status eq "APPROVED")
            }
            .map { it[ru.yasno.api.model.EventApplications.eventId] }

        MyEventsResponse(
            responsiblePlanned = responsiblePlanned,
            responsibleCompleted = responsibleCompleted,
            registeredEvents = findEventsByIdsInternal(registeredEventIds),
            pendingResponsibilityInvites = findPendingInvitesForUserInternal(userId),
        )
    }

    fun findResponsibleEventsForUser(userId: String): List<ru.yasno.api.model.EventDto> = transaction {
        val eventIds = EventResponsibilities.selectAll()
            .where { EventResponsibilities.userId eq userId }
            .map { it[EventResponsibilities.eventId] }
        findEventsByIdsInternal(eventIds)
    }

    fun isResponsible(eventId: String, userId: String): Boolean = transaction {
        EventResponsibilities.selectAll()
            .where {
                (EventResponsibilities.eventId eq eventId) and
                    (EventResponsibilities.userId eq userId)
            }
            .count() > 0
    }

    fun hasPendingInvite(eventId: String, inviteeUserId: String): Boolean = transaction {
        EventResponsibilityInvites.selectAll()
            .where {
                (EventResponsibilityInvites.eventId eq eventId) and
                    (EventResponsibilityInvites.inviteeUserId eq inviteeUserId) and
                    (EventResponsibilityInvites.status eq INVITE_PENDING)
            }
            .count() > 0
    }

    fun isPrimaryResponsible(eventId: String, userId: String): Boolean = transaction {
        EventResponsibilities.selectAll()
            .where {
                (EventResponsibilities.eventId eq eventId) and
                    (EventResponsibilities.userId eq userId) and
                    (EventResponsibilities.contributionOrder eq 0)
            }
            .count() > 0
    }

    // Authorisation rules below are STRICTLY scoped to the event's SNO.
    //
    // Earlier versions short-circuited to `true` for `globalRole == "leader"`. That was
    // a privilege-escalation hole: a user who is leader of SNO A could edit/delete
    // events of SNO B because the JWT role claim describes their relation to SOME SNO,
    // not a platform-wide capability. The `globalRole` parameter is kept on the signature
    // for backward compatibility with call-sites but is intentionally unused —
    // permissions come only from per-SNO membership tables.
    @Suppress("UNUSED_PARAMETER")
    fun canManageResponsibilities(userId: String, eventId: String, globalRole: String): Boolean = transaction {
        val event = Events.selectAll()
            .where { Events.id eq eventId }
            .singleOrNull()
            ?: return@transaction false
        SnoRepository.canManageSnoContent(userId, event[Events.snoId]) ||
            isPrimaryResponsible(eventId, userId)
    }

    @Suppress("UNUSED_PARAMETER")
    fun canEditEvent(userId: String, eventId: String, globalRole: String): Boolean = transaction {
        val event = Events.selectAll()
            .where { Events.id eq eventId }
            .singleOrNull()
            ?: return@transaction false
        SnoRepository.canManageSnoContent(userId, event[Events.snoId]) ||
            isResponsible(eventId, userId)
    }

    fun createInvite(
        eventId: String,
        inviterUserId: String,
        inviteeUserId: String,
        message: String?,
    ): EventResponsibilityInviteDto = transaction {
        val event = Events.selectAll()
            .where { Events.id eq eventId }
            .single()
        val id = UUID.randomUUID().toString()
        val now = Instant.now()
        EventResponsibilityInvites.insert {
            it[EventResponsibilityInvites.id] = id
            it[EventResponsibilityInvites.eventId] = eventId
            it[snoId] = event[Events.snoId]
            it[EventResponsibilityInvites.inviterUserId] = inviterUserId
            it[EventResponsibilityInvites.inviteeUserId] = inviteeUserId
            it[status] = INVITE_PENDING
            it[EventResponsibilityInvites.message] = message?.trim()?.takeIf { value -> value.isNotBlank() }
            it[createdAt] = now
        }
        findInviteByIdInternal(id)!!
    }

    fun acceptInvite(eventId: String, inviteId: String, userId: String): EventResponsibilityInviteDto? = transaction {
        val invite = EventResponsibilityInvites.selectAll()
            .where {
                (EventResponsibilityInvites.id eq inviteId) and
                    (EventResponsibilityInvites.eventId eq eventId)
            }
            .singleOrNull()
            ?: return@transaction null
        if (invite[EventResponsibilityInvites.inviteeUserId] != userId) {
            return@transaction null
        }
        if (invite[EventResponsibilityInvites.status] != INVITE_PENDING) {
            return@transaction null
        }
        if (!isResponsible(eventId, userId)) {
            val nextOrder = nextContributionOrderInternal(eventId)
            EventResponsibilities.insert {
                it[id] = UUID.randomUUID().toString()
                it[EventResponsibilities.eventId] = eventId
                it[snoId] = invite[EventResponsibilityInvites.snoId]
                it[EventResponsibilities.userId] = userId
                it[contributionOrder] = nextOrder
                it[createdAt] = Instant.now()
            }
        }
        EventResponsibilityInvites.update({ EventResponsibilityInvites.id eq inviteId }) {
            it[status] = INVITE_ACCEPTED
            it[resolvedAt] = Instant.now()
        }
        val currentEvent = Events.selectAll().where { Events.id eq eventId }.single()
        Events.update({ Events.id eq eventId }) {
            it[responsibilitiesVersion] = currentEvent[Events.responsibilitiesVersion] + 1
            it[updatedAt] = Instant.now()
            it[updatedBy] = userId
        }
        Events.selectAll().where { Events.id eq eventId }.singleOrNull()?.let { event ->
            ActivityRepository.appendForEvent("EVENT_RESPONSIBLES_CHANGED", userId, event)
            FeedRepository.upsertEventFeedItems(event, "EVENT_RESPONSIBLES_CHANGED", userId, "Изменены ответственные")
            NotificationRepository.createSystem(
                userId = invite[EventResponsibilityInvites.inviterUserId],
                type = "responsibility_invite_accepted",
                title = "Приглашение принято",
                body = event[Events.title],
                targetType = "EVENT",
                targetId = eventId,
                actorUserId = userId,
                dedupeKey = "responsibility_invite_accepted:$inviteId",
            )
        }
        findInviteByIdInternal(inviteId)
    }

    fun declineInvite(eventId: String, inviteId: String, userId: String): EventResponsibilityInviteDto? = transaction {
        val invite = EventResponsibilityInvites.selectAll()
            .where {
                (EventResponsibilityInvites.id eq inviteId) and
                    (EventResponsibilityInvites.eventId eq eventId)
            }
            .singleOrNull()
            ?: return@transaction null
        if (
            invite[EventResponsibilityInvites.inviteeUserId] != userId ||
            invite[EventResponsibilityInvites.status] != INVITE_PENDING
        ) {
            return@transaction null
        }
        EventResponsibilityInvites.update({ EventResponsibilityInvites.id eq inviteId }) {
            it[status] = INVITE_DECLINED
            it[resolvedAt] = Instant.now()
        }
        findInviteByIdInternal(inviteId)
    }

    fun reorder(eventId: String, userIds: List<String>, expectedResponsibilitiesVersion: Int? = null, actorUserId: String? = null): List<EventResponsibleDto>? = transaction {
        val event = Events.selectAll().where { Events.id eq eventId }.singleOrNull()
            ?: return@transaction null
        requireExpectedVersion(
            entityType = "event_responsibilities",
            entityId = eventId,
            expectedVersion = expectedResponsibilitiesVersion,
            actualVersion = event[Events.responsibilitiesVersion],
            updatedAt = event[Events.updatedAt],
            updatedBy = event[Events.updatedBy],
            fields = listOf("responsibles"),
        )
        val currentIds = findResponsiblesInternal(eventId).map { it.userId }
        if (currentIds.isEmpty() || userIds.toSet() != currentIds.toSet() || userIds.size != currentIds.size) {
            return@transaction null
        }
        userIds.forEachIndexed { index, userId ->
            EventResponsibilities.update({
                (EventResponsibilities.eventId eq eventId) and
                    (EventResponsibilities.userId eq userId)
            }) {
                it[contributionOrder] = index + 1000
            }
        }
        userIds.forEachIndexed { index, userId ->
            EventResponsibilities.update({
                (EventResponsibilities.eventId eq eventId) and
                    (EventResponsibilities.userId eq userId)
            }) {
                it[contributionOrder] = index
            }
        }
        Events.update({ Events.id eq eventId }) {
            it[responsibilitiesVersion] = event[Events.responsibilitiesVersion] + 1
            it[updatedAt] = Instant.now()
            it[updatedBy] = actorUserId
        }
        val updatedEvent = Events.selectAll().where { Events.id eq eventId }.single()
        ActivityRepository.appendForEvent("EVENT_RESPONSIBLES_CHANGED", actorUserId, updatedEvent)
        FeedRepository.upsertEventFeedItems(updatedEvent, "EVENT_RESPONSIBLES_CHANGED", actorUserId, "Изменены ответственные")
        findResponsiblesInternal(eventId).forEach { responsible ->
            actorUserId?.takeIf { it != responsible.userId }?.let { actor ->
                NotificationRepository.createSystem(
                    userId = responsible.userId,
                    type = "event_responsibles_reordered",
                    title = "Порядок ответственных изменен",
                    body = updatedEvent[Events.title],
                    targetType = "EVENT",
                    targetId = eventId,
                    actorUserId = actor,
                    dedupeKey = "event_responsibles_reordered:$eventId:${updatedEvent[Events.responsibilitiesVersion]}:${responsible.userId}",
                )
            }
        }
        findResponsiblesInternal(eventId)
    }

    fun deleteForEvent(eventId: String): Unit = transaction {
        EventResponsibilityInvites.deleteWhere { EventResponsibilityInvites.eventId eq eventId }
        EventResponsibilities.deleteWhere { EventResponsibilities.eventId eq eventId }
    }

    private fun findResponsiblesInternal(eventId: String): List<EventResponsibleDto> =
        (EventResponsibilities innerJoin Users)
            .selectAll()
            .where { EventResponsibilities.eventId eq eventId }
            .orderBy(EventResponsibilities.contributionOrder, SortOrder.ASC)
            .map { it.toResponsibleDto() }

    private fun findPendingInvitesForUserInternal(userId: String): List<EventResponsibilityInviteDto> =
        EventResponsibilityInvites.selectAll()
            .where {
                (EventResponsibilityInvites.inviteeUserId eq userId) and
                    (EventResponsibilityInvites.status eq INVITE_PENDING)
            }
            .orderBy(EventResponsibilityInvites.createdAt, SortOrder.DESC)
            .mapNotNull { findInviteByIdInternal(it[EventResponsibilityInvites.id]) }

    private fun findEventsByIdsInternal(eventIds: List<String>): List<ru.yasno.api.model.EventDto> {
        if (eventIds.isEmpty()) return emptyList()
        return Events.selectAll()
            .where { Events.id inList eventIds.distinct() }
            .orderBy(Events.startDateTime, SortOrder.DESC)
            .map { it.toEventDto() }
    }

    private fun insertPrimaryResponsibility(
        eventId: String,
        snoId: String,
        userId: String,
        now: Instant,
    ) {
        EventResponsibilities.insert {
            it[id] = UUID.randomUUID().toString()
            it[EventResponsibilities.eventId] = eventId
            it[EventResponsibilities.snoId] = snoId
            it[EventResponsibilities.userId] = userId
            it[contributionOrder] = 0
            it[createdAt] = now
        }
    }

    private fun nextContributionOrderInternal(eventId: String): Int =
        EventResponsibilities.selectAll()
            .where { EventResponsibilities.eventId eq eventId }
            .orderBy(EventResponsibilities.contributionOrder, SortOrder.DESC)
            .limit(1)
            .singleOrNull()
            ?.get(EventResponsibilities.contributionOrder)
            ?.plus(1)
            ?: 0

    private fun findInviteByIdInternal(id: String): EventResponsibilityInviteDto? {
        val invite = EventResponsibilityInvites.selectAll()
            .where { EventResponsibilityInvites.id eq id }
            .singleOrNull()
            ?: return null
        val event = Events.selectAll()
            .where { Events.id eq invite[EventResponsibilityInvites.eventId] }
            .singleOrNull()
            ?: return null
        val sno = Snos.selectAll()
            .where { Snos.id eq invite[EventResponsibilityInvites.snoId] }
            .singleOrNull()
            ?: return null
        val inviter = Users.selectAll()
            .where { Users.id eq invite[EventResponsibilityInvites.inviterUserId] }
            .singleOrNull()
            ?: return null
        val invitee = Users.selectAll()
            .where { Users.id eq invite[EventResponsibilityInvites.inviteeUserId] }
            .singleOrNull()
            ?: return null
        return EventResponsibilityInviteDto(
            id = invite[EventResponsibilityInvites.id],
            eventId = invite[EventResponsibilityInvites.eventId],
            eventTitle = event[Events.title],
            snoId = invite[EventResponsibilityInvites.snoId],
            snoName = sno[Snos.fullName],
            inviterUserId = invite[EventResponsibilityInvites.inviterUserId],
            inviterName = inviter.displayName(),
            inviteeUserId = invite[EventResponsibilityInvites.inviteeUserId],
            inviteeName = invitee.displayName(),
            status = invite[EventResponsibilityInvites.status],
            message = invite[EventResponsibilityInvites.message],
            createdAt = invite[EventResponsibilityInvites.createdAt].toString(),
            resolvedAt = invite[EventResponsibilityInvites.resolvedAt]?.toString(),
        )
    }

    private fun ResultRow.toResponsibleDto(): EventResponsibleDto {
        val order = this[EventResponsibilities.contributionOrder]
        return EventResponsibleDto(
            userId = this[Users.id],
            firstName = this[Users.firstName],
            lastName = this[Users.lastName],
            middleName = this[Users.middleName],
            profileImageUrl = this[Users.profileImageUrl],
            displayName = this.displayName(),
            contributionOrder = order,
            isPrimary = order == 0,
        )
    }

    private fun ResultRow.displayName(): String =
        "${this[Users.lastName]} ${this[Users.firstName]}".trim()
}
