package app.yasno.feature.events.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.yasno.core.domain.model.ApprovalStatus
import app.yasno.core.domain.model.Event
import app.yasno.core.domain.model.EventStatus
import app.yasno.feature.events.viewmodel.EventsListEvent
import app.yasno.feature.events.viewmodel.EventsListUiState
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventsListScreen(
    uiState: EventsListUiState,
    onEvent: (EventsListEvent) -> Unit,
    onEventClick: (String) -> Unit,
    onSearchClick: () -> Unit,
    onCreateClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Мероприятия") },
                actions = {
                    IconButton(onClick = onSearchClick) {
                        Icon(Icons.Filled.Search, contentDescription = "Поиск")
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onCreateClick) {
                Icon(Icons.Filled.Add, contentDescription = "Создать мероприятие")
            }
        },
        modifier = modifier,
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = { onEvent(EventsListEvent.Refresh) },
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when {
                uiState.isLoading && uiState.events.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                uiState.errorMessage != null && uiState.events.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = uiState.errorMessage.asString(LocalContext.current),
                                color = MaterialTheme.colorScheme.error,
                            )
                            Spacer(Modifier.height(16.dp))
                            Button(onClick = { onEvent(EventsListEvent.Retry) }) {
                                Text("Повторить")
                            }
                        }
                    }
                }
                uiState.isEmpty -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Нет мероприятий")
                    }
                }
                else -> {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(items = uiState.events, key = { it.id }) { event ->
                            EventListCard(
                                event = event,
                                onClick = { onEventClick(event.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun EventListCard(
    event: Event,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = event.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(Modifier.height(4.dp))

            Text(
                text = formatEventDate(event.startDateTime),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            event.description?.let { desc ->
                Spacer(Modifier.height(4.dp))
                Text(
                    text = desc,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (event.tags.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = event.tags.joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

// ── Preview ──────────────────────────────────────────────────

@Preview(showBackground = true)
@Composable
private fun EventsListScreenPreview() {
    MaterialTheme {
        EventsListScreen(
            uiState = EventsListUiState(events = previewEventsList),
            onEvent = {},
            onEventClick = {},
            onSearchClick = {},
            onCreateClick = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun EventsListScreenEmptyPreview() {
    MaterialTheme {
        EventsListScreen(
            uiState = EventsListUiState(),
            onEvent = {},
            onEventClick = {},
            onSearchClick = {},
            onCreateClick = {},
        )
    }
}

// ── Shared helpers ───────────────────────────────────────────

internal val eventDateFormatter: DateTimeFormatter = DateTimeFormatter
    .ofPattern("d MMMM yyyy, HH:mm")
    .withZone(ZoneId.systemDefault())

internal fun formatEventDate(instant: Instant): String = eventDateFormatter.format(instant)

internal val previewEventsList = listOf(
    Event(
        id = "1",
        title = "Хакатон «ЯСНО» 2026",
        description = "Весенний хакатон для студентов",
        startDateTime = Instant.parse("2026-04-15T10:00:00Z"),
        endDateTime = Instant.parse("2026-04-16T18:00:00Z"),
        organizerId = "user-1",
        snoId = "sno-1",
        tags = listOf("kotlin", "android"),
        status = EventStatus.PLANNED,
        approvalStatus = ApprovalStatus.APPROVED,
    ),
    Event(
        id = "2",
        title = "Семинар по ML",
        description = "Введение в нейронные сети",
        startDateTime = Instant.parse("2026-04-20T14:00:00Z"),
        endDateTime = Instant.parse("2026-04-20T17:00:00Z"),
        organizerId = "user-2",
        snoId = "sno-1",
        tags = listOf("ML", "python"),
        status = EventStatus.PLANNED,
        approvalStatus = ApprovalStatus.APPROVED,
    ),
)
