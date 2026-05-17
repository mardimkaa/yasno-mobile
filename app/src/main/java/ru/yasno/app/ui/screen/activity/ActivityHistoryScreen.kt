package ru.yasno.app.ui.screen.activity

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.yasno.app.R
import ru.yasno.app.domain.social.ActivityEntry
import ru.yasno.app.domain.social.LoadActivityUseCase
import ru.yasno.app.ui.components.ActivityTimelineRow
import ru.yasno.app.ui.components.ErrorState
import ru.yasno.app.ui.components.LoadingState
import javax.inject.Inject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivityHistoryScreen(
    onBackClick: () -> Unit,
    viewModel: ActivityHistoryViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val fallbackTitle = stringResource(R.string.activity_history_title)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = uiState.title.ifBlank { fallbackTitle },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.nav_back),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                windowInsets = WindowInsets(0, 0, 0, 0),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { innerPadding ->
        when {
            uiState.isInitialLoading -> LoadingState(modifier = Modifier.padding(innerPadding))
            uiState.error != null ->
                ErrorState(
                    message = uiState.error ?: "",
                    onRetry = viewModel::loadInitial,
                    modifier = Modifier.padding(innerPadding),
                )
            else ->
                ActivityHistoryList(
                    uiState = uiState,
                    onLoadMore = viewModel::loadMore,
                    onRetryPage = viewModel::loadMore,
                    modifier = Modifier.padding(innerPadding),
                )
        }
    }
}

@Composable
private fun ActivityHistoryList(
    uiState: ActivityHistoryUiState,
    onLoadMore: () -> Unit,
    onRetryPage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (uiState.entries.isEmpty()) {
            item(key = "empty") {
                Text(
                    text = stringResource(R.string.activity_history_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                )
            }
        } else {
            items(uiState.entries, key = { it.id }) { entry ->
                ActivityTimelineRow(entry)
            }
        }

        if (uiState.paginationError != null) {
            item(key = "pagination_error") {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = uiState.paginationError.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    TextButton(onClick = onRetryPage) {
                        Text(stringResource(R.string.btn_retry))
                    }
                }
            }
        } else if (uiState.hasMore) {
            item(key = "load_more_${uiState.nextCursor}") {
                LaunchedEffect(uiState.nextCursor) {
                    onLoadMore()
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                }
            }
        }
        item(key = "bottom_spacer") {
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@HiltViewModel
class ActivityHistoryViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val loadActivityUseCase: LoadActivityUseCase,
    ) : ViewModel() {
        private val scopeType: String = savedStateHandle["scopeType"] ?: ""
        private val scopeId: String = savedStateHandle["scopeId"] ?: ""
        private val title: String = savedStateHandle["title"] ?: ""

        private val _uiState = MutableStateFlow(ActivityHistoryUiState(title = title))
        val uiState: StateFlow<ActivityHistoryUiState> = _uiState.asStateFlow()

        init {
            loadInitial()
        }

        fun loadInitial() {
            if (scopeType.isBlank() || scopeId.isBlank()) {
                _uiState.update { it.copy(error = "Некорректная ссылка на историю") }
                return
            }
            viewModelScope.launch {
                _uiState.update { it.copy(isInitialLoading = true, error = null, paginationError = null) }
                loadActivityUseCase(scopeType, scopeId)
                    .onSuccess { page ->
                        _uiState.update {
                            it.copy(
                                isInitialLoading = false,
                                entries = page.items,
                                nextCursor = page.nextCursor,
                                hasMore = page.hasMore,
                            )
                        }
                    }
                    .onFailure { error ->
                        _uiState.update {
                            it.copy(
                                isInitialLoading = false,
                                error = error.message ?: "Не удалось загрузить историю",
                            )
                        }
                    }
            }
        }

        fun loadMore() {
            val state = _uiState.value
            val cursor = state.nextCursor ?: return
            if (!state.hasMore || state.isLoadingMore || state.isInitialLoading) return
            viewModelScope.launch {
                _uiState.update { it.copy(isLoadingMore = true, paginationError = null) }
                loadActivityUseCase(scopeType, scopeId, cursor = cursor)
                    .onSuccess { page ->
                        _uiState.update {
                            val knownIds = it.entries.map { entry -> entry.id }.toSet()
                            it.copy(
                                isLoadingMore = false,
                                entries = it.entries + page.items.filterNot { entry -> entry.id in knownIds },
                                nextCursor = page.nextCursor,
                                hasMore = page.hasMore,
                            )
                        }
                    }
                    .onFailure { error ->
                        _uiState.update {
                            it.copy(
                                isLoadingMore = false,
                                paginationError = error.message ?: "Не удалось загрузить ещё",
                            )
                        }
                    }
            }
        }
    }

data class ActivityHistoryUiState(
    val title: String = "",
    val entries: List<ActivityEntry> = emptyList(),
    val nextCursor: String? = null,
    val hasMore: Boolean = false,
    val isInitialLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val error: String? = null,
    val paginationError: String? = null,
)
