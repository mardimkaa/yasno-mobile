package ru.yasno.app.data.shared

import ru.yasno.app.domain.session.UserRelationsRepository
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UserRelationsRepositoryImpl
    @Inject
    constructor(
        private val userRelationsSyncSupport: UserRelationsSyncSupport,
    ) : UserRelationsRepository {
        override suspend fun syncUserRelations() {
            userRelationsSyncSupport.syncUserRelations()
        }
    }
