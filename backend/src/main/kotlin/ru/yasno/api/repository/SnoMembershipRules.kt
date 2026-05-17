package ru.yasno.api.repository

internal const val MEMBERSHIP_STATUS_PENDING = "PENDING"
internal const val MEMBERSHIP_STATUS_APPROVED = "APPROVED"
internal const val MEMBERSHIP_STATUS_REJECTED = "REJECTED"
internal const val MEMBERSHIP_POSITION_MEMBER = "member"
internal const val MEMBERSHIP_POSITION_ADMIN = "admin"
internal const val SNO_ROLE_OWNER = "OWNER"
internal const val SNO_ROLE_ADMIN = "ADMIN"
internal const val SNO_ROLE_MEMBER = "MEMBER"

internal val ALLOWED_MEMBERSHIP_STATUSES = setOf(
    MEMBERSHIP_STATUS_PENDING,
    MEMBERSHIP_STATUS_APPROVED,
    MEMBERSHIP_STATUS_REJECTED,
)

internal val ACTIVE_MEMBERSHIP_STATUSES = setOf(
    MEMBERSHIP_STATUS_PENDING,
    MEMBERSHIP_STATUS_APPROVED,
)

private val ALLOWED_MEMBERSHIP_POSITIONS = setOf(
    MEMBERSHIP_POSITION_MEMBER,
    MEMBERSHIP_POSITION_ADMIN,
    "chairman",
    "deputy",
    "secretary",
    "leader",
)

internal fun normalizeMembershipStatus(rawStatus: String): String =
    rawStatus.trim().uppercase()

internal fun requireValidMembershipStatus(rawStatus: String): String {
    val normalized = normalizeMembershipStatus(rawStatus)
    require(normalized in ALLOWED_MEMBERSHIP_STATUSES) { "Invalid status" }
    return normalized
}

internal fun isActiveMembershipStatus(rawStatus: String): Boolean =
    normalizeMembershipStatus(rawStatus) in ACTIVE_MEMBERSHIP_STATUSES

internal fun requireValidMembershipPosition(rawPosition: String): String {
    val normalized = rawPosition.trim().lowercase()
    require(normalized in ALLOWED_MEMBERSHIP_POSITIONS) { "Invalid role" }
    return when (normalized) {
        "leader", "chairman", "deputy", "secretary" -> MEMBERSHIP_POSITION_ADMIN
        else -> normalized
    }
}

internal fun normalizeSnoRole(position: String, isOwner: Boolean = false): String =
    when {
        isOwner -> SNO_ROLE_OWNER
        position.trim().lowercase() in setOf("leader", "chairman", "admin", "deputy", "secretary") -> SNO_ROLE_ADMIN
        else -> SNO_ROLE_MEMBER
    }

internal fun requireMutableSnoRole(rawRole: String): String =
    when (rawRole.trim().uppercase()) {
        SNO_ROLE_ADMIN -> MEMBERSHIP_POSITION_ADMIN
        SNO_ROLE_MEMBER -> MEMBERSHIP_POSITION_MEMBER
        else -> throw IllegalArgumentException("Invalid role")
    }
