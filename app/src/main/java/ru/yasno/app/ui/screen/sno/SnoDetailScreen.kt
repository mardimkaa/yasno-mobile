package ru.yasno.app.ui.screen.sno

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import kotlinx.coroutines.launch
import ru.yasno.app.R
import ru.yasno.app.domain.events.Event
import ru.yasno.app.domain.sno.SnoRelationState
import ru.yasno.app.domain.sno.SnoRole
import ru.yasno.app.domain.social.SocialPost
import ru.yasno.app.ui.components.EmptyState
import ru.yasno.app.ui.components.ErrorState
import ru.yasno.app.ui.components.LoadingState
import ru.yasno.app.ui.components.WallItemCard
import ru.yasno.app.ui.components.YasnoAvatar
import ru.yasno.app.ui.components.YasnoSectionHeader
import ru.yasno.app.ui.components.YasnoSnoAvatar
import ru.yasno.app.ui.components.yasnoCardShape
import ru.yasno.app.ui.components.yasnoSurfaceCardColors
import ru.yasno.app.ui.components.yasnoSurfaceCardElevation
import ru.yasno.app.ui.theme.YasnoRadius
import ru.yasno.app.ui.theme.YasnoSpacing
import ru.yasno.app.ui.theme.YasnoTelegram
import ru.yasno.app.ui.theme.YasnoVk

@Composable
fun SnoDetailScreen(
    onBackClick: () -> Unit,
    onEventClick: ((String) -> Unit)? = null,
    onCreateEventClick: ((String) -> Unit)? = null,
    onCreatePostClick: ((String) -> Unit)? = null,
    onManageMembersClick: ((String) -> Unit)? = null,
    onSnoEventsClick: ((String) -> Unit)? = null,
    onSnoMembersClick: ((String) -> Unit)? = null,
    onSnoSubscribersClick: ((String) -> Unit)? = null,
    onCabinetClick: ((String) -> Unit)? = null,
    onPostClick: ((String) -> Unit)? = null,
    onPostCommentClick: ((String) -> Unit)? = null,
    onUserClick: ((String) -> Unit)? = null,
    onMessageUserClick: ((String) -> Unit)? = null,
    onChatClick: ((String) -> Unit)? = null,
    onMediaClick: ((String, Int) -> Unit)? = null,
    onActivityHistoryClick: ((String, String) -> Unit)? = null,
    externalMessage: String? = null,
    onExternalMessageConsumed: () -> Unit = {},
    viewModel: SnoDetailViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    uiState.actionMessage?.let { message ->
        LaunchedEffect(message) {
            snackbarHostState.showSnackbar(message)
            viewModel.onActionMessageShown()
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is SnoDetailUiEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.message)
                is SnoDetailUiEffect.OpenChat -> onChatClick?.invoke(effect.chatId)
            }
        }
    }

    LaunchedEffect(externalMessage) {
        externalMessage?.let {
            viewModel.load()
            snackbarHostState.showSnackbar(it)
            onExternalMessageConsumed()
        }
    }

    when {
        uiState.isLoading -> LoadingState()
        uiState.error != null ->
            ErrorState(
                message = uiState.error!!,
                onRetry = viewModel::load,
            )
        uiState.sno != null ->
            SnoDetailContent(
                uiState = uiState,
                snackbarHostState = snackbarHostState,
                onBackClick = onBackClick,
                onPrimaryAction = viewModel::onPrimaryAction,
                onSubscriptionToggle = viewModel::onSubscriptionToggle,
                onLeaveDialogDismiss = viewModel::onLeaveDialogDismiss,
                onLeaveConfirmed = viewModel::onLeaveConfirmed,
                onEventClick = onEventClick,
                onCreateEventClick = onCreateEventClick,
                onCreatePostClick = onCreatePostClick,
                onManageMembersClick = onManageMembersClick,
                onSnoEventsClick = onSnoEventsClick,
                onSnoMembersClick = onSnoMembersClick,
                onSnoSubscribersClick = onSnoSubscribersClick,
                onCabinetClick = onCabinetClick,
                onPostClick = onPostClick,
                onPostCommentClick = onPostCommentClick,
                onUserClick = onUserClick,
                onMessageUserClick = onMessageUserClick,
                onChatClick = onChatClick,
                onMediaClick = onMediaClick,
                onActivityHistoryClick = onActivityHistoryClick,
                onRetryWall = viewModel::loadWall,
                onToggleReaction = viewModel::onToggleReaction,
                onToggleEventRegistration = viewModel::onToggleEventRegistration,
                onDeletePost = viewModel::onDeletePost,
                onContactSnoChat = viewModel::openSnoContact,
            )
        else ->
            EmptyState(
                message = stringResource(R.string.sno_not_found),
                onRetry = viewModel::load,
            )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun SnoDetailContent(
    uiState: SnoDetailUiState,
    snackbarHostState: SnackbarHostState,
    onBackClick: () -> Unit,
    onPrimaryAction: () -> Unit = {},
    onSubscriptionToggle: () -> Unit = {},
    onLeaveDialogDismiss: () -> Unit = {},
    onLeaveConfirmed: () -> Unit = {},
    onEventClick: ((String) -> Unit)? = null,
    onCreateEventClick: ((String) -> Unit)? = null,
    onCreatePostClick: ((String) -> Unit)? = null,
    onManageMembersClick: ((String) -> Unit)? = null,
    onSnoEventsClick: ((String) -> Unit)? = null,
    onSnoMembersClick: ((String) -> Unit)? = null,
    onSnoSubscribersClick: ((String) -> Unit)? = null,
    onCabinetClick: ((String) -> Unit)? = null,
    onPostClick: ((String) -> Unit)? = null,
    onPostCommentClick: ((String) -> Unit)? = null,
    onUserClick: ((String) -> Unit)? = null,
    onMessageUserClick: ((String) -> Unit)? = null,
    onChatClick: ((String) -> Unit)? = null,
    onMediaClick: ((String, Int) -> Unit)? = null,
    onActivityHistoryClick: ((String, String) -> Unit)? = null,
    onRetryWall: () -> Unit = {},
    onToggleReaction: (String) -> Unit = {},
    onToggleEventRegistration: (Event) -> Unit = {},
    onDeletePost: (SocialPost) -> Unit = {},
    onContactSnoChat: () -> Unit = {},
) {
    val sno = uiState.sno ?: return
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val cannotOpenLink = stringResource(R.string.event_cannot_open)
    val canManageSno = uiState.userRole == SnoRole.ADMIN || uiState.userRole == SnoRole.LEADER
    val showLegacyAdminSection = false
    val showInlineAdminComposer = false

    fun showMessage(message: String) {
        scope.launch { snackbarHostState.showSnackbar(message) }
    }

    fun safeStartActivity(intent: Intent) {
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            showMessage(cannotOpenLink)
        } catch (_: Exception) {
            showMessage(cannotOpenLink)
        }
    }

    fun safeOpenUri(uri: String) {
        try {
            uriHandler.openUri(uri)
        } catch (_: Exception) {
            showMessage(cannotOpenLink)
        }
    }

    if (uiState.showLeaveDialog) {
        AlertDialog(
            onDismissRequest = onLeaveDialogDismiss,
            title = { Text(stringResource(R.string.sno_leave_dialog_title)) },
            text = { Text(stringResource(R.string.sno_leave_dialog_message)) },
            confirmButton = {
                TextButton(onClick = onLeaveConfirmed) {
                    Text(
                        text = stringResource(R.string.sno_leave_dialog_confirm),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = onLeaveDialogDismiss) {
                    Text(stringResource(R.string.sno_leave_dialog_dismiss))
                }
            },
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = sno.name,
                        style = MaterialTheme.typography.titleMedium,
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
                    if (canManageSno) {
                        TextButton(onClick = { onCabinetClick?.invoke(sno.id) ?: showMessage(cannotOpenLink) }) {
                            // "ЛК" abbreviation was unclear for new users; full word fits the toolbar.
                            Text(text = "Кабинет", maxLines = 1)
                        }
                    }
                    IconButton(onClick = {
                        try {
                            val sendIntent =
                                Intent(Intent.ACTION_SEND).apply {
                                    putExtra(Intent.EXTRA_TEXT, "${sno.name} — ${sno.university}")
                                    type = "text/plain"
                                }
                            safeStartActivity(Intent.createChooser(sendIntent, null))
                        } catch (_: Exception) {
                            showMessage(cannotOpenLink)
                        }
                    }) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = stringResource(R.string.event_share),
                        )
                    }
                },
                colors =
                    TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState()),
        ) {
            Spacer(modifier = Modifier.height(16.dp))

            YasnoSnoAvatar(
                seed = sno.name.ifBlank { stringResource(R.string.sno_abbreviation) },
                avatarUrl = sno.avatarUrl,
                size = 72.dp,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Name
            Text(
                text = sno.name,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Bold,
                modifier =
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(horizontal = 32.dp),
            )

            Spacer(modifier = Modifier.height(4.dp))

            // University
            Text(
                text = sno.university,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )

            if (sno.category.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = sno.category,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            }

            if (sno.tags.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    modifier =
                        Modifier
                            .align(Alignment.CenterHorizontally)
                            .padding(horizontal = 32.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    sno.tags.forEach { tag ->
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ) {
                            Text(
                                text = tag,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            SnoStatusCard(
                relationState = uiState.relationState,
                isSubscribed = uiState.relationSnapshot.isSubscribed,
                modifier = Modifier.padding(horizontal = 20.dp),
            )

            Spacer(modifier = Modifier.height(12.dp))

            BottomActionBar(
                relationState = uiState.relationState,
                isSubscribed = uiState.relationSnapshot.isSubscribed,
                isMembershipLoading = uiState.isMembershipLoading,
                isSubscriptionLoading = uiState.isSubscriptionLoading,
                onPrimaryAction = onPrimaryAction,
                onSubscriptionToggle = onSubscriptionToggle,
            )

            val chatId = uiState.chatId
            if (chatId != null) {
                Button(
                    onClick = { onChatClick?.invoke(chatId) ?: showMessage(cannotOpenLink) },
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = YasnoSpacing.space20)
                            .heightIn(min = 46.dp),
                    shape = RoundedCornerShape(YasnoRadius.radius12),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Chat,
                        contentDescription = null,
                    )
                    Spacer(modifier = Modifier.width(YasnoSpacing.space8))
                    Text(stringResource(R.string.sno_chat))
                }
            } else {
                if (uiState.isContactChatLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .size(28.dp)
                            .align(Alignment.CenterHorizontally),
                        strokeWidth = 2.dp,
                    )
                } else {
                    OutlinedButton(
                        onClick = onContactSnoChat,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = YasnoSpacing.space20)
                                .heightIn(min = 46.dp),
                        shape = RoundedCornerShape(YasnoRadius.radius12),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Chat,
                            contentDescription = null,
                        )
                        Spacer(modifier = Modifier.width(YasnoSpacing.space8))
                        Text(stringResource(R.string.sno_contact))
                    }
                }
            }

            Spacer(modifier = Modifier.height(YasnoSpacing.space24))

            // Stats card
            Card(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = YasnoSpacing.space20),
                shape = yasnoCardShape(YasnoRadius.radius16),
                colors = yasnoSurfaceCardColors(),
            ) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = YasnoSpacing.space12, vertical = YasnoSpacing.space12),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    SnoStatItem(
                        value = sno.membersCount,
                        label = stringResource(R.string.sno_members_label),
                        onClick = { onSnoMembersClick?.invoke(sno.id) },
                        modifier = Modifier.weight(1f),
                    )
                    SnoStatItem(
                        value = sno.subscribersCount,
                        label = stringResource(R.string.sno_subscribers_label),
                        onClick = { onSnoSubscribersClick?.invoke(sno.id) },
                        modifier = Modifier.weight(1f),
                    )
                    SnoStatItem(
                        value = sno.eventsCount,
                        label = stringResource(R.string.sno_events_label),
                        onClick = { onSnoEventsClick?.invoke(sno.id) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Spacer(modifier = Modifier.height(YasnoSpacing.space24))

            // About section
            if (sno.description.isNotEmpty()) {
                SectionHeader(
                    title = stringResource(R.string.sno_about),
                    icon = null,
                )
                Spacer(modifier = Modifier.height(YasnoSpacing.space8))
                Text(
                    text = sno.description,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f),
                    modifier = Modifier.padding(horizontal = YasnoSpacing.space20),
                )
                Spacer(modifier = Modifier.height(YasnoSpacing.space24))
            }

            // Event showcase first, then wall.
            if (uiState.upcomingEvents.isNotEmpty()) {
                SectionHeader(
                    title = stringResource(R.string.sno_upcoming_events),
                    icon = Icons.Default.CalendarMonth,
                )
                Spacer(modifier = Modifier.height(YasnoSpacing.space8))
                LazyRow(
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = YasnoSpacing.space20),
                    horizontalArrangement = Arrangement.spacedBy(YasnoSpacing.space12),
                ) {
                    items(
                        items = uiState.upcomingEvents,
                        key = { it.id },
                    ) { event ->
                        CompactEventCard(
                            event = event,
                            onClick = { onEventClick?.invoke(event.id) },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(YasnoSpacing.space24))
            }

            // SNO wall
            if (
                uiState.wallItems.isNotEmpty() ||
                uiState.isWallLoading ||
                uiState.wallError != null ||
                canManageSno
            ) {
                SectionHeader(
                    title = stringResource(R.string.sno_announcements),
                    icon = Icons.Default.Newspaper,
                )
                Spacer(modifier = Modifier.height(YasnoSpacing.space8))
                if (showInlineAdminComposer && canManageSno) {
                    Card(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = YasnoSpacing.space20, vertical = YasnoSpacing.space6),
                        shape = yasnoCardShape(),
                        colors = yasnoSurfaceCardColors(),
                    ) {
                        Column(modifier = Modifier.padding(YasnoSpacing.space12)) {
                            Text(
                                text = stringResource(R.string.sno_post_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                            )
                            Spacer(modifier = Modifier.height(YasnoSpacing.space10))
                            Button(
                                onClick = { onCreatePostClick?.invoke(sno.id) ?: showMessage(cannotOpenLink) },
                            ) {
                                Text(stringResource(R.string.sno_create_post))
                            }
                        }
                    }
                }
                when {
                    uiState.isWallLoading -> {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        }
                    }
                    uiState.wallError != null -> {
                        ErrorState(
                            message = uiState.wallError,
                            onRetry = onRetryWall,
                        )
                    }
                    uiState.wallItems.isEmpty() -> {
                        Text(
                            text = stringResource(R.string.sno_activity_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                        )
                    }
                    else -> {
                        uiState.wallItems.forEach { item ->
                            WallItemCard(
                                item = item,
                                currentUserId = uiState.currentUserId,
                                onPostClick = { postId -> onPostClick?.invoke(postId) },
                                onEventClick = { eventId -> onEventClick?.invoke(eventId) },
                                onToggleEventRegistration = onToggleEventRegistration,
                                onUserClick = { userId -> onUserClick?.invoke(userId) },
                                onSnoClick = { targetSnoId ->
                                    if (targetSnoId != sno.id) {
                                        showMessage(cannotOpenLink)
                                    }
                                },
                                onReactionClick = onToggleReaction,
                                onCommentClick = { postId -> onPostCommentClick?.invoke(postId) },
                                onMediaClick = { postId, index -> onMediaClick?.invoke(postId, index) },
                                onMessageClick = { userId -> onMessageUserClick?.invoke(userId) },
                                onDeleteClick = onDeletePost,
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(YasnoSpacing.space24))
            }

            // Members section
            if (sno.memberNames.isNotEmpty()) {
                SectionHeader(
                    title = stringResource(R.string.sno_members_section),
                    icon = Icons.Default.Groups,
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    sno.memberNames.take(5).forEach { name ->
                        Box(
                            modifier =
                                Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = name.take(1),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Spacer(modifier = Modifier.width((-6).dp))
                    }
                    if (sno.membersCount > 5) {
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = stringResource(R.string.event_participants_more, sno.membersCount - 5),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }

            // Contacts section
            if (sno.contacts.isNotEmpty() || sno.email.isNotBlank() || sno.phone.isNotBlank()) {
                SectionHeader(
                    title = stringResource(R.string.sno_contacts),
                    icon = null,
                )
                Spacer(modifier = Modifier.height(12.dp))

                sno.contacts.forEach { contact ->
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier =
                                Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = contact.name.take(1),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = contact.name,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            if (contact.role.isNotEmpty()) {
                                Text(
                                    text = contact.role,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
                                )
                            }
                        }
                    }
                }

                if (sno.email.isNotBlank()) {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    safeStartActivity(
                                        Intent(Intent.ACTION_SENDTO).apply {
                                            data = Uri.parse("mailto:${sno.email}")
                                        },
                                    )
                                }
                                .padding(horizontal = 20.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Email,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = sno.email,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                if (sno.phone.isNotBlank()) {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    safeStartActivity(
                                        Intent(Intent.ACTION_DIAL).apply {
                                            data = Uri.parse("tel:${sno.phone}")
                                        },
                                    )
                                }
                                .padding(horizontal = 20.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Phone,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = sno.phone,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }

            // Social links section
            if (sno.socialLinks.isNotEmpty()) {
                SectionHeader(
                    title = stringResource(R.string.sno_social_links),
                    icon = null,
                )
                Spacer(modifier = Modifier.height(12.dp))

                FlowRow(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    sno.socialLinks.forEach { link ->
                        Box(
                            modifier =
                                Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when (link.type) {
                                            "telegram" -> YasnoTelegram
                                            "vk" -> YasnoVk
                                            else -> MaterialTheme.colorScheme.outline
                                        },
                                    )
                                    .clickable { safeOpenUri(link.url) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text =
                                    when (link.type) {
                                        "telegram" -> "TG"
                                        "vk" -> "VK"
                                        else -> "?"
                                    },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }

            // Admin section (role-based)
            if (showLegacyAdminSection && canManageSno) {
                Spacer(modifier = Modifier.height(24.dp))
                SectionHeader(
                    title = stringResource(R.string.sno_admin_section),
                    icon = Icons.Default.AdminPanelSettings,
                )
                Spacer(modifier = Modifier.height(YasnoSpacing.space8))

                Card(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = YasnoSpacing.space20),
                    shape = yasnoCardShape(),
                    colors =
                        CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.3f),
                        ),
                ) {
                    Column(modifier = Modifier.padding(YasnoSpacing.space16)) {
                        Text(
                            text = roleDescription(uiState.userRole),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = { onCreateEventClick?.invoke(sno.id) ?: showMessage(cannotOpenLink) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.sno_create_event),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (uiState.userRole == SnoRole.LEADER) {
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = { onManageMembersClick?.invoke(sno.id) ?: showMessage(cannotOpenLink) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.sno_manage_members),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SnoStatItem(
    value: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onClick)
                .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = value.toString(),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SectionHeader(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector?,
) {
    YasnoSectionHeader(title = title, icon = icon)
}

@Composable
private fun CompactEventCard(
    event: Event,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        modifier = Modifier.width(240.dp),
        shape = yasnoCardShape(),
        colors = yasnoSurfaceCardColors(),
        elevation = yasnoSurfaceCardElevation(),
    ) {
        Column(modifier = Modifier.padding(YasnoSpacing.space12)) {
            Text(
                text = event.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(YasnoSpacing.space4))
            Text(
                text = "${event.date} · ${event.time}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            )
            Spacer(modifier = Modifier.height(YasnoSpacing.space2))
            Text(
                text = if (event.isOnline) stringResource(R.string.event_format_online) else event.location,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SnoPostCard(
    post: SocialPost,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp),
        shape = yasnoCardShape(),
        colors = yasnoSurfaceCardColors(),
        elevation = yasnoSurfaceCardElevation(),
    ) {
        Column(modifier = Modifier.padding(YasnoSpacing.space12)) {
            Text(
                text = post.authorName,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(YasnoSpacing.space6))
            Text(
                text = post.body,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
            if (post.visibility != "VISIBLE") {
                Spacer(modifier = Modifier.height(YasnoSpacing.space6))
                Text(
                    text = post.visibility,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun SnoStatusCard(
    relationState: SnoRelationState,
    isSubscribed: Boolean,
    modifier: Modifier = Modifier,
) {
    val (title, message, containerColor) =
        when (relationState) {
            SnoRelationState.NONE ->
                Triple(
                    stringResource(R.string.sno_state_guest_title),
                    stringResource(R.string.sno_state_guest_message),
                    MaterialTheme.colorScheme.surfaceVariant,
                )

            SnoRelationState.SUBSCRIBER ->
                Triple(
                    stringResource(R.string.sno_state_subscriber_title),
                    stringResource(R.string.sno_state_subscriber_message),
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                )

            SnoRelationState.PENDING,
            SnoRelationState.PENDING_AND_SUBSCRIBER,
            ->
                Triple(
                    stringResource(R.string.sno_state_pending_title),
                    stringResource(R.string.sno_state_pending_message),
                    MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f),
                )

            SnoRelationState.MEMBER ->
                Triple(
                    stringResource(R.string.sno_state_member_title),
                    stringResource(R.string.sno_state_member_message),
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                )

            SnoRelationState.ADMIN ->
                Triple(
                    stringResource(R.string.sno_state_admin_title),
                    stringResource(R.string.sno_state_admin_message),
                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                )

            SnoRelationState.OWNER ->
                Triple(
                    stringResource(R.string.sno_state_owner_title),
                    stringResource(R.string.sno_state_owner_message),
                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                )

            SnoRelationState.BLOCKED_BY_OTHER_MEMBERSHIP ->
                Triple(
                    stringResource(R.string.sno_state_blocked_membership_title),
                    stringResource(R.string.sno_state_blocked_membership_message),
                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f),
                )

            SnoRelationState.BLOCKED_BY_OTHER_APPLICATION ->
                Triple(
                    stringResource(R.string.sno_state_blocked_pending_title),
                    stringResource(R.string.sno_state_blocked_pending_message),
                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f),
                )
        }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = yasnoCardShape(YasnoRadius.radius16),
        colors = CardDefaults.cardColors(containerColor = containerColor),
    ) {
        Column(modifier = Modifier.padding(YasnoSpacing.space16)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(YasnoSpacing.space6))
            Text(
                text =
                    if (isSubscribed && relationState == SnoRelationState.NONE) {
                        stringResource(R.string.sno_state_subscriber_message)
                    } else {
                        message
                    },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
            )
        }
    }
}

@Composable
private fun BottomActionBar(
    relationState: SnoRelationState,
    isSubscribed: Boolean,
    isMembershipLoading: Boolean,
    isSubscriptionLoading: Boolean,
    onPrimaryAction: () -> Unit,
    onSubscriptionToggle: () -> Unit,
) {
    val showSubscriptionAction =
        relationState !in
            setOf(
                SnoRelationState.MEMBER,
                SnoRelationState.ADMIN,
                SnoRelationState.OWNER,
            )
    val showPrimaryAction =
        relationState !in
            setOf(
                SnoRelationState.OWNER,
                SnoRelationState.BLOCKED_BY_OTHER_MEMBERSHIP,
                SnoRelationState.BLOCKED_BY_OTHER_APPLICATION,
            )

    if (!showSubscriptionAction && !showPrimaryAction) {
        return
    }

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                // 32-dp horizontal padding squeezed each weight(1f) button into ~140 dp on a
                // 360-dp screen, which couldn't fit "Отозвать заявку" / "Выйти из СНО".
                // 20 dp matches the rest of the app and gives ~150 dp per button — enough
                // for the longest CTA at default fontScale.
                .padding(horizontal = YasnoSpacing.space20, vertical = YasnoSpacing.space12),
        horizontalArrangement = Arrangement.spacedBy(YasnoSpacing.space12),
    ) {
        if (showSubscriptionAction) {
            OutlinedButton(
                onClick = onSubscriptionToggle,
                modifier =
                    Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                shape = RoundedCornerShape(YasnoRadius.radius24),
                enabled = !isSubscriptionLoading,
            ) {
                if (isSubscriptionLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    Text(
                        text =
                            if (isSubscribed) {
                                stringResource(R.string.sno_unsubscribe)
                            } else {
                                stringResource(R.string.sno_subscribe)
                            },
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        if (showPrimaryAction) {
            Button(
                onClick = onPrimaryAction,
                modifier =
                    Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                shape = RoundedCornerShape(YasnoRadius.radius24),
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = primaryActionContainerColor(relationState),
                    ),
                enabled = !isMembershipLoading,
            ) {
                if (isMembershipLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Text(
                        text = primaryActionLabel(relationState),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun primaryActionLabel(relationState: SnoRelationState): String =
    when (relationState) {
        SnoRelationState.NONE,
        SnoRelationState.SUBSCRIBER,
        -> stringResource(R.string.sno_btn_join)

        SnoRelationState.PENDING,
        SnoRelationState.PENDING_AND_SUBSCRIBER,
        -> stringResource(R.string.sno_withdraw_application)

        SnoRelationState.MEMBER,
        SnoRelationState.ADMIN,
        -> stringResource(R.string.sno_leave)

        else -> ""
    }

@Composable
private fun primaryActionContainerColor(relationState: SnoRelationState) =
    when (relationState) {
        SnoRelationState.PENDING,
        SnoRelationState.PENDING_AND_SUBSCRIBER,
        -> MaterialTheme.colorScheme.tertiary

        SnoRelationState.MEMBER,
        SnoRelationState.ADMIN,
        -> MaterialTheme.colorScheme.error

        else -> MaterialTheme.colorScheme.primary
    }

@Composable
private fun roleDescription(userRole: SnoRole?): String =
    when (userRole) {
        SnoRole.LEADER -> stringResource(R.string.sno_owner_actions_hint)
        SnoRole.ADMIN -> stringResource(R.string.sno_admin_hint)
        else -> ""
    }
