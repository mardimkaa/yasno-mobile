package ru.yasno.app.domain.sno

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import ru.yasno.app.domain.events.Event
import ru.yasno.app.domain.session.UserRelationsRepository
import timber.log.Timber
import javax.inject.Inject

data class SnoDetailData(
    val sno: Sno,
    val relationSnapshot: SnoRelationSnapshot,
    val relationState: SnoRelationState,
    val upcomingEvents: List<Event>,
)

sealed interface SnoMembershipResult {
    data class Success(
        val sno: Sno,
        val relationSnapshot: SnoRelationSnapshot,
        val relationState: SnoRelationState,
    ) : SnoMembershipResult

    data class Failure(val message: String) : SnoMembershipResult
}

sealed interface SnoSubscriptionResult {
    data class Success(
        val relationSnapshot: SnoRelationSnapshot,
        val relationState: SnoRelationState,
    ) : SnoSubscriptionResult

    data class Failure(val message: String) : SnoSubscriptionResult
}

class LoadSnoDetailUseCase
    @Inject
    constructor(
        private val snoRepository: SnoRepository,
        private val userRelationsRepository: UserRelationsRepository,
    ) {
        suspend operator fun invoke(snoId: String): Result<SnoDetailData> =
            coroutineScope {
                userRelationsRepository.syncUserRelations()
                val snoDeferred = async { snoRepository.getSno(snoId) }
                val eventsDeferred = async { snoRepository.getSnoUpcomingEvents(snoId) }

                snoDeferred.await().mapCatching { sno ->
                    val events = eventsDeferred.await().getOrDefault(emptyList())
                    val relationSnapshot = snoRepository.getSnoRelationSnapshot(snoId)
                    SnoDetailData(
                        sno = sno,
                        relationSnapshot = relationSnapshot,
                        relationState =
                            relationSnapshot.toRelationState(
                                hasApprovedMembershipElsewhere =
                                    snoRepository.hasApprovedSnoMembership(
                                        excludingSnoId = snoId,
                                    ),
                                hasPendingApplicationElsewhere =
                                    snoRepository.hasPendingSnoApplication(
                                        excludingSnoId = snoId,
                                    ),
                            ),
                        upcomingEvents = events.filter { !it.isPast },
                    )
                }
            }
    }

class JoinSnoUseCase
    @Inject
    constructor(
        private val snoRepository: SnoRepository,
    ) {
        suspend operator fun invoke(sno: Sno): SnoMembershipResult =
            snoRepository.joinSno(sno.id).fold(
                onSuccess = {
                    val updateResult = snoRepository.getSno(sno.id)
                    val updatedSno = updateResult.getOrDefault(sno)
                    Timber.d("SNO detail refreshed after join: snoId=%s success=%s", sno.id, updateResult.isSuccess)

                    val relationSnapshot = snoRepository.getSnoRelationSnapshot(sno.id)
                    SnoMembershipResult.Success(
                        sno = updatedSno,
                        relationSnapshot = relationSnapshot,
                        relationState =
                            relationSnapshot.toRelationState(
                                hasApprovedMembershipElsewhere =
                                    snoRepository.hasApprovedSnoMembership(
                                        excludingSnoId = sno.id,
                                    ),
                                hasPendingApplicationElsewhere =
                                    snoRepository.hasPendingSnoApplication(
                                        excludingSnoId = sno.id,
                                    ),
                            ),
                    )
                },
                onFailure = { error ->
                    Timber.d(error, "SNO join failed: snoId=%s message=%s", sno.id, error.message)
                    SnoMembershipResult.Failure(error.message ?: "Ошибка при вступлении")
                },
            )
    }

class LeaveSnoUseCase
    @Inject
    constructor(
        private val snoRepository: SnoRepository,
    ) {
        suspend operator fun invoke(sno: Sno): SnoMembershipResult =
            snoRepository.leaveSno(sno.id).fold(
                onSuccess = {
                    val updatedSno = snoRepository.getSno(sno.id).getOrDefault(sno)
                    val relationSnapshot = snoRepository.getSnoRelationSnapshot(sno.id)
                    SnoMembershipResult.Success(
                        sno = updatedSno,
                        relationSnapshot = relationSnapshot,
                        relationState =
                            relationSnapshot.toRelationState(
                                hasApprovedMembershipElsewhere =
                                    snoRepository.hasApprovedSnoMembership(
                                        excludingSnoId = sno.id,
                                    ),
                                hasPendingApplicationElsewhere =
                                    snoRepository.hasPendingSnoApplication(
                                        excludingSnoId = sno.id,
                                    ),
                            ),
                    )
                },
                onFailure = { error ->
                    SnoMembershipResult.Failure(error.message ?: "Ошибка при выходе")
                },
            )
    }

class SubscribeToSnoUseCase
    @Inject
    constructor(
        private val snoRepository: SnoRepository,
    ) {
        suspend operator fun invoke(snoId: String): SnoSubscriptionResult =
            snoRepository.subscribeToSno(snoId).fold(
                onSuccess = {
                    val relationSnapshot = snoRepository.getSnoRelationSnapshot(snoId)
                    SnoSubscriptionResult.Success(
                        relationSnapshot = relationSnapshot,
                        relationState =
                            relationSnapshot.toRelationState(
                                hasApprovedMembershipElsewhere =
                                    snoRepository.hasApprovedSnoMembership(
                                        excludingSnoId = snoId,
                                    ),
                                hasPendingApplicationElsewhere =
                                    snoRepository.hasPendingSnoApplication(
                                        excludingSnoId = snoId,
                                    ),
                            ),
                    )
                },
                onFailure = { error ->
                    SnoSubscriptionResult.Failure(error.message ?: "Ошибка подписки")
                },
            )
    }

class UnsubscribeFromSnoUseCase
    @Inject
    constructor(
        private val snoRepository: SnoRepository,
    ) {
        suspend operator fun invoke(snoId: String): SnoSubscriptionResult =
            snoRepository.unsubscribeFromSno(snoId).fold(
                onSuccess = {
                    val relationSnapshot = snoRepository.getSnoRelationSnapshot(snoId)
                    SnoSubscriptionResult.Success(
                        relationSnapshot = relationSnapshot,
                        relationState =
                            relationSnapshot.toRelationState(
                                hasApprovedMembershipElsewhere =
                                    snoRepository.hasApprovedSnoMembership(
                                        excludingSnoId = snoId,
                                    ),
                                hasPendingApplicationElsewhere =
                                    snoRepository.hasPendingSnoApplication(
                                        excludingSnoId = snoId,
                                    ),
                            ),
                    )
                },
                onFailure = { error ->
                    SnoSubscriptionResult.Failure(error.message ?: "Ошибка отписки")
                },
            )
    }
