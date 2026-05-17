package ru.yasno.api.repository

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SnoMembershipRulesTest {

    @Test
    fun normalizeMembershipStatus_uppercasesLegacyValues() {
        assertEquals(MEMBERSHIP_STATUS_PENDING, normalizeMembershipStatus("pending"))
        assertEquals(MEMBERSHIP_STATUS_APPROVED, normalizeMembershipStatus(" Approved "))
        assertEquals(MEMBERSHIP_STATUS_REJECTED, normalizeMembershipStatus("rejected"))
    }

    @Test
    fun requireValidMembershipStatus_rejectsUnknownValues() {
        assertEquals(MEMBERSHIP_STATUS_PENDING, requireValidMembershipStatus("pending"))
        assertFailsWith<IllegalArgumentException> {
            requireValidMembershipStatus("archived")
        }
    }

    @Test
    fun isActiveMembershipStatus_isTrueOnlyForPendingAndApproved() {
        assertTrue(isActiveMembershipStatus("pending"))
        assertTrue(isActiveMembershipStatus("APPROVED"))
        assertFalse(isActiveMembershipStatus("REJECTED"))
    }

    @Test
    fun normalizeSnoRole_mapsLegacyPositionsToApiRoles() {
        assertEquals(SNO_ROLE_OWNER, normalizeSnoRole("member", isOwner = true))
        assertEquals(SNO_ROLE_ADMIN, normalizeSnoRole("admin"))
        assertEquals(SNO_ROLE_ADMIN, normalizeSnoRole("deputy"))
        assertEquals(SNO_ROLE_ADMIN, normalizeSnoRole("secretary"))
        assertEquals(SNO_ROLE_MEMBER, normalizeSnoRole("member"))
    }

    @Test
    fun requireMutableSnoRole_acceptsOnlyAdminAndMember() {
        assertEquals(MEMBERSHIP_POSITION_ADMIN, requireMutableSnoRole("ADMIN"))
        assertEquals(MEMBERSHIP_POSITION_MEMBER, requireMutableSnoRole("member"))
        assertFailsWith<IllegalArgumentException> {
            requireMutableSnoRole("OWNER")
        }
    }
}
