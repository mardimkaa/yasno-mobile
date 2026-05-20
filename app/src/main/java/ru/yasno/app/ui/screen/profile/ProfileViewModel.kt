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
import ru.yasno.app.auth.AuthRepository
import ru.yasno.app.auth.AuthUser
import ru.yasno.app.data.shared.AvatarUpdate
import ru.yasno.app.data.shared.AvatarUpdateBus
import ru.yasno.app.domain.events.Event
import ru.yasno.app.domain.events.EventResponsibilityInvite
import ru.yasno.app.domain.profile.AcceptEventResponsibilityInviteUseCase
import ru.yasno.app.domain.profile.DeclineEventResponsibilityInviteUseCase
import ru.yasno.app.domain.profile.LoadProfileDataUseCase
import ru.yasno.app.domain.sno.Sno
import ru.yasno.app.domain.social.DeletePostUseCase
import ru.yasno.app.domain.social.LoadUserPostsUseCase
import ru.yasno.app.domain.social.PostReactionSummary
import ru.yasno.app.domain.social.SocialPost
import ru.yasno.app.domain.social.TogglePostReactionUseCase
import ru.yasno.app.domain.social.withSnoAvatarSnapshot
import ru.yasno.app.domain.social.withUserAvatarSnapshot
import javax.inject.Inject

enum class ProfileTab { INFO, EVENTS, COMMUNITIES }

sealed interface ProfileUiEffect {
    data class ShowMessage(val message: String) : ProfileUiEffect
}

@HiltViewModel
class ProfileViewModel
    @Inject
    constructor(
        private val authRepository: AuthRepository,
        private val loadProfileDataUseCase: LoadProfileDataUseCase,
        private val acceptEventResponsibilityInviteUseCase: AcceptEventResponsibilityInviteUseCase,
        private val declineEventResponsibilityInviteUseCase: DeclineEventResponsibilityInviteUseCase,
        private val loadUserPostsUseCase: LoadUserPostsUseCase,
        private val togglePostReactionUseCase: TogglePostReactionUseCase,
        private val deletePostUseCase: DeletePostUseCase,
        private val avatarUpdateBus: AvatarUpdateBus = AvatarUpdateBus(),
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(ProfileUiState())
        val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

        private val _effects = MutableSharedFlow<ProfileUiEffect>()
        val effects: SharedFlow<ProfileUiEffect> = _effects.asSharedFlow()

        init {
            observeAvatarUpdates()
            viewModelScope.launch {
                authRepository.authState.collect { authState ->
                    _uiState.update {
                        it.copy(
                            user = authState.user,
                            isLoggedIn = authState.isAuthenticated,
                        )
                    }
                    if (authState.isAuthenticated) {
                        loadUserData()
                        authState.user?.id?.let(::loadPersonalPosts)
                    } else {
                        _uiState.update {
                            it.copy(
                                personalPosts = emptyList(),
                                personalPostsError = null,
                                isPersonalPostsLoading = false,
                            )
                        }
                    }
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
                                    personalPosts =
                                        state.personalPosts.map {
                                            it.withUserAvatarSnapshot(update.userId, update.avatarUrl)
                                        },
                                )
                            is AvatarUpdate.Sno ->
                                state.copy(
                                    joinedSnoList =
                                        state.joinedSnoList.map {
                                            if (it.id == update.snoId) it.copy(avatarUrl = update.avatarUrl.orEmpty()) else it
                                        },
                                    subscribedSnoList =
                                        state.subscribedSnoList.map {
                                            if (it.id == update.snoId) it.copy(avatarUrl = update.avatarUrl.orEmpty()) else it
                                        },
                                    personalPosts =
                                        state.personalPosts.map {
                                            it.withSnoAvatarSnapshot(update.snoId, update.avatarUrl)
                                        },
                                )
                        }
                    }
                }
            }
        }

        private fun loadUserData() {
            viewModelScope.launch {
                _uiState.update { it.copy(isLoading = true, loadError = null) }
                val profileData = loadProfileDataUseCase()
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        loadError = profileData.error,
                        responsiblePlannedEvents = profileData.responsiblePlannedEvents,
                        responsibleCompletedEvents = profileData.responsibleCompletedEvents,
                        registeredEvents = profileData.registeredEvents,
                        responsibilityInvites = profileData.responsibilityInvites,
                        joinedSnoList = profileData.joinedSnoList,
                        subscribedSnoList = profileData.subscribedSnoList,
                    )
                }
            }
        }

        fun onRetryLoad() {
            if (_uiState.value.isLoggedIn) {
                loadUserData()
                _uiState.value.user?.id?.let(::loadPersonalPosts)
            }
        }

        private fun loadPersonalPosts(userId: String) {
            viewModelScope.launch {
                _uiState.update { it.copy(isPersonalPostsLoading = true, personalPostsError = null) }
                loadUserPostsUseCase(userId)
                    .onSuccess { posts ->
                        _uiState.update {
                            it.copy(
                                personalPosts = posts,
                                isPersonalPostsLoading = false,
                                personalPostsError = null,
                            )
                        }
                    }
                    .onFailure { error ->
                        _uiState.update {
                            it.copy(
                                isPersonalPostsLoading = false,
                                personalPostsError = error.message ?: "Не удалось загрузить публикации",
                            )
                        }
                    }
            }
        }

        fun onRetryPersonalPosts() {
            _uiState.value.user?.id?.let(::loadPersonalPosts)
        }

        fun onToggleReaction(postId: String) {
            val originalPost = _uiState.value.personalPosts.firstOrNull { it.id == postId } ?: return
            replacePersonalPost(originalPost.withToggledLike())
            viewModelScope.launch {
                togglePostReactionUseCase(originalPost)
                    .onSuccess(::replacePersonalPost)
                    .onFailure { error ->
                        replacePersonalPost(originalPost)
                        _effects.emit(ProfileUiEffect.ShowMessage(error.message ?: "Не удалось обновить реакцию"))
                    }
            }
        }

        fun onDeletePost(post: SocialPost) {
            viewModelScope.launch {
                deletePostUseCase(post)
                    .onSuccess {
                        _uiState.update { state ->
                            state.copy(personalPosts = state.personalPosts.filterNot { it.id == post.id })
                        }
                        _effects.emit(ProfileUiEffect.ShowMessage("Публикация удалена"))
                    }
                    .onFailure { error ->
                        _effects.emit(ProfileUiEffect.ShowMessage(error.message ?: "Не удалось удалить публикацию"))
                    }
            }
        }

        fun onAcceptResponsibilityInvite(invite: EventResponsibilityInvite) {
            handleResponsibilityInvite(invite, accept = true)
        }

        fun onDeclineResponsibilityInvite(invite: EventResponsibilityInvite) {
            handleResponsibilityInvite(invite, accept = false)
        }

        private fun handleResponsibilityInvite(
            invite: EventResponsibilityInvite,
            accept: Boolean,
        ) {
            if (_uiState.value.responsibilityInviteActionId != null) return
            viewModelScope.launch {
                _uiState.update { it.copy(responsibilityInviteActionId = invite.id) }
                val result =
                    if (accept) {
                        acceptEventResponsibilityInviteUseCase(invite.eventId, invite.id)
                    } else {
                        declineEventResponsibilityInviteUseCase(invite.eventId, invite.id)
                    }
                result.onSuccess {
                    _uiState.update { state ->
                        state.copy(
                            responsibilityInviteActionId = null,
                            responsibilityInvites = state.responsibilityInvites.filterNot { item -> item.id == invite.id },
                        )
                    }
                    _effects.emit(
                        ProfileUiEffect.ShowMessage(
                            if (accept) "Вы добавлены в ответственные" else "Приглашение отклонено",
                        ),
                    )
                    loadUserData()
                }.onFailure { error ->
                    _uiState.update { it.copy(responsibilityInviteActionId = null) }
                    _effects.emit(ProfileUiEffect.ShowMessage(error.message ?: "Не удалось обработать приглашение"))
                }
            }
        }

        private fun replacePersonalPost(post: SocialPost) {
            _uiState.update { state ->
                state.copy(personalPosts = state.personalPosts.map { current -> if (current.id == post.id) post else current })
            }
        }
    }

data class ProfileUiState(
    val user: AuthUser? = null,
    val isLoggedIn: Boolean = false,
    val isLoading: Boolean = false,
    val loadError: String? = null,
    val responsiblePlannedEvents: List<Event> = emptyList(),
    val responsibleCompletedEvents: List<Event> = emptyList(),
    val registeredEvents: List<Event> = emptyList(),
    val responsibilityInvites: List<EventResponsibilityInvite> = emptyList(),
    val responsibilityInviteActionId: String? = null,
    val joinedSnoList: List<Sno> = emptyList(),
    val subscribedSnoList: List<Sno> = emptyList(),
    val personalPosts: List<SocialPost> = emptyList(),
    val isPersonalPostsLoading: Boolean = false,
    val personalPostsError: String? = null,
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
