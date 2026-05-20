package ru.yasno.app.ui.screen.auth

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import ru.yasno.app.R
import ru.yasno.app.auth.ResetPasswordConfirmUiState
import ru.yasno.app.auth.ResetPasswordConfirmViewModel
import ru.yasno.app.auth.ResetPasswordTokenState
import ru.yasno.app.ui.components.YasnoNoticeCard
import ru.yasno.app.ui.components.YasnoNoticeTone
import ru.yasno.app.ui.components.YasnoPrimaryButton
import ru.yasno.app.ui.components.YasnoSecondaryButton
import ru.yasno.app.ui.components.YasnoTopAppBar
import ru.yasno.app.ui.components.yasnoFilledTextFieldColors
import ru.yasno.app.ui.theme.YasnoError
import ru.yasno.app.ui.theme.YasnoGreen
import ru.yasno.app.ui.theme.YasnoRadius
import ru.yasno.app.ui.theme.YasnoSpacing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResetPasswordConfirmScreen(
    onBackClick: () -> Unit,
    onOpenLoginClick: () -> Unit,
    viewModel: ResetPasswordConfirmViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val focusManager = LocalFocusManager.current

    Scaffold(
        topBar = {
            YasnoTopAppBar(
                title = stringResource(R.string.reset_password_confirm_title),
                subtitle = "Ссылка действует ограниченное время",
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
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = YasnoSpacing.space20),
            verticalArrangement = Arrangement.Center,
        ) {
            when {
                uiState.isCompleted -> ResetPasswordCompletedState(onOpenLoginClick)
                uiState.tokenState == ResetPasswordTokenState.VALIDATING -> ResetPasswordValidatingState()
                uiState.tokenState != ResetPasswordTokenState.VALID ->
                    ResetPasswordErrorState(
                        uiState = uiState,
                        onOpenLoginClick = onOpenLoginClick,
                    )
                else ->
                    ResetPasswordForm(
                        uiState = uiState,
                        onNewPasswordChange = viewModel::onNewPasswordChange,
                        onConfirmPasswordChange = viewModel::onConfirmPasswordChange,
                        onToggleNewPasswordVisible = viewModel::onToggleNewPasswordVisible,
                        onToggleConfirmPasswordVisible = viewModel::onToggleConfirmPasswordVisible,
                        onSubmit = viewModel::onSubmit,
                        moveFocusDown = { focusManager.moveFocus(FocusDirection.Down) },
                        clearFocus = { focusManager.clearFocus() },
                    )
            }
        }
    }
}

@Composable
private fun ResetPasswordValidatingState() {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(modifier = Modifier.size(36.dp))
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.reset_password_confirm_validating),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}

@Composable
private fun ResetPasswordErrorState(
    uiState: ResetPasswordConfirmUiState,
    onOpenLoginClick: () -> Unit,
) {
    YasnoNoticeCard(
        text =
            when (uiState.tokenState) {
                ResetPasswordTokenState.EXPIRED -> stringResource(R.string.reset_password_confirm_expired)
                else -> stringResource(R.string.reset_password_confirm_invalid)
            },
        tone = YasnoNoticeTone.Error,
    )
    if (uiState.errorMessage != null) {
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = uiState.errorMessage,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
        )
    }
    Spacer(modifier = Modifier.height(24.dp))
    YasnoSecondaryButton(
        text = stringResource(R.string.reset_password_confirm_open_login),
        onClick = onOpenLoginClick,
        modifier =
            Modifier
                .fillMaxWidth(),
    )
}

@Composable
private fun ResetPasswordCompletedState(onOpenLoginClick: () -> Unit) {
    YasnoNoticeCard(
        text = stringResource(R.string.reset_password_confirm_success),
        tone = YasnoNoticeTone.Info,
    )
    Spacer(modifier = Modifier.height(24.dp))
    YasnoPrimaryButton(
        text = stringResource(R.string.reset_password_confirm_open_login),
        onClick = onOpenLoginClick,
        modifier =
            Modifier
                .fillMaxWidth(),
    )
}

@Composable
private fun ResetPasswordForm(
    uiState: ResetPasswordConfirmUiState,
    onNewPasswordChange: (String) -> Unit,
    onConfirmPasswordChange: (String) -> Unit,
    onToggleNewPasswordVisible: () -> Unit,
    onToggleConfirmPasswordVisible: () -> Unit,
    onSubmit: () -> Unit,
    moveFocusDown: () -> Unit,
    clearFocus: () -> Unit,
) {
    Text(
        text = stringResource(R.string.reset_password_confirm_description),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
    )

    Spacer(modifier = Modifier.height(20.dp))

    PasswordField(
        label = stringResource(R.string.change_password_new),
        value = uiState.newPassword,
        onValueChange = onNewPasswordChange,
        visible = uiState.newPasswordVisible,
        onToggleVisibility = onToggleNewPasswordVisible,
        imeAction = ImeAction.Next,
        keyboardActions = KeyboardActions(onNext = { moveFocusDown() }),
    )

    if (uiState.newPassword.isNotEmpty()) {
        Spacer(modifier = Modifier.height(8.dp))
        val strengthColor by animateColorAsState(
            targetValue =
                when {
                    uiState.passwordStrength < 0.3f -> YasnoError
                    uiState.passwordStrength < 0.7f -> MaterialTheme.colorScheme.tertiary
                    else -> YasnoGreen
                },
            label = "resetPasswordStrengthColor",
        )
        val strengthLabel =
            when {
                uiState.passwordStrength < 0.3f -> stringResource(R.string.password_strength_weak)
                uiState.passwordStrength < 0.7f -> stringResource(R.string.password_strength_medium)
                else -> stringResource(R.string.password_strength_strong)
            }

        LinearProgressIndicator(
            progress = { uiState.passwordStrength },
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp)),
            color = strengthColor,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = strengthLabel,
            style = MaterialTheme.typography.labelSmall,
            color = strengthColor,
        )
    }

    Spacer(modifier = Modifier.height(16.dp))

    PasswordField(
        label = stringResource(R.string.change_password_confirm),
        value = uiState.confirmPassword,
        onValueChange = onConfirmPasswordChange,
        visible = uiState.confirmPasswordVisible,
        onToggleVisibility = onToggleConfirmPasswordVisible,
        imeAction = ImeAction.Done,
        keyboardActions =
            KeyboardActions(
                onDone = {
                    clearFocus()
                    onSubmit()
                },
            ),
    )

    if (uiState.errorMessage != null) {
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = uiState.errorMessage,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }

    Spacer(modifier = Modifier.height(24.dp))

    YasnoPrimaryButton(
        text = stringResource(R.string.reset_password_confirm_submit),
        onClick = onSubmit,
        modifier =
            Modifier
                .fillMaxWidth(),
        enabled = !uiState.isSubmitting,
        isLoading = uiState.isSubmitting,
    )
}

@Composable
private fun PasswordField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    visible: Boolean,
    onToggleVisibility: () -> Unit,
    imeAction: ImeAction,
    keyboardActions: KeyboardActions,
) {
    TextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        singleLine = true,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(imeAction = imeAction),
        keyboardActions = keyboardActions,
        trailingIcon = {
            IconButton(onClick = onToggleVisibility) {
                Icon(
                    imageVector = if (visible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    contentDescription = stringResource(R.string.btn_toggle_password),
                )
            }
        },
        shape = RoundedCornerShape(YasnoRadius.radius12),
        colors = yasnoFilledTextFieldColors(),
    )
}
