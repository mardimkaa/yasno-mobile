package ru.yasno.app.domain.session

interface UserRelationsRepository {
    suspend fun syncUserRelations()
}
