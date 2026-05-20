package ru.yasno.app.ui.screen.moderation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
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
import ru.yasno.app.ui.components.YasnoNoticeCard
import ru.yasno.app.ui.components.YasnoNoticeTone
import ru.yasno.app.ui.components.YasnoPrimaryButton
import ru.yasno.app.ui.components.YasnoSecondaryButton
import ru.yasno.app.ui.components.YasnoTopAppBar
import ru.yasno.app.ui.theme.YasnoRadius
import ru.yasno.app.ui.theme.YasnoSpacing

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
            YasnoTopAppBar(
                title = stringResource(R.string.moderation_case_title),
                subtitle = "Детальная карточка жалобы",
                onBackClick = onBackClick,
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
                .padding(YasnoSpacing.space16),
        verticalArrangement = Arrangement.spacedBy(YasnoSpacing.space12),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(YasnoSpacing.space8),
        ) {
            ModerationBadge(
                text = moderationCase.status,
                warning = !isResolved,
            )
            ModerationBadge(text = moderationCase.targetType)
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(YasnoRadius.radius16),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier.padding(YasnoSpacing.space16),
                verticalArrangement = Arrangement.spacedBy(YasnoSpacing.space10),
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
            YasnoNoticeCard(
                text = it,
                modifier = Modifier.fillMaxWidth(),
                tone = YasnoNoticeTone.Error,
            )
            YasnoSecondaryButton(
                text = stringResource(R.string.conflict_refresh),
                onClick = onRefresh,
            )
        }

        YasnoSecondaryButton(
            text = stringResource(R.string.moderation_case_open_target),
            onClick = { onTargetClick(moderationCase.targetType, moderationCase.targetId) },
            modifier = Modifier.fillMaxWidth(),
        )

        if (!isResolved) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(YasnoSpacing.space8),
            ) {
                YasnoPrimaryButton(
                    text = stringResource(R.string.moderation_case_hide),
                    onClick = onHide,
                    enabled = !isActionInProgress,
                    modifier = Modifier.weight(1f),
                    fullWidth = false,
                    isLoading = isActionInProgress,
                )
                YasnoSecondaryButton(
                    text = stringResource(R.string.moderation_case_close_no_action),
                    onClick = onCloseNoAction,
                    enabled = !isActionInProgress,
                    modifier = Modifier.weight(1f),
                    fullWidth = false,
                )
            }
        }

        if (moderationCase.status.equals("RESOLVED_HIDDEN", ignoreCase = true)) {
            YasnoSecondaryButton(
                text = stringResource(R.string.moderation_case_restore),
                onClick = onRestore,
                enabled = !isActionInProgress,
                modifier = Modifier.fillMaxWidth(),
            )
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

@Composable
private fun ModerationBadge(
    text: String,
    warning: Boolean = false,
) {
    Card(
        shape = RoundedCornerShape(YasnoRadius.pill),
        colors =
            CardDefaults.cardColors(
                containerColor =
                    if (warning) {
                        MaterialTheme.colorScheme.tertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
            ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color =
                if (warning) {
                    MaterialTheme.colorScheme.onTertiaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            modifier = Modifier.padding(horizontal = YasnoSpacing.space12, vertical = YasnoSpacing.space6),
            maxLines = 1,
        )
    }
}
