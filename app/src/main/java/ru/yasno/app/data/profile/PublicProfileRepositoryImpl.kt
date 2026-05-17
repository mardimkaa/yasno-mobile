package ru.yasno.app.data.profile

import ru.yasno.app.core.common.toReadableRepositoryError
import ru.yasno.app.data.remote.YasnoApi
import ru.yasno.app.data.remote.toPublicUserSearchResult
import ru.yasno.app.data.remote.toUserProfile
import ru.yasno.app.domain.profile.PublicProfileRepository
import ru.yasno.app.domain.profile.PublicUserSearchResult
import ru.yasno.app.domain.profile.UserProfile
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PublicProfileRepositoryImpl
    @Inject
    constructor(
        private val api: YasnoApi,
    ) : PublicProfileRepository {
        override suspend fun getPublicProfile(userId: String): Result<UserProfile> =
            runCatching {
                api.getPublicUserProfile(userId).toUserProfile()
            }.fold(
                onSuccess = { Result.success(it) },
                onFailure = { Result.failure(it.toReadableRepositoryError()) },
            )

        override suspend fun searchUsers(
            query: String,
            limit: Int,
        ): Result<List<PublicUserSearchResult>> =
            runCatching {
                api.searchUsers(query = query.takeIf { it.isNotBlank() }, limit = limit)
                    .map { it.toPublicUserSearchResult() }
            }.fold(
                onSuccess = { Result.success(it) },
                onFailure = { Result.failure(it.toReadableRepositoryError()) },
            )
    }
