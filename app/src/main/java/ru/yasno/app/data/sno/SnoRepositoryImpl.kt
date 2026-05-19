package ru.yasno.app.data.sno

import retrofit2.HttpException
import retrofit2.Response
import ru.yasno.app.BuildConfig
import ru.yasno.app.auth.AuthRepository
import ru.yasno.app.core.common.toReadableRepositoryError
import ru.yasno.app.data.local.SnoCacheDao
import ru.yasno.app.data.local.SnoCacheEntity
import ru.yasno.app.data.local.toEntity
import ru.yasno.app.data.local.toSno
import ru.yasno.app.data.remote.CreateSnoRequest
import ru.yasno.app.data.remote.SocialLinkRequest
import ru.yasno.app.data.remote.TransferSnoOwnershipRequest
import ru.yasno.app.data.remote.UpdateMembershipStatusRequest
import ru.yasno.app.data.remote.UpdateSnoMemberRoleRequest
import ru.yasno.app.data.remote.UpdateSnoRequest
import ru.yasno.app.data.remote.YasnoApi
import ru.yasno.app.data.remote.toAuditEntry
import ru.yasno.app.data.remote.toCursorPage
import ru.yasno.app.data.remote.toEvent
import ru.yasno.app.data.remote.toPublicSnoMember
import ru.yasno.app.data.remote.toSno
import ru.yasno.app.data.remote.toSnoCabinetSummary
import ru.yasno.app.data.remote.toSnoMembershipRosterEntry
import ru.yasno.app.data.remote.toSnoSubscriber
import ru.yasno.app.data.shared.AvatarUpdate
import ru.yasno.app.data.shared.AvatarUpdateBus
import ru.yasno.app.data.shared.CachePolicy
import ru.yasno.app.data.shared.SessionStateStore
import ru.yasno.app.data.shared.UserRelationsSyncSupport
import ru.yasno.app.data.shared.isCacheFresh
import ru.yasno.app.data.shared.isCacheWindowFresh
import ru.yasno.app.domain.events.Event
import ru.yasno.app.domain.sno.PublicSnoMember
import ru.yasno.app.domain.sno.Sno
import ru.yasno.app.domain.sno.SnoCabinetSummary
import ru.yasno.app.domain.sno.SnoMembershipRosterEntry
import ru.yasno.app.domain.sno.SnoMembershipStatus
import ru.yasno.app.domain.sno.SnoRelationSnapshot
import ru.yasno.app.domain.sno.SnoRepository
import ru.yasno.app.domain.sno.SnoRole
import ru.yasno.app.domain.sno.SnoSubscriber
import ru.yasno.app.domain.sno.SnoUpdateInput
import ru.yasno.app.domain.social.AuditEntry
import ru.yasno.app.domain.social.CursorPage
import timber.log.Timber
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SnoRepositoryImpl
    @Inject
    constructor(
        private val snoCacheDao: SnoCacheDao,
        private val api: YasnoApi,
        private val sessionStateStore: SessionStateStore,
        private val userRelationsSyncSupport: UserRelationsSyncSupport,
        private val authRepository: AuthRepository,
        private val avatarUpdateBus: AvatarUpdateBus = AvatarUpdateBus(),
    ) : SnoRepository {
        override suspend fun getSnoList(forceRefresh: Boolean): Result<List<Sno>> {
            sessionStateStore.ensureLoaded()
            val cached = readCachedSnoEntities()

            if (!forceRefresh && cached.isNotEmpty() && cached.map { it.cachedAt }.isCacheWindowFresh(CachePolicy.SNO_LIST_TTL_MS)) {
                return Result.success(cached.map { it.toSno() })
            }

            return runCatching {
                val snoList = api.getSnoList().map { it.toSno() }
                cacheSnoList(snoList)
                snoList
            }.fold(
                onSuccess = { Result.success(it) },
                onFailure = { error ->
                    if (cached.isNotEmpty()) {
                        Result.success(cached.map { it.toSno() })
                    } else {
                        Result.failure(error.toReadableRepositoryError())
                    }
                },
            )
        }

        override suspend fun getSno(snoId: String): Result<Sno> {
            sessionStateStore.ensureLoaded()
            val cached =
                try {
                    snoCacheDao.getById(snoId)
                } catch (_: Exception) {
                    null
                }

            return runCatching {
                debugLogSnoApiCall("GET /api/v1/sno/$snoId", snoId)
                api.getSno(snoId)
                    .toSno()
                    .also { sno ->
                        debugLogSnoDetailSource(snoId, source = "api", eventsCount = sno.eventsCount)
                        cacheSnoList(listOf(sno))
                    }
            }.fold(
                onSuccess = { Result.success(it) },
                onFailure = { error ->
                    if (cached != null && error is IOException && isCacheFresh(cached.cachedAt, CachePolicy.SNO_DETAIL_TTL_MS)) {
                        debugLogSnoDetailSource(snoId, source = "room-fallback", eventsCount = cached.eventsCount, error = error)
                        Result.success(cached.toSno())
                    } else {
                        Result.failure(error.toReadableRepositoryError())
                    }
                },
            )
        }

        override suspend fun updateSno(
            snoId: String,
            input: SnoUpdateInput,
        ): Result<Sno> =
            runCatching {
                sessionStateStore.ensureLoaded()
                api.updateSno(
                    snoId = snoId,
                    body =
                        UpdateSnoRequest(
                            description = input.description,
                            profileImageUrl = input.avatarUrl,
                            socialLinks = input.socialLinks?.map { SocialLinkRequest(it.type, it.url) },
                        ),
                ).toSno().also { updated ->
                    cacheSnoList(listOf(updated))
                    avatarUpdateBus.publish(AvatarUpdate.Sno(updated.id, updated.avatarUrl))
                }
            }.fold(
                onSuccess = { Result.success(it) },
                onFailure = { Result.failure(it.toReadableRepositoryError()) },
            )

        override suspend fun getSnoForEvent(event: Event): Sno? {
            return if (event.snoId.isBlank()) {
                getSnoList().getOrNull()?.firstOrNull { it.name == event.snoName }
            } else {
                getSno(event.snoId).getOrNull()
            }
        }

        override suspend fun getSnoEvents(snoId: String): Result<List<Event>> =
            runCatching {
                api.getEvents(snoId = snoId, size = 100).content.map { it.toEvent() }
            }.fold(
                onSuccess = { Result.success(it) },
                onFailure = { Result.failure(it.toReadableRepositoryError()) },
            )

        override suspend fun getSnoUpcomingEvents(
            snoId: String,
            limit: Int,
        ): Result<List<Event>> =
            runCatching {
                api.getSnoUpcomingEvents(snoId, limit).map { it.toEvent() }
            }.fold(
                onSuccess = { Result.success(it) },
                onFailure = { Result.failure(it.toReadableRepositoryError()) },
            )

        override suspend fun getSnoCabinetSummary(snoId: String): Result<SnoCabinetSummary> =
            runCatching {
                api.getSnoCabinetSummary(snoId).toSnoCabinetSummary()
            }.fold(
                onSuccess = { Result.success(it) },
                onFailure = { Result.failure(it.toReadableRepositoryError()) },
            )

        override suspend fun getSnoAudit(
            snoId: String,
            cursor: String?,
            limit: Int,
        ): Result<CursorPage<AuditEntry>> =
            runCatching {
                api.getSnoAudit(snoId, cursor, limit).toCursorPage { it.toAuditEntry() }
            }.fold(
                onSuccess = { Result.success(it) },
                onFailure = { Result.failure(it.toReadableRepositoryError()) },
            )

        override suspend fun joinSno(snoId: String): Result<Unit> =
            runCatching {
                sessionStateStore.ensureLoaded()
                debugLogSnoApiCall("POST /api/v1/sno/$snoId/membership", snoId)
                api.joinSno(snoId).requireSuccessfulSnoResponse("join", snoId)
                val synced = userRelationsSyncSupport.syncUserRelations()
                if (!synced) {
                    sessionStateStore.markSnoJoined(
                        snoId = snoId,
                        role = SnoRole.MEMBER,
                        status = SnoMembershipStatus.PENDING,
                    )
                }
            }.fold(
                onSuccess = { Result.success(Unit) },
                onFailure = { Result.failure(it.toReadableRepositoryError()) },
            )

        override suspend fun leaveSno(snoId: String): Result<Unit> =
            runCatching {
                sessionStateStore.ensureLoaded()
                debugLogSnoApiCall("DELETE /api/v1/sno/$snoId/membership", snoId)
                api.leaveSno(snoId).requireSuccessfulSnoResponse("leave", snoId)
                sessionStateStore.markSnoLeft(snoId)
            }.fold(
                onSuccess = { Result.success(Unit) },
                onFailure = { Result.failure(it.toReadableRepositoryError()) },
            )

        override suspend fun subscribeToSno(snoId: String): Result<Unit> =
            runCatching {
                sessionStateStore.ensureLoaded()
                debugLogSnoApiCall("POST /api/v1/sno/$snoId/subscription", snoId)
                val response = api.subscribeToSno(snoId)
                response.requireSuccessfulSnoResponse("subscribe", snoId)
                sessionStateStore.markSnoSubscribed(snoId)
            }.fold(
                onSuccess = { Result.success(Unit) },
                onFailure = { Result.failure(it.toReadableRepositoryError()) },
            )

        override suspend fun unsubscribeFromSno(snoId: String): Result<Unit> =
            runCatching {
                sessionStateStore.ensureLoaded()
                debugLogSnoApiCall("DELETE /api/v1/sno/$snoId/subscription", snoId)
                val response = api.unsubscribeFromSno(snoId)
                response.requireSuccessfulSnoResponse("unsubscribe", snoId)
                sessionStateStore.markSnoUnsubscribed(snoId)
            }.fold(
                onSuccess = { Result.success(Unit) },
                onFailure = { Result.failure(it.toReadableRepositoryError()) },
            )

        override suspend fun getMySnoSubscriptions(): Result<List<Sno>> =
            runCatching {
                sessionStateStore.ensureLoaded()
                api.getMySnoSubscriptions().map { it.toSno() }
            }.fold(
                onSuccess = { Result.success(it) },
                onFailure = { Result.failure(it.toReadableRepositoryError()) },
            )

        override suspend fun getSnoSubscribers(snoId: String): Result<List<SnoSubscriber>> =
            runCatching {
                sessionStateStore.ensureLoaded()
                api.getSnoSubscribers(snoId).map { it.toSnoSubscriber() }
            }.fold(
                onSuccess = { Result.success(it) },
                onFailure = { Result.failure(it.toReadableRepositoryError()) },
            )

        override suspend fun getPublicSnoMembers(snoId: String): Result<List<PublicSnoMember>> =
            runCatching {
                sessionStateStore.ensureLoaded()
                api.getPublicSnoMembers(snoId).map { it.toPublicSnoMember() }
            }.fold(
                onSuccess = { Result.success(it) },
                onFailure = { Result.failure(it.toReadableRepositoryError()) },
            )

        override suspend fun isSnoMember(snoId: String): Boolean = sessionStateStore.isSnoMember(snoId)

        override suspend fun getUserSnoRole(snoId: String): SnoRole? = sessionStateStore.getUserSnoRole(snoId)

        override suspend fun getSnoRelationSnapshot(snoId: String): SnoRelationSnapshot = sessionStateStore.getSnoRelationSnapshot(snoId)

        override suspend fun hasApprovedSnoMembership(excludingSnoId: String?): Boolean =
            sessionStateStore.hasApprovedSnoMembership(excludingSnoId)

        override suspend fun hasPendingSnoApplication(excludingSnoId: String?): Boolean =
            sessionStateStore.hasPendingSnoApplication(excludingSnoId)

        override suspend fun createSno(sno: Sno): Result<Sno> =
            runCatching {
                val createdSno =
                    api.createSno(
                        CreateSnoRequest(
                            fullName = sno.name,
                            description = sno.description,
                            universityId = sno.university,
                            profileImageUrl = sno.avatarUrl.takeIf { it.isNotBlank() },
                            category = sno.category.takeIf { it.isNotBlank() },
                            tags = sno.tags,
                        ),
                    ).toSno()

                cacheSnoList(listOf(createdSno))
                val synced = userRelationsSyncSupport.syncUserRelations()
                if (!synced) {
                    sessionStateStore.markSnoJoined(
                        snoId = createdSno.id,
                        role = SnoRole.LEADER,
                        status = SnoMembershipStatus.APPROVED,
                    )
                }
                authRepository.refreshCurrentUser()
                    .onFailure { error -> Timber.w(error, "User refresh after SNO creation failed") }
                createdSno
            }.fold(
                onSuccess = { Result.success(it) },
                onFailure = { Result.failure(it.toReadableRepositoryError()) },
            )

        override suspend fun checkSnoExists(name: String): Boolean = runCatching { api.checkSnoExists(name).exists }.getOrDefault(false)

        override suspend fun getSnoMemberships(
            snoId: String,
            status: SnoMembershipStatus?,
        ): Result<List<SnoMembershipRosterEntry>> =
            runCatching {
                api.getSnoMemberships(
                    snoId = snoId,
                    status = status?.name,
                ).map { it.toSnoMembershipRosterEntry() }
            }.fold(
                onSuccess = { Result.success(it) },
                onFailure = { Result.failure(it.toReadableRepositoryError()) },
            )

        override suspend fun updateSnoMembershipStatus(
            membershipId: String,
            status: SnoMembershipStatus,
        ): Result<Unit> =
            runCatching {
                api.updateSnoMembershipStatus(
                    membershipId = membershipId,
                    body = UpdateMembershipStatusRequest(status = status.name),
                )
            }.fold(
                onSuccess = { Result.success(Unit) },
                onFailure = { Result.failure(it.toReadableRepositoryError()) },
            )

        override suspend fun updateSnoMemberRole(
            membershipId: String,
            role: SnoRole,
        ): Result<Unit> =
            runCatching {
                api.updateSnoMemberRole(
                    membershipId = membershipId,
                    body = UpdateSnoMemberRoleRequest(role = role.toApiRole()),
                )
            }.fold(
                onSuccess = { Result.success(Unit) },
                onFailure = { Result.failure(it.toReadableRepositoryError()) },
            )

        override suspend fun updateSnoMembershipStatusByUser(
            snoId: String,
            userId: String,
            status: SnoMembershipStatus,
        ): Result<Unit> =
            runCatching {
                api.updateSnoMemberStatusByUser(
                    snoId = snoId,
                    userId = userId,
                    body = UpdateMembershipStatusRequest(status = status.name),
                )
                userRelationsSyncSupport.syncUserRelations()
            }.fold(
                onSuccess = { Result.success(Unit) },
                onFailure = { Result.failure(it.toReadableRepositoryError()) },
            )

        override suspend fun updateSnoMemberRoleByUser(
            snoId: String,
            userId: String,
            role: SnoRole,
        ): Result<Unit> =
            runCatching {
                api.updateSnoMemberRoleByUser(
                    snoId = snoId,
                    userId = userId,
                    body = UpdateSnoMemberRoleRequest(role = role.toApiRole()),
                )
                userRelationsSyncSupport.syncUserRelations()
            }.fold(
                onSuccess = { Result.success(Unit) },
                onFailure = { Result.failure(it.toReadableRepositoryError()) },
            )

        override suspend fun removeSnoMember(membershipId: String): Result<Unit> =
            runCatching {
                api.removeSnoMember(membershipId)
            }.fold(
                onSuccess = { Result.success(Unit) },
                onFailure = { Result.failure(it.toReadableRepositoryError()) },
            )

        override suspend fun removeSnoMemberByUser(
            snoId: String,
            userId: String,
        ): Result<Unit> =
            runCatching {
                api.removeSnoMemberByUser(snoId, userId)
                userRelationsSyncSupport.syncUserRelations()
            }.fold(
                onSuccess = { Result.success(Unit) },
                onFailure = { Result.failure(it.toReadableRepositoryError()) },
            )

        override suspend fun transferSnoOwnership(
            snoId: String,
            targetUserId: String,
        ): Result<Sno> =
            runCatching {
                api.transferSnoOwnership(
                    snoId = snoId,
                    body = TransferSnoOwnershipRequest(userId = targetUserId),
                ).toSno().also { updatedSno ->
                    cacheSnoList(listOf(updatedSno))
                    userRelationsSyncSupport.syncUserRelations()
                }
            }.fold(
                onSuccess = { Result.success(it) },
                onFailure = { Result.failure(it.toReadableRepositoryError()) },
            )

        private suspend fun readCachedSnoEntities(): List<SnoCacheEntity> =
            try {
                snoCacheDao.getAll()
            } catch (e: Exception) {
                Timber.w(e, "SNO cache read failed")
                emptyList()
            }

        private suspend fun cacheSnoList(snoList: List<Sno>) {
            try {
                snoCacheDao.upsertAll(snoList.map { it.toEntity() })
            } catch (e: Exception) {
                Timber.w(e, "SNO cache write failed")
            }
        }

        private fun debugLogSnoApiCall(
            endpoint: String,
            snoId: String,
        ) {
            if (!BuildConfig.DEBUG) return
            Timber.d(
                "SNO API call endpoint=%s snoId=%s userId=%s",
                endpoint,
                snoId,
                sessionStateStore.currentUserIdOrAnonymous(),
            )
        }

        private fun debugLogSnoDetailSource(
            snoId: String,
            source: String,
            eventsCount: Int,
            error: Throwable? = null,
        ) {
            if (!BuildConfig.DEBUG) return
            Timber.d(
                error,
                "SNO detail source=%s snoId=%s userId=%s eventsCount=%d",
                source,
                snoId,
                sessionStateStore.currentUserIdOrAnonymous(),
                eventsCount,
            )
        }
    }

private fun SnoRole.toApiRole(): String =
    when (this) {
        SnoRole.ADMIN -> "ADMIN"
        else -> "MEMBER"
    }

private fun Response<Unit>.requireSuccessfulSnoResponse(
    action: String,
    snoId: String,
) {
    if (BuildConfig.DEBUG) {
        Timber.d(
            "SNO API response action=%s snoId=%s status=%d message=%s",
            action,
            snoId,
            code(),
            message(),
        )
    }
    if (!isSuccessful) throw HttpException(this)
}
