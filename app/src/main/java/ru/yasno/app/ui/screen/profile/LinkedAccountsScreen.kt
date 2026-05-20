package ru.yasno.app.ui.screen.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
            TopAppBar(
                title = { Text("Привязанные аккаунты") },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Назад",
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
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 20.dp),
        ) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Привязка соцсетей позволяет входить в ЯСНО без пароля.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
            )
            Spacer(modifier = Modifier.height(16.dp))

            if (hasGoogleAuth) {
                LinkedAccountRow(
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
                    title = "ВКонтакте",
                    isLinked = uiState.vkLinked,
                    isLoading = uiState.actionInProgress == LinkedAccountProvider.VK,
                    isAnyActionInProgress = uiState.actionInProgress != null,
                    onLinkClick = viewModel::onLinkVk,
                    onUnlinkClick = { viewModel.onRequestUnlink(LinkedAccountProvider.VK) },
                )
            }

            if (!hasGoogleAuth && !hasVkAuth) {
                Text(
                    text =
                        "Внешние способы входа не настроены. Свяжитесь с поддержкой, " +
                            "если эта функция вам нужна.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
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
    title: String,
    isLinked: Boolean,
    isLoading: Boolean,
    isAnyActionInProgress: Boolean,
    onLinkClick: () -> Unit,
    onUnlinkClick: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.padding(end = 12.dp)) {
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
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        },
                )
            }
            OutlinedButton(
                onClick = if (isLinked) onUnlinkClick else onLinkClick,
                enabled = !isAnyActionInProgress,
                modifier = Modifier.heightIn(min = 40.dp),
                shape = RoundedCornerShape(50),
            ) {
                if (isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Text(if (isLinked) "Отвязать" else "Привязать")
                }
            }
        }
    }
}
