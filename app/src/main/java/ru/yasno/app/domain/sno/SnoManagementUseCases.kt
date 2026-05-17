package ru.yasno.app.domain.sno

import javax.inject.Inject

class LoadSnoMembershipsUseCase
    @Inject
    constructor(
        private val snoRepository: SnoRepository,
    ) {
        suspend operator fun invoke(snoId: String): Result<List<SnoMembershipRosterEntry>> = snoRepository.getSnoMemberships(snoId)
    }

class UpdateSnoMembershipStatusUseCase
    @Inject
    constructor(
        private val snoRepository: SnoRepository,
    ) {
        suspend operator fun invoke(
            membershipId: String,
            status: SnoMembershipStatus,
        ): Result<Unit> = snoRepository.updateSnoMembershipStatus(membershipId, status)
    }

class UpdateSnoMemberRoleUseCase
    @Inject
    constructor(
        private val snoRepository: SnoRepository,
    ) {
        suspend operator fun invoke(
            membershipId: String,
            role: SnoRole,
        ): Result<Unit> = snoRepository.updateSnoMemberRole(membershipId, role)
    }

class RemoveSnoMemberUseCase
    @Inject
    constructor(
        private val snoRepository: SnoRepository,
    ) {
        suspend operator fun invoke(membershipId: String): Result<Unit> = snoRepository.removeSnoMember(membershipId)
    }

class TransferSnoOwnershipUseCase
    @Inject
    constructor(
        private val snoRepository: SnoRepository,
    ) {
        suspend operator fun invoke(
            snoId: String,
            targetUserId: String,
        ): Result<Sno> = snoRepository.transferSnoOwnership(snoId, targetUserId)
    }
