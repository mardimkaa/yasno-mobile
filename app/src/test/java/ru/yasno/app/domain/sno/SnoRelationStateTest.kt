package ru.yasno.app.domain.sno

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SnoRelationStateTest {
    @Test
    fun pendingMembershipWithSubscription_mapsToPendingSubscriberState() {
        val snapshot =
            SnoRelationSnapshot(
                snoId = "sno-1",
                membershipStatus = SnoMembershipStatus.PENDING,
                role = SnoRole.MEMBER,
                isSubscribed = true,
            )

        val state =
            snapshot.toRelationState(
                hasApprovedMembershipElsewhere = false,
                hasPendingApplicationElsewhere = false,
            )

        assertThat(state).isEqualTo(SnoRelationState.PENDING_AND_SUBSCRIBER)
    }

    @Test
    fun unrelatedUserWithApprovedMembershipElsewhere_isBlockedFromNewApplication() {
        val snapshot = SnoRelationSnapshot(snoId = "sno-2")

        val state =
            snapshot.toRelationState(
                hasApprovedMembershipElsewhere = true,
                hasPendingApplicationElsewhere = false,
            )

        assertThat(state).isEqualTo(SnoRelationState.BLOCKED_BY_OTHER_MEMBERSHIP)
    }

    @Test
    fun approvedLeader_mapsToOwnerState() {
        val snapshot =
            SnoRelationSnapshot(
                snoId = "sno-1",
                membershipStatus = SnoMembershipStatus.APPROVED,
                role = SnoRole.LEADER,
            )

        val state =
            snapshot.toRelationState(
                hasApprovedMembershipElsewhere = false,
                hasPendingApplicationElsewhere = false,
            )

        assertThat(state).isEqualTo(SnoRelationState.OWNER)
    }
}
