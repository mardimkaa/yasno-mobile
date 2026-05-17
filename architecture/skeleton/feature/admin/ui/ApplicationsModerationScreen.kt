package app.yasno.feature.admin.ui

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.yasno.core.domain.model.ApplicationStatus
import app.yasno.feature.admin.viewmodel.ApplicationFilter
import app.yasno.feature.admin.viewmodel.EnrichedApplication
import app.yasno.feature.admin.viewmodel.ModerationEvent
import app.yasno.feature.admin.viewmodel.ModerationUiState
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApplicationsModerationScreen(
    uiState: ModerationUiState,
    onEvent: (ModerationEvent) -> Unit,
    onNavigateBack: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Модерация заявок") },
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
            uiState.isAccessDenied -> AccessDeniedModerationContent(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            )

            uiState.isLoading && uiState.allApplications.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }

            uiState.errorMessage != null && uiState.allApplications.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "Произошла ошибка",
                            style = MaterialTheme.typography.headlineSmall,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        TextButton(onClick = { onEvent(ModerationEvent.Refresh) }) {
                            Text("Повторить")
                        }
                    }
                }
            }

            else -> PullToRefreshBox(
                isRefreshing = uiState.isLoading,
                onRefresh = { onEvent(ModerationEvent.Refresh) },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                ModerationContent(
                    uiState = uiState,
                    onEvent = onEvent,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModerationContent(
    uiState: ModerationUiState,
    onEvent: (ModerationEvent) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // ── Filter chips ─────────────────────────────────
        item {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ApplicationFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = uiState.currentFilter == filter,
                        onClick = {
                            onEvent(ModerationEvent.FilterChanged(filter))
                        },
                        label = { Text(filter.label) },
                    )
                }
            }
        }

        // ── Counter ──────────────────────────────────────
        item {
            Text(
                text = "Найдено: ${uiState.filteredApplications.size}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // ── Empty state ──────────────────────────────────
        if (uiState.isEmpty) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Нет заявок по выбранному фильтру",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // ── Application cards ────────────────────────────
        items(
            items = uiState.filteredApplications,
            key = { it.id },
        ) { application ->
            ApplicationCard(
                application = application,
                isProcessing = uiState.processingApplicationId == application.id,
                onApprove = { onEvent(ModerationEvent.Approve(application.id)) },
                onReject = { onEvent(ModerationEvent.Reject(application.id)) },
            )
        }
    }
}

@Composable
private fun ApplicationCard(
    application: EnrichedApplication,
    isProcessing: Boolean,
    onApprove: () -> Unit,
    onReject: () -> Unit,
) {
    val formatter = DateTimeFormatter
        .ofPattern("dd.MM.yyyy HH:mm")
        .withZone(ZoneId.systemDefault())

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = when (application.status) {
                ApplicationStatus.APPROVED -> MaterialTheme.colorScheme
                    .primaryContainer.copy(alpha = 0.3f)
                ApplicationStatus.REJECTED -> MaterialTheme.colorScheme
                    .errorContainer.copy(alpha = 0.3f)
                ApplicationStatus.PENDING -> MaterialTheme.colorScheme.surface
            },
        ),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // ── Header: user info + status badge ─────────
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = application.userName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = application.userEmail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ApplicationStatusBadge(status = application.status)
            }

            Spacer(modifier = Modifier.height(8.dp))

            // ── Event info ───────────────────────────────
            Text(
                text = application.eventTitle,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "Подана: ${formatter.format(application.createdAt)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // ── Action buttons (only for PENDING) ────────
            if (application.status == ApplicationStatus.PENDING) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isProcessing) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    } else {
                        IconButton(onClick = onReject) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = "Отклонить",
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        IconButton(onClick = onApprove) {
                            Icon(
                                Icons.Filled.Check,
                                contentDescription = "Одобрить",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ApplicationStatusBadge(status: ApplicationStatus) {
    val (text, color) = when (status) {
        ApplicationStatus.PENDING -> "Ожидает" to MaterialTheme.colorScheme.tertiary
        ApplicationStatus.APPROVED -> "Одобрена" to MaterialTheme.colorScheme.primary
        ApplicationStatus.REJECTED -> "Отклонена" to MaterialTheme.colorScheme.error
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.15f)),
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            color = color,
        )
    }
}

@Composable
private fun AccessDeniedModerationContent(modifier: Modifier = Modifier) {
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
        }
    }
}

// ── Previews ─────────────────────────────────────────────────

private val previewApplications = listOf(
    EnrichedApplication(
        id = "a-1",
        userId = "u-1",
        userName = "Иванов Пётр Сергеевич",
        userEmail = "ivanov@university.ru",
        eventId = "e-1",
        eventTitle = "Конференция по машинному обучению",
        status = ApplicationStatus.PENDING,
        createdAt = Instant.now(),
    ),
    EnrichedApplication(
        id = "a-2",
        userId = "u-2",
        userName = "Сидорова Анна Викторовна",
        userEmail = "sidorova@university.ru",
        eventId = "e-1",
        eventTitle = "Конференция по машинному обучению",
        status = ApplicationStatus.PENDING,
        createdAt = Instant.now(),
    ),
    EnrichedApplication(
        id = "a-3",
        userId = "u-3",
        userName = "Козлов Дмитрий Олегович",
        userEmail = "kozlov@university.ru",
        eventId = "e-2",
        eventTitle = "Хакатон Spring 2026",
        status = ApplicationStatus.APPROVED,
        createdAt = Instant.now(),
    ),
    EnrichedApplication(
        id = "a-4",
        userId = "u-4",
        userName = "Волкова Мария Андреевна",
        userEmail = "volkova@university.ru",
        eventId = "e-2",
        eventTitle = "Хакатон Spring 2026",
        status = ApplicationStatus.REJECTED,
        createdAt = Instant.now(),
    ),
)

@Preview(showBackground = true)
@Composable
private fun ModerationPendingPreview() {
    MaterialTheme {
        ApplicationsModerationScreen(
            uiState = ModerationUiState(
                isLoading = false,
                allApplications = previewApplications,
                filteredApplications = previewApplications.filter {
                    it.status == ApplicationStatus.PENDING
                },
                currentFilter = ApplicationFilter.PENDING,
            ),
            onEvent = {},
            onNavigateBack = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ModerationAllPreview() {
    MaterialTheme {
        ApplicationsModerationScreen(
            uiState = ModerationUiState(
                isLoading = false,
                allApplications = previewApplications,
                filteredApplications = previewApplications,
                currentFilter = ApplicationFilter.ALL,
            ),
            onEvent = {},
            onNavigateBack = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ModerationEmptyPreview() {
    MaterialTheme {
        ApplicationsModerationScreen(
            uiState = ModerationUiState(
                isLoading = false,
                allApplications = emptyList(),
                filteredApplications = emptyList(),
                currentFilter = ApplicationFilter.PENDING,
            ),
            onEvent = {},
            onNavigateBack = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ModerationAccessDeniedPreview() {
    MaterialTheme {
        ApplicationsModerationScreen(
            uiState = ModerationUiState(
                isLoading = false,
                isAccessDenied = true,
            ),
            onEvent = {},
            onNavigateBack = {},
        )
    }
}
