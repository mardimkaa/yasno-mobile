package ru.yasno.app.ui.screen.social

import android.content.Intent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import ru.yasno.app.R
import ru.yasno.app.domain.social.PostComment
import ru.yasno.app.domain.social.SocialPost
import ru.yasno.app.ui.components.EmptyState
import ru.yasno.app.ui.components.ErrorState
import ru.yasno.app.ui.components.LoadingState
import ru.yasno.app.ui.components.SocialPostCard
import ru.yasno.app.ui.components.YasnoAvatar

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun PostDetailScreen(
    onBackClick: () -> Unit,
    onEventClick: (String) -> Unit = {},
    onUserClick: (String) -> Unit = {},
    onSnoClick: (String) -> Unit = {},
    onActivityHistoryClick: ((String, String) -> Unit)? = null,
    onMediaClick: (String, Int) -> Unit = { _, _ -> },
    onDeleted: (String) -> Unit = {},
    viewModel: PostDetailViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    var sharePost by remember { mutableStateOf<SocialPost?>(null) }
    val commentsBringIntoViewRequester = remember { BringIntoViewRequester() }
    val commentFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is PostDetailEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.message)
                is PostDetailEffect.CloseWithMessage -> onDeleted(effect.message)
            }
        }
    }

    LaunchedEffect(uiState.shouldFocusComments, uiState.post?.id) {
        if (uiState.shouldFocusComments && uiState.post != null) {
            commentsBringIntoViewRequester.bringIntoView()
            commentFocusRequester.requestFocus()
            viewModel.onCommentsFocusConsumed()
        }
    }

    sharePost?.let { post ->
        PostShareDialog(
            post = post,
            onRepost = {
                viewModel.repost()
                sharePost = null
            },
            onShareLink = {
                val intent =
                    Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, "https://api.yasno.ru/post/${post.id}")
                    }
                context.startActivity(Intent.createChooser(intent, context.getString(R.string.post_share_title)))
                sharePost = null
            },
            onDismiss = { sharePost = null },
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.post_detail_title)) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.nav_back))
                    }
                },
                windowInsets = WindowInsets(0, 0, 0, 0),
            )
        },
    ) { padding ->
        when {
            uiState.isLoading -> LoadingState(modifier = Modifier.padding(padding))
            uiState.error != null -> ErrorState(uiState.error!!, onRetry = viewModel::load, modifier = Modifier.padding(padding))
            uiState.post == null -> EmptyState("Публикация не найдена", onRetry = viewModel::load, modifier = Modifier.padding(padding))
            else -> {
                val post = uiState.post!!
                Column(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .padding(padding)
                            .imePadding()
                            .verticalScroll(rememberScrollState())
                            .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SocialPostCard(
                        post = post,
                        maxBodyLines = Int.MAX_VALUE,
                        onAuthorClick = onUserClick,
                        onSnoClick = onSnoClick,
                        onAttachedEventClick = onEventClick,
                        onReactionClick = { viewModel.toggleReaction() },
                        onCommentClick = {},
                        onShareClick = { sharePost = it },
                        onMediaClick = onMediaClick,
                        onDeleteClick = { viewModel.deletePost() },
                    )

                    ModerationActions(
                        post = post,
                        conflictMessage = uiState.conflictMessage,
                        isActionInProgress = uiState.isActionInProgress,
                        onRefresh = viewModel::load,
                        onHide = viewModel::hide,
                        onDelete = viewModel::deletePost,
                        onRestore = viewModel::restore,
                        onReport = viewModel::report,
                        onOpenHistory =
                            onActivityHistoryClick?.let { callback ->
                                { callback(post.id, post.snoName ?: post.authorName) }
                            },
                    )

                    CommentsSection(
                        uiState = uiState,
                        onBodyChange = viewModel::onCommentBodyChange,
                        onSend = viewModel::sendComment,
                        onDelete = viewModel::deleteComment,
                        onLoadMore = viewModel::loadMoreComments,
                        focusRequester = commentFocusRequester,
                        bringIntoViewRequester = commentsBringIntoViewRequester,
                    )
                }
            }
        }
    }
}

@Composable
private fun ModerationActions(
    post: SocialPost,
    conflictMessage: String?,
    isActionInProgress: Boolean,
    onRefresh: () -> Unit,
    onHide: () -> Unit,
    onDelete: () -> Unit,
    onRestore: () -> Unit,
    onReport: () -> Unit,
    onOpenHistory: (() -> Unit)? = null,
) {
    conflictMessage?.let {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(it, color = MaterialTheme.colorScheme.error)
            OutlinedButton(onClick = onRefresh, enabled = !isActionInProgress) {
                Text(stringResource(R.string.conflict_refresh))
            }
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (post.canDelete) {
            OutlinedButton(onClick = onDelete, enabled = !isActionInProgress) {
                Text(stringResource(R.string.post_delete_title))
            }
        }
        if (post.canHide) {
            OutlinedButton(onClick = onHide, enabled = !isActionInProgress) { Text("Скрыть") }
        }
        if (post.canRestore) {
            Button(onClick = onRestore, enabled = !isActionInProgress) { Text("Восстановить") }
        }
        OutlinedButton(onClick = onReport, enabled = !isActionInProgress) { Text("Пожаловаться") }
    }
    if (post.canViewHistory && onOpenHistory != null) {
        TextButton(onClick = onOpenHistory, enabled = !isActionInProgress) {
            Text(stringResource(R.string.activity_open_all))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CommentsSection(
    uiState: PostDetailUiState,
    onBodyChange: (String) -> Unit,
    onSend: () -> Unit,
    onDelete: (PostComment) -> Unit,
    onLoadMore: () -> Unit,
    focusRequester: FocusRequester,
    bringIntoViewRequester: BringIntoViewRequester,
) {
    Card(
        modifier =
            Modifier
                .fillMaxWidth()
                .bringIntoViewRequester(bringIntoViewRequester),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.post_comments_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = uiState.commentBody,
                    onValueChange = onBodyChange,
                    modifier =
                        Modifier
                            .weight(1f)
                            .focusRequester(focusRequester),
                    placeholder = { Text(stringResource(R.string.post_comment_hint)) },
                    maxLines = 4,
                    shape = RoundedCornerShape(12.dp),
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
            Button(
                onClick = onSend,
                enabled = uiState.commentBody.isNotBlank() && !uiState.isSendingComment,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
            ) {
                if (uiState.isSendingComment) {
                    CircularProgressIndicator(strokeWidth = 2.dp)
                } else {
                    Text(stringResource(R.string.post_comment_send))
                }
            }

            uiState.commentsError?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            when {
                uiState.isCommentsLoading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
                uiState.commentsError != null && uiState.comments.isEmpty() -> Unit
                uiState.comments.isEmpty() ->
                    Text(
                        text = stringResource(R.string.post_comments_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                    )
                else -> {
                    uiState.comments.forEach { comment ->
                        CommentRow(comment = comment, onDelete = onDelete)
                    }
                    if (uiState.commentsHasMore) {
                        TextButton(
                            onClick = onLoadMore,
                            enabled = !uiState.isCommentsLoadingMore,
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        ) {
                            Text(stringResource(R.string.post_comments_load_more))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommentRow(
    comment: PostComment,
    onDelete: (PostComment) -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            YasnoAvatar(
                seed = comment.authorName,
                avatarUrl = comment.authorProfileImageUrl,
                size = 32.dp,
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = comment.authorName,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = comment.body,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (comment.canDelete) {
                TextButton(onClick = { onDelete(comment) }) {
                    Text(stringResource(R.string.post_comment_delete))
                }
            }
        }
    }
}

@Composable
private fun PostShareDialog(
    post: SocialPost,
    onRepost: () -> Unit,
    onShareLink: () -> Unit,
    onDismiss: () -> Unit,
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.post_share_title)) },
        text = {
            Text(
                text = post.body.take(120).ifBlank { post.snoName ?: post.authorName },
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        },
        confirmButton = {
            TextButton(onClick = onRepost, enabled = post.canRepost) {
                Text(stringResource(R.string.post_share_repost))
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onShareLink) {
                    Text(stringResource(R.string.post_share_link))
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.post_share_cancel))
                }
            }
        },
    )
}
