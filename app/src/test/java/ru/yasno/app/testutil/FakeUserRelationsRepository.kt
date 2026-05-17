package ru.yasno.app.testutil

import ru.yasno.app.domain.session.UserRelationsRepository

class FakeUserRelationsRepository : UserRelationsRepository {
    var syncCalls: Int = 0
        private set

    override suspend fun syncUserRelations() {
        syncCalls++
    }
}
