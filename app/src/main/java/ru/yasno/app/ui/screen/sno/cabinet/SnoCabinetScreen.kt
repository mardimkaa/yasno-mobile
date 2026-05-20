package ru.yasno.app.ui.screen.sno.cabinet

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import ru.yasno.app.domain.events.Event
import ru.yasno.app.domain.sno.SnoMembershipRosterEntry
import ru.yasno.app.domain.sno.SnoMembershipStatus
import ru.yasno.app.domain.sno.SnoRole
import ru.yasno.app.domain.social.AuditEntry
import ru.yasno.app.domain.social.WallItem
import ru.yasno.app.ui.components.EmptyState
import ru.yasno.app.ui.components.LoadingState
import ru.yasno.app.ui.components.YasnoAvatar
import ru.yasno.app.ui.components.YasnoDestructiveButton
import ru.yasno.app.ui.components.YasnoPrimaryButton
import ru.yasno.app.ui.components.YasnoSecondaryButton
import ru.yasno.app.ui.components.YasnoSnoAvatar
import ru.yasno.app.ui.components.YasnoTopAppBar
import ru.yasno.app.ui.components.yasnoCardShape
import ru.yasno.app.ui.components.yasnoFilledTextFieldColors
import ru.yasno.app.ui.components.yasnoSurfaceCardColors
import ru.yasno.app.ui.theme.YasnoSpacing

@Composable
fun SnoCabinetScreen(
    onBackClick: () -> Unit,
    onCreatePostClick: (String) -> Unit,
    onCreateEventClick: (String) -> Unit,
    onEditEventClick: (String) -> Unit,
    onPostClick: (String) -> Unit,
    onAuditClick: (String) -> Unit,
    viewModel: SnoCabinetViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val avatarPicker =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickVisualMedia(),
        ) { uri ->
            uri?.let { viewModel.onSettingsAvatarSelected(it.toString()) }
        }
    val launchAvatarPicker = {
        avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    LaunchedEffect(state.errorMessage, state.actionMessage) {
        val message = state.errorMessage ?: state.actionMessage
        if (!message.isNullOrBlank()) snackbarHostState.showSnackbar(message)
    }

    SnoCabinetContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onBackClick = onBackClick,
        onRefresh = viewModel::refresh,
        onTabSelected = viewModel::selectTab,
        onCreatePostClick = { onCreatePostClick(state.snoId) },
        onCreateEventClick = { onCreateEventClick(state.snoId) },
        onEditEventClick = onEditEventClick,
        onPostClick = onPostClick,
        onAuditClick = { onAuditClick(state.snoId) },
        onDescriptionChange = viewModel::onSettingsDescriptionChange,
        onAvatarClick = launchAvatarPicker,
        onSaveSettings = viewModel::saveSettings,
        onApprove = viewModel::approve,
        onReject = viewModel::reject,
        onPromote = viewModel::promote,
        onDemote = viewModel::demote,
        onRemove = viewModel::remove,
        onTransferOwnership = viewModel::transferOwnership,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SnoCabinetContent(
    state: SnoCabinetUiState,
    snackbarHostState: SnackbarHostState,
    onBackClick: () -> Unit,
    onRefresh: () -> Unit,
    onTabSelected: (SnoCabinetTab) -> Unit,
    onCreatePostClick: () -> Unit,
    onCreateEventClick: () -> Unit,
    onEditEventClick: (String) -> Unit,
    onPostClick: (String) -> Unit,
    onAuditClick: () -> Unit,
    onDescriptionChange: (String) -> Unit,
    onAvatarClick: () -> Unit,
    onSaveSettings: () -> Unit,
    onApprove: (SnoMembershipRosterEntry) -> Unit,
    onReject: (SnoMembershipRosterEntry) -> Unit,
    onPromote: (SnoMembershipRosterEntry) -> Unit,
    onDemote: (SnoMembershipRosterEntry) -> Unit,
    onRemove: (SnoMembershipRosterEntry) -> Unit,
    onTransferOwnership: (SnoMembershipRosterEntry) -> Unit,
) {
    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            YasnoTopAppBar(
                title = state.sno?.name ?: "Кабинет СНО",
                subtitle = "Посты, события и участники",
                onBackClick = onBackClick,
                actions = {
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Default.Refresh, contentDescription = "Обновить")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(padding),
        ) {
            ScrollableTabRow(selectedTabIndex = state.selectedTab.ordinal) {
                SnoCabinetTab.entries.forEach { tab ->
                    Tab(
                        selected = state.selectedTab == tab,
                        onClick = { onTabSelected(tab) },
                        text = { Text(tab.title) },
                    )
                }
            }

            if (state.isLoading) {
                LoadingState()
                return@Column
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (state.selectedTab) {
                    SnoCabinetTab.Overview -> {
                        item { OverviewPanel(state, onCreatePostClick, onCreateEventClick, onAuditClick) }
                        items(state.summary?.latestPosts.orEmpty(), key = { "latest-${it.id}" }) { post ->
                            SimplePostRow(post.id, post.body.ifBlank { "Публикация без текста" }, onPostClick)
                        }
                    }
                    SnoCabinetTab.Wall -> {
                        item { ActionButton("Опубликовать пост", onCreatePostClick) }
                        items(state.wallItems, key = { it.id }) { item ->
                            WallRow(item, onPostClick)
                        }
                    }
                    SnoCabinetTab.Events -> {
                        item { ActionButton("Создать мероприятие", onCreateEventClick) }
                        items(state.upcomingEvents, key = { it.id }) { event ->
                            EventRow(event, onEditEventClick)
                        }
                    }
                    SnoCabinetTab.Members -> {
                        items(state.members, key = { it.userId }) { member ->
                            MemberRow(
                                member = member,
                                viewerIsOwner = state.viewerIsOwner,
                                onApprove = onApprove,
                                onReject = onReject,
                                onPromote = onPromote,
                                onDemote = onDemote,
                                onRemove = onRemove,
                                onTransferOwnership = onTransferOwnership,
                            )
                        }
                    }
                    SnoCabinetTab.Settings -> {
                        item {
                            SettingsPanel(
                                state = state,
                                onDescriptionChange = onDescriptionChange,
                                onAvatarClick = onAvatarClick,
                                onSaveSettings = onSaveSettings,
                                onAuditClick = onAuditClick,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OverviewPanel(
    state: SnoCabinetUiState,
    onCreatePostClick: () -> Unit,
    onCreateEventClick: () -> Unit,
    onAuditClick: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KpiCard("Участники", state.summary?.membersCount ?: state.members.size, Modifier.weight(1f))
            KpiCard(
                "Заявки",
                state.summary?.pendingCount ?: state.members.count { it.status == SnoMembershipStatus.PENDING },
                Modifier.weight(1f),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KpiCard("Мероприятия", state.summary?.upcomingEventsCount ?: state.upcomingEvents.size, Modifier.weight(1f))
            KpiCard("Посты за 7 дней", state.summary?.postsWeekCount ?: 0, Modifier.weight(1f))
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(YasnoSpacing.space8),
            verticalArrangement = Arrangement.spacedBy(YasnoSpacing.space8),
        ) {
            YasnoPrimaryButton(
                text = "Пост",
                onClick = onCreatePostClick,
                leadingIcon = Icons.Default.Add,
                fullWidth = false,
            )
            YasnoSecondaryButton(
                text = "Мероприятие",
                onClick = onCreateEventClick,
                fullWidth = false,
            )
            YasnoSecondaryButton(
                text = "Журнал",
                onClick = onAuditClick,
                fullWidth = false,
            )
        }
    }
}

@Composable
private fun KpiCard(
    title: String,
    value: Int,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        shape = yasnoCardShape(),
        colors = yasnoSurfaceCardColors(),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(text = title, style = MaterialTheme.typography.labelMedium)
            Text(text = value.toString(), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ActionButton(
    text: String,
    onClick: () -> Unit,
) {
    YasnoPrimaryButton(
        text = text,
        onClick = onClick,
        leadingIcon = Icons.Default.Add,
    )
}

@Composable
private fun WallRow(
    item: WallItem,
    onPostClick: (String) -> Unit,
) {
    val post = item.post
    if (post != null) {
        SimplePostRow(post.id, post.body.ifBlank { "Публикация без текста" }, onPostClick)
    }
}

@Composable
private fun SimplePostRow(
    postId: String,
    title: String,
    onPostClick: (String) -> Unit,
) {
    Card(
        onClick = { onPostClick(postId) },
        modifier = Modifier.fillMaxWidth(),
        shape = yasnoCardShape(),
        colors = yasnoSurfaceCardColors(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(text = title, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun EventRow(
    event: Event,
    onEditEventClick: (String) -> Unit,
) {
    Card(
        onClick = { onEditEventClick(event.id) },
        modifier = Modifier.fillMaxWidth(),
        shape = yasnoCardShape(),
        colors = yasnoSurfaceCardColors(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(text = event.title, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = event.date, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MemberRow(
    member: SnoMembershipRosterEntry,
    viewerIsOwner: Boolean,
    onApprove: (SnoMembershipRosterEntry) -> Unit,
    onReject: (SnoMembershipRosterEntry) -> Unit,
    onPromote: (SnoMembershipRosterEntry) -> Unit,
    onDemote: (SnoMembershipRosterEntry) -> Unit,
    onRemove: (SnoMembershipRosterEntry) -> Unit,
    onTransferOwnership: (SnoMembershipRosterEntry) -> Unit,
) {
    var transferConfirmOpen by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }

    if (transferConfirmOpen) {
        AlertDialog(
            onDismissRequest = { transferConfirmOpen = false },
            title = { Text("Передать владение?") },
            text = {
                Text(
                    "${member.displayName} станет владельцем СНО. Вы потеряете права " +
                        "владельца и останетесь администратором. Действие необратимо.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    transferConfirmOpen = false
                    onTransferOwnership(member)
                }) { Text("Передать") }
            },
            dismissButton = {
                TextButton(onClick = { transferConfirmOpen = false }) { Text("Отмена") }
            },
        )
    }

    Card(
        onClick = { expanded = !expanded },
        modifier = Modifier.fillMaxWidth(),
        shape = yasnoCardShape(),
        colors = yasnoSurfaceCardColors(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                YasnoAvatar(seed = member.displayName, avatarUrl = member.avatarUrl, size = 40.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = member.displayName, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(text = member.email, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                AssistChip(onClick = {}, label = { Text("${member.status.name} / ${member.role.name}") })
            }
            if (expanded) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(YasnoSpacing.space8),
                    verticalArrangement = Arrangement.spacedBy(YasnoSpacing.space8),
                ) {
                    if (member.status == SnoMembershipStatus.PENDING) {
                        YasnoPrimaryButton(
                            text = "Одобрить",
                            onClick = { onApprove(member) },
                            fullWidth = false,
                        )
                        YasnoSecondaryButton(
                            text = "Отклонить",
                            onClick = { onReject(member) },
                            fullWidth = false,
                        )
                    }
                    if (!member.isOwner && member.status == SnoMembershipStatus.APPROVED) {
                        YasnoSecondaryButton(
                            text = if (member.role == SnoRole.ADMIN) "В участники" else "В админы",
                            onClick = { if (member.role == SnoRole.ADMIN) onDemote(member) else onPromote(member) },
                            fullWidth = false,
                        )
                        YasnoDestructiveButton(
                            text = "Удалить",
                            onClick = { onRemove(member) },
                            fullWidth = false,
                        )
                        // Only the current owner can hand over ownership; backend also enforces this,
                        // but hiding the button avoids a wasted 403.
                        if (viewerIsOwner) {
                            YasnoSecondaryButton(
                                text = "Передать владение",
                                onClick = { transferConfirmOpen = true },
                                fullWidth = false,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsPanel(
    state: SnoCabinetUiState,
    onDescriptionChange: (String) -> Unit,
    onAvatarClick: () -> Unit,
    onSaveSettings: () -> Unit,
    onAuditClick: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            YasnoSnoAvatar(
                seed = state.sno?.name.orEmpty(),
                avatarUrl = state.settingsAvatarLocalUri.ifBlank { state.settingsAvatarUrl },
                size = 64.dp,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Аватар СНО",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Изображение сохранится после нажатия «Сохранить»",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f),
                )
            }
            YasnoSecondaryButton(
                text = "Выбрать",
                onClick = onAvatarClick,
                enabled = !state.isUploadingSettingsAvatar && !state.isSavingSettings,
                isLoading = state.isUploadingSettingsAvatar,
                fullWidth = false,
            )
        }
        TextField(
            value = state.settingsDescription,
            onValueChange = onDescriptionChange,
            modifier = Modifier.fillMaxWidth(),
            minLines = 4,
            label = { Text("Описание") },
            shape = yasnoCardShape(),
            colors = yasnoFilledTextFieldColors(),
        )
        YasnoPrimaryButton(
            text = "Сохранить",
            onClick = onSaveSettings,
            enabled = !state.isSavingSettings,
            isLoading = state.isSavingSettings,
        )
        YasnoSecondaryButton(
            text = "Журнал изменений",
            onClick = onAuditClick,
        )
    }
}

@Composable
fun SnoAuditScreen(
    onBackClick: () -> Unit,
    viewModel: SnoCabinetViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsState()
    Scaffold(
        topBar = {
            YasnoTopAppBar(
                title = "Журнал изменений",
                subtitle = state.sno?.name,
                onBackClick = onBackClick,
            )
        },
    ) { padding ->
        if (state.audit.isEmpty()) {
            EmptyState(
                title = "История пока пуста",
                message = "Здесь появятся изменения состава, настроек и контента СНО.",
                modifier = Modifier.padding(padding),
            )
        } else {
            LazyColumn(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(padding),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(YasnoSpacing.space16),
                verticalArrangement = Arrangement.spacedBy(YasnoSpacing.space10),
            ) {
                items(state.audit, key = { it.id }) { entry ->
                    AuditRow(entry)
                }
            }
        }
    }
}

@Composable
private fun AuditRow(entry: AuditEntry) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = yasnoCardShape(),
        colors = yasnoSurfaceCardColors(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(text = entry.action, fontWeight = FontWeight.SemiBold)
            Text(text = entry.actorName.ifBlank { entry.actorUserId }, style = MaterialTheme.typography.bodySmall)
            Text(text = entry.createdAt, style = MaterialTheme.typography.bodySmall)
        }
    }
}
