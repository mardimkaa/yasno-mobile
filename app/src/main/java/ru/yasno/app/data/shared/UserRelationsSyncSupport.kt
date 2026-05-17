package ru.yasno.app.data.shared

import ru.yasno.app.data.remote.YasnoApi
import ru.yasno.app.domain.sno.SnoMembershipStatus
import ru.yasno.app.domain.sno.SnoRole
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UserRelationsSyncSupport
    @Inject
    constructor(
        private val api: YasnoApi,
        private val sessionStateStore: SessionStateStore,
    ) {
        suspend fun syncUserRelations(): Boolean {
            sessionStateStore.ensureLoaded()
            return runCatching {
                val syncedRegistrations =
                    api.getMyApplications()
                        .filter { it.status != "REJECTED" }
                        .map { it.eventId }

                val memberships =
                    api.getMyMemberships()
                        .filter {
                            val normalizedStatus = it.status.uppercase()
                            normalizedStatus == "APPROVED" || normalizedStatus == "PENDING"
                        }
                        .map { membership ->
                            MembershipSnapshot(
                                snoId = membership.snoId,
                                role =
                                    when (membership.position.uppercase()) {
                                        "CHAIRMAN", "LEADER" -> SnoRole.LEADER
                                        "DEPUTY", "SECRETARY", "ADMIN" -> SnoRole.ADMIN
                                        else -> SnoRole.MEMBER
                                    },
                                status =
                                    when (membership.status.uppercase()) {
                                        SnoMembershipStatus.PENDING.name -> SnoMembershipStatus.PENDING
                                        else -> SnoMembershipStatus.APPROVED
                                    },
                            )
                        }
                sessionStateStore.replaceRegisteredEvents(syncedRegistrations)
                sessionStateStore.replaceMemberships(memberships)
            }.isSuccess
        }
    }
