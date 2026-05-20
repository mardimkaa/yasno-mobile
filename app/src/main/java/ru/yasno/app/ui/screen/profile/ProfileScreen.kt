package ru.yasno.app.ui.screen.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import ru.yasno.app.R
import ru.yasno.app.domain.events.Event
import ru.yasno.app.domain.events.EventResponsibilityInvite
import ru.yasno.app.domain.sno.Sno
import ru.yasno.app.domain.social.SocialPost
import ru.yasno.app.ui.components.ErrorState
import ru.yasno.app.ui.components.LoadingState
import ru.yasno.app.ui.components.SocialPostCard
import ru.yasno.app.ui.components.YasnoAvatar
import ru.yasno.app.ui.components.YasnoSectionHeader
import ru.yasno.app.ui.components.YasnoSnoAvatar
import ru.yasno.app.ui.components.yasnoCardShape
import ru.yasno.app.ui.components.yasnoSurfaceCardColors
import ru.yasno.app.ui.theme.YasnoRadius
import ru.yasno.app.ui.theme.YasnoSpacing

@Composable
fun ProfileScreen(
    onSettingsClick: () -> Unit = {},
    onEditProfileClick: () -> Unit = {},
    onNotificationsClick: () -> Unit = {},
    onEventClick: ((String) -> Unit)? = null,
    onUserClick: ((String) -> Unit)? = null,
    onSnoClick: ((String) -> Unit)? = null,
    onPostClick: ((String) -> Unit)? = null,
    onPostCommentClick: ((String) -> Unit)? = null,
    onMessageUserClick: ((String) -> Unit)? = null,
    onMediaClick: ((String, Int) -> Unit)? = null,
    onCreateEventClick: () -> Unit = {},
    onCreatePostClick: () -> Unit = {},
    onProfilePostsClick: () -> Unit = {},
    onProfileEventsClick: () -> Unit = {},
    onProfileRegisteredEventsClick: () -> Unit = {},
    onProfileSnoClick: () -> Unit = {},
    externalMessage: String? = null,
    onExternalMessageConsumed: () -> Unit = {},
    initialTab: ProfileTab = ProfileTab.INFO,
    viewModel: ProfileViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(initialTab) {
        // Route `profile/events` remains valid; the redesigned profile always shows event modules.
    }

    LaunchedEffect(externalMessage) {
        externalMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            onExternalMessageConsumed()
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is ProfileUiEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.message)
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        when {
            uiState.isLoading && uiState.user == null -> LoadingState()
            uiState.loadError != null && uiState.user == null ->
                ErrorState(
                    message = uiState.loadError.orEmpty(),
                    onRetry = viewModel::onRetryLoad,
                )
            else ->
                ProfileContent(
                    uiState = uiState,
                    modifier = Modifier.padding(innerPadding),
                    onSettingsClick = onSettingsClick,
                    onEditProfileClick = onEditProfileClick,
                    onNotificationsClick = onNotificationsClick,
                    onEventClick = { eventId -> onEventClick?.invoke(eventId) },
                    onUserClick = { userId -> onUserClick?.invoke(userId) },
                    onSnoClick = { snoId -> onSnoClick?.invoke(snoId) },
                    onPostClick = { postId -> onPostClick?.invoke(postId) },
                    onPostCommentClick = { postId -> onPostCommentClick?.invoke(postId) },
                    onMessageUserClick = { userId -> onMessageUserClick?.invoke(userId) },
                    onMediaClick = { postId, index -> onMediaClick?.invoke(postId, index) },
                    onCreateEventClick = onCreateEventClick,
                    onCreatePostClick = onCreatePostClick,
                    onProfilePostsClick = onProfilePostsClick,
                    onProfileEventsClick = onProfileEventsClick,
                    onProfileRegisteredEventsClick = onProfileRegisteredEventsClick,
                    onProfileSnoClick = onProfileSnoClick,
                    onAcceptResponsibilityInvite = viewModel::onAcceptResponsibilityInvite,
                    onDeclineResponsibilityInvite = viewModel::onDeclineResponsibilityInvite,
                    onRetryPersonalPosts = viewModel::onRetryPersonalPosts,
                    onTogglePersonalPostReaction = viewModel::onToggleReaction,
                    onDeletePersonalPost = viewModel::onDeletePost,
                )
        }
    }
}

@Composable
internal fun ProfileContent(
    uiState: ProfileUiState,
    modifier: Modifier = Modifier,
    onSettingsClick: () -> Unit = {},
    onEditProfileClick: () -> Unit = {},
    onNotificationsClick: () -> Unit = {},
    onEventClick: (String) -> Unit = {},
    onUserClick: (String) -> Unit = {},
    onSnoClick: (String) -> Unit = {},
    onPostClick: (String) -> Unit = {},
    onPostCommentClick: (String) -> Unit = {},
    onMessageUserClick: (String) -> Unit = {},
    onMediaClick: (String, Int) -> Unit = { _, _ -> },
    onCreateEventClick: () -> Unit = {},
    onCreatePostClick: () -> Unit = {},
    onProfilePostsClick: () -> Unit = {},
    onProfileEventsClick: () -> Unit = {},
    onProfileRegisteredEventsClick: () -> Unit = {},
    onProfileSnoClick: () -> Unit = {},
    onAcceptResponsibilityInvite: (EventResponsibilityInvite) -> Unit = {},
    onDeclineResponsibilityInvite: (EventResponsibilityInvite) -> Unit = {},
    onRetryPersonalPosts: () -> Unit = {},
    onTogglePersonalPostReaction: (String) -> Unit = {},
    onDeletePersonalPost: (SocialPost) -> Unit = {},
) {
    val user = uiState.user
    val displayName =
        listOfNotNull(user?.lastName, user?.firstName)
            .joinToString(" ")
            .ifBlank { stringResource(R.string.nav_profile) }
    val organizedCount = uiState.responsiblePlannedEvents.size + uiState.responsibleCompletedEvents.size

    LazyColumn(
        modifier =
            modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        verticalArrangement = Arrangement.spacedBy(YasnoSpacing.space12),
    ) {
        item(key = "header") {
            ProfileHeader(
                displayName = displayName,
                university = user?.university.orEmpty(),
                about = user?.about.orEmpty(),
                avatarUrl = user?.avatarUri,
                onSettingsClick = onSettingsClick,
                onEditProfileClick = onEditProfileClick,
                onNotificationsClick = onNotificationsClick,
            )
        }

        item(key = "modules") {
            Column(
                modifier = Modifier.padding(horizontal = YasnoSpacing.space20),
                verticalArrangement = Arrangement.spacedBy(YasnoSpacing.space10),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(YasnoSpacing.space10)) {
                    ProfileModuleCard(
                        title = stringResource(R.string.profile_posts_section),
                        count = uiState.personalPosts.size,
                        icon = Icons.Default.Edit,
                        modifier = Modifier.weight(1f),
                        onClick = onProfilePostsClick,
                    )
                    ProfileModuleCard(
                        title = stringResource(R.string.profile_events_my),
                        count = organizedCount,
                        icon = Icons.Default.Event,
                        modifier = Modifier.weight(1f),
                        onClick = onProfileEventsClick,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(YasnoSpacing.space10)) {
                    ProfileModuleCard(
                        title = stringResource(R.string.profile_events_registered),
                        count = uiState.registeredEvents.size,
                        icon = Icons.Default.Event,
                        modifier = Modifier.weight(1f),
                        onClick = onProfileRegisteredEventsClick,
                    )
                    ProfileModuleCard(
                        title = stringResource(R.string.nav_sno),
                        count = uiState.joinedSnoList.size,
                        icon = Icons.Default.Groups,
                        modifier = Modifier.weight(1f),
                        onClick = onProfileSnoClick,
                    )
                }
            }
        }

        if (uiState.responsibilityInvites.isNotEmpty()) {
            item(key = "invites_header") {
                SectionHeader(stringResource(R.string.profile_responsibility_invites))
            }
            items(
                items = uiState.responsibilityInvites,
                key = { "invite_${it.id}" },
            ) { invite ->
                ResponsibilityInviteItem(
                    invite = invite,
                    isLoading = uiState.responsibilityInviteActionId == invite.id,
                    onAccept = { onAcceptResponsibilityInvite(invite) },
                    onDecline = { onDeclineResponsibilityInvite(invite) },
                )
            }
        }

        item(key = "post_cta") {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = YasnoSpacing.space20),
                verticalArrangement = Arrangement.spacedBy(YasnoSpacing.space10),
            ) {
                Button(
                    onClick = onCreatePostClick,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 46.dp),
                    shape = RoundedCornerShape(YasnoRadius.radius12),
                ) {
                    Icon(imageVector = Icons.Default.Add, contentDescription = null)
                    Spacer(modifier = Modifier.size(YasnoSpacing.space8))
                    // softWrap = false alone clipped the text mid-character at fontScale 1.3.
                    // maxLines = 1 + Ellipsis renders "…" at the right edge instead.
                    Text(
                        text = stringResource(R.string.profile_create_post),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                OutlinedButton(
                    onClick = onCreateEventClick,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 46.dp),
                    shape = RoundedCornerShape(YasnoRadius.radius12),
                ) {
                    Icon(imageVector = Icons.Default.Event, contentDescription = null)
                    Spacer(modifier = Modifier.size(YasnoSpacing.space8))
                    Text(
                        text = stringResource(R.string.profile_events_plan),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        item(key = "posts_header") {
            SectionHeader(stringResource(R.string.profile_posts_section))
        }
        when {
            uiState.isPersonalPostsLoading ->
                item(key = "posts_loading") {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    }
                }
            uiState.personalPostsError != null ->
                item(key = "posts_error") {
                    InlineError(
                        message = uiState.personalPostsError,
                        onRetry = onRetryPersonalPosts,
                    )
                }
            uiState.personalPosts.isEmpty() ->
                item(key = "posts_empty") {
                    EmptyText(stringResource(R.string.profile_posts_empty))
                }
            else ->
                items(
                    items = uiState.personalPosts.take(3),
                    key = { "post_${it.id}" },
                ) { post ->
                    SocialPostCard(
                        post = post,
                        currentUserId = uiState.user?.id,
                        modifier = Modifier.padding(horizontal = YasnoSpacing.space20),
                        onClick = { onPostClick(post.id) },
                        onAuthorClick = onUserClick,
                        onAttachedEventClick = onEventClick,
                        onReactionClick = onTogglePersonalPostReaction,
                        onCommentClick = onPostCommentClick,
                        onMediaClick = onMediaClick,
                        onMessageClick = onMessageUserClick,
                        onDeleteClick = onDeletePersonalPost,
                    )
                }
        }

        item(key = "events_header") {
            SectionHeader(stringResource(R.string.profile_events_my))
        }
        if (organizedCount == 0) {
            item(key = "events_empty") {
                EmptyText(stringResource(R.string.profile_events_no_responsible))
            }
        } else {
            items(
                items = (uiState.responsiblePlannedEvents + uiState.responsibleCompletedEvents).take(3),
                key = { "event_${it.id}" },
            ) { event ->
                EventPreviewItem(event = event, onClick = { onEventClick(event.id) })
            }
        }

        item(key = "registered_header") {
            SectionHeader(stringResource(R.string.profile_events_registered))
        }
        if (uiState.registeredEvents.isEmpty()) {
            item(key = "registered_empty") {
                EmptyText(stringResource(R.string.profile_events_no_registered))
            }
        } else {
            items(
                items = uiState.registeredEvents.take(3),
                key = { "registered_${it.id}" },
            ) { event ->
                EventPreviewItem(event = event, onClick = { onEventClick(event.id) })
            }
        }

        item(key = "joined_sno_header") {
            SectionHeader(stringResource(R.string.profile_joined_sno_section))
        }
        if (uiState.joinedSnoList.isEmpty()) {
            item(key = "joined_sno_empty") {
                EmptyText(stringResource(R.string.profile_no_communities))
            }
        } else {
            items(
                items = uiState.joinedSnoList.take(4),
                key = { "joined_sno_${it.id}" },
            ) { sno ->
                SnoPreviewItem(sno = sno, onClick = { onSnoClick(sno.id) })
            }
        }

        item(key = "subscribed_sno_header") {
            SectionHeader(stringResource(R.string.profile_subscribed_sno_section))
        }
        if (uiState.subscribedSnoList.isEmpty()) {
            item(key = "subscribed_sno_empty") {
                EmptyText(stringResource(R.string.profile_no_sno_subscriptions))
            }
        } else {
            items(
                items = uiState.subscribedSnoList.take(4),
                key = { "subscribed_sno_${it.id}" },
            ) { sno ->
                SnoPreviewItem(sno = sno, onClick = { onSnoClick(sno.id) })
            }
        }

        item(key = "bottom_space") {
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ProfileHeader(
    displayName: String,
    university: String,
    about: String,
    avatarUrl: String?,
    onSettingsClick: () -> Unit,
    onEditProfileClick: () -> Unit,
    onNotificationsClick: () -> Unit,
) {
    Column(modifier = Modifier.padding(horizontal = YasnoSpacing.space20, vertical = YasnoSpacing.space16)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.nav_profile),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(onClick = onNotificationsClick) {
                    Icon(
                        imageVector = Icons.Default.Notifications,
                        contentDescription = stringResource(R.string.nav_notifications),
                    )
                }
                IconButton(onClick = onSettingsClick) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = stringResource(R.string.profile_settings),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(YasnoSpacing.space16))
        Row(verticalAlignment = Alignment.CenterVertically) {
            YasnoAvatar(seed = displayName, avatarUrl = avatarUrl, size = 72.dp)
            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .padding(start = YasnoSpacing.space16),
            ) {
                Text(
                    text = displayName,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (university.isNotBlank()) {
                    Text(
                        text = university,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.62f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(onClick = onEditProfileClick) {
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = stringResource(R.string.profile_edit),
                )
            }
        }
        if (about.isNotBlank()) {
            Spacer(modifier = Modifier.height(YasnoSpacing.space12))
            Text(
                text = about,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.78f),
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ProfileModuleCard(
    title: String,
    count: Int,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Card(
        modifier = modifier.clickable(role = Role.Button, onClick = onClick),
        shape = yasnoCardShape(),
        colors = yasnoSurfaceCardColors(),
    ) {
        Column(modifier = Modifier.padding(YasnoSpacing.space16)) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.height(YasnoSpacing.space8))
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun SectionHeader(title: String) {
    YasnoSectionHeader(title = title)
}

@Composable
private fun ResponsibilityInviteItem(
    invite: EventResponsibilityInvite,
    isLoading: Boolean,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
) {
    Card(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = YasnoSpacing.space20),
        shape = yasnoCardShape(),
        colors = yasnoSurfaceCardColors(),
    ) {
        Column(modifier = Modifier.padding(YasnoSpacing.space16)) {
            Text(
                text = invite.eventTitle,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(R.string.profile_responsibility_invite_from, invite.snoName, invite.inviterName),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f),
            )
            Spacer(modifier = Modifier.height(YasnoSpacing.space10))
            Row(horizontalArrangement = Arrangement.spacedBy(YasnoSpacing.space8)) {
                Button(onClick = onAccept, enabled = !isLoading) {
                    Text(stringResource(R.string.profile_responsibility_invite_accept))
                }
                OutlinedButton(onClick = onDecline, enabled = !isLoading) {
                    Text(stringResource(R.string.profile_responsibility_invite_decline))
                }
            }
        }
    }
}

@Composable
internal fun EventPreviewItem(
    event: Event,
    onClick: () -> Unit,
) {
    PreviewCard(onClick = onClick) {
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
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.58f),
        )
    }
}

@Composable
internal fun SnoPreviewItem(
    sno: Sno,
    onClick: () -> Unit,
) {
    PreviewCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            YasnoSnoAvatar(seed = sno.name, avatarUrl = sno.avatarUrl, size = 40.dp)
            Column(modifier = Modifier.padding(start = YasnoSpacing.space12)) {
                Text(
                    text = sno.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = sno.university,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.58f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun PreviewCard(
    onClick: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = YasnoSpacing.space20)
                .clickable(role = Role.Button, onClick = onClick),
        shape = yasnoCardShape(),
        colors = yasnoSurfaceCardColors(),
    ) {
        Column(
            modifier = Modifier.padding(YasnoSpacing.space16),
            content = content,
        )
    }
}

@Composable
internal fun InlineError(
    message: String?,
    onRetry: () -> Unit,
) {
    Card(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = YasnoSpacing.space20),
        shape = yasnoCardShape(),
        colors = yasnoSurfaceCardColors(),
    ) {
        Column(modifier = Modifier.padding(YasnoSpacing.space16)) {
            Text(
                text = message.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
            OutlinedButton(onClick = onRetry) {
                Text(stringResource(R.string.btn_retry))
            }
        }
    }
}

@Composable
internal fun EmptyText(message: String) {
    Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.58f),
        modifier = Modifier.padding(horizontal = YasnoSpacing.space20, vertical = YasnoSpacing.space4),
    )
}
