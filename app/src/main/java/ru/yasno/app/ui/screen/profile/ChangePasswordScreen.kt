package ru.yasno.app.ui.screen.profile

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import ru.yasno.app.ui.components.rememberBringIntoViewOnFocusModifier
import ru.yasno.app.ui.components.YasnoNoticeCard
import ru.yasno.app.ui.components.YasnoNoticeTone
import ru.yasno.app.ui.components.YasnoPrimaryButton
import ru.yasno.app.ui.components.YasnoTopAppBar
import ru.yasno.app.ui.components.yasnoFilledTextFieldColors
import ru.yasno.app.ui.theme.YasnoError
import ru.yasno.app.ui.theme.YasnoGreen
import ru.yasno.app.ui.theme.YasnoRadius
import ru.yasno.app.ui.theme.YasnoSpacing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChangePasswordScreen(
    onBackClick: () -> Unit,
    onPasswordChanged: (String) -> Unit = {},
    viewModel: ChangePasswordViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val focusManager = LocalFocusManager.current

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                ChangePasswordEvent.Success -> onPasswordChanged("Пароль успешно изменён")
            }
        }
    }

    uiState.actionMessage?.let { message ->
        LaunchedEffect(message) {
            snackbarHostState.showSnackbar(message)
            viewModel.onActionMessageShown()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            YasnoTopAppBar(
                title = stringResource(R.string.change_password_title),
                subtitle = "Минимум 8 символов, цифра и буква",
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
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = YasnoSpacing.space20),
        ) {
            Spacer(modifier = Modifier.height(YasnoSpacing.space16))

            Text(
                text = "Введите текущий пароль и новый — он должен отличаться от прошлого.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(modifier = Modifier.height(YasnoSpacing.space16))

            PasswordField(
                label = stringResource(R.string.change_password_current),
                value = uiState.currentPassword,
                onValueChange = viewModel::onCurrentPasswordChange,
                visible = uiState.currentPasswordVisible,
                onToggleVisibility = viewModel::onToggleCurrentPasswordVisible,
                imeAction = ImeAction.Next,
                keyboardActions =
                    KeyboardActions(
                        onNext = { focusManager.moveFocus(FocusDirection.Down) },
                    ),
            )

            Spacer(modifier = Modifier.height(YasnoSpacing.space16))

            PasswordField(
                label = stringResource(R.string.change_password_new),
                value = uiState.newPassword,
                onValueChange = viewModel::onNewPasswordChange,
                visible = uiState.newPasswordVisible,
                onToggleVisibility = viewModel::onToggleNewPasswordVisible,
                imeAction = ImeAction.Next,
                keyboardActions =
                    KeyboardActions(
                        onNext = { focusManager.moveFocus(FocusDirection.Down) },
                    ),
            )

            // Strength indicator
            if (uiState.newPassword.isNotEmpty()) {
                Spacer(modifier = Modifier.height(YasnoSpacing.space8))

                val strengthColor by animateColorAsState(
                    targetValue =
                        when {
                            uiState.passwordStrength < 0.3f -> YasnoError
                            uiState.passwordStrength < 0.7f -> MaterialTheme.colorScheme.tertiary
                            else -> YasnoGreen
                        },
                    label = "strengthColor",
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
                Spacer(modifier = Modifier.height(YasnoSpacing.space4))
                Text(
                    text = strengthLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = strengthColor,
                )
            }

            Spacer(modifier = Modifier.height(YasnoSpacing.space16))

            PasswordField(
                label = stringResource(R.string.change_password_confirm),
                value = uiState.confirmPassword,
                onValueChange = viewModel::onConfirmPasswordChange,
                visible = uiState.confirmPasswordVisible,
                onToggleVisibility = viewModel::onToggleConfirmPasswordVisible,
                imeAction = ImeAction.Done,
                keyboardActions =
                    KeyboardActions(
                        onDone = {
                            focusManager.clearFocus()
                            viewModel.onSubmit()
                        },
                    ),
            )

            if (uiState.error != null) {
                Spacer(modifier = Modifier.height(YasnoSpacing.space12))
                YasnoNoticeCard(
                    text = uiState.error!!,
                    tone = YasnoNoticeTone.Error,
                )
            }

            Spacer(modifier = Modifier.height(YasnoSpacing.space24))

            YasnoPrimaryButton(
                text = stringResource(R.string.change_password_submit),
                onClick = viewModel::onSubmit,
                modifier =
                    Modifier
                        .fillMaxWidth(),
                enabled = !uiState.isLoading,
                isLoading = uiState.isLoading,
            )

            Spacer(modifier = Modifier.height(YasnoSpacing.space24))
        }
    }
}

@Composable
private fun PasswordField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    visible: Boolean,
    onToggleVisibility: () -> Unit,
    imeAction: ImeAction = ImeAction.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    TextField(
        value = value,
        onValueChange = onValueChange,
        modifier =
            Modifier
                .fillMaxWidth()
                .then(rememberBringIntoViewOnFocusModifier()),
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
