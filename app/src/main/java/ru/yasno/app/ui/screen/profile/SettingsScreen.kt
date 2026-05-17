package ru.yasno.app.ui.screen.profile

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import kotlinx.coroutines.launch
import ru.yasno.app.BuildConfig
import ru.yasno.app.R
import ru.yasno.app.ui.components.yasnoCardShape
import ru.yasno.app.ui.components.yasnoSurfaceCardColors
import ru.yasno.app.ui.theme.YasnoRadius
import ru.yasno.app.ui.theme.YasnoSpacing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBackClick: () -> Unit,
    onChangePasswordClick: () -> Unit,
    onLinkedAccountsClick: () -> Unit,
    onLoggedOut: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val cannotOpen = stringResource(R.string.event_cannot_open)
    val supportEmail = stringResource(R.string.support_email_address)
    val supportSite = stringResource(R.string.support_site_url)
    val supportTelegram = stringResource(R.string.support_telegram_url)
    val supportVk = stringResource(R.string.support_vk_url)
    val externalAuthAvailable =
        BuildConfig.VK_CLIENT_ID.isNotBlank() || BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotBlank()

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                SettingsUiEffect.LoggedOut -> onLoggedOut()
            }
        }
    }

    LaunchedEffect(uiState.errorMessage, uiState.successMessage) {
        val message = uiState.errorMessage ?: uiState.successMessage
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            viewModel.clearMessages()
        }
    }

    fun showCannotOpen() {
        scope.launch { snackbarHostState.showSnackbar(cannotOpen) }
    }

    fun openUri(uri: String) {
        try {
            uriHandler.openUri(uri)
        } catch (_: Exception) {
            showCannotOpen()
        }
    }

    fun sendEmail() {
        try {
            context.startActivity(
                Intent(Intent.ACTION_SENDTO).apply {
                    data = Uri.parse("mailto:$supportEmail")
                },
            )
        } catch (_: ActivityNotFoundException) {
            showCannotOpen()
        } catch (_: Exception) {
            showCannotOpen()
        }
    }

    if (uiState.showLogoutDialog) {
        AlertDialog(
            onDismissRequest = viewModel::onDismissLogoutDialog,
            title = { Text(stringResource(R.string.logout_dialog_title)) },
            text = { Text(stringResource(R.string.logout_dialog_message)) },
            confirmButton = {
                TextButton(onClick = viewModel::onConfirmLogout) {
                    Text(
                        text = stringResource(R.string.logout_dialog_confirm),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::onDismissLogoutDialog) {
                    Text(stringResource(R.string.logout_dialog_cancel))
                }
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.profile_settings)) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.nav_back),
                        )
                    }
                },
                colors =
                    TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        LazyColumn(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            verticalArrangement = Arrangement.spacedBy(YasnoSpacing.space12),
        ) {
            item {
                SettingsCard {
                    SettingsToggleRow(
                        icon = Icons.Default.Notifications,
                        label = stringResource(R.string.settings_push),
                        checked = uiState.pushNotifications,
                        onCheckedChange = viewModel::onPushNotificationsToggle,
                    )
                    SectionDivider()
                    SettingsToggleRow(
                        icon = Icons.Default.Email,
                        label = stringResource(R.string.settings_email_notif),
                        checked = uiState.emailNotifications,
                        onCheckedChange = viewModel::onEmailNotificationsToggle,
                    )
                }
            }

            item {
                SettingsCard {
                    Text(
                        text = stringResource(R.string.settings_theme),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(YasnoSpacing.space10))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(YasnoSpacing.space8),
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            OutlinedButton(
                                onClick = { viewModel.onThemeModeChange(mode) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(YasnoRadius.radius10),
                                colors =
                                    if (uiState.themeMode == mode) {
                                        ButtonDefaults.outlinedButtonColors(
                                            containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                                        )
                                    } else {
                                        ButtonDefaults.outlinedButtonColors()
                                    },
                            ) {
                                Icon(
                                    imageVector =
                                        when (mode) {
                                            ThemeMode.SYSTEM -> Icons.Default.Settings
                                            ThemeMode.LIGHT -> Icons.Default.LightMode
                                            ThemeMode.DARK -> Icons.Default.DarkMode
                                        },
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text =
                                        when (mode) {
                                            ThemeMode.SYSTEM -> stringResource(R.string.settings_theme_system)
                                            ThemeMode.LIGHT -> stringResource(R.string.settings_theme_light)
                                            ThemeMode.DARK -> stringResource(R.string.settings_theme_dark)
                                        },
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            item {
                SettingsCard {
                    Text(
                        text = stringResource(R.string.settings_account),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(YasnoSpacing.space10))
                    if (externalAuthAvailable) {
                        SettingsActionRow(
                            icon = Icons.Default.AccountCircle,
                            label = "Привязанные аккаунты",
                            onClick = onLinkedAccountsClick,
                        )
                        SectionDivider()
                    }
                    SettingsActionRow(
                        icon = Icons.Default.Lock,
                        label = stringResource(R.string.settings_change_password),
                        onClick = onChangePasswordClick,
                    )
                }
            }

            item {
                SettingsCard {
                    SettingsActionRow(
                        icon = Icons.AutoMirrored.Filled.HelpOutline,
                        label = stringResource(R.string.support_help),
                        onClick = { openUri(supportSite) },
                    )
                    SectionDivider()
                    SettingsActionRow(
                        icon = Icons.Default.SupportAgent,
                        label = stringResource(R.string.support_contacts),
                        onClick = ::sendEmail,
                    )
                    SectionDivider()
                    TextButton(onClick = { openUri(supportTelegram) }) {
                        Text(stringResource(R.string.support_open_telegram))
                    }
                    TextButton(onClick = { openUri(supportVk) }) {
                        Text(stringResource(R.string.support_open_vk))
                    }
                }
            }

            item {
                Button(
                    onClick = viewModel::onShowLogoutDialog,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = YasnoSpacing.space20)
                            .heightIn(min = 48.dp),
                    shape = RoundedCornerShape(YasnoRadius.radius12),
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                        ),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onError,
                    )
                    Spacer(modifier = Modifier.width(YasnoSpacing.space8))
                    Text(
                        text = stringResource(R.string.btn_logout),
                        color = MaterialTheme.colorScheme.onError,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.height(YasnoSpacing.space24))
            }
        }
    }
}

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = YasnoSpacing.space20),
        shape = yasnoCardShape(YasnoRadius.radius16),
        colors = yasnoSurfaceCardColors(),
    ) {
        Column(
            modifier = Modifier.padding(YasnoSpacing.space16),
            content = content,
        )
    }
}

@Composable
private fun SettingsToggleRow(
    icon: ImageVector,
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier =
                Modifier
                    .weight(1f)
                    .padding(horizontal = YasnoSpacing.space12),
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .padding(vertical = YasnoSpacing.space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(start = YasnoSpacing.space12),
        )
    }
}

@Composable
private fun SectionDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(vertical = YasnoSpacing.space10),
        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f),
    )
}
