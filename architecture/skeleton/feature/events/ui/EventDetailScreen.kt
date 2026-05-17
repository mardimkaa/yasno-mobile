package app.yasno.feature.events.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.yasno.core.common.UiText
import app.yasno.core.domain.model.ApprovalStatus
import app.yasno.core.domain.model.Event
import app.yasno.core.domain.model.EventStatus
import app.yasno.core.domain.model.EventType
import app.yasno.feature.events.viewmodel.EventDetailUiState
import java.time.Instant

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventDetailScreen(
    uiState: EventDetailUiState,
    onNavigateBack: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(uiState.event?.title ?: "Мероприятие") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
            )
        },
        modifier = modifier,
    ) { padding ->
        when {
            uiState.isLoading -> {
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }
            uiState.errorMessage != null -> {
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = uiState.errorMessage.asString(LocalContext.current),
                            color = MaterialTheme.colorScheme.error,
                        )
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = onRetry) {
                            Text("Повторить")
                        }
                    }
                }
            }
            uiState.event != null -> {
                EventDetailContent(
                    event = uiState.event,
                    modifier = Modifier.padding(padding),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EventDetailContent(
    event: Event,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) {
        Text(
            text = event.title,
            style = MaterialTheme.typography.headlineSmall,
        )

        Spacer(Modifier.height(8.dp))

        // ── Date & time ──
        DetailRow("Начало", formatEventDate(event.startDateTime))
        DetailRow("Окончание", formatEventDate(event.endDateTime))

        event.registrationDeadline?.let { deadline ->
            DetailRow("Регистрация до", formatEventDate(deadline))
        }

        Spacer(Modifier.height(8.dp))
        HorizontalDivider()
        Spacer(Modifier.height(8.dp))

        // ── Location ──
        if (event.isOnline) {
            DetailRow("Формат", "Онлайн")
            event.onlineLink?.let { link ->
                DetailRow("Ссылка", link)
            }
        } else {
            DetailRow("Формат", "Очный")
            event.location?.let { loc ->
                DetailRow("Место", loc)
            }
        }

        // ── Type & status ──
        DetailRow("Тип", eventTypeLabel(event.eventType))
        DetailRow("Статус", eventStatusLabel(event.status))

        event.category?.let { cat ->
            DetailRow("Категория", cat)
        }

        // ── Description ──
        event.description?.let { desc ->
            Spacer(Modifier.height(8.dp))
            HorizontalDivider()
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Описание",
                style = MaterialTheme.typography.titleSmall,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = desc,
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        // ── Tags ──
        if (event.tags.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                event.tags.forEach { tag ->
                    AssistChip(
                        onClick = {},
                        label = { Text(tag) },
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Column(modifier = Modifier.padding(vertical = 2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

private fun eventTypeLabel(type: EventType): String = when (type) {
    EventType.OPEN -> "Открытый"
    EventType.CLOSED -> "Закрытый"
    EventType.INTERNAL -> "Внутренний"
}

private fun eventStatusLabel(status: EventStatus): String = when (status) {
    EventStatus.PLANNED -> "Запланировано"
    EventStatus.IN_PROGRESS -> "Проходит"
    EventStatus.COMPLETED -> "Завершено"
    EventStatus.CANCELLED -> "Отменено"
}

// ── Preview ──────────────────────────────────────────────────

@Preview(showBackground = true)
@Composable
private fun EventDetailScreenPreview() {
    MaterialTheme {
        EventDetailScreen(
            uiState = EventDetailUiState(
                event = Event(
                    id = "1",
                    title = "Хакатон «ЯСНО» 2026",
                    description = "Весенний хакатон для студентов всех факультетов.\n\nПриглашаем всех желающих принять участие.",
                    startDateTime = Instant.parse("2026-04-15T10:00:00Z"),
                    endDateTime = Instant.parse("2026-04-16T18:00:00Z"),
                    location = "Корпус Б, ауд. 301",
                    organizerId = "user-1",
                    snoId = "sno-1",
                    category = "Хакатон",
                    tags = listOf("kotlin", "android", "compose"),
                    eventType = EventType.OPEN,
                    status = EventStatus.PLANNED,
                    approvalStatus = ApprovalStatus.APPROVED,
                    registrationDeadline = Instant.parse("2026-04-10T23:59:00Z"),
                ),
            ),
            onNavigateBack = {},
            onRetry = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun EventDetailScreenLoadingPreview() {
    MaterialTheme {
        EventDetailScreen(
            uiState = EventDetailUiState(isLoading = true),
            onNavigateBack = {},
            onRetry = {},
        )
    }
}
