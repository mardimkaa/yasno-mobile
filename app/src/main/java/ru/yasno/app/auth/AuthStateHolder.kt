package ru.yasno.app.auth

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthStateHolder
    @Inject
    constructor() {
        private val _authState = MutableStateFlow(AuthState())
        val authState: StateFlow<AuthState> = _authState.asStateFlow()

        private val _authEvents = MutableSharedFlow<AuthEvent>(extraBufferCapacity = 1)
        val authEvents: SharedFlow<AuthEvent> = _authEvents.asSharedFlow()

        fun setAuthenticated(user: AuthUser) {
            _authState.value = AuthState(isAuthenticated = true, user = user)
        }

        fun clear() {
            _authState.value = AuthState()
        }

        fun clearAndEmit(event: AuthEvent) {
            _authState.value = AuthState()
            _authEvents.tryEmit(event)
        }
    }
