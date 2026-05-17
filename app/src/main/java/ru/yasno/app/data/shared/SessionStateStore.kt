package ru.yasno.app.data.shared

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import ru.yasno.app.auth.AuthRepository
import ru.yasno.app.data.local.EventRegistrationDao
import ru.yasno.app.data.local.EventRegistrationEntity
import ru.yasno.app.data.local.EventReminderDao
import ru.yasno.app.data.local.EventReminderEntity
import ru.yasno.app.data.local.NotificationDao
import ru.yasno.app.data.local.PreferencesManager
import ru.yasno.app.data.local.SnoMembershipDao
import ru.yasno.app.data.local.SnoMembershipEntity
import ru.yasno.app.domain.events.ApplicationStatus
import ru.yasno.app.domain.events.EventApplication
import ru.yasno.app.domain.sno.SnoMembershipStatus
import ru.yasno.app.domain.sno.SnoRelationSnapshot
import ru.yasno.app.domain.sno.SnoRole
import javax.inject.Inject
import javax.inject.Singleton

data class MembershipSnapshot(
    val snoId: String,
    val role: SnoRole,
    val status: SnoMembershipStatus,
)

data class EventApplicationSnapshot(
    val eventId: String,
    val applicationId: String,
    val status: ApplicationStatus,
)

private data class StoredSnoRelation(
    val role: SnoRole,
    val status: SnoMembershipStatus,
)

@Singleton
class SessionStateStore
    @Inject
    constructor(
        private val eventRegistrationDao: EventRegistrationDao,
        private val snoMembershipDao: SnoMembershipDao,
        private val eventReminderDao: EventReminderDao,
        private val notificationDao: NotificationDao,
        private val preferencesManager: PreferencesManager,
        private val authRepository: AuthRepository,
    ) {
        private val loadMutex = Mutex()
        private val snoRelations = mutableMapOf<String, StoredSnoRelation>()
        private val subscribedSnoIds = mutableSetOf<String>()
        private val eventApplications = mutableMapOf<String, EventApplicationSnapshot>()
        private val remindedEvents = mutableSetOf<String>()
        private var loadedStateUserId: String? = null

        suspend fun ensureLoaded() {
            val userId = currentUserIdOrAnonymous()
            if (loadedStateUserId == userId) return

            loadMutex.withLock {
                if (loadedStateUserId == userId) return

                eventApplications.clear()
                eventRegistrationDao.getAllForUser(userId).forEach { entity ->
                    eventApplications[entity.eventId] =
                        EventApplicationSnapshot(
                            eventId = entity.eventId,
                            applicationId = entity.applicationId,
                            status = entity.status.toApplicationStatus(),
                        )
                }

                snoRelations.clear()
                snoMembershipDao.getAllForUser(userId).forEach { membership ->
                    snoRelations[membership.snoId] = membership.role.toStoredSnoRelation()
                }

                subscribedSnoIds.clear()
                subscribedSnoIds.addAll(preferencesManager.getSubscribedSnoIds(userId))
                subscribedSnoIds.removeAll(
                    snoRelations.filterValues { it.status == SnoMembershipStatus.APPROVED }.keys,
                )
                persistSubscribedSnoIds(userId)

                remindedEvents.clear()
                remindedEvents.addAll(
                    eventReminderDao.getAllForUser(userId).map { it.eventId },
                )

                loadedStateUserId = userId
            }
        }

        fun currentUserIdOrAnonymous(): String = authRepository.authState.value.user?.id?.takeIf { it.isNotBlank() } ?: "anonymous"

        suspend fun replaceRegisteredEvents(eventIds: List<String>) {
            ensureLoaded()
            val userId = currentUserIdOrAnonymous()
            eventApplications.keys
                .filter { it !in eventIds }
                .forEach { eventApplications.remove(it) }
            eventIds.forEach { eventId ->
                eventApplications[eventId] =
                    EventApplicationSnapshot(
                        eventId = eventId,
                        applicationId = eventApplications[eventId]?.applicationId.orEmpty(),
                        status = ApplicationStatus.APPROVED,
                    )
            }
            eventRegistrationDao.replaceForUser(userId, eventIds)
        }

        suspend fun replaceMemberships(memberships: List<MembershipSnapshot>) {
            ensureLoaded()
            val userId = currentUserIdOrAnonymous()
            snoRelations.clear()
            memberships.forEach { membership ->
                snoRelations[membership.snoId] =
                    StoredSnoRelation(
                        role = membership.role,
                        status = membership.status,
                    )
            }
            subscribedSnoIds.removeAll(
                memberships
                    .filter { it.status == SnoMembershipStatus.APPROVED }
                    .map { it.snoId }
                    .toSet(),
            )
            persistSubscribedSnoIds(userId)
            snoMembershipDao.replaceForUser(
                userId = userId,
                memberships =
                    memberships.map { membership ->
                        SnoMembershipEntity(
                            userId = userId,
                            snoId = membership.snoId,
                            role = membership.toStorageValue(),
                        )
                    },
            )
        }

        suspend fun markEventRegistered(eventId: String) {
            ensureLoaded()
            val userId = currentUserIdOrAnonymous()
            eventApplications[eventId] =
                EventApplicationSnapshot(
                    eventId = eventId,
                    applicationId = eventApplications[eventId]?.applicationId.orEmpty(),
                    status = ApplicationStatus.APPROVED,
                )
            eventRegistrationDao.upsert(
                EventRegistrationEntity(
                    userId = userId,
                    eventId = eventId,
                    applicationId = eventApplications[eventId]?.applicationId.orEmpty(),
                    status = ApplicationStatus.APPROVED.name,
                ),
            )
        }

        suspend fun markEventApplication(application: EventApplication) {
            ensureLoaded()
            val userId = currentUserIdOrAnonymous()
            eventApplications[application.eventId] =
                EventApplicationSnapshot(
                    eventId = application.eventId,
                    applicationId = application.id,
                    status = application.status,
                )
            eventRegistrationDao.upsert(
                EventRegistrationEntity(
                    userId = userId,
                    eventId = application.eventId,
                    applicationId = application.id,
                    status = application.status.name,
                ),
            )
        }

        suspend fun markEventUnregistered(eventId: String) {
            ensureLoaded()
            val userId = currentUserIdOrAnonymous()
            eventApplications.remove(eventId)
            eventRegistrationDao.delete(userId, eventId)
        }

        suspend fun markSnoJoined(
            snoId: String,
            role: SnoRole = SnoRole.MEMBER,
            status: SnoMembershipStatus = SnoMembershipStatus.APPROVED,
        ) {
            ensureLoaded()
            val userId = currentUserIdOrAnonymous()
            snoRelations[snoId] = StoredSnoRelation(role = role, status = status)
            if (status == SnoMembershipStatus.APPROVED) {
                subscribedSnoIds.remove(snoId)
            }
            persistSubscribedSnoIds(userId)
            snoMembershipDao.upsert(
                SnoMembershipEntity(
                    userId = userId,
                    snoId = snoId,
                    role =
                        MembershipSnapshot(
                            snoId = snoId,
                            role = role,
                            status = status,
                        ).toStorageValue(),
                ),
            )
        }

        suspend fun markSnoLeft(snoId: String) {
            ensureLoaded()
            val userId = currentUserIdOrAnonymous()
            snoRelations.remove(snoId)
            snoMembershipDao.delete(userId, snoId)
        }

        suspend fun markSnoSubscribed(snoId: String) {
            ensureLoaded()
            val userId = currentUserIdOrAnonymous()
            subscribedSnoIds.add(snoId)
            persistSubscribedSnoIds(userId)
        }

        suspend fun markSnoUnsubscribed(snoId: String) {
            ensureLoaded()
            val userId = currentUserIdOrAnonymous()
            subscribedSnoIds.remove(snoId)
            persistSubscribedSnoIds(userId)
        }

        suspend fun isRegistered(eventId: String): Boolean {
            ensureLoaded()
            return eventApplications[eventId]?.status == ApplicationStatus.APPROVED
        }

        suspend fun eventApplicationStatus(eventId: String): ApplicationStatus? {
            ensureLoaded()
            return eventApplications[eventId]?.status
        }

        suspend fun eventApplicationId(eventId: String): String? {
            ensureLoaded()
            return eventApplications[eventId]?.applicationId?.takeIf { it.isNotBlank() }
        }

        suspend fun isSnoMember(snoId: String): Boolean {
            ensureLoaded()
            return snoRelations[snoId]?.status == SnoMembershipStatus.APPROVED
        }

        suspend fun getUserSnoRole(snoId: String): SnoRole? {
            ensureLoaded()
            return snoRelations[snoId]
                ?.takeIf { it.status == SnoMembershipStatus.APPROVED }
                ?.role
        }

        suspend fun getSnoRelationSnapshot(snoId: String): SnoRelationSnapshot {
            ensureLoaded()
            val relation = snoRelations[snoId]
            return SnoRelationSnapshot(
                snoId = snoId,
                membershipStatus = relation?.status,
                role = relation?.role,
                isSubscribed = snoId in subscribedSnoIds && relation?.status != SnoMembershipStatus.APPROVED,
            )
        }

        suspend fun hasApprovedSnoMembership(excludingSnoId: String? = null): Boolean {
            ensureLoaded()
            return snoRelations.any { (snoId, relation) ->
                snoId != excludingSnoId && relation.status == SnoMembershipStatus.APPROVED
            }
        }

        suspend fun hasPendingSnoApplication(excludingSnoId: String? = null): Boolean {
            ensureLoaded()
            return snoRelations.any { (snoId, relation) ->
                snoId != excludingSnoId && relation.status == SnoMembershipStatus.PENDING
            }
        }

        suspend fun firstJoinedSnoId(): String? {
            ensureLoaded()
            return snoRelations.entries
                .firstOrNull { it.value.status == SnoMembershipStatus.APPROVED }
                ?.key
        }

        suspend fun setReminder(eventId: String): Boolean {
            ensureLoaded()
            remindedEvents.add(eventId)
            eventReminderDao.upsert(
                EventReminderEntity(
                    userId = currentUserIdOrAnonymous(),
                    eventId = eventId,
                ),
            )
            return true
        }

        suspend fun removeReminder(eventId: String) {
            ensureLoaded()
            remindedEvents.remove(eventId)
            eventReminderDao.delete(currentUserIdOrAnonymous(), eventId)
        }

        suspend fun hasReminder(eventId: String): Boolean {
            ensureLoaded()
            return eventId in remindedEvents
        }

        suspend fun clearSyncedUserState() {
            val userId = currentUserIdOrAnonymous()
            eventApplications.clear()
            snoRelations.clear()
            subscribedSnoIds.clear()
            loadedStateUserId = null
            notificationDao.deleteAllForUser(userId)
            eventRegistrationDao.deleteAllForUser(userId)
            snoMembershipDao.deleteAllForUser(userId)
        }

        private fun persistSubscribedSnoIds(userId: String) {
            preferencesManager.setSubscribedSnoIds(userId, subscribedSnoIds)
        }
    }

private fun MembershipSnapshot.toStorageValue(): String = "${status.name}|${role.name}"

private fun String.toStoredSnoRelation(): StoredSnoRelation {
    val parts = split('|')
    if (parts.size == 2) {
        val status = parts[0].toMembershipStatus()
        val role = parts[1].toSnoRole()
        return StoredSnoRelation(role = role, status = status)
    }

    return StoredSnoRelation(
        role = toSnoRole(),
        status = SnoMembershipStatus.APPROVED,
    )
}

private fun String.toMembershipStatus(): SnoMembershipStatus =
    when (uppercase()) {
        SnoMembershipStatus.PENDING.name -> SnoMembershipStatus.PENDING
        SnoMembershipStatus.REJECTED.name -> SnoMembershipStatus.REJECTED
        else -> SnoMembershipStatus.APPROVED
    }

private fun String.toApplicationStatus(): ApplicationStatus =
    when (uppercase()) {
        ApplicationStatus.NOT_APPLIED.name -> ApplicationStatus.NOT_APPLIED
        ApplicationStatus.PENDING.name -> ApplicationStatus.PENDING
        ApplicationStatus.APPROVED.name -> ApplicationStatus.APPROVED
        ApplicationStatus.REJECTED.name -> ApplicationStatus.REJECTED
        ApplicationStatus.WITHDRAWN.name -> ApplicationStatus.WITHDRAWN
        else -> ApplicationStatus.UNKNOWN
    }

private fun String.toSnoRole(): SnoRole =
    when (uppercase()) {
        SnoRole.LEADER.name -> SnoRole.LEADER
        SnoRole.ADMIN.name -> SnoRole.ADMIN
        else -> SnoRole.MEMBER
    }
