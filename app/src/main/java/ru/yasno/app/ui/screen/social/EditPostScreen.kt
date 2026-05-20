package ru.yasno.app.ui.screen.social

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import ru.yasno.app.ui.components.ErrorState
import ru.yasno.app.ui.components.LoadingState
import ru.yasno.app.ui.components.YasnoNoticeCard
import ru.yasno.app.ui.components.YasnoNoticeTone
import ru.yasno.app.ui.components.YasnoTopAppBar
import ru.yasno.app.ui.components.yasnoFilledTextFieldColors
import ru.yasno.app.ui.theme.YasnoRadius
import ru.yasno.app.ui.theme.YasnoSpacing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditPostScreen(
    onBack: () -> Unit,
    onSaved: () -> Unit,
    viewModel: EditPostViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                EditPostEvent.Saved -> onSaved()
                is EditPostEvent.Error -> snackbar.showSnackbar(event.message)
            }
        }
    }

    Scaffold(
        topBar = {
            YasnoTopAppBar(
                title = "Редактировать пост",
                subtitle = "Только текст публикации",
                onBackClick = onBack,
                actions = {
                    TextButton(
                        onClick = viewModel::save,
                        enabled = state.canSave && !state.isSaving,
                    ) {
                        Text("Сохранить")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
            when {
                state.isLoading -> LoadingState(modifier = Modifier.padding(padding))
                state.errorMessage != null && state.body.isBlank() -> {
                    ErrorState(
                        message = state.errorMessage.orEmpty(),
                        onRetry = viewModel::retryLoad,
                        modifier = Modifier.padding(padding),
                    )
                }
                else -> {
                    Column(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .padding(padding)
                                .verticalScroll(rememberScrollState())
                                .padding(YasnoSpacing.space16),
                    ) {
                        YasnoNoticeCard(
                            text = "Медиа и прикреплённое событие изменить нельзя. Только текст поста.",
                            tone = YasnoNoticeTone.Warning,
                        )
                        Spacer(Modifier.height(YasnoSpacing.space12))
                        TextField(
                            value = state.body,
                            onValueChange = viewModel::onBodyChange,
                            label = { Text("Текст публикации") },
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .height(220.dp),
                            shape = RoundedCornerShape(YasnoRadius.radius12),
                            colors = yasnoFilledTextFieldColors(),
                        )
                        Spacer(Modifier.height(YasnoSpacing.space8))
                        Text(
                            text = "${state.body.length} / 4000",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (state.isSaving) {
                            Spacer(Modifier.height(YasnoSpacing.space12))
                            CircularProgressIndicator(modifier = Modifier.height(20.dp))
                        }
                    }
                }
            }
    }
}
