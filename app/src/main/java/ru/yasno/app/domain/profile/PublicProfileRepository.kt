package ru.yasno.app.domain.profile

interface PublicProfileRepository {
    suspend fun getPublicProfile(userId: String): Result<UserProfile>

    suspend fun searchUsers(
        query: String,
        limit: Int = 20,
    ): Result<List<PublicUserSearchResult>> = Result.failure(UnsupportedOperationException("Public user search is not implemented"))
}
