package ru.yasno.app.ui.screen.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import kotlinx.coroutines.launch
import ru.yasno.app.BuildConfig
import ru.yasno.app.auth.GoogleCredentialResult
import ru.yasno.app.auth.requestGoogleIdToken
import ru.yasno.app.ui.components.YasnoNoticeCard
import ru.yasno.app.ui.components.YasnoNoticeTone
import ru.yasno.app.ui.components.YasnoPrimaryButton
import ru.yasno.app.ui.components.YasnoSecondaryButton
import ru.yasno.app.ui.components.YasnoTopAppBar
import ru.yasno.app.ui.theme.YasnoRadius
import ru.yasno.app.ui.theme.YasnoSpacing

/**
 * Standalone screen for managing linked OAuth accounts (Google + VK).
 * Reachable from Settings → "Привязанные аккаунты".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LinkedAccountsScreen(
    onBackClick: () -> Unit,
    viewModel: LinkedAccountsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val googleWebClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID
    val vkClientId = BuildConfig.VK_CLIENT_ID
    val hasGoogleAuth = googleWebClientId.isNotBlank()
    val hasVkAuth = vkClientId.isNotBlank()

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is LinkedAccountsUiEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.message)
            }
        }
    }

    LaunchedEffect(uiState.errorMessage) {
        uiState.errorMessage?.let { snackbarHostState.showSnackbar(it) }
    }

    uiState.unlinkConfirmationFor?.let { provider ->
        AlertDialog(
            onDismissRequest = viewModel::onDismissUnlink,
            title = { Text("Отвязать аккаунт?") },
            text = {
                Text(
                    text =
                        when (provider) {
                            LinkedAccountProvider.GOOGLE ->
                                "После отвязки Google вы не сможете входить в приложение через этот аккаунт. " +
                                    "Убедитесь, что у вас есть пароль или другой способ входа."
                            LinkedAccountProvider.VK ->
                                "После отвязки ВКонтакте вы не сможете входить в приложение через этот аккаунт. " +
                                    "Убедитесь, что у вас есть пароль или другой способ входа."
                        },
                )
            },
            confirmButton = {
                TextButton(onClick = { viewModel.onConfirmUnlink(provider) }) {
                    Text(text = "Отвязать", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::onDismissUnlink) { Text("Отмена") }
            },
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            YasnoTopAppBar(
                title = "Связанные аккаунты",
                onBackClick = onBackClick,
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = YasnoSpacing.space16),
        ) {
            Spacer(modifier = Modifier.height(YasnoSpacing.space12))
            YasnoNoticeCard(
                text =
                    "Привязка ВКонтакте и Google зависит от текущей конфигурации сервера. " +
                        "Хотя бы один способ входа должен оставаться активным.",
                tone = YasnoNoticeTone.Warning,
            )
            Spacer(modifier = Modifier.height(YasnoSpacing.space16))

            if (hasGoogleAuth) {
                LinkedAccountRow(
                    icon = Icons.Default.Email,
                    title = "Google",
                    isLinked = uiState.googleLinked,
                    isLoading = uiState.actionInProgress == LinkedAccountProvider.GOOGLE,
                    isAnyActionInProgress = uiState.actionInProgress != null,
                    onLinkClick = {
                        viewModel.onLinkGoogleStarted()
                        coroutineScope.launch {
                            when (val result = requestGoogleIdToken(context, googleWebClientId)) {
                                GoogleCredentialResult.Cancelled -> viewModel.onLinkGoogleCancelled()
                                is GoogleCredentialResult.Failure -> viewModel.onLinkGoogleFailed(result.message)
                                is GoogleCredentialResult.Success -> viewModel.onLinkGoogleIdTokenReceived(result.idToken)
                            }
                        }
                    },
                    onUnlinkClick = { viewModel.onRequestUnlink(LinkedAccountProvider.GOOGLE) },
                )
                Spacer(modifier = Modifier.height(12.dp))
            }

            if (hasVkAuth) {
                LinkedAccountRow(
                    icon = Icons.Default.Public,
                    title = "ВКонтакте",
                    isLinked = uiState.vkLinked,
                    isLoading = uiState.actionInProgress == LinkedAccountProvider.VK,
                    isAnyActionInProgress = uiState.actionInProgress != null,
                    onLinkClick = viewModel::onLinkVk,
                    onUnlinkClick = { viewModel.onRequestUnlink(LinkedAccountProvider.VK) },
                )
            }

            Spacer(modifier = Modifier.height(YasnoSpacing.space12))
            LinkedAccountInfoRow(
                icon = Icons.Default.AlternateEmail,
                title = "Email + пароль",
                subtitle = "Основной способ входа",
            )

            if (!hasGoogleAuth && !hasVkAuth) {
                Spacer(modifier = Modifier.height(YasnoSpacing.space12))
                YasnoNoticeCard(
                    text =
                        "Внешние способы входа не настроены. Свяжитесь с поддержкой, " +
                            "если эта функция вам нужна.",
                    tone = YasnoNoticeTone.Info,
                )
            }

            if (uiState.isLoading) {
                Spacer(modifier = Modifier.height(16.dp))
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            }
        }
    }
}

@Composable
private fun LinkedAccountRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    isLinked: Boolean,
    isLoading: Boolean,
    isAnyActionInProgress: Boolean,
    onLinkClick: () -> Unit,
    onUnlinkClick: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(YasnoRadius.radius16),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = YasnoSpacing.space16, vertical = YasnoSpacing.space12),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(44.dp)
                        .padding(end = YasnoSpacing.space4),
                contentAlignment = Alignment.Center,
            ) {
                Card(
                    shape = RoundedCornerShape(YasnoRadius.radius12),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(YasnoSpacing.space10),
                    )
                }
            }
            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .padding(horizontal = YasnoSpacing.space12),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = if (isLinked) "Привязан" else "Не привязан",
                    style = MaterialTheme.typography.bodySmall,
                    color =
                        if (isLinked) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                )
            }
            if (isLinked) {
                YasnoSecondaryButton(
                    text = "Отвязать",
                    onClick = onUnlinkClick,
                    enabled = !isAnyActionInProgress,
                    isLoading = isLoading,
                    fullWidth = false,
                )
            } else {
                YasnoPrimaryButton(
                    text = "Привязать",
                    onClick = onLinkClick,
                    enabled = !isAnyActionInProgress,
                    isLoading = isLoading,
                    fullWidth = false,
                )
            }
        }
    }
}

@Composable
private fun LinkedAccountInfoRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(YasnoRadius.radius16),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = YasnoSpacing.space16, vertical = YasnoSpacing.space12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Card(
                shape = RoundedCornerShape(YasnoRadius.radius12),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(YasnoSpacing.space10),
                )
            }
            Column(modifier = Modifier.padding(start = YasnoSpacing.space12)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}
