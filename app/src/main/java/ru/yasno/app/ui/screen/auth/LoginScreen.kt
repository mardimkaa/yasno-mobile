package ru.yasno.app.ui.screen.auth

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import kotlinx.coroutines.launch
import ru.yasno.app.BuildConfig
import ru.yasno.app.R
import ru.yasno.app.auth.FormValidators
import ru.yasno.app.auth.GoogleCredentialResult
import ru.yasno.app.auth.LoginUiEffect
import ru.yasno.app.auth.LoginViewModel
import ru.yasno.app.auth.requestGoogleIdToken
import ru.yasno.app.ui.TestTags
import ru.yasno.app.ui.components.YasnoLogoMark
import ru.yasno.app.ui.theme.YasnoError
import ru.yasno.app.ui.theme.YasnoGreen
import ru.yasno.app.ui.theme.YasnoRadius
import ru.yasno.app.ui.theme.YasnoSpacing

@Composable
fun LoginScreen(
    onLoginSuccess: () -> Unit,
    onRegisterClick: () -> Unit,
    onForgotPasswordClick: () -> Unit = {},
    onProfileSetupRequired: () -> Unit = onLoginSuccess,
    externalMessage: String? = null,
    onExternalMessageConsumed: () -> Unit = {},
    viewModel: LoginViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val googleWebClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID
    val vkClientId = BuildConfig.VK_CLIENT_ID
    val hasGoogleAuth = googleWebClientId.isNotBlank()
    val hasVkAuth = vkClientId.isNotBlank()
    val authControlsEnabled = !uiState.isLoading && !uiState.isGoogleLoading && !uiState.isVkLoading

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                LoginUiEffect.NavigateToHome -> onLoginSuccess()
                LoginUiEffect.NavigateToProfileSetup -> onProfileSetupRequired()
            }
        }
    }

    LaunchedEffect(uiState.errorMessage) {
        uiState.errorMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearError()
        }
    }

    LaunchedEffect(externalMessage) {
        externalMessage?.let {
            snackbarHostState.showSnackbar(it)
            onExternalMessageConsumed()
        }
    }

    val inputBg = MaterialTheme.colorScheme.surfaceVariant
    val inputText = MaterialTheme.colorScheme.onSurface
    val inputPlaceholder = MaterialTheme.colorScheme.onSurfaceVariant
    val filledFieldColors =
        TextFieldDefaults.colors(
            focusedContainerColor = inputBg,
            unfocusedContainerColor = inputBg,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            cursorColor = YasnoGreen,
            focusedTextColor = inputText,
            unfocusedTextColor = inputText,
            focusedPlaceholderColor = inputPlaceholder,
            unfocusedPlaceholderColor = inputPlaceholder,
            errorContainerColor = inputBg,
            errorIndicatorColor = YasnoError,
        )

    val focusManager = LocalFocusManager.current
    val passwordFocus = remember { FocusRequester() }

    Scaffold(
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
                    .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(modifier = Modifier.height(48.dp))

            YasnoLogoMark(size = 64.dp)

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = stringResource(R.string.heading_login),
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag(TestTags.LOGIN_HEADING),
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = stringResource(R.string.heading_login_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(40.dp))

            Column(
                modifier =
                    Modifier
                        .widthIn(max = 480.dp)
                        .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                TextField(
                    value = uiState.email,
                    onValueChange = { if (it.length <= FormValidators.MAX_EMAIL_LENGTH) viewModel.onEmailChange(it) },
                    placeholder = { Text(stringResource(R.string.hint_email)) },
                    singleLine = true,
                    keyboardOptions =
                        KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Next,
                        ),
                    keyboardActions = KeyboardActions(onNext = { passwordFocus.requestFocus() }),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .testTag(TestTags.LOGIN_EMAIL_FIELD),
                    shape = RoundedCornerShape(YasnoRadius.radius12),
                    colors = filledFieldColors,
                    isError = uiState.emailError != null,
                    supportingText =
                        uiState.emailError?.let { error ->
                            { Text(error, color = MaterialTheme.colorScheme.error) }
                        },
                    enabled = authControlsEnabled,
                )

                Spacer(modifier = Modifier.height(12.dp))

                TextField(
                    value = uiState.password,
                    onValueChange = { if (it.length <= FormValidators.MAX_PASSWORD_LENGTH) viewModel.onPasswordChange(it) },
                    placeholder = { Text(stringResource(R.string.hint_password)) },
                    singleLine = true,
                    visualTransformation = if (uiState.passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions =
                        KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done,
                        ),
                    keyboardActions =
                        KeyboardActions(onDone = {
                            focusManager.clearFocus()
                            viewModel.onLogin()
                        }),
                    trailingIcon = {
                        IconButton(
                            onClick = viewModel::onTogglePasswordVisibility,
                            enabled = authControlsEnabled,
                        ) {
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
                            .focusRequester(passwordFocus)
                            .testTag(TestTags.LOGIN_PASSWORD_FIELD),
                    shape = RoundedCornerShape(YasnoRadius.radius12),
                    colors = filledFieldColors,
                    isError = uiState.passwordError != null,
                    supportingText =
                        uiState.passwordError?.let { error ->
                            { Text(error, color = MaterialTheme.colorScheme.error) }
                        },
                    enabled = authControlsEnabled,
                )

                Text(
                    text = stringResource(R.string.link_forgot_password),
                    style = MaterialTheme.typography.bodySmall,
                    color = YasnoGreen,
                    fontWeight = FontWeight.Medium,
                    modifier =
                        Modifier
                            .align(Alignment.End)
                            .clickable(
                                enabled = authControlsEnabled,
                                role = Role.Button,
                            ) { onForgotPasswordClick() }
                            .padding(vertical = YasnoSpacing.space8, horizontal = YasnoSpacing.space4),
                )

                Spacer(modifier = Modifier.height(24.dp))

                Button(
                    onClick = viewModel::onLogin,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag(TestTags.LOGIN_BUTTON),
                    shape = RoundedCornerShape(YasnoRadius.pill),
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = YasnoGreen,
                            disabledContainerColor = YasnoGreen.copy(alpha = 0.5f),
                        ),
                    enabled = authControlsEnabled,
                ) {
                    if (uiState.isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.btn_login),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                }

                if (hasGoogleAuth || hasVkAuth) {
                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = stringResource(R.string.label_or),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
                    )

                    Spacer(modifier = Modifier.height(16.dp))
                }

                if (hasGoogleAuth) {
                    OutlinedButton(
                        onClick = {
                            viewModel.onGoogleSignInStarted()
                            coroutineScope.launch {
                                when (val result = requestGoogleIdToken(context, googleWebClientId)) {
                                    GoogleCredentialResult.Cancelled -> viewModel.onGoogleSignInCancelled()
                                    is GoogleCredentialResult.Failure -> viewModel.onGoogleSignInFailed(result.message)
                                    is GoogleCredentialResult.Success -> viewModel.onGoogleIdTokenReceived(result.idToken)
                                }
                            }
                        },
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag(TestTags.LOGIN_GOOGLE_BUTTON),
                        shape = RoundedCornerShape(YasnoRadius.pill),
                        enabled = authControlsEnabled,
                    ) {
                        if (uiState.isGoogleLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.btn_login_google),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                if (hasGoogleAuth && hasVkAuth) {
                    Spacer(modifier = Modifier.height(12.dp))
                }

                if (hasVkAuth) {
                    OutlinedButton(
                        onClick = viewModel::onVkSignIn,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag(TestTags.LOGIN_VK_BUTTON),
                        shape = RoundedCornerShape(YasnoRadius.pill),
                        enabled = authControlsEnabled,
                    ) {
                        if (uiState.isVkLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.btn_login_vk),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(32.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.link_no_account),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                    )
                    Text(
                        text = stringResource(R.string.link_register),
                        style = MaterialTheme.typography.bodyMedium,
                        color = YasnoGreen,
                        fontWeight = FontWeight.SemiBold,
                        modifier =
                            Modifier
                                .clickable(
                                    enabled = authControlsEnabled,
                                    role = Role.Button,
                                ) { onRegisterClick() }
                                .padding(8.dp)
                                .testTag(TestTags.LOGIN_REGISTER_LINK),
                    )
                }

                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }
}

// requestGoogleIdToken / GoogleCredentialResult moved to ru.yasno.app.auth.GoogleCredentialClient
// so they can be shared with the LinkedAccountsScreen Google-link flow.
