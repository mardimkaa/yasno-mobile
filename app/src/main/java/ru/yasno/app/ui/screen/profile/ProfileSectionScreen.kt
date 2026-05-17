package ru.yasno.app.ui.screen.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import ru.yasno.app.R
import ru.yasno.app.domain.social.SocialPost
import ru.yasno.app.ui.components.ErrorState
import ru.yasno.app.ui.components.LoadingState
import ru.yasno.app.ui.components.SocialPostCard

enum class ProfileSection {
    POSTS,
    MY_EVENTS,
    REGISTERED_EVENTS,
    SNO,
}

@Composable
fun ProfileSectionScreen(
    section: ProfileSection,
    onBackClick: () -> Unit,
    onEventClick: (String) -> Unit = {},
    onUserClick: (String) -> Unit = {},
    onSnoClick: (String) -> Unit = {},
    onPostClick: (String) -> Unit = {},
    onPostCommentClick: (String) -> Unit = {},
    onMessageUserClick: (String) -> Unit = {},
    onMediaClick: (String, Int) -> Unit = { _, _ -> },
    viewModel: ProfileViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val title = profileSectionTitle(section)

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is ProfileUiEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.message)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.nav_back),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        when {
            uiState.isLoading && uiState.user == null ->
                LoadingState(modifier = Modifier.padding(innerPadding))
            uiState.loadError != null && uiState.user == null ->
                ErrorState(
                    message = uiState.loadError.orEmpty(),
                    onRetry = viewModel::onRetryLoad,
                    modifier = Modifier.padding(innerPadding),
                )
            else ->
                ProfileSectionContent(
                    section = section,
                    uiState = uiState,
                    modifier = Modifier.padding(innerPadding),
                    onEventClick = onEventClick,
                    onUserClick = onUserClick,
                    onSnoClick = onSnoClick,
                    onPostClick = onPostClick,
                    onPostCommentClick = onPostCommentClick,
                    onMessageUserClick = onMessageUserClick,
                    onMediaClick = onMediaClick,
                    onRetryPersonalPosts = viewModel::onRetryPersonalPosts,
                    onTogglePersonalPostReaction = viewModel::onToggleReaction,
                    onDeletePersonalPost = viewModel::onDeletePost,
                )
        }
    }
}

@Composable
private fun profileSectionTitle(section: ProfileSection): String =
    when (section) {
        ProfileSection.POSTS -> stringResource(R.string.profile_posts_section)
        ProfileSection.MY_EVENTS -> stringResource(R.string.profile_events_my)
        ProfileSection.REGISTERED_EVENTS -> stringResource(R.string.profile_events_registered)
        ProfileSection.SNO -> stringResource(R.string.nav_sno)
    }

@Composable
private fun ProfileSectionContent(
    section: ProfileSection,
    uiState: ProfileUiState,
    modifier: Modifier = Modifier,
    onEventClick: (String) -> Unit,
    onUserClick: (String) -> Unit,
    onSnoClick: (String) -> Unit,
    onPostClick: (String) -> Unit,
    onPostCommentClick: (String) -> Unit,
    onMessageUserClick: (String) -> Unit,
    onMediaClick: (String, Int) -> Unit,
    onRetryPersonalPosts: () -> Unit,
    onTogglePersonalPostReaction: (String) -> Unit,
    onDeletePersonalPost: (SocialPost) -> Unit,
) {
    LazyColumn(
        modifier =
            modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when (section) {
            ProfileSection.POSTS -> {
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
                            items = uiState.personalPosts,
                            key = { "post_${it.id}" },
                        ) { post ->
                            SocialPostCard(
                                post = post,
                                currentUserId = uiState.user?.id,
                                modifier = Modifier.padding(horizontal = 20.dp),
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
            }

            ProfileSection.MY_EVENTS -> {
                val plannedEvents = uiState.responsiblePlannedEvents
                val completedEvents = uiState.responsibleCompletedEvents
                if (plannedEvents.isEmpty() && completedEvents.isEmpty()) {
                    item(key = "events_empty") {
                        EmptyText(stringResource(R.string.profile_events_no_responsible))
                    }
                } else {
                    if (plannedEvents.isNotEmpty()) {
                        item(key = "planned_header") {
                            SectionHeader(stringResource(R.string.profile_events_planned))
                        }
                        items(
                            items = plannedEvents,
                            key = { "planned_${it.id}" },
                        ) { event ->
                            EventPreviewItem(event = event, onClick = { onEventClick(event.id) })
                        }
                    }
                    if (completedEvents.isNotEmpty()) {
                        item(key = "completed_header") {
                            SectionHeader(stringResource(R.string.profile_events_completed))
                        }
                        items(
                            items = completedEvents,
                            key = { "completed_${it.id}" },
                        ) { event ->
                            EventPreviewItem(event = event, onClick = { onEventClick(event.id) })
                        }
                    }
                }
            }

            ProfileSection.REGISTERED_EVENTS -> {
                if (uiState.registeredEvents.isEmpty()) {
                    item(key = "registered_empty") {
                        EmptyText(stringResource(R.string.profile_events_no_registered))
                    }
                } else {
                    items(
                        items = uiState.registeredEvents,
                        key = { "registered_${it.id}" },
                    ) { event ->
                        EventPreviewItem(event = event, onClick = { onEventClick(event.id) })
                    }
                }
            }

            ProfileSection.SNO -> {
                item(key = "joined_sno_header") {
                    SectionHeader(stringResource(R.string.profile_joined_sno_section))
                }
                if (uiState.joinedSnoList.isEmpty()) {
                    item(key = "joined_sno_empty") {
                        EmptyText(stringResource(R.string.profile_no_communities))
                    }
                } else {
                    items(
                        items = uiState.joinedSnoList,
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
                        items = uiState.subscribedSnoList,
                        key = { "subscribed_sno_${it.id}" },
                    ) { sno ->
                        SnoPreviewItem(sno = sno, onClick = { onSnoClick(sno.id) })
                    }
                }
            }
        }

        item(key = "bottom_space") {
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
