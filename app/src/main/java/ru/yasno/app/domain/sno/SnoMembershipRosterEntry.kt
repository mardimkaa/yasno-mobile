package ru.yasno.app.domain.sno

data class SnoMembershipRosterEntry(
    val membershipId: String?,
    val snoId: String,
    val userId: String,
    val email: String,
    val firstName: String,
    val lastName: String,
    val middleName: String,
    val avatarUrl: String = "",
    val status: SnoMembershipStatus,
    val role: SnoRole,
    val isOwner: Boolean,
    val createdAt: String,
) {
    val displayName: String
        get() =
            listOf(lastName, firstName, middleName)
                .filter { it.isNotBlank() }
                .joinToString(" ")
                .ifBlank { email }
}
