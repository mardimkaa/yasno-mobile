package ru.yasno.app.domain.profile

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import ru.yasno.app.auth.AuthRepository
import ru.yasno.app.auth.AuthUser
import ru.yasno.app.auth.UserProfileUpdate
import ru.yasno.app.domain.events.Event
import ru.yasno.app.domain.events.EventResponsibilityInvite
import ru.yasno.app.domain.events.EventsRepository
import ru.yasno.app.domain.session.UserRelationsRepository
import ru.yasno.app.domain.sno.Sno
import ru.yasno.app.domain.sno.SnoMembershipStatus
import ru.yasno.app.domain.sno.SnoRepository
import javax.inject.Inject

data class ProfileData(
    val responsiblePlannedEvents: List<Event>,
    val responsibleCompletedEvents: List<Event>,
    val registeredEvents: List<Event>,
    val responsibilityInvites: List<EventResponsibilityInvite>,
    val joinedSnoList: List<Sno>,
    val subscribedSnoList: List<Sno>,
    val error: String? = null,
)

data class UpdateProfileCommand(
    val about: String,
    val avatarUri: String,
)

class LoadProfileDataUseCase
    @Inject
    constructor(
        private val eventsRepository: EventsRepository,
        private val snoRepository: SnoRepository,
        private val userRelationsRepository: UserRelationsRepository,
    ) {
        suspend operator fun invoke(): ProfileData =
            coroutineScope {
                userRelationsRepository.syncUserRelations()
                val myEventsResultDeferred = async { eventsRepository.getMyEvents() }
                val eventsResultDeferred = async { eventsRepository.getEvents() }
                val snoResultDeferred = async { snoRepository.getSnoList() }
                val subscriptionsResultDeferred = async { snoRepository.getMySnoSubscriptions() }

                val myEventsResult = myEventsResultDeferred.await()
                val eventsResult = eventsResultDeferred.await()
                val snoResult = snoResultDeferred.await()
                val subscriptionsResult = subscriptionsResultDeferred.await()

                val fallbackRegisteredEvents =
                    eventsResult.getOrDefault(emptyList())
                        .filter { eventsRepository.isRegistered(it.id) }
                val myEvents = myEventsResult.getOrNull()
                val registeredEvents = myEvents?.registeredEvents ?: fallbackRegisteredEvents
                val joinedSnoList =
                    snoResult.getOrDefault(emptyList())
                        .filter { snoRepository.isSnoMember(it.id) }
                val subscribedSnoList =
                    subscriptionsResult.getOrNull()
                        ?.filterNot { subscribed -> joinedSnoList.any { joined -> joined.id == subscribed.id } }
                        ?: snoResult.getOrDefault(emptyList())
                            .filter { sno ->
                                val relation = snoRepository.getSnoRelationSnapshot(sno.id)
                                relation.isSubscribed && relation.membershipStatus != SnoMembershipStatus.APPROVED
                            }

                val error =
                    if (myEventsResult.isFailure && eventsResult.isFailure && snoResult.isFailure) {
                        "Не удалось загрузить данные профиля"
                    } else {
                        null
                    }

                ProfileData(
                    responsiblePlannedEvents = myEvents?.responsiblePlanned.orEmpty(),
                    responsibleCompletedEvents = myEvents?.responsibleCompleted.orEmpty(),
                    registeredEvents = registeredEvents,
                    responsibilityInvites = myEvents?.pendingResponsibilityInvites.orEmpty(),
                    joinedSnoList = joinedSnoList,
                    subscribedSnoList = subscribedSnoList,
                    error = error,
                )
            }
    }

class UpdateProfileUseCase
    @Inject
    constructor(
        private val authRepository: AuthRepository,
    ) {
        suspend operator fun invoke(command: UpdateProfileCommand): Result<AuthUser> =
            authRepository.updateProfile(
                UserProfileUpdate(
                    about = command.about.trim(),
                    avatarUri = command.avatarUri,
                ),
            )
    }

class AcceptEventResponsibilityInviteUseCase
    @Inject
    constructor(
        private val eventsRepository: EventsRepository,
    ) {
        suspend operator fun invoke(
            eventId: String,
            inviteId: String,
        ): Result<EventResponsibilityInvite> = eventsRepository.acceptEventResponsibilityInvite(eventId, inviteId)
    }

class DeclineEventResponsibilityInviteUseCase
    @Inject
    constructor(
        private val eventsRepository: EventsRepository,
    ) {
        suspend operator fun invoke(
            eventId: String,
            inviteId: String,
        ): Result<EventResponsibilityInvite> = eventsRepository.declineEventResponsibilityInvite(eventId, inviteId)
    }
