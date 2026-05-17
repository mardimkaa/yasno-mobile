package ru.yasno.app.ui.screen.home

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import ru.yasno.app.R
import ru.yasno.app.domain.social.FeedItem
import ru.yasno.app.domain.social.SocialPost
import ru.yasno.app.ui.components.EmptyState
import ru.yasno.app.ui.components.ErrorState
import ru.yasno.app.ui.components.FeedEventCard
import ru.yasno.app.ui.components.LoadingState
import ru.yasno.app.ui.components.SocialPostCard
import ru.yasno.app.ui.theme.YasnoAvatarEnd
import ru.yasno.app.ui.theme.YasnoAvatarStart

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onEventClick: (String) -> Unit,
    onPostClick: (String) -> Unit = {},
    onPostCommentClick: (String) -> Unit = onPostClick,
    onSnoClick: (String) -> Unit = {},
    onUserClick: (String) -> Unit = {},
    onProfileClick: () -> Unit = {},
    onMessageUserClick: (String) -> Unit = {},
    onSearchClick: () -> Unit = {},
    onCreatePostClick: () -> Unit = {},
    onMediaClick: (String, Int) -> Unit = { _, _ -> },
    onNotificationsClick: () -> Unit = {},
    notificationUnreadCount: Long = 0,
    externalMessage: String? = null,
    onExternalMessageConsumed: () -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    var sharePost by remember { mutableStateOf<SocialPost?>(null) }

    LaunchedEffect(uiState.refreshError) {
        uiState.refreshError?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeRefreshError()
        }
    }

    LaunchedEffect(externalMessage) {
        externalMessage?.let {
            viewModel.load(forceRefresh = true)
            snackbarHostState.showSnackbar(it)
            onExternalMessageConsumed()
        }
    }

    sharePost?.let { post ->
        SharePostDialog(
            post = post,
            onRepost = {
                viewModel.onRepost(post.id)
                sharePost = null
            },
            onShareLink = {
                val shareIntent =
                    Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, "https://api.yasno.ru/post/${post.id}")
                    }
                context.startActivity(Intent.createChooser(shareIntent, context.getString(R.string.post_share_title)))
                sharePost = null
            },
            onDismiss = { sharePost = null },
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { paddingValues ->
        when {
            uiState.isLoading && uiState.socialFeedItems.isEmpty() ->
                LoadingState(
                    modifier = Modifier.padding(paddingValues),
                )
            uiState.error != null && uiState.socialFeedItems.isEmpty() ->
                ErrorState(
                    message = uiState.error!!,
                    onRetry = { viewModel.load() },
                    modifier = Modifier.padding(paddingValues),
                )
            else ->
                PullToRefreshBox(
                    isRefreshing = uiState.isRefreshing,
                    onRefresh = viewModel::onRefresh,
                    modifier = Modifier.padding(paddingValues),
                ) {
                    HomeContent(
                        uiState = uiState,
                        onEventClick = onEventClick,
                        onPostClick = onPostClick,
                        onSnoClick = onSnoClick,
                        onUserClick = onUserClick,
                        onProfileClick = onProfileClick,
                        onMessageUserClick = onMessageUserClick,
                        onSearchClick = onSearchClick,
                        onCreatePostClick = onCreatePostClick,
                        onReactionClick = viewModel::onToggleReaction,
                        onCommentClick = onPostCommentClick,
                        onShareClick = { post -> sharePost = post },
                        onMediaClick = onMediaClick,
                        onDeleteClick = viewModel::onDeletePost,
                        onToggleEventRegistration = viewModel::onToggleEventRegistration,
                        onNotificationsClick = onNotificationsClick,
                        notificationUnreadCount = notificationUnreadCount,
                        onLoadNextSocialFeedPage = viewModel::loadNextSocialFeedPage,
                        onRetry = { viewModel.load() },
                    )
                }
        }
    }
}

@Composable
internal fun HomeContent(
    uiState: HomeUiState,
    onEventClick: (String) -> Unit,
    onPostClick: (String) -> Unit = {},
    onSnoClick: (String) -> Unit = {},
    onUserClick: (String) -> Unit = {},
    onProfileClick: () -> Unit = {},
    onMessageUserClick: (String) -> Unit = {},
    onSearchClick: () -> Unit = {},
    onCreatePostClick: () -> Unit = {},
    onReactionClick: (String) -> Unit = {},
    onCommentClick: (String) -> Unit = {},
    onShareClick: (SocialPost) -> Unit = {},
    onMediaClick: (String, Int) -> Unit = { _, _ -> },
    onDeleteClick: (SocialPost) -> Unit = {},
    onToggleEventRegistration: (ru.yasno.app.domain.events.Event) -> Unit = {},
    onNotificationsClick: () -> Unit = {},
    notificationUnreadCount: Long = 0,
    onLoadNextSocialFeedPage: () -> Unit = {},
    onRetry: () -> Unit = {},
) {
    LazyColumn(
        modifier =
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
    ) {
        item(key = "header", contentType = "header") {
            HomeHeader(
                uiState = uiState,
                onProfileClick = onProfileClick,
                onSearchClick = onSearchClick,
                onNotificationsClick = onNotificationsClick,
                notificationUnreadCount = notificationUnreadCount,
            )
        }

        item(key = "composer_cta", contentType = "composer_cta") {
            HomeComposerEntry(
                uiState = uiState,
                onClick = onCreatePostClick,
            )
            Spacer(modifier = Modifier.height(8.dp))
        }

        item(key = "feed_header", contentType = "section_header") {
            SectionHeader(stringResource(R.string.nav_feed))
        }

        if (uiState.socialFeedItems.isEmpty()) {
            item(key = "empty_feed", contentType = "empty") {
                EmptyState(
                    message = stringResource(R.string.home_feed_empty),
                    onRetry = onRetry,
                )
            }
        } else {
            items(
                items = uiState.socialFeedItems,
                key = { "feed_${it.id}" },
                contentType = { "feed_item" },
            ) { item ->
                SocialFeedCard(
                    item = item,
                    onEventClick = onEventClick,
                    onPostClick = onPostClick,
                    onSnoClick = onSnoClick,
                    onUserClick = onUserClick,
                    onReactionClick = onReactionClick,
                    onCommentClick = onCommentClick,
                    onShareClick = onShareClick,
                    onMediaClick = onMediaClick,
                    onMessageUserClick = onMessageUserClick,
                    onDeleteClick = onDeleteClick,
                    onToggleEventRegistration = onToggleEventRegistration,
                    currentUserId = uiState.authUser?.id,
                )
            }
            if (uiState.socialFeedHasMore || uiState.isSocialFeedLoadingMore || uiState.socialFeedPaginationError != null) {
                item(key = "feed_pagination", contentType = "feed_pagination") {
                    SocialFeedPagination(
                        isLoading = uiState.isSocialFeedLoadingMore,
                        error = uiState.socialFeedPaginationError,
                        onLoadMore = onLoadNextSocialFeedPage,
                    )
                }
            }
        }

        item(key = "bottom_spacer") { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun HomeComposerEntry(
    uiState: HomeUiState,
    onClick: () -> Unit,
) {
    Card(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 4.dp)
                .clickable(role = Role.Button, onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(YasnoAvatarStart, YasnoAvatarEnd),
                            ),
                        ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text =
                        uiState.authUser?.let { user ->
                            buildString {
                                if (user.lastName.isNotBlank()) append(user.lastName.first())
                                if (user.firstName.isNotBlank()) append(user.firstName.first())
                            }
                        }.orEmpty().ifBlank { "Я" },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimary,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.home_create_post_hint),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
            )
            Icon(
                imageVector = Icons.Default.Image,
                contentDescription = stringResource(R.string.home_create_post_image),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun HomeHeader(
    uiState: HomeUiState,
    onProfileClick: () -> Unit,
    onSearchClick: () -> Unit,
    onNotificationsClick: () -> Unit,
    notificationUnreadCount: Long,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onProfileClick)
                .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(YasnoAvatarStart, YasnoAvatarEnd),
                        ),
                    ),
            contentAlignment = Alignment.Center,
        ) {
            val user = uiState.authUser
            Text(
                text =
                    buildString {
                        if (user != null) {
                            if (user.lastName.isNotEmpty()) append(user.lastName.first())
                            if (user.firstName.isNotEmpty()) append(user.firstName.first())
                        }
                    },
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimary,
                fontWeight = FontWeight.Bold,
            )
        }

        Spacer(modifier = Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = uiState.authUser?.lastName.orEmpty(),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = uiState.authUser?.firstName.orEmpty(),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            IconButton(onClick = onSearchClick) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = stringResource(R.string.search_title),
                )
            }
            IconButton(onClick = onNotificationsClick) {
                if (notificationUnreadCount > 0) {
                    BadgedBox(
                        badge = {
                            Badge {
                                Text(notificationUnreadCount.coerceAtMost(99).toString())
                            }
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Default.Notifications,
                            contentDescription = stringResource(R.string.nav_notifications),
                        )
                    }
                } else {
                    Icon(
                        imageVector = Icons.Default.Notifications,
                        contentDescription = stringResource(R.string.nav_notifications),
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
    )
    Spacer(modifier = Modifier.height(8.dp))
}

@Composable
private fun SocialFeedPagination(
    isLoading: Boolean,
    error: String?,
    onLoadMore: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (error != null) {
            Text(
                text = error,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
            Spacer(modifier = Modifier.height(6.dp))
        }
        Button(
            onClick = onLoadMore,
            enabled = !isLoading,
            shape = RoundedCornerShape(10.dp),
        ) {
            if (isLoading) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.home_feed_loading_more))
            } else {
                Text(
                    stringResource(
                        if (error == null) R.string.home_feed_load_more else R.string.home_feed_retry_more,
                    ),
                )
            }
        }
    }
}

@Composable
private fun SocialFeedCard(
    item: FeedItem,
    onEventClick: (String) -> Unit,
    onPostClick: (String) -> Unit,
    onSnoClick: (String) -> Unit,
    onUserClick: (String) -> Unit,
    onReactionClick: (String) -> Unit,
    onCommentClick: (String) -> Unit,
    onShareClick: (SocialPost) -> Unit,
    onMediaClick: (String, Int) -> Unit,
    onMessageUserClick: (String) -> Unit,
    onDeleteClick: (SocialPost) -> Unit,
    onToggleEventRegistration: (ru.yasno.app.domain.events.Event) -> Unit,
    currentUserId: String?,
) {
    item.post?.let { post ->
        SocialPostCard(
            post = post,
            currentUserId = currentUserId,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
            sourceName = item.snoName.ifBlank { item.actorName }.ifBlank { item.sourceName },
            onClick = { onPostClick(post.id.ifBlank { item.postId.ifBlank { item.targetId } }) },
            onAuthorClick = onUserClick,
            onSnoClick = onSnoClick,
            onAttachedEventClick = onEventClick,
            onReactionClick = onReactionClick,
            onCommentClick = onCommentClick,
            onShareClick = onShareClick,
            onMediaClick = onMediaClick,
            onMessageClick = onMessageUserClick,
            onDeleteClick = onDeleteClick,
        )
        return
    }

    item.event?.let { event ->
        FeedEventCard(
            event = event,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
            sourceName = item.snoName.ifBlank { item.sourceName },
            onToggleRegistration = onToggleEventRegistration,
            onClick = { onEventClick(event.id.ifBlank { item.eventId.ifBlank { item.targetId } }) },
        )
    }
}

@Composable
private fun SharePostDialog(
    post: SocialPost,
    onRepost: () -> Unit,
    onShareLink: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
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
