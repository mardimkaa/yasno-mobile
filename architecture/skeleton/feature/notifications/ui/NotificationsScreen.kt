package app.yasno.feature.notifications.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Badge
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.yasno.core.domain.model.Notification
import app.yasno.core.domain.model.NotificationType
import app.yasno.feature.notifications.viewmodel.NotificationsEvent
import app.yasno.feature.notifications.viewmodel.NotificationsUiState
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(
    uiState: NotificationsUiState,
    onEvent: (NotificationsEvent) -> Unit,
    onNotificationClick: (Notification) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Уведомления")
                        if (uiState.unreadCount > 0) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Badge {
                                Text(uiState.unreadCount.toString())
                            }
                        }
                    }
                },
                actions = {
                    if (uiState.unreadCount > 0) {
                        TextButton(
                            onClick = { onEvent(NotificationsEvent.MarkAllAsRead) },
                        ) {
                            Text("Прочитать все")
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        when {
            uiState.isLoading && uiState.notifications.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }

            uiState.errorMessage != null && uiState.notifications.isEmpty() -> {
                ErrorContent(
                    onRetry = { onEvent(NotificationsEvent.Retry) },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                )
            }

            uiState.isEmpty -> {
                EmptyContent(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                )
            }

            else -> PullToRefreshBox(
                isRefreshing = uiState.isLoading,
                onRefresh = { onEvent(NotificationsEvent.Refresh) },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                NotificationsList(
                    notifications = uiState.notifications,
                    onNotificationClick = { notification ->
                        if (!notification.isRead) {
                            onEvent(NotificationsEvent.MarkAsRead(notification.id))
                        }
                        onNotificationClick(notification)
                    },
                    onDelete = { id -> onEvent(NotificationsEvent.Delete(id)) },
                    onMarkAsRead = { id -> onEvent(NotificationsEvent.MarkAsRead(id)) },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NotificationsList(
    notifications: List<Notification>,
    onNotificationClick: (Notification) -> Unit,
    onDelete: (String) -> Unit,
    onMarkAsRead: (String) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 8.dp),
    ) {
        items(
            items = notifications,
            key = { it.id },
        ) { notification ->
            val dismissState = rememberSwipeToDismissBoxState(
                confirmValueChange = { value ->
                    when (value) {
                        SwipeToDismissBoxValue.EndToStart -> {
                            onDelete(notification.id)
                            true
                        }
                        SwipeToDismissBoxValue.StartToEnd -> {
                            onMarkAsRead(notification.id)
                            false // return false so the box animates back to Settled
                        }
                        SwipeToDismissBoxValue.Settled -> false
                    }
                },
            )

            SwipeToDismissBox(
                state = dismissState,
                backgroundContent = {
                    val direction = dismissState.dismissDirection
                    val color by animateColorAsState(
                        targetValue = when (direction) {
                            SwipeToDismissBoxValue.EndToStart ->
                                MaterialTheme.colorScheme.errorContainer
                            SwipeToDismissBoxValue.StartToEnd ->
                                MaterialTheme.colorScheme.primaryContainer
                            else -> MaterialTheme.colorScheme.surface
                        },
                        label = "swipe_bg",
                    )
                    val icon = when (direction) {
                        SwipeToDismissBoxValue.EndToStart -> Icons.Filled.Delete
                        else -> Icons.Filled.Notifications
                    }
                    val alignment = when (direction) {
                        SwipeToDismissBoxValue.EndToStart -> Alignment.CenterEnd
                        else -> Alignment.CenterStart
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(color)
                            .padding(horizontal = 20.dp),
                        contentAlignment = alignment,
                    ) {
                        Icon(icon, contentDescription = null)
                    }
                },
            ) {
                NotificationItem(
                    notification = notification,
                    onClick = { onNotificationClick(notification) },
                )
            }
        }
    }
}

@Composable
private fun NotificationItem(
    notification: Notification,
    onClick: () -> Unit,
) {
    val bgColor = if (!notification.isRead) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.12f)
    } else {
        MaterialTheme.colorScheme.surface
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        // ── Type icon ────────────────────────────────────
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(
                    MaterialTheme.colorScheme.secondaryContainer,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = notification.type.icon(),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        // ── Content ──────────────────────────────────────
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = notification.title,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = if (!notification.isRead) {
                            FontWeight.SemiBold
                        } else {
                            FontWeight.Normal
                        },
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = formatRelativeTime(notification.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (!notification.body.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = notification.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // ── Unread indicator ─────────────────────────────
        if (!notification.isRead) {
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .padding(top = 6.dp)
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}

// ── Helpers ──────────────────────────────────────────────────

private fun NotificationType.icon(): ImageVector = when (this) {
    NotificationType.EVENT_NEW -> Icons.Filled.DateRange
    NotificationType.APPLICATION_STATUS -> Icons.Filled.Person
    NotificationType.MEMBERSHIP_STATUS -> Icons.Filled.Person
    NotificationType.SYSTEM -> Icons.Filled.Info
}

private val timeFormatter = DateTimeFormatter
    .ofPattern("dd.MM HH:mm")
    .withZone(ZoneId.systemDefault())

private fun formatRelativeTime(instant: Instant): String {
    val now = Instant.now()
    val minutes = ChronoUnit.MINUTES.between(instant, now)
    return when {
        minutes < 1 -> "только что"
        minutes < 60 -> "${minutes}м"
        minutes < 1440 -> "${minutes / 60}ч"
        minutes < 10080 -> "${minutes / 1440}д"
        else -> timeFormatter.format(instant)
    }
}

// ── Shared helper composables ────────────────────────────────

@Composable
private fun EmptyContent(modifier: Modifier = Modifier) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                Icons.Filled.Notifications,
                contentDescription = null,
                modifier = Modifier.size(64.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Нет уведомлений",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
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

private val previewNotifications = listOf(
    Notification(
        id = "n-1",
        userId = "u-1",
        type = NotificationType.EVENT_NEW,
        title = "Новое мероприятие",
        body = "Конференция по машинному обучению добавлена в расписание",
        payload = mapOf("event_id" to "e-1"),
        isRead = false,
        createdAt = Instant.now().minus(5, ChronoUnit.MINUTES),
    ),
    Notification(
        id = "n-2",
        userId = "u-1",
        type = NotificationType.APPLICATION_STATUS,
        title = "Заявка одобрена",
        body = "Ваша заявка на участие в хакатоне была одобрена",
        isRead = false,
        createdAt = Instant.now().minus(2, ChronoUnit.HOURS),
    ),
    Notification(
        id = "n-3",
        userId = "u-1",
        type = NotificationType.MEMBERSHIP_STATUS,
        title = "Вступление в НОЦ",
        body = "Вы приняты в НОЦ «Информатика»",
        isRead = true,
        createdAt = Instant.now().minus(1, ChronoUnit.DAYS),
    ),
    Notification(
        id = "n-4",
        userId = "u-1",
        type = NotificationType.SYSTEM,
        title = "Обновление системы",
        body = "Доступна новая версия приложения",
        isRead = true,
        createdAt = Instant.now().minus(3, ChronoUnit.DAYS),
    ),
)

@Preview(showBackground = true)
@Composable
private fun NotificationsPreview() {
    MaterialTheme {
        NotificationsScreen(
            uiState = NotificationsUiState(
                isLoading = false,
                notifications = previewNotifications,
                unreadCount = 2,
            ),
            onEvent = {},
            onNotificationClick = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun NotificationsEmptyPreview() {
    MaterialTheme {
        NotificationsScreen(
            uiState = NotificationsUiState(
                isLoading = false,
                notifications = emptyList(),
            ),
            onEvent = {},
            onNotificationClick = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun NotificationsLoadingPreview() {
    MaterialTheme {
        NotificationsScreen(
            uiState = NotificationsUiState(isLoading = true),
            onEvent = {},
            onNotificationClick = {},
        )
    }
}
