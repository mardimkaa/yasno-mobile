package ru.yasno.app.domain.events

import android.net.Uri
import ru.yasno.app.auth.AuthRepository
import ru.yasno.app.domain.session.UserRelationsRepository
import ru.yasno.app.domain.sno.Sno
import ru.yasno.app.domain.sno.SnoMembershipRosterEntry
import ru.yasno.app.domain.sno.SnoRepository
import ru.yasno.app.domain.sno.SnoRole
import javax.inject.Inject

data class EventDetailData(
    val event: Event,
    val sno: Sno?,
    val applicationStatus: ApplicationStatus?,
    val hasReminder: Boolean,
    val canEditEvent: Boolean,
    val canDeleteEvent: Boolean,
    val canManageResponsibilities: Boolean,
    val canModerateEventVisibility: Boolean,
)

enum class EventRegistrationAction {
    APPLICATION_SUBMITTED,
    APPLICATION_WITHDRAWN,
    UNREGISTERED,
}

sealed interface EventRegistrationResult {
    data class Success(
        val event: Event,
        val applicationStatus: ApplicationStatus?,
        val action: EventRegistrationAction,
    ) : EventRegistrationResult

    data object EventFull : EventRegistrationResult

    data class Failure(val message: String) : EventRegistrationResult
}

data class ReminderToggleResult(
    val hasReminder: Boolean,
    val reminderEnabled: Boolean,
)

class LoadEventDetailUseCase
    @Inject
    constructor(
        private val eventsRepository: EventsRepository,
        private val snoRepository: SnoRepository,
        private val userRelationsRepository: UserRelationsRepository,
        private val authRepository: AuthRepository,
    ) {
        suspend operator fun invoke(eventId: String): Result<EventDetailData> {
            userRelationsRepository.syncUserRelations()
            return eventsRepository.getEvent(eventId).mapCatching { event ->
                val currentUserId = authRepository.authState.value.user?.id.orEmpty()
                val role = if (event.snoId.isBlank()) null else snoRepository.getUserSnoRole(event.snoId)
                val isPrimaryResponsible = event.responsibles.firstOrNull { it.isPrimary }?.userId == currentUserId
                val canEditEvent =
                    event.responsibles.any { it.userId == currentUserId } ||
                        role == SnoRole.ADMIN ||
                        role == SnoRole.LEADER
                val canDeleteEvent = role == SnoRole.ADMIN || role == SnoRole.LEADER
                val canManageResponsibilities = isPrimaryResponsible || role == SnoRole.ADMIN || role == SnoRole.LEADER
                val canModerateEventVisibility = role == SnoRole.ADMIN || role == SnoRole.LEADER
                EventDetailData(
                    event = event,
                    sno = snoRepository.getSnoForEvent(event),
                    applicationStatus = event.applicationStatus ?: eventsRepository.eventApplicationStatus(eventId),
                    hasReminder = eventsRepository.hasReminder(eventId),
                    canEditEvent = canEditEvent,
                    canDeleteEvent = canDeleteEvent,
                    canManageResponsibilities = canManageResponsibilities,
                    canModerateEventVisibility = canModerateEventVisibility,
                )
            }
        }
    }

class RegisterForEventUseCase
    @Inject
    constructor(
        private val eventsRepository: EventsRepository,
    ) {
        suspend operator fun invoke(
            event: Event,
            applicationStatus: ApplicationStatus?,
            applicationInput: EventApplicationInput = EventApplicationInput(),
        ): EventRegistrationResult {
            val currentStatus = applicationStatus ?: event.applicationStatus
            val isApproved = currentStatus == ApplicationStatus.APPROVED
            val isPending = currentStatus == ApplicationStatus.PENDING
            if (event.status == EventStatus.CANCELLED) {
                return EventRegistrationResult.Failure("Мероприятие отменено")
            }
            if (event.status == EventStatus.COMPLETED || event.isPast) {
                return EventRegistrationResult.Failure("Мероприятие завершено")
            }
            if (event.registrationStatus == RegistrationStatus.CLOSED) {
                return EventRegistrationResult.Failure("Регистрация закрыта")
            }
            if (event.registrationStatus == RegistrationStatus.FINISHED) {
                return EventRegistrationResult.Failure("Регистрация завершена")
            }
            if (event.visibility.uppercase() != "VISIBLE") {
                return EventRegistrationResult.Failure("Мероприятие недоступно")
            }
            if (currentStatus == ApplicationStatus.REJECTED) {
                return EventRegistrationResult.Failure("Заявка отклонена")
            }

            val reservedCount = event.participantsCount + event.pendingApplicationsCount
            if (!isApproved && !isPending && event.maxParticipants > 0 && reservedCount >= event.maxParticipants) {
                return EventRegistrationResult.EventFull
            }

            val result =
                if (isApproved || isPending) {
                    eventsRepository.unregisterFromEvent(event.id)
                } else {
                    eventsRepository.applyForEvent(event.id, applicationInput)
                }

            return result.fold(
                onSuccess = { application ->
                    val nextStatus =
                        when {
                            isApproved || isPending -> null
                            application is EventApplication -> application.status
                            else -> ApplicationStatus.PENDING
                        }
                    val nextApplicationId =
                        if (application is EventApplication) {
                            application.id
                        } else {
                            null
                        }
                    val participantDelta =
                        when {
                            isApproved -> -1
                            nextStatus == ApplicationStatus.APPROVED -> 1
                            else -> 0
                        }
                    val pendingDelta =
                        when {
                            isPending -> -1
                            nextStatus == ApplicationStatus.PENDING -> 1
                            else -> 0
                        }
                    EventRegistrationResult.Success(
                        event =
                            event.copy(
                                participantsCount = (event.participantsCount + participantDelta).coerceAtLeast(0),
                                pendingApplicationsCount = (event.pendingApplicationsCount + pendingDelta).coerceAtLeast(0),
                                applicationId = nextApplicationId,
                                applicationStatus = nextStatus,
                                isRegistered = nextStatus == ApplicationStatus.APPROVED,
                            ),
                        applicationStatus = nextStatus,
                        action =
                            when {
                                isApproved -> EventRegistrationAction.UNREGISTERED
                                isPending -> EventRegistrationAction.APPLICATION_WITHDRAWN
                                else -> EventRegistrationAction.APPLICATION_SUBMITTED
                            },
                    )
                },
                onFailure = { error ->
                    EventRegistrationResult.Failure(error.message ?: "Ошибка регистрации")
                },
            )
        }
    }

class LoadEventApplicationsUseCase
    @Inject
    constructor(
        private val eventsRepository: EventsRepository,
    ) {
        suspend operator fun invoke(eventId: String): Result<List<EventApplication>> = eventsRepository.getEventApplications(eventId)
    }

class ExportEventApplicationsUseCase
    @Inject
    constructor(
        private val eventsRepository: EventsRepository,
    ) {
        suspend operator fun invoke(
            eventId: String,
            destinationUri: Uri,
            status: ApplicationStatus? = null,
            includeSensitive: Boolean = false,
            onProgress: (Int) -> Unit = {},
        ): Result<Unit> =
            eventsRepository.exportEventApplicationsToExcel(
                eventId = eventId,
                destinationUri = destinationUri,
                status = status,
                includeSensitive = includeSensitive,
                onProgress = onProgress,
            )
    }

class UpdateEventApplicationStatusUseCase
    @Inject
    constructor(
        private val eventsRepository: EventsRepository,
    ) {
        suspend fun approve(applicationId: String): Result<EventApplication> = eventsRepository.approveEventApplication(applicationId)

        suspend fun reject(applicationId: String): Result<EventApplication> = eventsRepository.rejectEventApplication(applicationId)
    }

class ToggleEventReminderUseCase
    @Inject
    constructor(
        private val eventsRepository: EventsRepository,
    ) {
        suspend operator fun invoke(
            eventId: String,
            hasReminder: Boolean,
        ): ReminderToggleResult {
            if (hasReminder) {
                eventsRepository.removeReminder(eventId)
            } else {
                eventsRepository.setReminder(eventId)
            }

            return ReminderToggleResult(
                hasReminder = !hasReminder,
                reminderEnabled = !hasReminder,
            )
        }
    }

class LoadEventResponsibleCandidatesUseCase
    @Inject
    constructor(
        private val eventsRepository: EventsRepository,
    ) {
        suspend operator fun invoke(eventId: String): Result<List<SnoMembershipRosterEntry>> =
            eventsRepository.getEventResponsibleCandidates(eventId)
    }

class InviteEventResponsibleUseCase
    @Inject
    constructor(
        private val eventsRepository: EventsRepository,
    ) {
        suspend operator fun invoke(
            eventId: String,
            inviteeUserId: String,
            message: String,
        ): Result<EventResponsibilityInvite> = eventsRepository.inviteEventResponsible(eventId, inviteeUserId, message)
    }

class ReorderEventResponsiblesUseCase
    @Inject
    constructor(
        private val eventsRepository: EventsRepository,
    ) {
        suspend operator fun invoke(
            eventId: String,
            userIds: List<String>,
            expectedResponsibilitiesVersion: Int? = null,
        ): Result<List<EventResponsible>> = eventsRepository.reorderEventResponsibles(eventId, userIds, expectedResponsibilitiesVersion)
    }

class HideEventFromWallUseCase
    @Inject
    constructor(
        private val eventsRepository: EventsRepository,
    ) {
        suspend operator fun invoke(
            event: Event,
            reason: String = "OTHER",
        ): Result<Event> = eventsRepository.hideEventFromWall(event.id, event.version, reason)
    }

class RestoreEventToWallUseCase
    @Inject
    constructor(
        private val eventsRepository: EventsRepository,
    ) {
        suspend operator fun invoke(
            event: Event,
            reason: String = "OTHER",
        ): Result<Event> = eventsRepository.restoreEventToWall(event.id, event.version, reason)
    }

class DeleteEventUseCase
    @Inject
    constructor(
        private val eventsRepository: EventsRepository,
    ) {
        suspend operator fun invoke(eventId: String): Result<Unit> = eventsRepository.deleteEvent(eventId)
    }
