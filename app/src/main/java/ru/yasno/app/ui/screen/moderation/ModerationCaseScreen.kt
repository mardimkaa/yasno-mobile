package ru.yasno.app.ui.screen.moderation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import ru.yasno.app.R
import ru.yasno.app.domain.social.ModerationCase
import ru.yasno.app.ui.components.EmptyState
import ru.yasno.app.ui.components.ErrorState
import ru.yasno.app.ui.components.LoadingState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModerationCaseScreen(
    onBackClick: () -> Unit,
    onTargetClick: (String, String) -> Unit,
    viewModel: ModerationCaseViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is ModerationCaseEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.message)
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.moderation_case_title)) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.nav_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                windowInsets = WindowInsets(0, 0, 0, 0),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        when {
            uiState.isLoading -> LoadingState(modifier = Modifier.padding(padding))
            uiState.error != null -> ErrorState(uiState.error!!, onRetry = viewModel::load, modifier = Modifier.padding(padding))
            uiState.moderationCase == null ->
                EmptyState(
                    message = stringResource(R.string.moderation_case_empty),
                    onRetry = viewModel::load,
                    modifier = Modifier.padding(padding),
                )
            else ->
                ModerationCaseContent(
                    moderationCase = uiState.moderationCase!!,
                    isActionInProgress = uiState.isActionInProgress,
                    conflictMessage = uiState.conflictMessage,
                    onTargetClick = onTargetClick,
                    onHide = viewModel::hide,
                    onRestore = viewModel::restore,
                    onCloseNoAction = viewModel::closeNoAction,
                    onRefresh = viewModel::load,
                    modifier = Modifier.padding(padding),
                )
        }
    }
}

@Composable
private fun ModerationCaseContent(
    moderationCase: ModerationCase,
    isActionInProgress: Boolean,
    conflictMessage: String?,
    onTargetClick: (String, String) -> Unit,
    onHide: () -> Unit,
    onRestore: () -> Unit,
    onCloseNoAction: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isResolved = moderationCase.status.startsWith("RESOLVED", ignoreCase = true)

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = moderationCase.status,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                ModerationInfoRow(stringResource(R.string.moderation_case_reason), moderationCase.reason)
                ModerationInfoRow(
                    stringResource(R.string.moderation_case_target),
                    "${moderationCase.targetType} · ${moderationCase.targetId}",
                )
                ModerationInfoRow(stringResource(R.string.moderation_case_scope), "${moderationCase.scopeType} · ${moderationCase.scopeId}")
                ModerationInfoRow(stringResource(R.string.moderation_case_version), moderationCase.version.toString())
            }
        }

        conflictMessage?.let {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = it,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    OutlinedButton(onClick = onRefresh, shape = RoundedCornerShape(50)) {
                        Text(stringResource(R.string.conflict_refresh))
                    }
                }
            }
        }

        OutlinedButton(
            onClick = { onTargetClick(moderationCase.targetType, moderationCase.targetId) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(50),
        ) {
            Text(stringResource(R.string.moderation_case_open_target))
        }

        if (!isResolved) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onHide,
                    enabled = !isActionInProgress,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(50),
                ) {
                    Text(stringResource(R.string.moderation_case_hide))
                }
                OutlinedButton(
                    onClick = onCloseNoAction,
                    enabled = !isActionInProgress,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(50),
                ) {
                    Text(stringResource(R.string.moderation_case_close_no_action))
                }
            }
        }

        if (moderationCase.status.equals("RESOLVED_HIDDEN", ignoreCase = true)) {
            OutlinedButton(
                onClick = onRestore,
                enabled = !isActionInProgress,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(50),
            ) {
                Text(stringResource(R.string.moderation_case_restore))
            }
        }

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun ModerationInfoRow(
    label: String,
    value: String,
) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
