package ru.yasno.app.ui.screen.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import ru.yasno.app.R
import ru.yasno.app.domain.events.Event
import ru.yasno.app.domain.profile.UserProfile
import ru.yasno.app.domain.social.WallItem
import ru.yasno.app.ui.components.EmptyState
import ru.yasno.app.ui.components.ErrorState
import ru.yasno.app.ui.components.LoadingState
import ru.yasno.app.ui.components.WallItemCard
import ru.yasno.app.ui.components.YasnoAvatar
import ru.yasno.app.ui.components.YasnoSectionHeader
import ru.yasno.app.ui.components.yasnoCardShape
import ru.yasno.app.ui.components.yasnoSurfaceCardColors
import ru.yasno.app.ui.theme.YasnoSpacing

@Composable
fun PublicProfileScreen(
    onBackClick: () -> Unit,
    onEventClick: (String) -> Unit,
    onPostClick: (String) -> Unit = {},
    onPostCommentClick: (String) -> Unit = {},
    onUserClick: (String) -> Unit = {},
    onSnoClick: (String) -> Unit = {},
    onMessageUserClick: (String) -> Unit = {},
    onMediaClick: (String, Int) -> Unit = { _, _ -> },
    onActivityHistoryClick: ((String, String) -> Unit)? = null,
    externalMessage: String? = null,
    onExternalMessageConsumed: () -> Unit = {},
    viewModel: PublicProfileViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is PublicProfileUiEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.message)
            }
        }
    }

    LaunchedEffect(externalMessage) {
        externalMessage?.let { message ->
            viewModel.loadWall()
            snackbarHostState.showSnackbar(message)
            onExternalMessageConsumed()
        }
    }

    when {
        uiState.isLoading -> LoadingState()
        uiState.error != null && uiState.profile == null ->
            ErrorState(
                message = uiState.error!!,
                onRetry = viewModel::load,
            )
        uiState.profile != null ->
            PublicProfileContent(
                profile = uiState.profile!!,
                currentUserId = uiState.currentUserId,
                wallItems = uiState.wallItems,
                isWallLoading = uiState.isWallLoading,
                wallError = uiState.wallError,
                onBackClick = onBackClick,
                onEventClick = onEventClick,
                onPostClick = onPostClick,
                onPostCommentClick = onPostCommentClick,
                onUserClick = onUserClick,
                onSnoClick = onSnoClick,
                onMessageUserClick = onMessageUserClick,
                onMediaClick = onMediaClick,
                onActivityHistoryClick = onActivityHistoryClick,
                onRetryWall = viewModel::loadWall,
                onToggleReaction = viewModel::onToggleReaction,
                onToggleEventRegistration = viewModel::onToggleEventRegistration,
                onDeletePost = viewModel::onDeletePost,
                snackbarHostState = snackbarHostState,
            )
        else ->
            EmptyState(
                message = stringResource(R.string.profile_public_not_found),
                onRetry = viewModel::load,
            )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PublicProfileContent(
    profile: UserProfile,
    currentUserId: String?,
    wallItems: List<WallItem>,
    isWallLoading: Boolean,
    wallError: String?,
    onBackClick: () -> Unit,
    onEventClick: (String) -> Unit,
    onPostClick: (String) -> Unit,
    onPostCommentClick: (String) -> Unit,
    onUserClick: (String) -> Unit,
    onSnoClick: (String) -> Unit,
    onMessageUserClick: (String) -> Unit,
    onMediaClick: (String, Int) -> Unit,
    onActivityHistoryClick: ((String, String) -> Unit)?,
    onRetryWall: () -> Unit,
    onToggleReaction: (String) -> Unit,
    onToggleEventRegistration: (Event) -> Unit,
    onDeletePost: (ru.yasno.app.domain.social.SocialPost) -> Unit,
    snackbarHostState: SnackbarHostState,
) {
    val displayName = "${profile.lastName} ${profile.firstName}".trim()
    val initials =
        buildString {
            profile.lastName.firstOrNull()?.let(::append)
            profile.firstName.firstOrNull()?.let(::append)
        }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = displayName,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.nav_back),
                        )
                    }
                },
                actions = {
                    if (profile.id != currentUserId) {
                        TextButton(onClick = { onMessageUserClick(profile.id) }) {
                            Text(stringResource(R.string.profile_public_message))
                        }
                    }
                },
                colors =
                    TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        LazyColumn(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
        ) {
            item(key = "header") {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(YasnoSpacing.space20),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    YasnoAvatar(
                        seed = initials.ifBlank { displayName },
                        avatarUrl = profile.avatarUrl,
                        size = 64.dp,
                    )
                    Spacer(modifier = Modifier.width(YasnoSpacing.space16))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (profile.university.isNotBlank()) {
                            Text(
                                text = profile.university,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                            )
                        }
                    }
                }
                if (profile.profileDescription.isNotBlank()) {
                    Text(
                        text = profile.profileDescription,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.82f),
                        modifier = Modifier.padding(horizontal = YasnoSpacing.space20),
                    )
                    Spacer(modifier = Modifier.height(YasnoSpacing.space20))
                }
            }

            item(key = "modules") {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = YasnoSpacing.space20),
                    horizontalArrangement = Arrangement.spacedBy(YasnoSpacing.space10),
                ) {
                    PublicProfileModuleCard(
                        title = stringResource(R.string.profile_posts_section),
                        count = wallItems.count { it.post != null },
                        icon = Icons.Default.Edit,
                        modifier = Modifier.weight(1f),
                    )
                    PublicProfileModuleCard(
                        title = stringResource(R.string.profile_events_my),
                        count = profile.responsibleEvents.size,
                        icon = Icons.Default.Event,
                        modifier = Modifier.weight(1f),
                    )
                    PublicProfileModuleCard(
                        title = stringResource(R.string.nav_sno),
                        count = if (profile.snoName.isBlank()) 0 else 1,
                        icon = Icons.Default.Groups,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(modifier = Modifier.height(YasnoSpacing.space12))
            }

            item(key = "posts_header") {
                YasnoSectionHeader(title = stringResource(R.string.profile_posts_section))
            }

            when {
                isWallLoading ->
                    item(key = "wall_loading") {
                        Text(
                            text = stringResource(R.string.home_feed_loading_more),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f),
                            modifier = Modifier.padding(horizontal = YasnoSpacing.space20, vertical = YasnoSpacing.space8),
                        )
                    }
                wallError != null ->
                    item(key = "wall_error") {
                        Column(modifier = Modifier.padding(horizontal = YasnoSpacing.space20, vertical = YasnoSpacing.space8)) {
                            Text(
                                text = wallError,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.error,
                            )
                            TextButton(onClick = onRetryWall) {
                                Text(stringResource(R.string.btn_retry))
                            }
                        }
                    }
                wallItems.isEmpty() ->
                    item(key = "empty_wall") {
                        Text(
                            text = stringResource(R.string.profile_posts_empty),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f),
                            modifier = Modifier.padding(horizontal = YasnoSpacing.space20, vertical = YasnoSpacing.space8),
                        )
                    }
                else -> {
                    items(
                        items = wallItems,
                        key = { "wall_${it.id}" },
                    ) { item ->
                        WallItemCard(
                            item = item,
                            currentUserId = currentUserId,
                            onPostClick = onPostClick,
                            onEventClick = onEventClick,
                            onToggleEventRegistration = onToggleEventRegistration,
                            onUserClick = onUserClick,
                            onSnoClick = onSnoClick,
                            onReactionClick = onToggleReaction,
                            onCommentClick = onPostCommentClick,
                            onMediaClick = onMediaClick,
                            onMessageClick = onMessageUserClick,
                            onDeleteClick = onDeletePost,
                        )
                    }
                }
            }

            item(key = "events_header") {
                YasnoSectionHeader(
                    title = stringResource(R.string.profile_events_my),
                    icon = Icons.Default.Event,
                )
            }

            if (profile.responsibleEvents.isEmpty()) {
                item(key = "empty_events") {
                    Text(
                        text = stringResource(R.string.profile_events_no_responsible),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f),
                        modifier = Modifier.padding(YasnoSpacing.space20),
                    )
                }
            } else {
                items(
                    items = profile.responsibleEvents,
                    key = { it.id },
                ) { event ->
                    PublicProfileEventItem(
                        event = event,
                        onClick = { onEventClick(event.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun PublicProfileModuleCard(
    title: String,
    count: Int,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        shape = yasnoCardShape(),
        colors = yasnoSurfaceCardColors(),
    ) {
        Column(modifier = Modifier.padding(YasnoSpacing.space12)) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.height(YasnoSpacing.space8))
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PublicProfileEventItem(
    event: Event,
    onClick: () -> Unit,
) {
    Card(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = YasnoSpacing.space20, vertical = YasnoSpacing.space4)
                .clickable(role = Role.Button, onClick = onClick),
        shape = yasnoCardShape(),
        colors = yasnoSurfaceCardColors(),
    ) {
        Column(modifier = Modifier.padding(YasnoSpacing.space12)) {
            Text(
                text = event.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${event.date} · ${event.time}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
            )
        }
    }
}
