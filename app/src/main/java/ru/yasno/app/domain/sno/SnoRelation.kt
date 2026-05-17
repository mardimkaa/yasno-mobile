package ru.yasno.app.domain.sno

enum class SnoMembershipStatus {
    PENDING,
    APPROVED,
    REJECTED,
}

data class SnoRelationSnapshot(
    val snoId: String,
    val membershipStatus: SnoMembershipStatus? = null,
    val role: SnoRole? = null,
    val isSubscribed: Boolean = false,
)

enum class SnoRelationState {
    NONE,
    SUBSCRIBER,
    PENDING,
    PENDING_AND_SUBSCRIBER,
    MEMBER,
    ADMIN,
    OWNER,
    BLOCKED_BY_OTHER_MEMBERSHIP,
    BLOCKED_BY_OTHER_APPLICATION,
}

fun SnoRelationSnapshot.toRelationState(
    hasApprovedMembershipElsewhere: Boolean,
    hasPendingApplicationElsewhere: Boolean,
): SnoRelationState {
    if (membershipStatus == SnoMembershipStatus.APPROVED) {
        return when (role) {
            SnoRole.LEADER -> SnoRelationState.OWNER
            SnoRole.ADMIN -> SnoRelationState.ADMIN
            else -> SnoRelationState.MEMBER
        }
    }

    if (membershipStatus == SnoMembershipStatus.PENDING) {
        return if (isSubscribed) {
            SnoRelationState.PENDING_AND_SUBSCRIBER
        } else {
            SnoRelationState.PENDING
        }
    }

    if (hasApprovedMembershipElsewhere) {
        return SnoRelationState.BLOCKED_BY_OTHER_MEMBERSHIP
    }

    if (hasPendingApplicationElsewhere) {
        return SnoRelationState.BLOCKED_BY_OTHER_APPLICATION
    }

    return if (isSubscribed) {
        SnoRelationState.SUBSCRIBER
    } else {
        SnoRelationState.NONE
    }
}
