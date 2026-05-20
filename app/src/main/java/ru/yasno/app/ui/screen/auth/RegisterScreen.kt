package ru.yasno.app.ui.screen.auth

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import ru.yasno.app.R
import ru.yasno.app.auth.FormValidators
import ru.yasno.app.auth.RegisterViewModel
import ru.yasno.app.ui.components.YasnoPrimaryButton
import ru.yasno.app.ui.components.YasnoTopAppBar
import ru.yasno.app.ui.components.yasnoFilledTextFieldColors
import ru.yasno.app.ui.theme.YasnoError
import ru.yasno.app.ui.theme.YasnoGreen
import ru.yasno.app.ui.theme.YasnoRadius
import ru.yasno.app.ui.theme.YasnoWarningDark

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegisterScreen(
    onRegisterSuccess: () -> Unit,
    onBackToLogin: () -> Unit,
    viewModel: RegisterViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.registerSuccess) {
        if (uiState.registerSuccess) {
            viewModel.consumeRegisterSuccess()
            onRegisterSuccess()
        }
    }

    LaunchedEffect(uiState.errorMessage) {
        uiState.errorMessage?.let {
            snackbarHostState.showSnackbar(it)
        }
    }

    val fieldShape = RoundedCornerShape(YasnoRadius.radius16)

    val focusManager = LocalFocusManager.current
    val firstNameFocus = remember { FocusRequester() }
    val middleNameFocus = remember { FocusRequester() }
    val emailFocus = remember { FocusRequester() }
    val passwordFocus = remember { FocusRequester() }
    val confirmPasswordFocus = remember { FocusRequester() }

    Scaffold(
        topBar = {
            YasnoTopAppBar(
                title = "Создай аккаунт",
                subtitle = "Шаг 1 из 3",
                onBackClick = if (!uiState.isLoading) onBackToLogin else null,
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { paddingValues ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            // Avatar placeholder
            Column(
                modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Фамилия
                SectionLabel(stringResource(R.string.label_last_name))
                TextField(
                    value = uiState.lastName,
                    onValueChange = { if (it.length <= FormValidators.MAX_NAME_LENGTH) viewModel.onLastNameChange(it) },
                    placeholder = { Text(stringResource(R.string.hint_last_name)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { firstNameFocus.requestFocus() }),
                    modifier = Modifier.fillMaxWidth(),
                    shape = fieldShape,
                    colors = yasnoFilledTextFieldColors(),
                    isError = uiState.lastNameError != null,
                    supportingText =
                        uiState.lastNameError?.let { error ->
                            { Text(error, color = MaterialTheme.colorScheme.error) }
                        },
                    enabled = !uiState.isLoading,
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Имя
                SectionLabel(stringResource(R.string.label_first_name))
                TextField(
                    value = uiState.firstName,
                    onValueChange = { if (it.length <= FormValidators.MAX_NAME_LENGTH) viewModel.onFirstNameChange(it) },
                    placeholder = { Text(stringResource(R.string.hint_first_name)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { middleNameFocus.requestFocus() }),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .focusRequester(firstNameFocus),
                    shape = fieldShape,
                    colors = yasnoFilledTextFieldColors(),
                    isError = uiState.firstNameError != null,
                    supportingText =
                        uiState.firstNameError?.let { error ->
                            { Text(error, color = MaterialTheme.colorScheme.error) }
                        },
                    enabled = !uiState.isLoading,
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Отчество
                SectionLabel(stringResource(R.string.label_middle_name))
                TextField(
                    value = uiState.middleName,
                    onValueChange = { if (it.length <= FormValidators.MAX_NAME_LENGTH) viewModel.onMiddleNameChange(it) },
                    placeholder = { Text(stringResource(R.string.hint_middle_name)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { emailFocus.requestFocus() }),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .focusRequester(middleNameFocus),
                    shape = fieldShape,
                    colors = yasnoFilledTextFieldColors(),
                    isError = uiState.middleNameError != null,
                    supportingText =
                        uiState.middleNameError?.let { error ->
                            { Text(error, color = MaterialTheme.colorScheme.error) }
                        },
                    enabled = !uiState.isLoading,
                )

                Spacer(modifier = Modifier.height(20.dp))

                // Электронная почта
                SectionLabel(stringResource(R.string.label_email))
                TextField(
                    value = uiState.email,
                    onValueChange = { if (it.length <= FormValidators.MAX_EMAIL_LENGTH) viewModel.onEmailChange(it) },
                    placeholder = { Text(stringResource(R.string.hint_email)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { passwordFocus.requestFocus() }),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .focusRequester(emailFocus),
                    shape = fieldShape,
                    colors = yasnoFilledTextFieldColors(),
                    isError = uiState.emailError != null,
                    supportingText =
                        uiState.emailError?.let { error ->
                            { Text(error, color = MaterialTheme.colorScheme.error) }
                        },
                    enabled = !uiState.isLoading,
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Пароль
                SectionLabel(stringResource(R.string.label_password))
                TextField(
                    value = uiState.password,
                    onValueChange = { if (it.length <= FormValidators.MAX_PASSWORD_LENGTH) viewModel.onPasswordChange(it) },
                    placeholder = { Text(stringResource(R.string.hint_password_min)) },
                    singleLine = true,
                    visualTransformation = if (uiState.passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { confirmPasswordFocus.requestFocus() }),
                    trailingIcon = {
                        IconButton(onClick = viewModel::onTogglePasswordVisibility) {
                            Icon(
                                imageVector = if (uiState.passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = stringResource(R.string.btn_toggle_password),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .focusRequester(passwordFocus),
                    shape = fieldShape,
                    colors = yasnoFilledTextFieldColors(),
                    isError = uiState.passwordError != null,
                    supportingText =
                        uiState.passwordError?.let { error ->
                            { Text(error, color = MaterialTheme.colorScheme.error) }
                        },
                    enabled = !uiState.isLoading,
                )

                // Password strength indicator
                if (uiState.password.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))

                    val strengthColor by animateColorAsState(
                        targetValue =
                            when {
                                uiState.passwordStrength < 0.3f -> YasnoError
                                uiState.passwordStrength < 0.6f -> YasnoWarningDark
                                else -> YasnoGreen
                            },
                        label = "strengthColor",
                    )

                    val strengthLabel =
                        when {
                            uiState.passwordStrength < 0.3f -> stringResource(R.string.password_strength_weak)
                            uiState.passwordStrength < 0.6f -> stringResource(R.string.password_strength_medium)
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
                        modifier = Modifier.align(Alignment.Start),
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Подтверждение пароля
                SectionLabel(stringResource(R.string.label_confirm_password))
                TextField(
                    value = uiState.confirmPassword,
                    onValueChange = { if (it.length <= FormValidators.MAX_PASSWORD_LENGTH) viewModel.onConfirmPasswordChange(it) },
                    placeholder = { Text(stringResource(R.string.hint_confirm_password)) },
                    singleLine = true,
                    visualTransformation =
                        if (uiState.confirmPasswordVisible) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                    trailingIcon = {
                        IconButton(onClick = viewModel::onToggleConfirmPasswordVisibility) {
                            Icon(
                                imageVector = if (uiState.confirmPasswordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = stringResource(R.string.btn_toggle_password),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .focusRequester(confirmPasswordFocus),
                    shape = fieldShape,
                    colors = yasnoFilledTextFieldColors(),
                    isError = uiState.confirmPasswordError != null,
                    supportingText =
                        uiState.confirmPasswordError?.let { error ->
                            { Text(error, color = MaterialTheme.colorScheme.error) }
                        },
                    enabled = !uiState.isLoading,
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Terms checkbox
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = uiState.termsAccepted,
                        onCheckedChange = viewModel::onTermsAcceptedChange,
                        enabled = !uiState.isLoading,
                        colors =
                            CheckboxDefaults.colors(
                                checkedColor = MaterialTheme.colorScheme.primary,
                                uncheckedColor = MaterialTheme.colorScheme.outline,
                            ),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.label_terms_accept),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Register button
                YasnoPrimaryButton(
                    text = stringResource(R.string.btn_register),
                    onClick = viewModel::onRegister,
                    enabled = !uiState.isLoading && uiState.termsAccepted,
                    isLoading = uiState.isLoading,
                )

                Spacer(modifier = Modifier.height(20.dp))

                TextButton(
                    onClick = onBackToLogin,
                    enabled = !uiState.isLoading,
                ) {
                    Text(
                        text = stringResource(R.string.link_have_account),
                        style = MaterialTheme.typography.bodyMedium,
                        color = YasnoGreen,
                    )
                }

                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground,
        fontWeight = FontWeight.Bold,
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
    )
}
