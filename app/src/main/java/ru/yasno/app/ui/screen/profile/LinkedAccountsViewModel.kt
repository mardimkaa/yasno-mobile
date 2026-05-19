package ru.yasno.app.ui.screen.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.yasno.app.auth.AuthMessageResolver
import ru.yasno.app.auth.AuthRepository
import ru.yasno.app.auth.VkSignInCancelledException
import javax.inject.Inject

enum class LinkedAccountProvider { GOOGLE, VK }

sealed interface LinkedAccountsUiEffect {
    data class ShowMessage(val message: String) : LinkedAccountsUiEffect
}

@HiltViewModel
class LinkedAccountsViewModel
    @Inject
    constructor(
        private val authRepository: AuthRepository,
        private val authMessageResolver: AuthMessageResolver,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(LinkedAccountsUiState())
        val uiState: StateFlow<LinkedAccountsUiState> = _uiState.asStateFlow()

        private val _effects = MutableSharedFlow<LinkedAccountsUiEffect>(extraBufferCapacity = 1)
        val effects: SharedFlow<LinkedAccountsUiEffect> = _effects.asSharedFlow()

        init {
            loadLinks()
        }

        fun loadLinks() {
            viewModelScope.launch {
                _uiState.update { it.copy(isLoading = true, errorMessage = null) }
                authRepository.getAuthLinks()
                    .onSuccess { links ->
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                vkLinked = links.vkLinked,
                                googleLinked = links.googleLinked,
                                hasPassword = links.hasPassword,
                                errorMessage = null,
                            )
                        }
                    }
                    .onFailure { error ->
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                errorMessage = authMessageResolver.resolve(error),
                            )
                        }
                    }
            }
        }

        fun onLinkVk() {
            val state = _uiState.value
            if (state.actionInProgress != null || state.vkLinked) return

            viewModelScope.launch {
                _uiState.update { it.copy(actionInProgress = LinkedAccountProvider.VK, errorMessage = null) }
                authRepository.linkVk()
                    .onSuccess { links -> applyLinks(links.vkLinked, links.googleLinked, links.hasPassword, "VK ID привязан") }
                    .onFailure { error ->
                        clearAction()
                        if (error !is VkSignInCancelledException) {
                            _effects.emit(LinkedAccountsUiEffect.ShowMessage(authMessageResolver.resolve(error)))
                        }
                    }
            }
        }

        fun onLinkGoogleIdTokenReceived(idToken: String) {
            val state = _uiState.value
            if (state.actionInProgress != null || state.googleLinked) return
            val token = idToken.trim()
            if (token.isBlank()) {
                viewModelScope.launch {
                    _effects.emit(LinkedAccountsUiEffect.ShowMessage("Не удалось получить Google ID token"))
                }
                return
            }

            viewModelScope.launch {
                _uiState.update { it.copy(actionInProgress = LinkedAccountProvider.GOOGLE, errorMessage = null) }
                authRepository.linkGoogle(token)
                    .onSuccess { links -> applyLinks(links.vkLinked, links.googleLinked, links.hasPassword, "Google привязан") }
                    .onFailure { error ->
                        clearAction()
                        _effects.emit(LinkedAccountsUiEffect.ShowMessage(authMessageResolver.resolve(error)))
                    }
            }
        }

        fun onLinkGoogleStarted() {
            // Reflect "loading" state for the button while the system Credential Manager dialog is open.
            _uiState.update { it.copy(actionInProgress = LinkedAccountProvider.GOOGLE, errorMessage = null) }
        }

        fun onLinkGoogleCancelled() {
            clearAction()
        }

        fun onLinkGoogleFailed(message: String) {
            clearAction()
            viewModelScope.launch { _effects.emit(LinkedAccountsUiEffect.ShowMessage(message)) }
        }

        fun onRequestUnlink(provider: LinkedAccountProvider) {
            _uiState.update { it.copy(unlinkConfirmationFor = provider) }
        }

        fun onDismissUnlink() {
            _uiState.update { it.copy(unlinkConfirmationFor = null) }
        }

        fun onConfirmUnlink(provider: LinkedAccountProvider) {
            if (_uiState.value.actionInProgress != null) return
            _uiState.update { it.copy(unlinkConfirmationFor = null, actionInProgress = provider, errorMessage = null) }

            viewModelScope.launch {
                val result =
                    when (provider) {
                        LinkedAccountProvider.VK -> authRepository.unlinkVk()
                        LinkedAccountProvider.GOOGLE -> authRepository.unlinkGoogle()
                    }
                result.onSuccess { links ->
                    val message =
                        when (provider) {
                            LinkedAccountProvider.VK -> "VK ID отвязан"
                            LinkedAccountProvider.GOOGLE -> "Google отвязан"
                        }
                    applyLinks(links.vkLinked, links.googleLinked, links.hasPassword, message)
                }.onFailure { error ->
                    clearAction()
                    _effects.emit(LinkedAccountsUiEffect.ShowMessage(authMessageResolver.resolve(error)))
                }
            }
        }

        private suspend fun applyLinks(
            vkLinked: Boolean,
            googleLinked: Boolean,
            hasPassword: Boolean,
            successMessage: String,
        ) {
            _uiState.update {
                it.copy(
                    vkLinked = vkLinked,
                    googleLinked = googleLinked,
                    hasPassword = hasPassword,
                    actionInProgress = null,
                )
            }
            _effects.emit(LinkedAccountsUiEffect.ShowMessage(successMessage))
        }

        private fun clearAction() {
            _uiState.update { it.copy(actionInProgress = null) }
        }
    }

data class LinkedAccountsUiState(
    val isLoading: Boolean = false,
    val vkLinked: Boolean = false,
    val googleLinked: Boolean = false,
    val hasPassword: Boolean = true,
    val errorMessage: String? = null,
    val actionInProgress: LinkedAccountProvider? = null,
    val unlinkConfirmationFor: LinkedAccountProvider? = null,
) {
    /**
     * Number of currently enabled sign-in methods. Used to disable the "unlink" button
     * when the user only has one way left to log in — backend will also refuse the call,
     * but disabling the button gives clearer UX.
     */
    val totalLoginMethods: Int
        get() = listOf(hasPassword, googleLinked, vkLinked).count { it }

    fun canUnlink(provider: LinkedAccountProvider): Boolean = when (provider) {
        LinkedAccountProvider.GOOGLE -> googleLinked && totalLoginMethods > 1
        LinkedAccountProvider.VK -> vkLinked && totalLoginMethods > 1
    }
}
