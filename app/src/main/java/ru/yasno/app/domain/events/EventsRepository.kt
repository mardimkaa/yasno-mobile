package ru.yasno.app.domain.events

import android.net.Uri
import ru.yasno.app.domain.sno.SnoMembershipRosterEntry

interface EventsRepository {
    suspend fun getEvents(forceRefresh: Boolean = false): Result<List<Event>>

    suspend fun getEvent(eventId: String): Result<Event>

    suspend fun getMyEvents(): Result<MyEvents> = Result.failure(UnsupportedOperationException("My events API is not implemented"))

    suspend fun getEventResponsibleCandidates(eventId: String): Result<List<SnoMembershipRosterEntry>> =
        Result.failure(UnsupportedOperationException("Responsible candidates API is not implemented"))

    suspend fun inviteEventResponsible(
        eventId: String,
        inviteeUserId: String,
        message: String = "",
    ): Result<EventResponsibilityInvite> = Result.failure(UnsupportedOperationException("Responsible invite API is not implemented"))

    suspend fun acceptEventResponsibilityInvite(
        eventId: String,
        inviteId: String,
    ): Result<EventResponsibilityInvite> = Result.failure(UnsupportedOperationException("Accept invite API is not implemented"))

    suspend fun declineEventResponsibilityInvite(
        eventId: String,
        inviteId: String,
    ): Result<EventResponsibilityInvite> = Result.failure(UnsupportedOperationException("Decline invite API is not implemented"))

    suspend fun reorderEventResponsibles(
        eventId: String,
        userIds: List<String>,
        expectedResponsibilitiesVersion: Int? = null,
    ): Result<List<EventResponsible>> = Result.failure(UnsupportedOperationException("Reorder responsibles API is not implemented"))

    suspend fun applyForEvent(
        eventId: String,
        input: EventApplicationInput = EventApplicationInput(),
    ): Result<EventApplication> = Result.failure(UnsupportedOperationException("Event application API is not implemented"))

    suspend fun getEventApplications(eventId: String): Result<List<EventApplication>> =
        Result.failure(UnsupportedOperationException("Event application list API is not implemented"))

    suspend fun exportEventApplicationsToExcel(
        eventId: String,
        destinationUri: Uri,
        status: ApplicationStatus? = null,
        includeSensitive: Boolean = false,
        onProgress: (Int) -> Unit = {},
    ): Result<Unit> = Result.failure(UnsupportedOperationException("Event application export API is not implemented"))

    suspend fun approveEventApplication(applicationId: String): Result<EventApplication> =
        Result.failure(UnsupportedOperationException("Approve event application API is not implemented"))

    suspend fun rejectEventApplication(applicationId: String): Result<EventApplication> =
        Result.failure(UnsupportedOperationException("Reject event application API is not implemented"))

    suspend fun registerForEvent(eventId: String): Result<Unit>

    suspend fun unregisterFromEvent(eventId: String): Result<Unit>

    suspend fun isRegistered(eventId: String): Boolean

    suspend fun eventApplicationStatus(eventId: String): ApplicationStatus? = null

    suspend fun setReminder(eventId: String): Boolean

    suspend fun removeReminder(eventId: String)

    suspend fun hasReminder(eventId: String): Boolean

    suspend fun uploadEventBanner(localUri: String): Result<String>

    suspend fun createEvent(event: Event): Result<Event>

    suspend fun updateEvent(
        event: Event,
        expectedVersion: Int,
    ): Result<Event> = Result.failure(UnsupportedOperationException("Update event API is not implemented"))

    suspend fun hideEventFromWall(
        eventId: String,
        expectedVersion: Int,
        reason: String = "OTHER",
    ): Result<Event> = Result.failure(UnsupportedOperationException("Hide event API is not implemented"))

    suspend fun restoreEventToWall(
        eventId: String,
        expectedVersion: Int,
        reason: String = "OTHER",
    ): Result<Event> = Result.failure(UnsupportedOperationException("Restore event API is not implemented"))

    suspend fun deleteEvent(eventId: String): Result<Unit> =
        Result.failure(UnsupportedOperationException("Delete event API is not implemented"))
}
