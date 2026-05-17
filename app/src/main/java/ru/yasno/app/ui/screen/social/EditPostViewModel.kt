package ru.yasno.app.ui.screen.social

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.yasno.app.domain.social.LoadPostUseCase
import ru.yasno.app.domain.social.SocialRepository
import ru.yasno.app.domain.social.VersionConflict
import timber.log.Timber
import javax.inject.Inject

data class EditPostUiState(
    val isLoading: Boolean = true,
    val body: String = "",
    val originalBody: String = "",
    val expectedVersion: Int = 1,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    val canSave: Boolean = false,
)

sealed interface EditPostEvent {
    data object Saved : EditPostEvent

    data class Error(val message: String) : EditPostEvent
}

/**
 * Minimal post editor — body-only, in line with the backend `PUT /api/v1/posts/{id}` contract.
 * Media and event re-attachment are deliberately deferred (see Phase 2 plan): the existing
 * post create flow handles those at composition time, and a server-side path that mutates
 * media in place isn't yet wired.
 */
@HiltViewModel
class EditPostViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val loadPostUseCase: LoadPostUseCase,
        private val socialRepository: SocialRepository,
    ) : ViewModel() {
        private val postId: String = checkNotNull(savedStateHandle["postId"]) { "postId is required" }

        private val _state = MutableStateFlow(EditPostUiState())
        val state: StateFlow<EditPostUiState> = _state.asStateFlow()

        private val _events = Channel<EditPostEvent>(Channel.BUFFERED)
        val events = _events.receiveAsFlow()

        init {
            load()
        }

        fun onBodyChange(value: String) {
            _state.update { it.copy(body = value, canSave = value.isNotBlank() && value.trim() != it.originalBody.trim()) }
        }

        fun retryLoad() {
            load()
        }

        private fun load() {
            viewModelScope.launch {
                _state.update { it.copy(isLoading = true, errorMessage = null) }
                loadPostUseCase(postId).fold(
                    onSuccess = { post ->
                        val body = post.body
                        _state.update {
                            it.copy(
                                isLoading = false,
                                body = body,
                                originalBody = body,
                                expectedVersion = post.version,
                                canSave = false,
                                errorMessage = null,
                            )
                        }
                    },
                    onFailure = { error ->
                        Timber.w(error, "EditPost: load failed postId=%s", postId)
                        _state.update {
                            it.copy(
                                isLoading = false,
                                errorMessage = error.localizedMessage ?: "Не удалось загрузить публикацию",
                            )
                        }
                    },
                )
            }
        }

        fun save() {
            val current = _state.value
            if (!current.canSave || current.isSaving) return
            viewModelScope.launch {
                _state.update { it.copy(isSaving = true, errorMessage = null) }
                socialRepository.updatePost(postId, current.body.trim(), current.expectedVersion).fold(
                    onSuccess = {
                        _state.update { it.copy(isSaving = false) }
                        _events.trySend(EditPostEvent.Saved)
                    },
                    onFailure = { error ->
                        val message =
                            when (error) {
                                is VersionConflict -> "Публикация уже была изменена. Откройте её заново."
                                else -> error.localizedMessage ?: "Не удалось сохранить изменения"
                            }
                        Timber.w(error, "EditPost: save failed postId=%s", postId)
                        _state.update { it.copy(isSaving = false, errorMessage = message) }
                        _events.trySend(EditPostEvent.Error(message))
                    },
                )
            }
        }
    }
