package ru.yasno.app.ui.screen.profile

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
import ru.yasno.app.auth.AuthRepository
import ru.yasno.app.data.shared.AvatarUpdate
import ru.yasno.app.data.shared.AvatarUpdateBus
import ru.yasno.app.domain.events.ApplicationStatus
import ru.yasno.app.domain.events.Event
import ru.yasno.app.domain.events.EventRegistrationAction
import ru.yasno.app.domain.events.EventRegistrationResult
import ru.yasno.app.domain.events.EventStatus
import ru.yasno.app.domain.events.RegisterForEventUseCase
import ru.yasno.app.domain.profile.PublicProfileRepository
import ru.yasno.app.domain.profile.UserProfile
import ru.yasno.app.domain.social.DeletePostUseCase
import ru.yasno.app.domain.social.LoadUserWallUseCase
import ru.yasno.app.domain.social.PostReactionSummary
import ru.yasno.app.domain.social.SocialPost
import ru.yasno.app.domain.social.TogglePostReactionUseCase
import ru.yasno.app.domain.social.WallItem
import ru.yasno.app.domain.social.withSnoAvatarSnapshot
import ru.yasno.app.domain.social.withUserAvatarSnapshot
import javax.inject.Inject

sealed interface PublicProfileUiEffect {
    data class ShowMessage(val message: String) : PublicProfileUiEffect
}

@HiltViewModel
class PublicProfileViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val authRepository: AuthRepository,
        private val publicProfileRepository: PublicProfileRepository,
        private val loadUserWallUseCase: LoadUserWallUseCase,
        private val togglePostReactionUseCase: TogglePostReactionUseCase,
        private val deletePostUseCase: DeletePostUseCase,
        private val registerForEventUseCase: RegisterForEventUseCase,
        private val avatarUpdateBus: AvatarUpdateBus = AvatarUpdateBus(),
    ) : ViewModel() {
        private val userId: String = savedStateHandle["userId"] ?: ""

        private val _uiState = MutableStateFlow(PublicProfileUiState())
        val uiState: StateFlow<PublicProfileUiState> = _uiState.asStateFlow()

        private val _effects = MutableSharedFlow<PublicProfileUiEffect>()
        val effects: SharedFlow<PublicProfileUiEffect> = _effects.asSharedFlow()

        init {
            observeAuthUser()
            observeAvatarUpdates()
            load()
        }

        private fun observeAuthUser() {
            viewModelScope.launch {
                authRepository.authState.collect { authState ->
                    _uiState.update { it.copy(currentUserId = authState.user?.id) }
                }
            }
        }

        private fun observeAvatarUpdates() {
            viewModelScope.launch {
                avatarUpdateBus.events.collect { update ->
                    _uiState.update { state ->
                        when (update) {
                            is AvatarUpdate.User ->
                                state.copy(
                                    profile =
                                        state.profile?.let {
                                            if (it.id == update.userId) it.copy(avatarUrl = update.avatarUrl.orEmpty()) else it
                                        },
                                    wallItems =
                                        state.wallItems.map {
                                            it.withUserAvatarSnapshot(update.userId, update.avatarUrl)
                                        },
                                )
                            is AvatarUpdate.Sno ->
                                state.copy(
                                    wallItems =
                                        state.wallItems.map {
                                            it.withSnoAvatarSnapshot(update.snoId, update.avatarUrl)
                                        },
                                )
                        }
                    }
                }
            }
        }

        fun load() {
            if (userId.isBlank()) {
                _uiState.update { it.copy(error = "Некорректная ссылка на профиль") }
                return
            }
            viewModelScope.launch {
                _uiState.update { it.copy(isLoading = true, error = null) }
                publicProfileRepository.getPublicProfile(userId)
                    .onSuccess { profile ->
                        _uiState.update { it.copy(isLoading = false, profile = profile) }
                        loadWall()
                    }
                    .onFailure { error ->
                        _uiState.update {
                            it.copy(isLoading = false, error = error.message ?: "Не удалось загрузить профиль")
                        }
                    }
            }
        }

        fun loadWall() {
            if (userId.isBlank()) return
            viewModelScope.launch {
                _uiState.update { it.copy(isWallLoading = true, wallError = null) }
                loadUserWallUseCase(userId)
                    .onSuccess { page ->
                        _uiState.update {
                            it.copy(
                                wallItems = page.items,
                                isWallLoading = false,
                                wallError = null,
                            )
                        }
                    }
                    .onFailure { error ->
                        _uiState.update {
                            it.copy(
                                isWallLoading = false,
                                wallError = error.message ?: "Не удалось загрузить стену",
                            )
                        }
                    }
            }
        }

        fun onToggleReaction(postId: String) {
            val originalPost = _uiState.value.wallItems.firstNotNullOfOrNull { it.post?.takeIf { post -> post.id == postId } } ?: return
            replaceWallPost(originalPost.withToggledLike())
            viewModelScope.launch {
                togglePostReactionUseCase(originalPost)
                    .onSuccess(::replaceWallPost)
                    .onFailure { error ->
                        replaceWallPost(originalPost)
                        _effects.emit(PublicProfileUiEffect.ShowMessage(error.message ?: "Не удалось обновить реакцию"))
                    }
            }
        }

        fun onDeletePost(post: SocialPost) {
            viewModelScope.launch {
                deletePostUseCase(post)
                    .onSuccess {
                        _uiState.update { state ->
                            state.copy(wallItems = state.wallItems.filterNot { it.post?.id == post.id })
                        }
                        _effects.emit(PublicProfileUiEffect.ShowMessage("Публикация удалена"))
                    }
                    .onFailure { error ->
                        _effects.emit(PublicProfileUiEffect.ShowMessage(error.message ?: "Не удалось удалить публикацию"))
                    }
            }
        }

        fun onToggleEventRegistration(event: Event) {
            if (event.isPast) return
            if (event.status == EventStatus.CANCELLED || event.status == EventStatus.COMPLETED) return
            if (event.applicationStatus == ApplicationStatus.REJECTED) return
            if (
                event.applicationStatus != ApplicationStatus.PENDING &&
                !event.isRegistered &&
                event.maxParticipants > 0 &&
                event.participantsCount + event.pendingApplicationsCount >= event.maxParticipants
            ) {
                emitMessage("Все места заняты")
                return
            }
            replaceWallEvent(event.withPendingApplication())
            viewModelScope.launch {
                when (val result = registerForEventUseCase(event, event.applicationStatus)) {
                    is EventRegistrationResult.Success -> {
                        replaceWallEvent(result.event)
                        emitMessage(
                            when (result.action) {
                                EventRegistrationAction.APPLICATION_SUBMITTED -> "Заявка отправлена на рассмотрение"
                                EventRegistrationAction.APPLICATION_WITHDRAWN -> "Заявка отозвана"
                                EventRegistrationAction.UNREGISTERED -> "Регистрация отменена"
                            },
                        )
                    }
                    EventRegistrationResult.EventFull -> {
                        replaceWallEvent(event)
                        emitMessage("Все места заняты")
                    }
                    is EventRegistrationResult.Failure -> {
                        replaceWallEvent(event)
                        emitMessage(result.message)
                    }
                }
            }
        }

        private fun replaceWallPost(post: SocialPost) {
            _uiState.update { state ->
                state.copy(
                    wallItems =
                        state.wallItems.map { item ->
                            if (item.post?.id == post.id) item.copy(post = post) else item
                        },
                )
            }
        }

        private fun replaceWallEvent(event: Event) {
            _uiState.update { state ->
                state.copy(
                    wallItems =
                        state.wallItems.map { item ->
                            if (item.event?.id == event.id) item.copy(event = event) else item
                        },
                )
            }
        }

        private fun emitMessage(message: String) {
            viewModelScope.launch {
                _effects.emit(PublicProfileUiEffect.ShowMessage(message))
            }
        }
    }

data class PublicProfileUiState(
    val isLoading: Boolean = false,
    val currentUserId: String? = null,
    val profile: UserProfile? = null,
    val error: String? = null,
    val wallItems: List<WallItem> = emptyList(),
    val isWallLoading: Boolean = false,
    val wallError: String? = null,
)

private fun SocialPost.withToggledLike(): SocialPost {
    val isLiked = viewerReaction == "LIKE"
    return copy(
        viewerReaction = if (isLiked) null else "LIKE",
        reactionSummary =
            PostReactionSummary(
                likesCount =
                    if (isLiked) {
                        (reactionSummary.likesCount - 1).coerceAtLeast(0)
                    } else {
                        reactionSummary.likesCount + 1
                    },
            ),
    )
}

private fun Event.withPendingApplication(): Event =
    when {
        isRegistered || applicationStatus == ApplicationStatus.APPROVED ->
            copy(
                isRegistered = false,
                applicationId = null,
                applicationStatus = null,
                participantsCount = (participantsCount - 1).coerceAtLeast(0),
            )
        applicationStatus == ApplicationStatus.PENDING ->
            copy(
                isRegistered = false,
                applicationId = null,
                applicationStatus = null,
                pendingApplicationsCount = (pendingApplicationsCount - 1).coerceAtLeast(0),
            )
        else ->
            copy(
                applicationStatus = ApplicationStatus.PENDING,
                isRegistered = false,
                pendingApplicationsCount = pendingApplicationsCount + 1,
            )
    }
