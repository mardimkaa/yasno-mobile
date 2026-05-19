package ru.yasno.api.repository

import at.favre.lib.crypto.bcrypt.BCrypt
import kotlinx.serialization.json.Json
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.transactions.transaction
import ru.yasno.api.model.*
import ru.yasno.api.service.PasswordResetUser
import java.time.Instant
import java.util.*

object UserRepository {

    fun findPasswordResetUserByEmail(email: String): PasswordResetUser? = transaction {
        Users.selectAll().where { Users.email eq email }
            .singleOrNull()
            ?.let { row ->
                PasswordResetUser(
                    id = row[Users.id],
                    email = row[Users.email],
                )
            }
    }

    fun findById(id: String): UserDto? = transaction {
        Users.selectAll().where { Users.id eq id }
            .singleOrNull()
            ?.toUserDto()
    }

    fun findByIdRow(id: String): ResultRow? = transaction {
        Users.selectAll().where { Users.id eq id }
            .singleOrNull()
    }

    fun findPublicProfileById(id: String, viewerUserId: String): PublicUserProfileDto? = transaction {
        val user = Users.selectAll().where { Users.id eq id }
            .singleOrNull()
            ?: return@transaction null
        val universityId = user[Users.universityId]
        val universityName = universityId?.let { value ->
            Universities.selectAll()
                .where { Universities.id eq value }
                .singleOrNull()
                ?.get(Universities.name)
        }
        val links = try {
            Json.decodeFromString(SocialLinkListSerializer, user[Users.socialLinks])
        } catch (_: Exception) {
            emptyList()
        }

        PublicUserProfileDto(
            id = user[Users.id],
            firstName = user[Users.firstName],
            lastName = user[Users.lastName],
            middleName = user[Users.middleName],
            universityId = universityId,
            universityName = universityName,
            profileDescription = user[Users.profileDescription],
            profileImageUrl = user[Users.profileImageUrl],
            socialLinks = links,
            responsibleEvents = EventResponsibilityRepository.findResponsibleEventsForUser(id),
            posts = PostRepository.findByUser(id, viewerUserId),
        )
    }

    fun findByEmail(email: String): ResultRow? = transaction {
        Users.selectAll().where { Users.email eq email }
            .singleOrNull()
    }

    fun findByGoogleSub(googleSub: String): ResultRow? = transaction {
        Users.selectAll().where { Users.googleSub eq googleSub }
            .singleOrNull()
    }

    fun findByVkSub(vkSub: String): ResultRow? = transaction {
        Users.selectAll().where { Users.vkSub eq vkSub }
            .singleOrNull()
    }

    fun getAuthLinks(userId: String): AuthLinksResponse? = transaction {
        Users.selectAll().where { Users.id eq userId }
            .singleOrNull()
            ?.let { row ->
                AuthLinksResponse(
                    vkLinked = row[Users.vkSub] != null,
                    googleLinked = row[Users.googleSub] != null,
                    hasPassword = row[Users.hasPassword],
                )
            }
    }

    fun searchPublicUsers(query: String?, limit: Int): List<PublicUserSearchResultDto> = transaction {
        val searchTerms = query
            ?.trim()
            ?.lowercase()
            ?.split(Regex("\\s+"))
            ?.mapNotNull { it.takeIf(String::isNotBlank)?.escapeLikePattern() }
            ?.take(5)
            .orEmpty()
        val pageSize = limit.coerceIn(1, 50)
        val joined =
            Users.join(
                Universities,
                JoinType.LEFT,
                onColumn = Users.universityId,
                otherColumn = Universities.id,
            )
        val condition = Op.build {
            val active = Users.isActive eq true
            if (searchTerms.isEmpty()) {
                active
            } else {
                searchTerms.fold(active) { acc, term ->
                    val pattern = "%$term%"
                    acc and (
                        (Users.firstName.lowerCase() like pattern) or
                            (Users.lastName.lowerCase() like pattern) or
                            (Users.middleName.lowerCase() like pattern) or
                            (Users.profileDescription.lowerCase() like pattern) or
                            (Universities.name.lowerCase() like pattern)
                        )
                }
            }
        }

        joined.selectAll()
            .where { condition }
            .orderBy(Users.lastName, SortOrder.ASC)
            .orderBy(Users.firstName, SortOrder.ASC)
            .limit(pageSize)
            .map { it.toPublicUserSearchResultDto() }
    }

    fun create(request: RegisterRequest): UserDto = transaction {
        val id = UUID.randomUUID().toString()
        val now = Instant.now()
        val hash = BCrypt.withDefaults().hashToString(12, request.password.toCharArray())

        Users.insert {
            it[Users.id] = id
            it[email] = request.email
            it[passwordHash] = hash
            it[firstName] = request.firstName
            it[lastName] = request.lastName
            it[middleName] = request.middleName
            it[hasPassword] = true
            // university_id is collected separately on the ProfileSetup screen,
            // so a fresh email/password account starts as incomplete.
            it[profileCompleted] = false
            it[createdAt] = now
            it[updatedAt] = now
        }

        findById(id)!!
    }

    fun createGoogleUser(
        email: String,
        googleSub: String,
        firstName: String,
        lastName: String,
        middleName: String?,
        profileImageUrl: String?,
    ): UserDto = transaction {
        val id = UUID.randomUUID().toString()
        val now = Instant.now()
        // Synthetic password so the user cannot ever sign in by guessing it.
        // has_password=false flags "no real password set" — clients use this for unlink rules.
        val randomPassword = UUID.randomUUID().toString() + UUID.randomUUID().toString()
        val hash = BCrypt.withDefaults().hashToString(12, randomPassword.toCharArray())

        Users.insert {
            it[Users.id] = id
            it[Users.email] = email
            it[Users.googleSub] = googleSub
            it[Users.passwordHash] = hash
            it[Users.firstName] = firstName
            it[Users.lastName] = lastName
            it[Users.middleName] = middleName
            it[Users.profileImageUrl] = profileImageUrl
            it[Users.hasPassword] = false
            it[Users.profileCompleted] = false
            it[Users.createdAt] = now
            it[Users.updatedAt] = now
        }

        findById(id)!!
    }

    fun createVkUser(
        email: String,
        vkSub: String,
        firstName: String,
        lastName: String,
        middleName: String?,
        profileImageUrl: String?,
    ): UserDto = transaction {
        val id = UUID.randomUUID().toString()
        val now = Instant.now()
        val randomPassword = UUID.randomUUID().toString() + UUID.randomUUID().toString()
        val hash = BCrypt.withDefaults().hashToString(12, randomPassword.toCharArray())

        Users.insert {
            it[Users.id] = id
            it[Users.email] = email
            it[Users.vkSub] = vkSub
            it[Users.passwordHash] = hash
            it[Users.firstName] = firstName
            it[Users.lastName] = lastName
            it[Users.middleName] = middleName
            it[Users.profileImageUrl] = profileImageUrl
            it[Users.hasPassword] = false
            it[Users.profileCompleted] = false
            it[Users.createdAt] = now
            it[Users.updatedAt] = now
        }

        findById(id)!!
    }

    fun linkGoogleSub(id: String, googleSub: String): UserDto? = transaction {
        val updated = Users.update({ Users.id eq id }) {
            it[Users.googleSub] = googleSub
            it[updatedAt] = Instant.now()
        }
        if (updated > 0) findById(id) else null
    }

    fun linkVkSub(id: String, vkSub: String): UserDto? = transaction {
        val updated = Users.update({ Users.id eq id }) {
            it[Users.vkSub] = vkSub
            it[updatedAt] = Instant.now()
        }
        if (updated > 0) findById(id) else null
    }

    fun unlinkGoogleSub(id: String): UserDto? = transaction {
        val updated = Users.update({ Users.id eq id }) {
            it[Users.googleSub] = null
            it[updatedAt] = Instant.now()
        }
        if (updated > 0) findById(id) else null
    }

    fun unlinkVkSub(id: String): UserDto? = transaction {
        val updated = Users.update({ Users.id eq id }) {
            it[Users.vkSub] = null
            it[updatedAt] = Instant.now()
        }
        if (updated > 0) findById(id) else null
    }

    fun update(id: String, request: UpdateUserRequest): UserDto? = transaction {
        val profileImageUrl = normalizeOptionalUploadedImageReference(request.profileImageUrl)
        profileImageUrl?.let { UploadedImageRepository.requireKnownCanonicalPath(it) }

        // Validate university_id against the universities table if the client sent a non-null value.
        // An empty string clears the field; a non-blank value must point to an existing university.
        val universityIdToWrite: String? = request.universityId?.let { raw ->
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) {
                null
            } else {
                val exists = Universities.selectAll().where { Universities.id eq trimmed }.limit(1).any()
                if (!exists) {
                    throw IllegalArgumentException("Unknown university_id")
                }
                trimmed
            }
        }

        val updated = Users.update({ Users.id eq id }) {
            request.firstName?.let { v -> it[firstName] = v }
            request.lastName?.let { v -> it[lastName] = v }
            request.middleName?.let { v -> it[middleName] = v }
            request.profileDescription?.let { v -> it[profileDescription] = v }
            if (request.profileImageUrl != null) {
                it[Users.profileImageUrl] = profileImageUrl
            }
            request.socialLinks?.let { v ->
                it[socialLinks] = Json.encodeToString(SocialLinkListSerializer, v)
            }
            if (request.universityId != null) {
                it[Users.universityId] = universityIdToWrite
            }
            it[updatedAt] = Instant.now()
        }
        if (updated <= 0) return@transaction null
        // Re-evaluate profile_completed in the same transaction so the response reflects the new state.
        recomputeProfileCompletedInTransaction(id)
        findById(id)
    }

    fun updatePasswordHash(id: String, newHash: String): Boolean = transaction {
        Users.update({ Users.id eq id }) {
            it[passwordHash] = newHash
            it[hasPassword] = true
            it[updatedAt] = Instant.now()
        } > 0
    }

    /**
     * Recomputes [Users.profileCompleted] from the current row state.
     * Must be called from within an existing Exposed transaction (used by [update]).
     */
    private fun recomputeProfileCompletedInTransaction(userId: String) {
        val row = Users.selectAll().where { Users.id eq userId }.singleOrNull() ?: return
        val completed = row[Users.firstName].isNotBlank() &&
            row[Users.lastName].isNotBlank() &&
            !row[Users.universityId].isNullOrBlank()
        if (row[Users.profileCompleted] != completed) {
            Users.update({ Users.id eq userId }) {
                it[profileCompleted] = completed
                it[updatedAt] = Instant.now()
            }
        }
    }

    fun verifyPassword(row: ResultRow, password: String): Boolean {
        val hash = row[Users.passwordHash]
        return BCrypt.verifyer().verify(password.toCharArray(), hash).verified
    }
}

// ── Serializer helper for social_links JSON column ───────────

private val SocialLinkListSerializer = kotlinx.serialization.builtins.ListSerializer(SocialLinkDto.serializer())

fun ResultRow.toUserDto(): UserDto {
    val linksJson = this[Users.socialLinks]
    val universityId = this[Users.universityId]
    val links = try {
        Json.decodeFromString(SocialLinkListSerializer, linksJson)
    } catch (_: Exception) {
        emptyList()
    }
    // Wrap in a transaction because callers (e.g. AuthRoutes.login) invoke this mapper
    // outside of any active Exposed transaction context. Without this wrapper Exposed
    // throws `IllegalStateException: No transaction in context.` and the request 500s
    // for any user whose universityId is non-null (which is most SNO owners).
    val universityName = universityId?.let { id ->
        org.jetbrains.exposed.sql.transactions.transaction {
            Universities.selectAll()
                .where { Universities.id eq id }
                .singleOrNull()
                ?.get(Universities.name)
        }
    }

    return UserDto(
        id = this[Users.id],
        email = this[Users.email],
        firstName = this[Users.firstName],
        lastName = this[Users.lastName],
        middleName = this[Users.middleName],
        role = this[Users.role],
        universityId = universityId,
        universityName = universityName,
        profileDescription = this[Users.profileDescription],
        profileImageUrl = this[Users.profileImageUrl],
        socialLinks = links,
        isActive = this[Users.isActive],
        profileCompleted = this[Users.profileCompleted],
        hasPassword = this[Users.hasPassword],
    )
}

private fun ResultRow.toPublicUserSearchResultDto(): PublicUserSearchResultDto =
    PublicUserSearchResultDto(
        id = this[Users.id],
        firstName = this[Users.firstName],
        lastName = this[Users.lastName],
        middleName = this[Users.middleName],
        universityId = this[Users.universityId],
        universityName = getOrNull(Universities.name),
        profileDescription = this[Users.profileDescription],
        profileImageUrl = this[Users.profileImageUrl],
    )

private fun String.escapeLikePattern(): String =
    buildString(length) {
        for (char in this@escapeLikePattern) {
            when (char) {
                '\\', '%', '_' -> append('\\')
            }
            append(char)
        }
    }
