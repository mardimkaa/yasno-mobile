package ru.yasno.app.ui.screen.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.yasno.app.auth.AuthRepository
import ru.yasno.app.auth.AuthUser
import ru.yasno.app.data.shared.AvatarUpdate
import ru.yasno.app.data.shared.AvatarUpdateBus
import ru.yasno.app.domain.events.ApplicationStatus
import ru.yasno.app.domain.events.Event
import ru.yasno.app.domain.events.EventRegistrationAction
import ru.yasno.app.domain.events.EventRegistrationResult
import ru.yasno.app.domain.events.EventStatus
import ru.yasno.app.domain.events.RegisterForEventUseCase
import ru.yasno.app.domain.social.DeletePostUseCase
import ru.yasno.app.domain.social.FeedItem
import ru.yasno.app.domain.social.LoadFeedPageUseCase
import ru.yasno.app.domain.social.PostReactionSummary
import ru.yasno.app.domain.social.RepostPostUseCase
import ru.yasno.app.domain.social.SocialPost
import ru.yasno.app.domain.social.TogglePostReactionUseCase
import ru.yasno.app.domain.social.withSnoAvatarSnapshot
import ru.yasno.app.domain.social.withUserAvatarSnapshot
import javax.inject.Inject

@HiltViewModel
class HomeViewModel
    @Inject
    constructor(
        private val loadFeedPageUseCase: LoadFeedPageUseCase,
        private val togglePostReactionUseCase: TogglePostReactionUseCase,
        private val deletePostUseCase: DeletePostUseCase,
        private val repostPostUseCase: RepostPostUseCase,
        private val registerForEventUseCase: RegisterForEventUseCase,
        private val authRepository: AuthRepository,
        private val avatarUpdateBus: AvatarUpdateBus = AvatarUpdateBus(),
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(HomeUiState())
        val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

        init {
            observeAuthUser()
            observeAvatarUpdates()
            load()
        }

        private fun observeAuthUser() {
            viewModelScope.launch {
                authRepository.authState.collect { authState ->
                    _uiState.update { it.copy(authUser = authState.user) }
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
                                    socialFeedItems =
                                        state.socialFeedItems.map {
                                            it.withUserAvatarSnapshot(update.userId, update.avatarUrl)
                                        },
                                )
                            is AvatarUpdate.Sno ->
                                state.copy(
                                    socialFeedItems =
                                        state.socialFeedItems.map {
                                            it.withSnoAvatarSnapshot(update.snoId, update.avatarUrl)
                                        },
                                )
                        }
                    }
                }
            }
        }

        fun load(forceRefresh: Boolean = false) {
            viewModelScope.launch {
                val showFullLoading = _uiState.value.socialFeedItems.isEmpty() && !_uiState.value.isRefreshing
                _uiState.update {
                    it.copy(
                        isLoading = showFullLoading,
                        error = null,
                        socialFeedPaginationError = null,
                    )
                }

                loadFeedPageUseCase(cursor = null, limit = 20)
                    .onSuccess { page ->
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                isRefreshing = false,
                                socialFeedItems = page.items,
                                socialFeedNextCursor = page.nextCursor,
                                socialFeedHasMore = page.hasMore,
                                isSocialFeedLoadingMore = false,
                                socialFeedPaginationError = null,
                                error = null,
                                refreshError = null,
                            )
                        }
                    }
                    .onFailure { error ->
                        val message = error.message ?: "Ошибка загрузки"
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                isRefreshing = false,
                                error = if (it.socialFeedItems.isEmpty()) message else null,
                                refreshError = if (it.socialFeedItems.isNotEmpty() || forceRefresh) message else null,
                            )
                        }
                    }
            }
        }

        fun onRefresh() {
            _uiState.update { it.copy(isRefreshing = true) }
            load(forceRefresh = true)
        }

        fun loadNextSocialFeedPage() {
            val state = _uiState.value
            val cursor = state.socialFeedNextCursor
            if (!state.socialFeedHasMore || state.isSocialFeedLoadingMore || cursor.isNullOrBlank()) return
            viewModelScope.launch {
                _uiState.update { it.copy(isSocialFeedLoadingMore = true, socialFeedPaginationError = null) }
                loadFeedPageUseCase(cursor = cursor, limit = 20)
                    .onSuccess { page ->
                        _uiState.update {
                            it.copy(
                                socialFeedItems = it.socialFeedItems + page.items,
                                socialFeedNextCursor = page.nextCursor,
                                socialFeedHasMore = page.hasMore,
                                isSocialFeedLoadingMore = false,
                                socialFeedPaginationError = null,
                            )
                        }
                    }
                    .onFailure { error ->
                        _uiState.update {
                            it.copy(
                                isSocialFeedLoadingMore = false,
                                socialFeedPaginationError = error.message ?: "Не удалось загрузить продолжение ленты",
                            )
                        }
                    }
            }
        }

        fun onToggleReaction(postId: String) {
            val originalPost =
                _uiState.value.socialFeedItems
                    .firstNotNullOfOrNull { item -> item.post?.takeIf { it.id == postId } }
                    ?: return
            val optimisticPost = originalPost.withToggledLike()
            replacePostInFeed(optimisticPost)

            viewModelScope.launch {
                togglePostReactionUseCase(originalPost)
                    .onSuccess { updated -> replacePostInFeed(updated) }
                    .onFailure { error ->
                        replacePostInFeed(originalPost)
                        _uiState.update {
                            it.copy(refreshError = error.message ?: "Не удалось обновить реакцию")
                        }
                    }
            }
        }

        fun onRepost(
            postId: String,
            body: String = "",
        ) {
            viewModelScope.launch {
                repostPostUseCase(postId, body)
                    .onSuccess { post ->
                        _uiState.update { state ->
                            state.copy(
                                socialFeedItems = listOf(post.toFeedItem()) + state.socialFeedItems,
                                refreshError = "Репост опубликован",
                            )
                        }
                    }
                    .onFailure { error ->
                        _uiState.update {
                            it.copy(refreshError = error.message ?: "Не удалось сделать репост")
                        }
                    }
            }
        }

        fun onDeletePost(post: SocialPost) {
            viewModelScope.launch {
                deletePostUseCase(post)
                    .onSuccess {
                        _uiState.update { state ->
                            state.copy(
                                socialFeedItems = state.socialFeedItems.filterNot { it.post?.id == post.id },
                                refreshError = "Публикация удалена",
                            )
                        }
                    }
                    .onFailure { error ->
                        _uiState.update {
                            it.copy(refreshError = error.message ?: "Не удалось удалить публикацию")
                        }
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
                _uiState.update { it.copy(refreshError = "Все места заняты") }
                return
            }
            val optimistic = event.withPendingApplication()
            replaceEventInFeed(optimistic)
            viewModelScope.launch {
                when (val result = registerForEventUseCase(event, event.applicationStatus)) {
                    is EventRegistrationResult.Success -> {
                        replaceEventInFeed(result.event)
                        _uiState.update {
                            it.copy(
                                refreshError =
                                    when (result.action) {
                                        EventRegistrationAction.APPLICATION_SUBMITTED -> "Заявка отправлена на рассмотрение"
                                        EventRegistrationAction.APPLICATION_WITHDRAWN -> "Заявка отозвана"
                                        EventRegistrationAction.UNREGISTERED -> "Регистрация отменена"
                                    },
                            )
                        }
                    }
                    EventRegistrationResult.EventFull -> {
                        replaceEventInFeed(event)
                        _uiState.update { it.copy(refreshError = "Все места заняты") }
                    }
                    is EventRegistrationResult.Failure -> {
                        replaceEventInFeed(event)
                        _uiState.update { it.copy(refreshError = result.message) }
                    }
                }
            }
        }

        fun consumeRefreshError() {
            _uiState.update { it.copy(refreshError = null) }
        }

        private fun replacePostInFeed(post: SocialPost) {
            _uiState.update { state ->
                state.copy(
                    socialFeedItems =
                        state.socialFeedItems.map { item ->
                            if (item.post?.id == post.id) item.copy(post = post) else item
                        },
                )
            }
        }

        private fun replaceEventInFeed(event: Event) {
            _uiState.update { state ->
                state.copy(
                    socialFeedItems =
                        state.socialFeedItems.map { item ->
                            if (item.event?.id == event.id) item.copy(event = event) else item
                        },
                )
            }
        }
    }

private fun SocialPost.toFeedItem(): FeedItem =
    FeedItem(
        id = "post_$id",
        itemType = "POST_CREATED",
        sourceType = snoId?.let { "SNO" } ?: "USER",
        sourceId = snoId ?: authorUserId,
        sourceName = snoName ?: authorName,
        targetType = "POST",
        targetId = id,
        actorUserId = authorUserId,
        actorName = authorName,
        snoId = snoId.orEmpty(),
        snoName = snoName.orEmpty(),
        postId = id,
        summary = "Публикация",
        createdAt = createdAt,
        post = this,
    )

private fun SocialPost.withToggledLike(): SocialPost {
    val isLiked = viewerReaction == "LIKE"
    val nextCount =
        if (isLiked) {
            (reactionSummary.likesCount - 1).coerceAtLeast(0)
        } else {
            reactionSummary.likesCount + 1
        }
    return copy(
        viewerReaction = if (isLiked) null else "LIKE",
        reactionSummary = PostReactionSummary(likesCount = nextCount),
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

data class HomeUiState(
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val authUser: AuthUser? = null,
    val error: String? = null,
    val refreshError: String? = null,
    val socialFeedItems: List<FeedItem> = emptyList(),
    val socialFeedNextCursor: String? = null,
    val socialFeedHasMore: Boolean = false,
    val isSocialFeedLoadingMore: Boolean = false,
    val socialFeedPaginationError: String? = null,
)
