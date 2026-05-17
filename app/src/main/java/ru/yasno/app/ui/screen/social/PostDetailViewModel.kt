package ru.yasno.app.ui.screen.social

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
import ru.yasno.app.domain.social.CreatePostCommentUseCase
import ru.yasno.app.domain.social.DeletePostCommentUseCase
import ru.yasno.app.domain.social.DeletePostUseCase
import ru.yasno.app.domain.social.HidePostUseCase
import ru.yasno.app.domain.social.LoadPostCommentsUseCase
import ru.yasno.app.domain.social.LoadPostUseCase
import ru.yasno.app.domain.social.PostComment
import ru.yasno.app.domain.social.PostReactionSummary
import ru.yasno.app.domain.social.ReportContentUseCase
import ru.yasno.app.domain.social.RepostPostUseCase
import ru.yasno.app.domain.social.RestorePostUseCase
import ru.yasno.app.domain.social.SocialPost
import ru.yasno.app.domain.social.TogglePostReactionUseCase
import ru.yasno.app.domain.social.VersionConflict
import timber.log.Timber
import javax.inject.Inject

sealed interface PostDetailEffect {
    data class ShowMessage(val message: String) : PostDetailEffect

    data class CloseWithMessage(val message: String) : PostDetailEffect
}

@HiltViewModel
class PostDetailViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val loadPostUseCase: LoadPostUseCase,
        private val loadPostCommentsUseCase: LoadPostCommentsUseCase,
        private val createPostCommentUseCase: CreatePostCommentUseCase,
        private val deletePostCommentUseCase: DeletePostCommentUseCase,
        private val deletePostUseCase: DeletePostUseCase,
        private val togglePostReactionUseCase: TogglePostReactionUseCase,
        private val repostPostUseCase: RepostPostUseCase,
        private val hidePostUseCase: HidePostUseCase,
        private val restorePostUseCase: RestorePostUseCase,
        private val reportContentUseCase: ReportContentUseCase,
    ) : ViewModel() {
        private val postId: String = savedStateHandle["postId"] ?: ""
        private val focusCommentsOnOpen: Boolean = savedStateHandle["focusComments"] ?: false
        private val _uiState = MutableStateFlow(PostDetailUiState())
        val uiState: StateFlow<PostDetailUiState> = _uiState.asStateFlow()
        private val _effects = MutableSharedFlow<PostDetailEffect>()
        val effects: SharedFlow<PostDetailEffect> = _effects.asSharedFlow()

        init {
            load()
        }

        fun load() {
            if (postId.isBlank()) {
                _uiState.update { it.copy(error = "Некорректная ссылка на публикацию") }
                return
            }
            viewModelScope.launch {
                Timber.d("PostDetail: load postId=%s", postId)
                _uiState.update {
                    it.copy(
                        isLoading = true,
                        error = null,
                        conflictMessage = null,
                        commentsError = null,
                    )
                }
                loadPostUseCase(postId)
                    .onSuccess { post ->
                        Timber.d("PostDetail: loaded postId=%s mediaCount=%d", post.id, post.media.size)
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                post = post,
                                shouldFocusComments = focusCommentsOnOpen,
                            )
                        }
                        loadComments(refresh = true)
                    }
                    .onFailure { error ->
                        Timber.w(error, "PostDetail: load failed postId=%s", postId)
                        _uiState.update { it.copy(isLoading = false, error = error.message ?: "Ошибка загрузки") }
                    }
            }
        }

        fun loadMoreComments() {
            val state = _uiState.value
            if (!state.commentsHasMore || state.isCommentsLoadingMore || state.commentsNextCursor.isNullOrBlank()) return
            loadComments(refresh = false)
        }

        fun onCommentBodyChange(value: String) {
            if (value.length <= 1000) {
                _uiState.update { it.copy(commentBody = value, commentsError = null) }
            }
        }

        fun sendComment() {
            val body = _uiState.value.commentBody.trim()
            if (body.isBlank() || _uiState.value.isSendingComment) return
            val targetPostId = _uiState.value.post?.id ?: postId
            viewModelScope.launch {
                Timber.d("PostDetail: send comment postId=%s bodyChars=%d", targetPostId, body.length)
                _uiState.update { it.copy(isSendingComment = true, commentsError = null) }
                createPostCommentUseCase(targetPostId, body)
                    .onSuccess { comment ->
                        Timber.d("PostDetail: comment created commentId=%s postId=%s", comment.id, targetPostId)
                        _uiState.update {
                            it.copy(
                                isSendingComment = false,
                                commentBody = "",
                                comments = listOf(comment) + it.comments,
                                post = it.post?.copy(commentsCount = it.post.commentsCount + 1),
                            )
                        }
                    }
                    .onFailure { error ->
                        Timber.w(error, "PostDetail: send comment failed postId=%s", targetPostId)
                        _uiState.update {
                            it.copy(
                                isSendingComment = false,
                                commentsError = error.message ?: "Не удалось отправить комментарий",
                            )
                        }
                    }
            }
        }

        fun deleteComment(comment: PostComment) {
            if (!comment.canDelete) return
            val targetPostId = _uiState.value.post?.id ?: postId
            viewModelScope.launch {
                deletePostCommentUseCase(targetPostId, comment)
                    .onSuccess {
                        _uiState.update { state ->
                            state.copy(
                                comments = state.comments.filterNot { it.id == comment.id },
                                post =
                                    state.post?.copy(
                                        commentsCount = (state.post.commentsCount - 1).coerceAtLeast(0),
                                    ),
                            )
                        }
                    }
                    .onFailure { error ->
                        _effects.emit(PostDetailEffect.ShowMessage(error.message ?: "Не удалось удалить комментарий"))
                    }
            }
        }

        fun toggleReaction() {
            val original = _uiState.value.post ?: return
            _uiState.update { it.copy(post = original.withToggledLike()) }
            viewModelScope.launch {
                togglePostReactionUseCase(original)
                    .onSuccess { updated -> _uiState.update { it.copy(post = updated) } }
                    .onFailure { error ->
                        _uiState.update { it.copy(post = original) }
                        _effects.emit(PostDetailEffect.ShowMessage(error.message ?: "Не удалось обновить реакцию"))
                    }
            }
        }

        fun repost(body: String = "") {
            viewModelScope.launch {
                repostPostUseCase(postId, body)
                    .onSuccess {
                        _uiState.update { state ->
                            state.copy(post = state.post?.copy(repostsCount = state.post.repostsCount + 1))
                        }
                        _effects.emit(PostDetailEffect.ShowMessage("Репост опубликован"))
                    }
                    .onFailure { error ->
                        _effects.emit(PostDetailEffect.ShowMessage(error.message ?: "Не удалось сделать репост"))
                    }
            }
        }

        fun hide() = act { post -> hidePostUseCase(post) }

        fun deletePost() {
            val post = _uiState.value.post ?: return
            viewModelScope.launch {
                _uiState.update { it.copy(isActionInProgress = true) }
                deletePostUseCase(post)
                    .onSuccess {
                        _uiState.update { it.copy(isActionInProgress = false) }
                        _effects.emit(PostDetailEffect.CloseWithMessage("Публикация удалена"))
                    }
                    .onFailure { error ->
                        _uiState.update { it.copy(isActionInProgress = false) }
                        _effects.emit(PostDetailEffect.ShowMessage(error.message ?: "Не удалось удалить публикацию"))
                    }
            }
        }

        fun restore() = act { post -> restorePostUseCase(post) }

        fun onCommentsFocusConsumed() {
            _uiState.update { it.copy(shouldFocusComments = false) }
        }

        fun report() {
            val post = _uiState.value.post ?: return
            viewModelScope.launch {
                reportContentUseCase("post", post.id, "OTHER")
                    .onSuccess { _effects.emit(PostDetailEffect.ShowMessage("Жалоба отправлена")) }
                    .onFailure { _effects.emit(PostDetailEffect.ShowMessage(it.message ?: "Не удалось отправить жалобу")) }
            }
        }

        private fun loadComments(refresh: Boolean) {
            viewModelScope.launch {
                val targetPostId = _uiState.value.post?.id ?: postId
                val cursor = if (refresh) null else _uiState.value.commentsNextCursor
                if (refresh) {
                    _uiState.update { it.copy(isCommentsLoading = true, commentsError = null) }
                } else {
                    _uiState.update { it.copy(isCommentsLoadingMore = true, commentsError = null) }
                }
                Timber.d(
                    "PostDetail: load comments postId=%s refresh=%s cursor=%s",
                    targetPostId,
                    refresh,
                    cursor ?: "<none>",
                )
                loadPostCommentsUseCase(targetPostId, cursor, 20)
                    .onSuccess { page ->
                        Timber.d(
                            "PostDetail: comments loaded postId=%s count=%d nextCursor=%s",
                            targetPostId,
                            page.items.size,
                            page.nextCursor ?: "<none>",
                        )
                        _uiState.update {
                            it.copy(
                                isCommentsLoading = false,
                                isCommentsLoadingMore = false,
                                comments = if (refresh) page.items else it.comments + page.items,
                                commentsNextCursor = page.nextCursor,
                                commentsHasMore = page.hasMore,
                            )
                        }
                    }
                    .onFailure { error ->
                        Timber.w(error, "PostDetail: comments load failed postId=%s", targetPostId)
                        _uiState.update {
                            it.copy(
                                isCommentsLoading = false,
                                isCommentsLoadingMore = false,
                                commentsError = error.message ?: "Не удалось загрузить комментарии",
                            )
                        }
                    }
            }
        }

        private fun act(block: suspend (SocialPost) -> Result<SocialPost>) {
            val post = _uiState.value.post ?: return
            viewModelScope.launch {
                _uiState.update { it.copy(isActionInProgress = true, conflictMessage = null) }
                block(post)
                    .onSuccess { updated ->
                        _uiState.update { it.copy(isActionInProgress = false, post = updated) }
                    }
                    .onFailure { error ->
                        if (error is VersionConflict) {
                            _uiState.update {
                                it.copy(
                                    isActionInProgress = false,
                                    conflictMessage = error.toPostConflictMessage(),
                                )
                            }
                        } else {
                            _uiState.update { it.copy(isActionInProgress = false) }
                            _effects.emit(PostDetailEffect.ShowMessage(error.message ?: "Ошибка действия"))
                        }
                    }
            }
        }
    }

data class PostDetailUiState(
    val isLoading: Boolean = false,
    val isActionInProgress: Boolean = false,
    val post: SocialPost? = null,
    val comments: List<PostComment> = emptyList(),
    val isCommentsLoading: Boolean = false,
    val isCommentsLoadingMore: Boolean = false,
    val commentsNextCursor: String? = null,
    val commentsHasMore: Boolean = false,
    val commentsError: String? = null,
    val commentBody: String = "",
    val isSendingComment: Boolean = false,
    val error: String? = null,
    val conflictMessage: String? = null,
    val shouldFocusComments: Boolean = false,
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

private fun VersionConflict.toPostConflictMessage(): String =
    buildString {
        append(message.ifBlank { "Публикация изменилась другим пользователем" })
        if (actualVersion > 0) {
            append(". Актуальная версия: ")
            append(actualVersion)
            expectedVersion?.let {
                append(", ваша версия: ")
                append(it)
            }
        }
        if (conflictingFields.isNotEmpty()) {
            append(". Изменены поля: ")
            append(conflictingFields.joinToString())
        }
        if (serverUpdatedAt.isNotBlank()) {
            append(". Обновлено: ")
            append(serverUpdatedAt)
        }
        append(". Обновите экран и повторите действие.")
    }
