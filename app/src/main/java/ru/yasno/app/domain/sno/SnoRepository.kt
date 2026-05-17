package ru.yasno.app.domain.sno

import ru.yasno.app.domain.events.Event
import ru.yasno.app.domain.social.AuditEntry
import ru.yasno.app.domain.social.CursorPage

interface SnoRepository {
    suspend fun getSnoList(forceRefresh: Boolean = false): Result<List<Sno>>

    suspend fun getSno(snoId: String): Result<Sno>

    suspend fun updateSno(
        snoId: String,
        input: SnoUpdateInput,
    ): Result<Sno> = Result.failure(UnsupportedOperationException("SNO update is not implemented"))

    suspend fun getSnoForEvent(event: Event): Sno?

    suspend fun getSnoEvents(snoId: String): Result<List<Event>>

    suspend fun getSnoUpcomingEvents(
        snoId: String,
        limit: Int = 10,
    ): Result<List<Event>> = getSnoEvents(snoId).map { events -> events.take(limit) }

    suspend fun getSnoCabinetSummary(snoId: String): Result<SnoCabinetSummary> =
        Result.failure(UnsupportedOperationException("SNO cabinet summary is not implemented"))

    suspend fun getSnoAudit(
        snoId: String,
        cursor: String? = null,
        limit: Int = 20,
    ): Result<CursorPage<AuditEntry>> = Result.failure(UnsupportedOperationException("SNO audit is not implemented"))

    suspend fun joinSno(snoId: String): Result<Unit>

    suspend fun leaveSno(snoId: String): Result<Unit>

    suspend fun subscribeToSno(snoId: String): Result<Unit>

    suspend fun unsubscribeFromSno(snoId: String): Result<Unit>

    suspend fun getMySnoSubscriptions(): Result<List<Sno>> =
        Result.failure(UnsupportedOperationException("SNO subscriptions API is not implemented"))

    suspend fun getSnoSubscribers(snoId: String): Result<List<SnoSubscriber>> =
        Result.failure(UnsupportedOperationException("SNO subscribers API is not implemented"))

    suspend fun getPublicSnoMembers(snoId: String): Result<List<PublicSnoMember>> =
        Result.failure(UnsupportedOperationException("Public SNO members API is not implemented"))

    suspend fun isSnoMember(snoId: String): Boolean

    suspend fun getUserSnoRole(snoId: String): SnoRole?

    suspend fun getSnoRelationSnapshot(snoId: String): SnoRelationSnapshot

    suspend fun hasApprovedSnoMembership(excludingSnoId: String? = null): Boolean

    suspend fun hasPendingSnoApplication(excludingSnoId: String? = null): Boolean

    suspend fun createSno(sno: Sno): Result<Sno>

    suspend fun checkSnoExists(name: String): Boolean

    suspend fun getSnoMemberships(
        snoId: String,
        status: SnoMembershipStatus? = null,
    ): Result<List<SnoMembershipRosterEntry>>

    suspend fun updateSnoMembershipStatus(
        membershipId: String,
        status: SnoMembershipStatus,
    ): Result<Unit>

    suspend fun updateSnoMembershipStatusByUser(
        snoId: String,
        userId: String,
        status: SnoMembershipStatus,
    ): Result<Unit> = Result.failure(UnsupportedOperationException("SNO member status by user is not implemented"))

    suspend fun updateSnoMemberRole(
        membershipId: String,
        role: SnoRole,
    ): Result<Unit>

    suspend fun updateSnoMemberRoleByUser(
        snoId: String,
        userId: String,
        role: SnoRole,
    ): Result<Unit> = Result.failure(UnsupportedOperationException("SNO member role by user is not implemented"))

    suspend fun removeSnoMember(membershipId: String): Result<Unit>

    suspend fun removeSnoMemberByUser(
        snoId: String,
        userId: String,
    ): Result<Unit> = Result.failure(UnsupportedOperationException("SNO member removal by user is not implemented"))

    suspend fun transferSnoOwnership(
        snoId: String,
        targetUserId: String,
    ): Result<Sno>
}
