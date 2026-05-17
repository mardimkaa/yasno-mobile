package app.yasno.feature.admin.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.yasno.core.domain.model.ApprovalStatus
import app.yasno.core.domain.model.Event
import app.yasno.core.domain.model.EventStatus
import app.yasno.core.domain.model.EventType
import app.yasno.feature.admin.viewmodel.AdminPanelEvent
import app.yasno.feature.admin.viewmodel.AdminPanelUiState
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminPanelScreen(
    uiState: AdminPanelUiState,
    onEvent: (AdminPanelEvent) -> Unit,
    onNavigateToModeration: () -> Unit,
    onNavigateBack: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Панель администратора") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Назад",
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        when {
            uiState.isAccessDenied -> AccessDeniedContent(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            )

            uiState.isLoading -> LoadingContent(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            )

            uiState.errorMessage != null -> ErrorContent(
                onRetry = { onEvent(AdminPanelEvent.Retry) },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            )

            else -> PullToRefreshBox(
                isRefreshing = uiState.isLoading,
                onRefresh = { onEvent(AdminPanelEvent.Refresh) },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                AdminPanelContent(
                    uiState = uiState,
                    onNavigateToModeration = onNavigateToModeration,
                )
            }
        }
    }
}

@Composable
private fun AdminPanelContent(
    uiState: AdminPanelUiState,
    onNavigateToModeration: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // ── Summary cards ────────────────────────────────
        item {
            Text(
                text = "Обзор",
                style = MaterialTheme.typography.titleLarge,
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                StatCard(
                    title = "Заявки",
                    value = uiState.pendingApplicationsCount.toString(),
                    subtitle = "ожидают модерации",
                    icon = Icons.Filled.Person,
                    modifier = Modifier.weight(1f),
                )
                StatCard(
                    title = "Мероприятия",
                    value = uiState.pendingEventsCount.toString(),
                    subtitle = "на согласовании",
                    icon = Icons.Filled.DateRange,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                StatCard(
                    title = "Всего событий",
                    value = uiState.totalEventsCount.toString(),
                    subtitle = "в системе",
                    icon = Icons.Filled.Notifications,
                    modifier = Modifier.weight(1f),
                )
                StatCard(
                    title = "Всего заявок",
                    value = uiState.totalApplicationsCount.toString(),
                    subtitle = "в системе",
                    icon = Icons.Filled.Person,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // ── Quick action ─────────────────────────────────
        item {
            Spacer(modifier = Modifier.height(8.dp))
            Card(
                onClick = onNavigateToModeration,
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                ),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Filled.Person,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Модерация заявок",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(
                            text = "${uiState.pendingApplicationsCount} заявок ожидают решения",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                .copy(alpha = 0.7f),
                        )
                    }
                }
            }
        }

        // ── Recent pending events ────────────────────────
        if (uiState.recentPendingEvents.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Мероприятия на согласовании",
                    style = MaterialTheme.typography.titleMedium,
                )
            }

            items(
                items = uiState.recentPendingEvents,
                key = { it.id },
            ) { event ->
                PendingEventCard(event = event)
            }
        }
    }
}

@Composable
private fun StatCard(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    icon,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PendingEventCard(event: Event) {
    val formatter = DateTimeFormatter
        .ofPattern("dd.MM.yyyy HH:mm")
        .withZone(ZoneId.systemDefault())

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = event.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = formatter.format(event.startDateTime),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!event.description.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = event.description,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

// ── Shared helper composables ────────────────────────────────

@Composable
private fun AccessDeniedContent(modifier: Modifier = Modifier) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                Icons.Filled.Lock,
                contentDescription = null,
                modifier = Modifier.size(64.dp),
                tint = MaterialTheme.colorScheme.error,
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Доступ запрещён",
                style = MaterialTheme.typography.headlineSmall,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Эта страница доступна только администраторам",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun LoadingContent(modifier: Modifier = Modifier) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}

@Composable
private fun ErrorContent(
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "Произошла ошибка",
                style = MaterialTheme.typography.headlineSmall,
            )
            Spacer(modifier = Modifier.height(8.dp))
            TextButton(onClick = onRetry) {
                Text("Повторить")
            }
        }
    }
}

// ── Previews ─────────────────────────────────────────────────

private val previewEvents = listOf(
    Event(
        id = "e-1",
        title = "Конференция по машинному обучению",
        description = "Ежегодная конференция для студентов и аспирантов",
        startDateTime = Instant.now(),
        endDateTime = Instant.now(),
        organizerId = "u-1",
        snoId = "sno-1",
        approvalStatus = ApprovalStatus.PENDING,
    ),
    Event(
        id = "e-2",
        title = "Хакатон Spring 2026",
        startDateTime = Instant.now(),
        endDateTime = Instant.now(),
        organizerId = "u-2",
        snoId = "sno-1",
        approvalStatus = ApprovalStatus.PENDING,
    ),
)

@Preview(showBackground = true)
@Composable
private fun AdminPanelPreview() {
    MaterialTheme {
        AdminPanelScreen(
            uiState = AdminPanelUiState(
                isLoading = false,
                pendingEventsCount = 3,
                pendingApplicationsCount = 12,
                totalEventsCount = 47,
                totalApplicationsCount = 156,
                recentPendingEvents = previewEvents,
            ),
            onEvent = {},
            onNavigateToModeration = {},
            onNavigateBack = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun AdminPanelAccessDeniedPreview() {
    MaterialTheme {
        AdminPanelScreen(
            uiState = AdminPanelUiState(
                isLoading = false,
                isAccessDenied = true,
            ),
            onEvent = {},
            onNavigateToModeration = {},
            onNavigateBack = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun AdminPanelLoadingPreview() {
    MaterialTheme {
        AdminPanelScreen(
            uiState = AdminPanelUiState(isLoading = true),
            onEvent = {},
            onNavigateToModeration = {},
            onNavigateBack = {},
        )
    }
}
