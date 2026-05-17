package app.yasno.feature.home.ui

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import app.yasno.feature.home.viewmodel.HomeEvent
import app.yasno.feature.home.viewmodel.HomeUiState
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    uiState: HomeUiState,
    onEvent: (HomeEvent) -> Unit,
    onEventClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()

    PullToRefreshBox(
        isRefreshing = uiState.isRefreshing,
        onRefresh = { onEvent(HomeEvent.Refresh) },
        modifier = modifier.fillMaxSize(),
    ) {
        when {
            uiState.isLoading && uiState.events.isEmpty() -> {
                LoadingContent()
            }
            uiState.errorMessage != null && uiState.events.isEmpty() -> {
                ErrorContent(
                    message = uiState.errorMessage.asString(LocalContext.current),
                    onRetry = { onEvent(HomeEvent.Retry) },
                )
            }
            uiState.isEmpty -> {
                EmptyContent()
            }
            else -> {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(bottom = 16.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    // ── Featured carousel ────────────────────
                    if (uiState.featuredEvents.isNotEmpty()) {
                        item(key = "carousel_header") {
                            Text(
                                text = "Избранное",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(
                                    start = 16.dp, end = 16.dp,
                                    top = 16.dp, bottom = 8.dp,
                                ),
                            )
                        }
                        item(key = "carousel") {
                            FeaturedCarousel(
                                events = uiState.featuredEvents,
                                onEventClick = onEventClick,
                            )
                        }
                    }

                    // ── Feed header ──────────────────────────
                    item(key = "feed_header") {
                        Text(
                            text = "Мероприятия",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(
                                start = 16.dp, end = 16.dp,
                                top = 16.dp, bottom = 8.dp,
                            ),
                        )
                    }

                    // ── Event feed ───────────────────────────
                    items(
                        items = uiState.events,
                        key = { it.id },
                    ) { event ->
                        EventFeedCard(
                            event = event,
                            onClick = { onEventClick(event.id) },
                            modifier = Modifier.padding(
                                horizontal = 16.dp, vertical = 4.dp,
                            ),
                        )
                    }
                }
            }
        }
    }
}

// ── Carousel ─────────────────────────────────────────────────

@Composable
private fun FeaturedCarousel(
    events: List<Event>,
    onEventClick: (String) -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(items = events, key = { "featured-${it.id}" }) { event ->
            FeaturedCard(
                event = event,
                onClick = { onEventClick(event.id) },
            )
        }
    }
}

@Composable
private fun FeaturedCard(
    event: Event,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth(0.8f)
            .height(160.dp)
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = event.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Column {
                event.description?.let { desc ->
                    Text(
                        text = desc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                }
                Text(
                    text = formatDate(event.startDateTime),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.6f),
                )
            }
        }
    }
}

// ── Event feed card ──────────────────────────────────────────

@Composable
private fun EventFeedCard(
    event: Event,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
        ) {
            Text(
                text = event.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(Modifier.height(4.dp))

            Text(
                text = formatDate(event.startDateTime),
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
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

// ── State screens ────────────────────────────────────────────

@Composable
private fun LoadingContent() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator()
    }
}

@Composable
private fun ErrorContent(
    message: String,
    onRetry: () -> Unit,
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.error,
            )
            Spacer(Modifier.height(16.dp))
            Button(onClick = onRetry) {
                Text("Повторить")
            }
        }
    }
}

@Composable
private fun EmptyContent() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "Нет мероприятий",
                style = MaterialTheme.typography.bodyLarge,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Потяните вниз для обновления",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// ── Helpers ──────────────────────────────────────────────────

private val dateFormatter = DateTimeFormatter
    .ofPattern("d MMMM yyyy, HH:mm")
    .withZone(ZoneId.systemDefault())

private fun formatDate(instant: Instant): String = dateFormatter.format(instant)

// ── Previews ─────────────────────────────────────────────────

private val previewEvents = listOf(
    Event(
        id = "1",
        title = "Хакатон «ЯСНО» 2026",
        description = "Весенний хакатон для студентов всех факультетов",
        startDateTime = Instant.parse("2026-04-15T10:00:00Z"),
        endDateTime = Instant.parse("2026-04-16T18:00:00Z"),
        organizerId = "user-1",
        snoId = "sno-1",
        tags = listOf("kotlin", "android"),
        bannerImageUrl = "https://example.com/banner.jpg",
        status = EventStatus.PLANNED,
        approvalStatus = ApprovalStatus.APPROVED,
    ),
    Event(
        id = "2",
        title = "Семинар по машинному обучению",
        description = "Введение в нейронные сети и PyTorch",
        startDateTime = Instant.parse("2026-04-20T14:00:00Z"),
        endDateTime = Instant.parse("2026-04-20T17:00:00Z"),
        organizerId = "user-2",
        snoId = "sno-1",
        tags = listOf("ML", "python"),
        status = EventStatus.PLANNED,
        approvalStatus = ApprovalStatus.APPROVED,
    ),
    Event(
        id = "3",
        title = "Конференция «Наука и инновации»",
        startDateTime = Instant.parse("2026-05-10T09:00:00Z"),
        endDateTime = Instant.parse("2026-05-11T18:00:00Z"),
        organizerId = "user-1",
        snoId = "sno-2",
        bannerImageUrl = "https://example.com/conf.jpg",
        status = EventStatus.PLANNED,
        approvalStatus = ApprovalStatus.APPROVED,
    ),
)

@Preview(showBackground = true)
@Composable
private fun HomeScreenPreview() {
    MaterialTheme {
        HomeScreen(
            uiState = HomeUiState(
                events = previewEvents,
                featuredEvents = previewEvents.filter { it.bannerImageUrl != null },
            ),
            onEvent = {},
            onEventClick = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun HomeScreenLoadingPreview() {
    MaterialTheme {
        HomeScreen(
            uiState = HomeUiState(isLoading = true),
            onEvent = {},
            onEventClick = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun HomeScreenEmptyPreview() {
    MaterialTheme {
        HomeScreen(
            uiState = HomeUiState(),
            onEvent = {},
            onEventClick = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun HomeScreenErrorPreview() {
    MaterialTheme {
        HomeScreen(
            uiState = HomeUiState(
                errorMessage = app.yasno.core.common.UiText.literal(
                    "Не удалось загрузить мероприятия",
                ),
            ),
            onEvent = {},
            onEventClick = {},
        )
    }
}
