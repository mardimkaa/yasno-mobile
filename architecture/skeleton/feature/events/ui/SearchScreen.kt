package app.yasno.feature.events.ui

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.yasno.core.domain.model.ApprovalStatus
import app.yasno.core.domain.model.Event
import app.yasno.core.domain.model.EventStatus
import app.yasno.feature.events.viewmodel.SearchUiState
import app.yasno.feature.events.viewmodel.SearchViewModel
import java.time.Instant

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    uiState: SearchUiState,
    onQueryChange: (String) -> Unit,
    onFilterOnlineChange: (Boolean?) -> Unit,
    onEventClick: (String) -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Поиск") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
            )
        },
        modifier = modifier,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            // ── Search field ──
            OutlinedTextField(
                value = uiState.query,
                onValueChange = onQueryChange,
                label = { Text("Поиск мероприятий") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .focusRequester(focusRequester),
            )

            Spacer(Modifier.height(8.dp))

            // ── Filters ──
            Row(
                modifier = Modifier.padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = uiState.filterOnline == null,
                    onClick = { onFilterOnlineChange(null) },
                    label = { Text("Все") },
                )
                FilterChip(
                    selected = uiState.filterOnline == false,
                    onClick = {
                        onFilterOnlineChange(if (uiState.filterOnline == false) null else false)
                    },
                    label = { Text("Очные") },
                )
                FilterChip(
                    selected = uiState.filterOnline == true,
                    onClick = {
                        onFilterOnlineChange(if (uiState.filterOnline == true) null else true)
                    },
                    label = { Text("Онлайн") },
                )
            }

            // ── Progress ──
            if (uiState.isSearching) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            } else {
                Spacer(Modifier.height(4.dp))
            }

            // ── Results ──
            when {
                uiState.errorMessage != null -> {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = uiState.errorMessage.asString(LocalContext.current),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                uiState.query.length < SearchViewModel.MIN_QUERY_LENGTH -> {
                    Box(
                        Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Введите минимум ${SearchViewModel.MIN_QUERY_LENGTH} символа",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                uiState.isEmpty -> {
                    Box(
                        Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("Ничего не найдено")
                    }
                }
                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(items = uiState.results, key = { it.id }) { event ->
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

// ── Preview ──────────────────────────────────────────────────

@Preview(showBackground = true)
@Composable
private fun SearchScreenPreview() {
    MaterialTheme {
        SearchScreen(
            uiState = SearchUiState(
                query = "хакатон",
                results = listOf(
                    Event(
                        id = "1",
                        title = "Хакатон 2026",
                        description = "Весенний хакатон",
                        startDateTime = Instant.parse("2026-04-15T10:00:00Z"),
                        endDateTime = Instant.parse("2026-04-16T18:00:00Z"),
                        organizerId = "user-1",
                        snoId = "sno-1",
                        status = EventStatus.PLANNED,
                        approvalStatus = ApprovalStatus.APPROVED,
                    ),
                ),
            ),
            onQueryChange = {},
            onFilterOnlineChange = {},
            onEventClick = {},
            onNavigateBack = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun SearchScreenEmptyPreview() {
    MaterialTheme {
        SearchScreen(
            uiState = SearchUiState(query = "xyz"),
            onQueryChange = {},
            onFilterOnlineChange = {},
            onEventClick = {},
            onNavigateBack = {},
        )
    }
}
