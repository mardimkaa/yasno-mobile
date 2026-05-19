package ru.yasno.app.data.shared

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import javax.inject.Inject
import javax.inject.Singleton

sealed interface AvatarUpdate {
    data class User(
        val userId: String,
        val avatarUrl: String?,
    ) : AvatarUpdate

    data class Sno(
        val snoId: String,
        val avatarUrl: String?,
    ) : AvatarUpdate
}

@Singleton
class AvatarUpdateBus
    @Inject
    constructor() {
        private val _events = MutableSharedFlow<AvatarUpdate>(extraBufferCapacity = 16)
        val events: SharedFlow<AvatarUpdate> = _events

        fun publish(update: AvatarUpdate) {
            _events.tryEmit(update)
        }
    }
