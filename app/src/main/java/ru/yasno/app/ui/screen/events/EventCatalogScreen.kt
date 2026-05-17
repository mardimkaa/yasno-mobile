package ru.yasno.app.ui.screen.events

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import ru.yasno.app.R
import ru.yasno.app.domain.events.EventTagGroup
import ru.yasno.app.ui.components.EmptyState
import ru.yasno.app.ui.components.ErrorState
import ru.yasno.app.ui.components.EventCompactCard
import ru.yasno.app.ui.components.EventHeroCard
import ru.yasno.app.ui.components.EventStatusBadge
import ru.yasno.app.ui.components.LoadingState
import ru.yasno.app.ui.components.YasnoSectionHeader
import ru.yasno.app.ui.components.eventCategoryLabel
import ru.yasno.app.ui.theme.YasnoCategoryDefaultEnd
import ru.yasno.app.ui.theme.YasnoCategoryDefaultStart
import ru.yasno.app.ui.theme.YasnoConferenceEnd
import ru.yasno.app.ui.theme.YasnoConferenceStart
import ru.yasno.app.ui.theme.YasnoDanger
import ru.yasno.app.ui.theme.YasnoGreen
import ru.yasno.app.ui.theme.YasnoMasterclassEnd
import ru.yasno.app.ui.theme.YasnoMasterclassStart
import ru.yasno.app.ui.theme.YasnoPurple
import ru.yasno.app.ui.theme.YasnoRadius
import ru.yasno.app.ui.theme.YasnoRoundTableEnd
import ru.yasno.app.ui.theme.YasnoRoundTableStart
import ru.yasno.app.ui.theme.YasnoSpacing
import ru.yasno.app.ui.theme.YasnoWarning
import ru.yasno.app.ui.theme.YasnoWebinarEnd
import ru.yasno.app.ui.theme.YasnoWebinarStart

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventCatalogScreen(
    onBackClick: () -> Unit,
    onEventClick: (String) -> Unit,
    viewModel: EventCatalogViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.refreshError) {
        uiState.refreshError?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeRefreshError()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.nav_events)) },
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
    ) { paddingValues ->
        when {
            uiState.isLoading && uiState.filteredEvents.isEmpty() ->
                LoadingState(
                    modifier = Modifier.padding(paddingValues),
                )
            uiState.error != null && uiState.filteredEvents.isEmpty() ->
                ErrorState(
                    message = uiState.error!!,
                    onRetry = { viewModel.load() },
                    modifier = Modifier.padding(paddingValues),
                )
            else ->
                PullToRefreshBox(
                    isRefreshing = uiState.isRefreshing,
                    onRefresh = viewModel::onRefresh,
                    modifier = Modifier.padding(paddingValues),
                ) {
                    EventCatalogContent(
                        uiState = uiState,
                        onEventClick = onEventClick,
                        onSearchQueryChange = viewModel::onSearchQueryChange,
                        onCategorySelected = viewModel::onCategorySelected,
                        onFormatSelected = viewModel::onFormatSelected,
                        onLocationSelected = viewModel::onLocationSelected,
                        onTagToggled = viewModel::onTagToggled,
                        onClearFilters = viewModel::clearFilters,
                        onRetry = { viewModel.load() },
                    )
                }
        }
    }
}

@Composable
internal fun EventCatalogContent(
    uiState: EventCatalogUiState,
    onEventClick: (String) -> Unit,
    onSearchQueryChange: (String) -> Unit = {},
    onCategorySelected: (String?) -> Unit = {},
    onFormatSelected: (EventCatalogFormat?) -> Unit = {},
    onLocationSelected: (String?) -> Unit = {},
    onTagToggled: (String) -> Unit = {},
    onClearFilters: () -> Unit = {},
    onRetry: () -> Unit = {},
) {
    val focusManager = LocalFocusManager.current

    LazyColumn(
        modifier =
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
    ) {
        item(key = "search", contentType = "search") {
            SearchBar(
                query = uiState.searchQuery,
                onQueryChange = onSearchQueryChange,
                onDone = { focusManager.clearFocus() },
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            Spacer(modifier = Modifier.height(12.dp))
        }

        item(key = "format_filters", contentType = "filter_row") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item(key = "format_online") {
                    FilterChip(
                        selected = uiState.selectedFormat == EventCatalogFormat.ONLINE,
                        onClick = { onFormatSelected(EventCatalogFormat.ONLINE) },
                        label = { Text(stringResource(R.string.filter_online)) },
                        colors = filterChipColors(),
                    )
                }
                item(key = "format_offline") {
                    FilterChip(
                        selected = uiState.selectedFormat == EventCatalogFormat.OFFLINE,
                        onClick = { onFormatSelected(EventCatalogFormat.OFFLINE) },
                        label = { Text(stringResource(R.string.filter_offline)) },
                        colors = filterChipColors(),
                    )
                }
                items(
                    items = uiState.availableCategories,
                    key = { "cat_$it" },
                ) { category ->
                    FilterChip(
                        selected = uiState.selectedCategory == category,
                        onClick = { onCategorySelected(category) },
                        label = { Text(eventCategoryLabel(category)) },
                        colors = filterChipColors(),
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        if (uiState.availableLocations.isNotEmpty()) {
            item(key = "location_filters", contentType = "filter_row") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(
                        items = uiState.availableLocations,
                        key = { "loc_$it" },
                    ) { location ->
                        FilterChip(
                            selected = uiState.selectedLocation == location,
                            onClick = { onLocationSelected(location) },
                            label = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Default.LocationOn,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = location,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            },
                            colors = filterChipColors(),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
        }

        if (uiState.availableTags.isNotEmpty()) {
            item(key = "tags", contentType = "tags") {
                Column {
                    Text(
                        text = stringResource(R.string.catalog_tags),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    EventTagGroup.entries.forEach { group ->
                        val groupTags = uiState.availableTags.filter { tag -> tag.group == group }
                        if (groupTags.isNotEmpty()) {
                            Text(
                                text = group.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                                modifier = Modifier.padding(horizontal = 20.dp),
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(
                                    items = groupTags,
                                    key = { tag -> tag.id },
                                ) { tag ->
                                    FilterChip(
                                        selected = tag.id in uiState.selectedTags,
                                        onClick = { onTagToggled(tag.id) },
                                        label = {
                                            Text(
                                                text = "#${tag.label}",
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        },
                                        colors = filterChipColors(),
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
            }
        }

        if (uiState.hasActiveFilters) {
            item(key = "clear_filters", contentType = "clear") {
                Button(
                    onClick = onClearFilters,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.catalog_clear_filters))
                    if (uiState.activeFilterCount > 0) {
                        Spacer(Modifier.width(8.dp))
                        Badge {
                            Text("${uiState.activeFilterCount}")
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }

        if (!uiState.hasActiveFilters && uiState.featuredEvents.isNotEmpty()) {
            item(key = "featured_header", contentType = "section_header") {
                SectionHeader(stringResource(R.string.catalog_featured))
            }
            item(key = "featured_carousel", contentType = "carousel") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(
                        items = uiState.featuredEvents,
                        key = { "feat_${it.id}" },
                        contentType = { "featured_event" },
                    ) { event ->
                        EventCompactCard(
                            event = event,
                            onClick = { onEventClick(event.id) },
                            modifier = Modifier.fillParentMaxWidth(0.82f),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }

        if (!uiState.hasActiveFilters && uiState.recommendedEvents.isNotEmpty()) {
            item(key = "recommended_header", contentType = "section_header") {
                SectionHeader(stringResource(R.string.catalog_recommended))
            }
            item(key = "recommended_carousel", contentType = "carousel") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(
                        items = uiState.recommendedEvents,
                        key = { "rec_${it.id}" },
                        contentType = { "recommended_event" },
                    ) { event ->
                        EventCompactCard(
                            event = event,
                            onClick = { onEventClick(event.id) },
                            modifier = Modifier.fillParentMaxWidth(0.65f),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }

        if (!uiState.hasActiveFilters && uiState.nearbyEvents.isNotEmpty()) {
            item(key = "nearby_header", contentType = "section_header") {
                SectionHeader(stringResource(R.string.catalog_nearby))
            }
            item(key = "nearby_carousel", contentType = "carousel") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(
                        items = uiState.nearbyEvents,
                        key = { "near_${it.id}" },
                        contentType = { "nearby_event" },
                    ) { event ->
                        EventCompactCard(
                            event = event,
                            onClick = { onEventClick(event.id) },
                            modifier = Modifier.fillParentMaxWidth(0.65f),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }

        item(key = "all_header", contentType = "section_header") {
            SectionHeader(
                if (uiState.hasActiveFilters) {
                    stringResource(R.string.catalog_search_results, uiState.filteredEvents.size)
                } else {
                    stringResource(R.string.catalog_all_events)
                },
            )
        }

        if (uiState.filteredEvents.isEmpty() && !uiState.isLoading) {
            item(key = "empty") {
                EmptyState(
                    message =
                        if (uiState.hasActiveFilters) {
                            stringResource(R.string.catalog_no_results)
                        } else {
                            stringResource(R.string.home_no_events)
                        },
                    onRetry = if (uiState.hasActiveFilters) onClearFilters else onRetry,
                )
            }
        } else {
            items(
                items = uiState.filteredEvents,
                key = { "event_${it.id}" },
                contentType = { "event_card" },
            ) { event ->
                EventHeroCard(
                    event = event,
                    onClick = { onEventClick(event.id) },
                )
            }
        }

        item(key = "bottom_spacer") { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun SearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = {
            Text(
                text = stringResource(R.string.catalog_search_hint),
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        leadingIcon = {
            Icon(
                Icons.Default.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        trailingIcon =
            if (query.isNotEmpty()) {
                {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = stringResource(R.string.catalog_clear_search),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                null
            },
        singleLine = true,
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
        shape = RoundedCornerShape(YasnoRadius.radius24),
        colors =
            TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                cursorColor = YasnoGreen,
            ),
    )
}

@Composable
private fun SectionHeader(title: String) {
    YasnoSectionHeader(title = title)
    Spacer(modifier = Modifier.height(YasnoSpacing.space8))
}

// FeaturedEventBanner / CompactEventCard / CapacityBadge удалены —
// их визуал теперь обеспечивает единый ru.yasno.app.ui.components.EventCompactCard
// (тот же дизайн-язык, что и у EventHeroCard).

@Composable
private fun filterChipColors() =
    FilterChipDefaults.filterChipColors(
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
        selectedContainerColor = YasnoGreen.copy(alpha = 0.15f),
        selectedLabelColor = YasnoGreen,
    )

// getEventGradient удалён — категорийный градиент теперь определяется
// внутри ru.yasno.app.ui.components.EventHeroCard / EventCompactCard.
