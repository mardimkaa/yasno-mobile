package ru.yasno.app.ui.screen.social

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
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
import ru.yasno.app.R
import ru.yasno.app.data.events.MediaDraftStore
import ru.yasno.app.domain.events.Event
import ru.yasno.app.domain.events.EventsRepository
import ru.yasno.app.domain.social.CreatePersonalPostUseCase
import ru.yasno.app.domain.social.CreatePostInput
import ru.yasno.app.domain.social.CreateSnoPostUseCase
import ru.yasno.app.domain.social.MAX_POST_MEDIA_ITEMS
import ru.yasno.app.domain.social.PostMediaUpload
import ru.yasno.app.domain.social.UploadPostMediaUseCase
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject

sealed interface CreatePostNavEvent {
    data class Created(val postId: String) : CreatePostNavEvent
}

@HiltViewModel
class CreatePostViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val createPersonalPostUseCase: CreatePersonalPostUseCase,
        private val createSnoPostUseCase: CreateSnoPostUseCase,
        private val uploadPostMediaUseCase: UploadPostMediaUseCase,
        private val eventsRepository: EventsRepository,
        private val localMediaDraftStore: MediaDraftStore,
    ) : ViewModel() {
        private val targetType: String = savedStateHandle["targetType"] ?: TARGET_USER
        private val targetId: String = savedStateHandle["targetId"] ?: ""
        private val attachedEventId: String = savedStateHandle["attachedEventId"] ?: ""

        private val _uiState =
            MutableStateFlow(
                CreatePostUiState(
                    targetType = targetType,
                    targetId = targetId,
                ),
            )
        val uiState: StateFlow<CreatePostUiState> = _uiState.asStateFlow()

        private val _events = MutableSharedFlow<CreatePostNavEvent>()
        val events: SharedFlow<CreatePostNavEvent> = _events.asSharedFlow()

        init {
            loadAvailableEvents(attachedEventId.takeIf { it.isNotBlank() })
        }

        fun onBodyChange(value: String) {
            if (value.length <= MAX_POST_BODY_LENGTH) {
                _uiState.update { it.copy(body = value, error = null) }
            }
        }

        fun onMediaSelected(localUris: List<String>) {
            if (localUris.isEmpty()) return
            Timber.d("CreatePost: media selected count=%d", localUris.size)
            val state = _uiState.value
            val remainingCapacity = MAX_POST_MEDIA_ITEMS - state.media.size
            if (remainingCapacity <= 0) {
                _uiState.update {
                    it.copy(
                        error =
                            CreatePostMessage(
                                resId = R.string.create_post_error_max_media,
                                args = listOf(MAX_POST_MEDIA_ITEMS),
                            ),
                    )
                }
                return
            }

            val drafts =
                localUris
                    .take(remainingCapacity)
                    .map { uri ->
                        CreatePostMediaDraft(
                            id = UUID.randomUUID().toString(),
                            localUri = uri,
                        )
                    }

            _uiState.update {
                it.copy(
                    media = it.media + drafts,
                    error = null,
                )
            }

            drafts.forEach { draft ->
                stageMedia(draft.id, draft.localUri)
            }
        }

        fun onRemoveMedia(mediaId: String) {
            val draft = _uiState.value.media.firstOrNull { it.id == mediaId }
            if (draft != null) {
                localMediaDraftStore.deleteIfManaged(draft.localUri)
            }
            _uiState.update { it.copy(media = it.media.filterNot { media -> media.id == mediaId }, error = null) }
        }

        fun onRetryMedia(mediaId: String) {
            val draft = _uiState.value.media.firstOrNull { it.id == mediaId } ?: return
            if (draft.isUploading) return
            _uiState.update { state ->
                state.copy(
                    media =
                        state.media.map { media ->
                            if (media.id == mediaId) {
                                media.copy(error = null, remoteUrl = "", remoteMedia = null)
                            } else {
                                media
                            }
                        },
                    error = null,
                )
            }
            stageMedia(draft.id, draft.localUri)
        }

        fun onSelectAttachedEvent(event: Event) {
            _uiState.update {
                it.copy(
                    selectedAttachedEvent = event,
                    error = null,
                )
            }
        }

        fun onClearAttachedEvent() {
            _uiState.update {
                it.copy(
                    selectedAttachedEvent = null,
                    error = null,
                )
            }
        }

        fun onRetryEvents() {
            loadAvailableEvents(_uiState.value.selectedAttachedEvent?.id ?: attachedEventId.takeIf { it.isNotBlank() })
        }

        fun onPublish() {
            val state = _uiState.value
            Timber.d(
                "CreatePost: publish requested bodyChars=%d mediaCount=%d uploadedMedia=%d failedMedia=%d attachedEventId=%s",
                state.body.length,
                state.media.size,
                state.media.count { it.remoteUrl.isNotBlank() },
                state.media.count { it.error != null },
                state.selectedAttachedEvent?.id ?: "<none>",
            )
            if (state.isPublishing || state.hasUploadingMedia) return
            if (state.media.any { it.error != null }) {
                _uiState.update { it.copy(error = CreatePostMessage(R.string.create_post_error_media_failed_action)) }
                return
            }
            if (!state.hasPublishableDraft) {
                _uiState.update { it.copy(error = CreatePostMessage(R.string.create_post_error_empty)) }
                return
            }

            viewModelScope.launch {
                _uiState.update { it.copy(isPublishing = true, error = null) }
                val uploadedMedia = mutableListOf<PostMediaUpload>()
                for (draft in state.media) {
                    val existing = draft.remoteMedia
                    if (existing != null) {
                        uploadedMedia += existing
                        continue
                    }
                    uploadMediaForPublish(draft.id, draft.localUri).fold(
                        onSuccess = { remoteMedia -> uploadedMedia += remoteMedia },
                        onFailure = {
                            _uiState.update { current ->
                                current.copy(
                                    isPublishing = false,
                                    error = CreatePostMessage(R.string.create_post_error_media_failed_action),
                                )
                            }
                            return@launch
                        },
                    )
                }
                val input =
                    CreatePostInput(
                        body = state.body,
                        media = uploadedMedia,
                        attachedEventId = state.selectedAttachedEvent?.id,
                    )
                Timber.d(
                    "CreatePost: normalized publish input mediaUrls=%s attachedEventId=%s",
                    input.media.joinToString { it.url },
                    input.attachedEventId ?: "<none>",
                )
                val result =
                    when (state.targetType.uppercase()) {
                        TARGET_SNO -> {
                            if (state.targetId.isBlank()) {
                                Result.failure(IllegalArgumentException())
                            } else {
                                createSnoPostUseCase(state.targetId, input)
                            }
                        }
                        else -> createPersonalPostUseCase(input)
                    }

                result
                    .onSuccess { post ->
                        Timber.d("CreatePost: publish success postId=%s mediaCount=%d", post.id, post.media.size)
                        _uiState.update { it.copy(isPublishing = false) }
                        cleanupDraftMedia(state.media)
                        _events.emit(CreatePostNavEvent.Created(post.id))
                    }
                    .onFailure { error ->
                        Timber.w(error, "CreatePost: publish failed")
                        _uiState.update {
                            it.copy(
                                isPublishing = false,
                                error =
                                    error.message
                                        ?.takeIf { message -> message.isNotBlank() }
                                        ?.let { message -> CreatePostMessage(raw = message) }
                                        ?: CreatePostMessage(
                                            if (state.targetType.uppercase() == TARGET_SNO && state.targetId.isBlank()) {
                                                R.string.create_post_error_invalid_sno
                                            } else {
                                                R.string.create_post_error_publish_failed
                                            },
                                        ),
                            )
                        }
                    }
            }
        }

        private fun loadAvailableEvents(selectedEventId: String?) {
            viewModelScope.launch {
                _uiState.update { it.copy(isEventsLoading = true, eventsError = null) }
                eventsRepository.getEvents()
                    .onSuccess { events ->
                        val filtered = filterAttachableEvents(events)
                        _uiState.update { state ->
                            state.copy(
                                availableEvents = filtered,
                                selectedAttachedEvent =
                                    selectedEventId
                                        ?.let { eventId -> filtered.firstOrNull { event -> event.id == eventId } }
                                        ?: state.selectedAttachedEvent?.let { selected ->
                                            filtered.firstOrNull { event -> event.id == selected.id }
                                        },
                                isEventsLoading = false,
                                eventsError = null,
                            )
                        }
                    }
                    .onFailure { error ->
                        _uiState.update {
                            it.copy(
                                isEventsLoading = false,
                                eventsError =
                                    error.message
                                        ?.takeIf { message -> message.isNotBlank() }
                                        ?.let { message -> CreatePostMessage(raw = message) }
                                        ?: CreatePostMessage(R.string.create_post_events_load_error),
                            )
                        }
                    }
            }
        }

        private fun filterAttachableEvents(events: List<Event>): List<Event> =
            if (targetType.uppercase() == TARGET_SNO && targetId.isNotBlank()) {
                events.filter { it.snoId == targetId }
            } else {
                events
            }

        private fun stageMedia(
            mediaId: String,
            pickedUri: String,
        ) {
            viewModelScope.launch {
                Timber.d("CreatePost: stage media mediaId=%s", mediaId)
                localMediaDraftStore.stageForLocalUse(
                    localUri = pickedUri,
                    tempDirName = "post_drafts",
                ).onSuccess { stagedUri ->
                    if (_uiState.value.media.none { it.id == mediaId }) {
                        localMediaDraftStore.deleteIfManaged(stagedUri)
                        return@onSuccess
                    }
                    Timber.d("CreatePost: staged media mediaId=%s", mediaId)
                    _uiState.update { state ->
                        state.copy(
                            media =
                                state.media.map { media ->
                                    if (media.id == mediaId) {
                                        media.copy(localUri = stagedUri)
                                    } else {
                                        media
                                    }
                                },
                        )
                    }
                }.onFailure { error ->
                    Timber.w(error, "CreatePost: staging failed mediaId=%s", mediaId)
                    _uiState.update { state ->
                        state.copy(
                            media =
                                state.media.map { media ->
                                    if (media.id == mediaId) {
                                        media.copy(
                                            isUploading = false,
                                            error =
                                                error.message
                                                    ?.takeIf { message -> message.isNotBlank() }
                                                    ?.let { message -> CreatePostMessage(raw = message) }
                                                    ?: CreatePostMessage(R.string.create_post_error_upload_failed),
                                        )
                                    } else {
                                        media
                                    }
                                },
                        )
                    }
                }
            }
        }

        private suspend fun uploadMediaForPublish(
            mediaId: String,
            localUri: String,
        ): Result<PostMediaUpload> {
            Timber.d("CreatePost: upload start mediaId=%s", mediaId)
            _uiState.update { state ->
                state.copy(
                    media =
                        state.media.map { media ->
                            if (media.id == mediaId) {
                                media.copy(isUploading = true, error = null)
                            } else {
                                media
                            }
                        },
                )
            }
            return uploadPostMediaUseCase(localUri)
                .onSuccess { remoteMedia ->
                    Timber.d(
                        "CreatePost: upload success mediaId=%s remoteUrl=%s",
                        mediaId,
                        remoteMedia.url,
                    )
                    _uiState.update { state ->
                        state.copy(
                            media =
                                state.media.map { media ->
                                    if (media.id == mediaId) {
                                        media.copy(
                                            remoteUrl = remoteMedia.url,
                                            remoteMedia = remoteMedia,
                                            isUploading = false,
                                            error = null,
                                        )
                                    } else {
                                        media
                                    }
                                },
                        )
                    }
                }
                .onFailure { error ->
                    Timber.w(error, "CreatePost: upload failed mediaId=%s", mediaId)
                    _uiState.update { state ->
                        state.copy(
                            media =
                                state.media.map { media ->
                                    if (media.id == mediaId) {
                                        media.copy(
                                            isUploading = false,
                                            remoteUrl = "",
                                            remoteMedia = null,
                                            error =
                                                error.message
                                                    ?.takeIf { message -> message.isNotBlank() }
                                                    ?.let { message -> CreatePostMessage(raw = message) }
                                                    ?: CreatePostMessage(R.string.create_post_error_upload_failed),
                                        )
                                    } else {
                                        media
                                    }
                                },
                        )
                    }
                }
        }

        private fun cleanupDraftMedia(media: List<CreatePostMediaDraft>) {
            media.forEach { draft ->
                localMediaDraftStore.deleteIfManaged(draft.localUri)
            }
        }

        override fun onCleared() {
            cleanupDraftMedia(_uiState.value.media)
            super.onCleared()
        }

        companion object {
            const val TARGET_USER = "USER"
            const val TARGET_SNO = "SNO"
            private const val MAX_POST_BODY_LENGTH = 4000
        }
    }

data class CreatePostUiState(
    val targetType: String = CreatePostViewModel.TARGET_USER,
    val targetId: String = "",
    val body: String = "",
    val media: List<CreatePostMediaDraft> = emptyList(),
    val availableEvents: List<Event> = emptyList(),
    val selectedAttachedEvent: Event? = null,
    val isEventsLoading: Boolean = false,
    val eventsError: CreatePostMessage? = null,
    val isPublishing: Boolean = false,
    val error: CreatePostMessage? = null,
) {
    val hasUploadingMedia: Boolean
        get() = media.any { it.isUploading }

    val attachedEventId: String?
        get() = selectedAttachedEvent?.id

    val hasPublishableDraft: Boolean
        get() = body.isNotBlank() || media.isNotEmpty() || selectedAttachedEvent != null
}

data class CreatePostMediaDraft(
    val id: String,
    val localUri: String,
    val remoteUrl: String = "",
    val remoteMedia: PostMediaUpload? = null,
    val isUploading: Boolean = false,
    val error: CreatePostMessage? = null,
)

data class CreatePostMessage(
    @StringRes val resId: Int = 0,
    val args: List<Any> = emptyList(),
    val raw: String? = null,
)
