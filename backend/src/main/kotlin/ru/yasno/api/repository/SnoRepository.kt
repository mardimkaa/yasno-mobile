package ru.yasno.api.repository

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.neq
import org.jetbrains.exposed.sql.transactions.transaction
import org.slf4j.LoggerFactory
import ru.yasno.api.model.*
import java.time.Instant
import java.util.*

sealed interface SnoMembershipRequestResult {
    data object Created : SnoMembershipRequestResult
    data object SnoNotFound : SnoMembershipRequestResult
    data object BlockedByActiveRelation : SnoMembershipRequestResult
}

interface SnoMembershipRequestDataSource {
    fun requestMembership(
        snoId: String,
        userId: String,
    ): SnoMembershipRequestResult
}

object SnoRepository : SnoMembershipRequestDataSource {
    private val logger = LoggerFactory.getLogger(SnoRepository::class.java)

    private val snoTagListSerializer = ListSerializer(String.serializer())

    fun findAll(viewerUserId: String? = null): List<SnoDto> = transaction {
        // Per-row defensive handling. A row may fail to project for two reasons:
        //   1. Data quality — e.g., a deleted referenced user or malformed JSON
        //      in social_links / tags that slipped past the try/catch in toSnoDto.
        //   2. Schema drift — a deployed DB missing a column that Tables.kt expects.
        //      In this case Snos.selectAll() itself may fail; this defensive `mapNotNull`
        //      only helps when the failure is row-scoped, not query-scoped, but in either
        //      case it logs WHICH row tripped, which is the missing diagnostic that
        //      otherwise leaves /api/v1/sno returning a bare 500.
        Snos.selectAll()
            .orderBy(Snos.fullName, SortOrder.ASC)
            .mapNotNull { row ->
                val snoId = runCatching { row[Snos.id] }.getOrNull() ?: "<unknown>"
                runCatching { row.toSnoDto(viewerUserId) }
                    .onFailure { error ->
                        logger.warn(
                            "Skipping SNO row in /api/v1/sno because projection failed (snoId={}): {}",
                            snoId,
                            error.message,
                            error,
                        )
                    }
                    .getOrNull()
            }
    }

    fun findById(id: String, viewerUserId: String? = null): SnoDto? = transaction {
        Snos.selectAll().where { Snos.id eq id }
            .singleOrNull()
            ?.toSnoDto(viewerUserId)
    }

    fun existsByFullName(name: String): Boolean = transaction {
        Snos.selectAll()
            .where { Snos.fullName.lowerCase() eq name.lowercase() }
            .count() > 0
    }

    fun hasBlockingSnoRelation(
        userId: String,
        excludingMembershipId: String? = null,
    ): Boolean = transaction {
        hasBlockingSnoRelationInternal(
            userId = userId,
            excludingMembershipId = excludingMembershipId,
        )
    }

    private fun hasBlockingSnoRelationInternal(
        userId: String,
        excludingMembershipId: String? = null,
    ): Boolean {
        val ownsSno = Snos.selectAll()
            .where { Snos.headId eq userId }
            .count() > 0
        if (ownsSno) return true

        return SnoMembers.selectAll()
            .where {
                val baseCondition = (SnoMembers.userId eq userId) and activeMembershipStatusOp()
                excludingMembershipId?.let { membershipId ->
                    baseCondition and (SnoMembers.id neq membershipId)
                } ?: baseCondition
            }
            .count() > 0
    }

    fun create(request: CreateSnoRequest, headId: String): SnoDto = transaction {
        val id = UUID.randomUUID().toString()
        val now = Instant.now()
        val category = request.category?.trim()?.takeIf { it.isNotBlank() }
        val tags = normalizeSnoTags(request.tags)
        val profileImageUrl = normalizeOptionalUploadedImageReference(request.profileImageUrl)
        profileImageUrl?.let { UploadedImageRepository.requireKnownCanonicalPath(it) }

        Snos.insert {
            it[Snos.id] = id
            it[fullName] = request.fullName
            it[description] = request.description
            it[universityId] = request.universityId
            it[Snos.headId] = headId
            it[Snos.category] = category
            it[Snos.tags] = Json.encodeToString(snoTagListSerializer, tags)
            profileImageUrl?.let { url -> it[Snos.profileImageUrl] = url }
            it[createdAt] = now
        }

        Users.update({ Users.id eq headId }) {
            it[Users.universityId] = request.universityId
            it[updatedAt] = now
        }

        findById(id)!!
    }

    fun update(id: String, actorUserId: String, request: UpdateSnoRequest): SnoDto? = transaction {
        val current = Snos.selectAll().where { Snos.id eq id }.singleOrNull() ?: return@transaction null
        if (!canManageSnoContent(actorUserId, id)) {
            throw ru.yasno.api.plugins.AuthorizationException()
        }
        val before = mapOf(
            "description" to current[Snos.description].orEmpty(),
            "profile_image_url" to current[Snos.profileImageUrl].orEmpty(),
            "social_links" to current[Snos.socialLinks],
        )
        val profileImageUrl = normalizeOptionalUploadedImageReference(request.profileImageUrl)
        profileImageUrl?.let { UploadedImageRepository.requireKnownCanonicalPath(it) }
        val now = Instant.now()
        Snos.update({ Snos.id eq id }) {
            request.description?.let { value ->
                it[description] = value.trim().takeIf { text -> text.isNotBlank() }
            }
            if (request.profileImageUrl != null) {
                it[Snos.profileImageUrl] = profileImageUrl
            }
            request.socialLinks?.let { links ->
                it[socialLinks] = Json.encodeToString(ListSerializer(SocialLinkDto.serializer()), normalizeSocialLinks(links))
            }
            it[updatedAt] = now
        }
        val updated = Snos.selectAll().where { Snos.id eq id }.single()
        AuditRepository.append(
            actorUserId,
            "SNO_UPDATED",
            "SNO",
            id,
            before = before,
            after = mapOf(
                "description" to updated[Snos.description].orEmpty(),
                "profile_image_url" to updated[Snos.profileImageUrl].orEmpty(),
                "social_links" to updated[Snos.socialLinks],
            ),
        )
        updated.toSnoDto()
    }

    override fun requestMembership(
        snoId: String,
        userId: String,
    ): SnoMembershipRequestResult = transaction {
        val sno = Snos.selectAll()
            .where { Snos.id eq snoId }
            .singleOrNull()
            ?: return@transaction SnoMembershipRequestResult.SnoNotFound

        if (hasBlockingSnoRelationInternal(userId = userId)) {
            return@transaction SnoMembershipRequestResult.BlockedByActiveRelation
        }

        val existing = SnoMembers.selectAll()
            .where { (SnoMembers.snoId eq snoId) and (SnoMembers.userId eq userId) }
            .singleOrNull()

        if (existing != null) {
            val existingStatus = normalizeMembershipStatus(existing[SnoMembers.status])
            if (existingStatus != MEMBERSHIP_STATUS_REJECTED) {
                return@transaction SnoMembershipRequestResult.BlockedByActiveRelation
            }

            val updated = SnoMembers.update({ SnoMembers.id eq existing[SnoMembers.id] }) {
                it[SnoMembers.status] = MEMBERSHIP_STATUS_PENDING
                it[SnoMembers.createdAt] = Instant.now()
            } > 0
            if (updated) {
                notifySnoManagersAboutMembershipRequest(snoId, userId, existing[SnoMembers.id], sno[Snos.fullName])
            }
            return@transaction if (updated) {
                SnoMembershipRequestResult.Created
            } else {
                SnoMembershipRequestResult.BlockedByActiveRelation
            }
        }

        val membershipId = UUID.randomUUID().toString()
        SnoMembers.insert {
            it[id] = membershipId
            it[SnoMembers.snoId] = snoId
            it[SnoMembers.userId] = userId
            it[SnoMembers.status] = MEMBERSHIP_STATUS_PENDING
            it[createdAt] = Instant.now()
        }
        notifySnoManagersAboutMembershipRequest(snoId, userId, membershipId, sno[Snos.fullName])
        SnoMembershipRequestResult.Created
    }

    fun subscribe(snoId: String, userId: String): Boolean = transaction {
        Snos.selectAll().where { Snos.id eq snoId }.singleOrNull() ?: return@transaction false
        if (isApprovedSnoParticipant(userId, snoId)) {
            return@transaction false
        }
        val existing = SnoSubscriptions.selectAll()
            .where { (SnoSubscriptions.snoId eq snoId) and (SnoSubscriptions.userId eq userId) }
            .singleOrNull()
        if (existing != null) return@transaction true

        SnoSubscriptions.insert {
            it[id] = UUID.randomUUID().toString()
            it[SnoSubscriptions.snoId] = snoId
            it[SnoSubscriptions.userId] = userId
            it[createdAt] = Instant.now()
        }
        true
    }

    fun unsubscribe(snoId: String, userId: String): Boolean = transaction {
        SnoSubscriptions.deleteWhere {
            (SnoSubscriptions.snoId eq snoId) and (SnoSubscriptions.userId eq userId)
        } > 0
    }

    fun updateMembershipStatus(membershipId: String, status: String): Boolean = transaction {
        val normalizedStatus = requireValidMembershipStatus(status)
        SnoMembers.update({ SnoMembers.id eq membershipId }) {
            it[SnoMembers.status] = normalizedStatus
        } > 0
    }

    fun updateMembershipPosition(membershipId: String, position: String): Boolean = transaction {
        val normalizedPosition = requireValidMembershipPosition(position)
        SnoMembers.update({ SnoMembers.id eq membershipId }) {
            it[SnoMembers.position] = normalizedPosition
        } > 0
    }

    fun deleteMembershipById(membershipId: String): Boolean = transaction {
        SnoMembers.deleteWhere { SnoMembers.id eq membershipId } > 0
    }

    fun deleteMembershipByUserAndSno(snoId: String, userId: String): Boolean = transaction {
        SnoMembers.deleteWhere {
            (SnoMembers.snoId eq snoId) and (SnoMembers.userId eq userId)
        } > 0
    }

    fun findMembershipById(membershipId: String): SnoMembershipDto? = transaction {
        SnoMembers.selectAll()
            .where { SnoMembers.id eq membershipId }
            .singleOrNull()
            ?.toMembershipDto()
    }

    fun findMembershipByUserAndSno(snoId: String, userId: String): SnoMembershipDto? = transaction {
        SnoMembers.selectAll()
            .where { (SnoMembers.snoId eq snoId) and (SnoMembers.userId eq userId) }
            .singleOrNull()
            ?.toMembershipDto()
    }

    fun transferOwnership(
        snoId: String,
        oldOwnerUserId: String,
        newOwnerUserId: String,
    ): SnoDto? = transaction {
        val sno = Snos.selectAll()
            .where { (Snos.id eq snoId) and (Snos.headId eq oldOwnerUserId) }
            .singleOrNull()
            ?: return@transaction null

        val targetMembership = SnoMembers.selectAll()
            .where {
                (SnoMembers.snoId eq snoId) and
                    (SnoMembers.userId eq newOwnerUserId) and
                    membershipStatusEquals(MEMBERSHIP_STATUS_APPROVED)
            }
            .singleOrNull()
            ?: return@transaction null

        Snos.update({ Snos.id eq snoId }) {
            it[headId] = targetMembership[SnoMembers.userId]
            it[updatedAt] = Instant.now()
        }

        SnoMembers.deleteWhere {
            (SnoMembers.snoId eq snoId) and (SnoMembers.userId eq newOwnerUserId)
        }

        val oldOwnerMembership = SnoMembers.selectAll()
            .where { (SnoMembers.snoId eq snoId) and (SnoMembers.userId eq sno[Snos.headId]) }
            .singleOrNull()

        if (oldOwnerMembership == null) {
            SnoMembers.insert {
                it[id] = UUID.randomUUID().toString()
                it[SnoMembers.snoId] = snoId
                it[SnoMembers.userId] = sno[Snos.headId]
                it[position] = MEMBERSHIP_POSITION_ADMIN
                it[status] = MEMBERSHIP_STATUS_APPROVED
                it[createdAt] = Instant.now()
            }
        } else {
            SnoMembers.update({ SnoMembers.id eq oldOwnerMembership[SnoMembers.id] }) {
                it[position] = MEMBERSHIP_POSITION_ADMIN
                it[status] = MEMBERSHIP_STATUS_APPROVED
            }
        }

        AuditRepository.append(
            oldOwnerUserId,
            "SNO_OWNERSHIP_TRANSFERRED",
            "SNO",
            snoId,
            before = mapOf("owner_user_id" to oldOwnerUserId),
            after = mapOf("owner_user_id" to newOwnerUserId),
        )

        findById(snoId)
    }

    fun updateMemberRoleByUser(snoId: String, actorUserId: String, targetUserId: String, role: String): Boolean = transaction {
        val sno = Snos.selectAll().where { Snos.id eq snoId }.singleOrNull() ?: return@transaction false
        if (sno[Snos.headId] != actorUserId) {
            throw ru.yasno.api.plugins.AuthorizationException()
        }
        if (targetUserId == sno[Snos.headId]) {
            throw ru.yasno.api.plugins.ConflictException("Owner role cannot be changed")
        }
        val targetPosition = requireMutableSnoRole(role)
        val membership = SnoMembers.selectAll()
            .where {
                (SnoMembers.snoId eq snoId) and
                    (SnoMembers.userId eq targetUserId) and
                    membershipStatusEquals(MEMBERSHIP_STATUS_APPROVED)
            }
            .singleOrNull()
            ?: return@transaction false
        SnoMembers.update({ SnoMembers.id eq membership[SnoMembers.id] }) {
            it[position] = targetPosition
        }
        AuditRepository.append(
            actorUserId,
            "SNO_MEMBER_ROLE_UPDATED",
            "SNO",
            snoId,
            before = mapOf("user_id" to targetUserId, "role" to normalizeSnoRole(membership[SnoMembers.position])),
            after = mapOf("user_id" to targetUserId, "role" to normalizeSnoRole(targetPosition)),
        )
        true
    }

    fun updateMembershipStatusByUser(
        snoId: String,
        actorUserId: String,
        targetUserId: String,
        status: String,
    ): Boolean = transaction {
        val normalizedStatus = requireValidMembershipStatus(status)
        ensureCanManageMembers(actorUserId, snoId, targetUserId, allowAdminForMember = true)
        val membership = SnoMembers.selectAll()
            .where { (SnoMembers.snoId eq snoId) and (SnoMembers.userId eq targetUserId) }
            .singleOrNull()
            ?: return@transaction false
        SnoMembers.update({ SnoMembers.id eq membership[SnoMembers.id] }) {
            it[SnoMembers.status] = normalizedStatus
        }
        AuditRepository.append(
            actorUserId,
            "SNO_MEMBER_STATUS_UPDATED",
            "SNO",
            snoId,
            before = mapOf("user_id" to targetUserId, "status" to normalizeMembershipStatus(membership[SnoMembers.status])),
            after = mapOf("user_id" to targetUserId, "status" to normalizedStatus),
        )
        true
    }

    fun removeMemberByUser(snoId: String, actorUserId: String, targetUserId: String): Boolean = transaction {
        ensureCanManageMembers(actorUserId, snoId, targetUserId, allowAdminForMember = true)
        val deleted = SnoMembers.deleteWhere {
            (SnoMembers.snoId eq snoId) and (SnoMembers.userId eq targetUserId)
        } > 0
        if (deleted) {
            AuditRepository.append(
                actorUserId,
                "SNO_MEMBER_REMOVED",
                "SNO",
                snoId,
                metadata = mapOf("user_id" to targetUserId),
            )
        }
        deleted
    }

    fun findMembershipsByUser(userId: String): List<SnoMembershipDto> = transaction {
        val ownedSnos = Snos.selectAll()
            .where { Snos.headId eq userId }
            .map { it.toOwnerMembershipDto() }
        val ownedSnoIds = ownedSnos.map { it.snoId }.toSet()

        val persistedMemberships = SnoMembers.selectAll()
            .where { SnoMembers.userId eq userId }
            .orderBy(SnoMembers.createdAt, SortOrder.DESC)
            .map { it.toMembershipDto() }
            .filterNot { it.snoId in ownedSnoIds }

        (ownedSnos + persistedMemberships)
            .sortedByDescending { it.createdAt }
    }

    fun findMembershipsBySno(
        snoId: String,
        status: String? = null,
    ): List<SnoMembershipRosterEntryDto> = transaction {
        val normalizedStatus = status?.let(::requireValidMembershipStatus)
        val sno = Snos.selectAll()
            .where { Snos.id eq snoId }
            .singleOrNull()
            ?: return@transaction emptyList()

        val ownerEntry = if (normalizedStatus == null || normalizedStatus == MEMBERSHIP_STATUS_APPROVED) {
            Users.selectAll()
                .where { Users.id eq sno[Snos.headId] }
                .singleOrNull()
                ?.let { owner ->
                    listOf(
                        SnoMembershipRosterEntryDto(
                            snoId = snoId,
                            userId = owner[Users.id],
                            email = owner[Users.email],
                            firstName = owner[Users.firstName],
                            lastName = owner[Users.lastName],
                            middleName = owner[Users.middleName],
                            profileImageUrl = owner[Users.profileImageUrl],
                            status = MEMBERSHIP_STATUS_APPROVED,
                            position = "leader",
                            role = SNO_ROLE_OWNER,
                            isOwner = true,
                            createdAt = sno[Snos.createdAt].toString(),
                        ),
                    )
                }
                .orEmpty()
        } else {
            emptyList()
        }

        val dbEntries = (SnoMembers innerJoin Users)
            .selectAll()
            .where {
                val baseCondition = (SnoMembers.snoId eq snoId)
                val filteredByStatus = normalizedStatus?.let { normalized ->
                    baseCondition and membershipStatusEquals(normalized)
                } ?: baseCondition
                filteredByStatus and (SnoMembers.userId neq sno[Snos.headId])
            }
            .orderBy(SnoMembers.createdAt, SortOrder.DESC)
            .map { it.toRosterEntryDto() }

        ownerEntry + dbEntries
    }

    fun findPublicMembersBySno(snoId: String): List<PublicSnoMemberDto> = transaction {
        val sno = Snos.selectAll()
            .where { Snos.id eq snoId }
            .singleOrNull()
            ?: return@transaction emptyList()

        val owner = Users.selectAll()
            .where { Users.id eq sno[Snos.headId] }
            .singleOrNull()
            ?.let { row ->
                PublicSnoMemberDto(
                    userId = row[Users.id],
                    firstName = row[Users.firstName],
                    lastName = row[Users.lastName],
                    middleName = row[Users.middleName],
                    profileImageUrl = row[Users.profileImageUrl],
                    role = SNO_ROLE_OWNER,
                    isOwner = true,
                    createdAt = sno[Snos.createdAt].toString(),
                )
            }

        val members = (SnoMembers innerJoin Users)
            .selectAll()
            .where {
                (SnoMembers.snoId eq snoId) and
                    membershipStatusEquals(MEMBERSHIP_STATUS_APPROVED) and
                    (SnoMembers.userId neq sno[Snos.headId])
            }
            .orderBy(SnoMembers.createdAt, SortOrder.ASC)
            .map { row ->
                val role = normalizeSnoRole(row[SnoMembers.position])
                PublicSnoMemberDto(
                    userId = row[Users.id],
                    firstName = row[Users.firstName],
                    lastName = row[Users.lastName],
                    middleName = row[Users.middleName],
                    profileImageUrl = row[Users.profileImageUrl],
                    role = role.takeIf { it != SNO_ROLE_MEMBER },
                    isOwner = false,
                    createdAt = row[SnoMembers.createdAt].toString(),
                )
            }

        listOfNotNull(owner) + members
    }

    fun findSubscribersBySno(snoId: String): List<SnoSubscriberDto> = transaction {
        val sno = Snos.selectAll().where { Snos.id eq snoId }.singleOrNull() ?: return@transaction emptyList()
        (SnoSubscriptions innerJoin Users)
            .selectAll()
            .where {
                (SnoSubscriptions.snoId eq snoId) and
                    (SnoSubscriptions.userId neq sno[Snos.headId]) and
                    (Users.isActive eq true)
            }
            .orderBy(SnoSubscriptions.createdAt, SortOrder.DESC)
            .mapNotNull { row ->
                if (isApprovedSnoParticipant(row[Users.id], snoId)) {
                    null
                } else {
                    SnoSubscriberDto(
                        userId = row[Users.id],
                        firstName = row[Users.firstName],
                        lastName = row[Users.lastName],
                        middleName = row[Users.middleName],
                        profileImageUrl = row[Users.profileImageUrl],
                        createdAt = row[SnoSubscriptions.createdAt].toString(),
                    )
                }
            }
    }

    fun findSubscriptionsByUser(userId: String): List<SnoDto> = transaction {
        (SnoSubscriptions innerJoin Snos)
            .selectAll()
            .where { SnoSubscriptions.userId eq userId }
            .orderBy(SnoSubscriptions.createdAt, SortOrder.DESC)
            .mapNotNull { row ->
                if (isApprovedSnoParticipant(userId, row[Snos.id])) {
                    null
                } else {
                    row.toSnoDto(userId)
                }
            }
    }

    fun canManageSnoContent(userId: String, snoId: String): Boolean = transaction {
        val sno = Snos.selectAll()
            .where { Snos.id eq snoId }
            .singleOrNull()
            ?: return@transaction false

        if (sno[Snos.headId] == userId) {
            return@transaction true
        }

        SnoMembers.selectAll()
            .where {
                (SnoMembers.snoId eq snoId) and
                    (SnoMembers.userId eq userId) and
                    membershipStatusEquals(MEMBERSHIP_STATUS_APPROVED)
            }
            .singleOrNull()
            ?.let { membership ->
                membership[SnoMembers.position].lowercase() in contentManagerPositions
            }
            ?: false
    }

    fun canManageSnoMembers(userId: String, snoId: String): Boolean = canManageSnoContent(userId, snoId)

    fun managerUserIds(snoId: String): Set<String> = transaction {
        val sno = Snos.selectAll()
            .where { Snos.id eq snoId }
            .singleOrNull()
            ?: return@transaction emptySet()
        val admins = SnoMembers.selectAll()
            .where {
                (SnoMembers.snoId eq snoId) and
                    membershipStatusEquals(MEMBERSHIP_STATUS_APPROVED)
            }
            .filter { normalizeSnoRole(it[SnoMembers.position]) == SNO_ROLE_ADMIN }
            .map { it[SnoMembers.userId] }
        (admins + sno[Snos.headId]).toSet()
    }

    fun isApprovedSnoParticipant(userId: String, snoId: String): Boolean = transaction {
        val sno = Snos.selectAll()
            .where { Snos.id eq snoId }
            .singleOrNull()
            ?: return@transaction false

        if (sno[Snos.headId] == userId) {
            return@transaction true
        }

        SnoMembers.selectAll()
            .where {
                (SnoMembers.snoId eq snoId) and
                    (SnoMembers.userId eq userId) and
                    membershipStatusEquals(MEMBERSHIP_STATUS_APPROVED)
            }
            .count() > 0
    }

    fun findUpcomingEvents(snoId: String, viewerUserId: String, limit: Int): List<EventDto> = transaction {
        val now = Instant.now()
        Events.selectAll()
            .where {
                (Events.snoId eq snoId) and
                    (Events.approvalStatus eq "APPROVED") and
                    (Events.visibility eq "VISIBLE") and
                    (Events.endDateTime greaterEq now)
            }
            .orderBy(Events.startDateTime, SortOrder.ASC)
            .limit(limit.coerceIn(1, 20))
            .map { it.toEventDto(viewerUserId) }
    }

    fun cabinetSummary(snoId: String, viewerUserId: String): SnoCabinetSummaryDto = transaction {
        if (!canManageSnoContent(viewerUserId, snoId)) {
            throw ru.yasno.api.plugins.AuthorizationException()
        }
        val weekAgo = Instant.now().minusSeconds(7 * 24 * 60 * 60)
        val membersCount = findMembershipsBySno(snoId, MEMBERSHIP_STATUS_APPROVED).size
        val pendingCount = SnoMembers.selectAll()
            .where { (SnoMembers.snoId eq snoId) and membershipStatusEquals(MEMBERSHIP_STATUS_PENDING) }
            .count()
            .toInt()
        val upcomingEvents = findUpcomingEvents(snoId, viewerUserId, 3)
        val upcomingCount = Events.selectAll()
            .where {
                (Events.snoId eq snoId) and
                    (Events.approvalStatus eq "APPROVED") and
                    (Events.visibility eq "VISIBLE") and
                    (Events.endDateTime greaterEq Instant.now())
            }
            .count()
            .toInt()
        val postsWeekCount = Posts.selectAll()
            .where {
                (Posts.snoId eq snoId) and
                    (Posts.visibility eq "VISIBLE") and
                    (Posts.createdAt greaterEq weekAgo)
            }
            .count()
            .toInt()
        val latestPosts = PostRepository.findBySno(snoId, viewerUserId, limit = 3)
        SnoCabinetSummaryDto(
            membersCount = membersCount,
            pendingCount = pendingCount,
            upcomingEventsCount = upcomingCount,
            postsWeekCount = postsWeekCount,
            latestPosts = latestPosts,
            upcomingEvents = upcomingEvents,
        )
    }

    fun findAuditEntries(snoId: String, viewerUserId: String, cursor: String?, limit: Int): CursorPageDto<AuditEntryDto> =
        transaction {
            if (!canManageSnoContent(viewerUserId, snoId)) {
                throw ru.yasno.api.plugins.AuthorizationException()
            }
            AuditRepository.findForSno(snoId, cursor, limit)
        }

    private fun ResultRow.toSnoDto(viewerUserId: String? = null): SnoDto {
        val snoId = this[Snos.id]
        val headId = this[Snos.headId]
        val universityId = this[Snos.universityId]
        val linksJson = this[Snos.socialLinks]
        val links = try {
            Json.decodeFromString(
                ListSerializer(SocialLinkDto.serializer()),
                linksJson,
            )
        } catch (_: Exception) {
            emptyList<SocialLinkDto>()
        }
        val tags = try {
            Json.decodeFromString(snoTagListSerializer, this[Snos.tags])
        } catch (_: Exception) {
            emptyList()
        }

        val approvedMemberCount = SnoMembers.selectAll()
            .where {
                (SnoMembers.snoId eq snoId) and
                    (SnoMembers.userId neq headId) and
                    membershipStatusEquals(MEMBERSHIP_STATUS_APPROVED)
            }
            .count().toInt()
        val memberCount = approvedMemberCount + 1

        val eventCount = Events.selectAll()
            .where {
                (Events.snoId eq snoId) and
                    (Events.approvalStatus eq "APPROVED") and
                    (Events.visibility eq "VISIBLE") and
                    Events.deletedAt.isNull()
            }
            .count().toInt()
        logger.debug(
            "SNO event_count source=events_visible_approved snoId={} eventCount={}",
            snoId,
            eventCount,
        )

        val subscribersCount = findSubscribersBySno(snoId).size
        val viewerIsSubscribed = viewerUserId?.let { userId ->
            SnoSubscriptions.selectAll()
                .where { (SnoSubscriptions.snoId eq snoId) and (SnoSubscriptions.userId eq userId) }
                .count() > 0 && !isApprovedSnoParticipant(userId, snoId)
        } ?: false

        val head = Users.selectAll()
            .where { Users.id eq headId }
            .singleOrNull()
        val universityName = Universities.selectAll()
            .where { Universities.id eq universityId }
            .singleOrNull()
            ?.get(Universities.name)

        return SnoDto(
            id = snoId,
            fullName = this[Snos.fullName],
            description = this[Snos.description],
            universityId = universityId,
            universityName = universityName ?: universityId,
            headId = headId,
            headName = head?.let { row: ResultRow -> "${row[Users.lastName]} ${row[Users.firstName]}" },
            profileImageUrl = this[Snos.profileImageUrl],
            socialLinks = links,
            category = this[Snos.category],
            tags = tags,
            memberCount = memberCount,
            eventCount = eventCount,
            subscribersCount = subscribersCount,
            viewerIsSubscribed = viewerIsSubscribed,
        )
    }

    private fun normalizeSnoTags(tags: List<String>): List<String> =
        tags.map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()

    private fun ResultRow.toOwnerMembershipDto(): SnoMembershipDto = SnoMembershipDto(
        id = "owner-${this[Snos.id]}",
        snoId = this[Snos.id],
        userId = this[Snos.headId],
        status = MEMBERSHIP_STATUS_APPROVED,
        position = "leader",
        role = SNO_ROLE_OWNER,
        createdAt = this[Snos.createdAt].toString(),
    )

    private fun ResultRow.toRosterEntryDto(): SnoMembershipRosterEntryDto = SnoMembershipRosterEntryDto(
        membershipId = this[SnoMembers.id],
        snoId = this[SnoMembers.snoId],
        userId = this[Users.id],
        email = this[Users.email],
        firstName = this[Users.firstName],
        lastName = this[Users.lastName],
        middleName = this[Users.middleName],
        profileImageUrl = this[Users.profileImageUrl],
        status = normalizeMembershipStatus(this[SnoMembers.status]),
        position = this[SnoMembers.position],
        role = normalizeSnoRole(this[SnoMembers.position]),
        createdAt = this[SnoMembers.createdAt].toString(),
    )

    private fun activeMembershipStatusOp(): Op<Boolean> =
        Op.build {
            (SnoMembers.status.lowerCase() eq MEMBERSHIP_STATUS_PENDING.lowercase()) or
                (SnoMembers.status.lowerCase() eq MEMBERSHIP_STATUS_APPROVED.lowercase())
        }

    private fun membershipStatusEquals(normalizedStatus: String): Op<Boolean> =
        SnoMembers.status.lowerCase() eq normalizedStatus.lowercase()

    private fun ResultRow.toMembershipDto(): SnoMembershipDto = SnoMembershipDto(
        id = this[SnoMembers.id],
        snoId = this[SnoMembers.snoId],
        userId = this[SnoMembers.userId],
        status = normalizeMembershipStatus(this[SnoMembers.status]),
        position = this[SnoMembers.position],
        role = normalizeSnoRole(this[SnoMembers.position]),
        createdAt = this[SnoMembers.createdAt].toString(),
    )

    private fun normalizeSocialLinks(links: List<SocialLinkDto>): List<SocialLinkDto> =
        links.mapNotNull { link ->
            val platform = link.platform.trim().lowercase()
            val url = link.url.trim()
            if (platform.isBlank() || url.isBlank()) {
                null
            } else {
                require(url.startsWith("http://") || url.startsWith("https://")) { "Social link URL must be absolute" }
                SocialLinkDto(platform = platform.take(40), url = url.take(500))
            }
        }.take(10)

    private fun ensureCanManageMembers(
        actorUserId: String,
        snoId: String,
        targetUserId: String,
        allowAdminForMember: Boolean,
    ) {
        val sno = Snos.selectAll().where { Snos.id eq snoId }.singleOrNull()
            ?: throw ru.yasno.api.plugins.NotFoundException("SNO not found")
        if (targetUserId == sno[Snos.headId]) {
            throw ru.yasno.api.plugins.ConflictException("Owner cannot be managed as a member")
        }
        if (sno[Snos.headId] == actorUserId) return
        if (!allowAdminForMember || !canManageSnoContent(actorUserId, snoId)) {
            throw ru.yasno.api.plugins.AuthorizationException()
        }
        val target = SnoMembers.selectAll()
            .where { (SnoMembers.snoId eq snoId) and (SnoMembers.userId eq targetUserId) }
            .singleOrNull()
        if (target != null && normalizeSnoRole(target[SnoMembers.position]) == SNO_ROLE_ADMIN) {
            throw ru.yasno.api.plugins.AuthorizationException()
        }
    }

    private fun notifySnoManagersAboutMembershipRequest(
        snoId: String,
        applicantUserId: String,
        membershipId: String,
        snoName: String,
    ) {
        runCatching {
            val applicant = Users.selectAll()
                .where { Users.id eq applicantUserId }
                .singleOrNull()
            val applicantName = applicant?.let { "${it[Users.lastName]} ${it[Users.firstName]}".trim() }
                .orEmpty()
                .ifBlank { "Новый пользователь" }
            managerUserIds(snoId).forEach { managerUserId ->
                if (managerUserId != applicantUserId) {
                    NotificationRepository.createSystem(
                        userId = managerUserId,
                        type = "sno_membership_request",
                        title = "Новая заявка в СНО",
                        body = "$applicantName хочет вступить в $snoName",
                        payload = mapOf(
                            "snoId" to snoId,
                            "membershipId" to membershipId,
                        ),
                        targetType = "SNO",
                        targetId = snoId,
                        actorUserId = applicantUserId,
                        dedupeKey = "sno_membership_request:$membershipId:$managerUserId",
                    )
                }
            }
        }.onFailure { error ->
            logger.warn(
                "SNO membership notification failed snoId={} membershipId={} applicantUserId={}",
                snoId,
                membershipId,
                applicantUserId,
                error,
            )
        }
    }

    private val contentManagerPositions = setOf(
        "leader",
        "chairman",
        "admin",
        "deputy",
        "secretary",
    )
}
