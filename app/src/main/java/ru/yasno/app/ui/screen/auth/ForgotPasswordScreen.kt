package ru.yasno.app.ui.screen.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import ru.yasno.app.R
import ru.yasno.app.auth.ForgotPasswordViewModel
import ru.yasno.app.auth.FormValidators
import ru.yasno.app.ui.components.YasnoGhostButton
import ru.yasno.app.ui.components.YasnoNoticeCard
import ru.yasno.app.ui.components.YasnoNoticeTone
import ru.yasno.app.ui.components.YasnoPrimaryButton
import ru.yasno.app.ui.theme.YasnoRadius
import ru.yasno.app.ui.theme.YasnoSpacing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForgotPasswordScreen(
    onBackClick: () -> Unit,
    onEmailSent: (String) -> Unit,
    viewModel: ForgotPasswordViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(uiState.emailSent) {
        if (uiState.emailSent) {
            viewModel.consumeEmailSent()
            onEmailSent("Если аккаунт существует, письмо для сброса уже отправлено")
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
            cursorColor = MaterialTheme.colorScheme.primary,
            focusedTextColor = inputText,
            unfocusedTextColor = inputText,
            focusedPlaceholderColor = inputPlaceholder,
            unfocusedPlaceholderColor = inputPlaceholder,
            errorContainerColor = inputBg,
            errorIndicatorColor = MaterialTheme.colorScheme.error,
        )

    val focusManager = LocalFocusManager.current

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { innerPadding ->
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .imePadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier =
                    Modifier
                        .widthIn(max = 480.dp)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.Start,
            ) {
                Spacer(modifier = Modifier.height(YasnoSpacing.space24))

                IconButton(onClick = onBackClick) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.nav_back),
                    )
                }

                Spacer(modifier = Modifier.height(YasnoSpacing.space24))

                Box(
                    modifier =
                        Modifier
                            .size(64.dp)
                            .background(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(YasnoRadius.radius20),
                            ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }

                Spacer(modifier = Modifier.height(YasnoSpacing.space20))

                Text(
                    text = stringResource(R.string.forgot_password_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )

                Spacer(modifier = Modifier.height(YasnoSpacing.space8))

                Text(
                    text = stringResource(R.string.forgot_password_description),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Start,
                )

                Spacer(modifier = Modifier.height(YasnoSpacing.space32))

                if (uiState.errorMessage != null) {
                    YasnoNoticeCard(
                        text = uiState.errorMessage!!,
                        tone = YasnoNoticeTone.Error,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(bottom = YasnoSpacing.space16),
                    )
                }

                TextField(
                    value = uiState.email,
                    onValueChange = { if (it.length <= FormValidators.MAX_EMAIL_LENGTH) viewModel.onEmailChange(it) },
                    placeholder = { Text(stringResource(R.string.hint_email)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(YasnoRadius.radius12),
                    colors = filledFieldColors,
                    isError = uiState.emailError != null,
                    supportingText =
                        uiState.emailError?.let { error ->
                            { Text(error, color = MaterialTheme.colorScheme.error) }
                        },
                    enabled = !uiState.isLoading,
                )

                Spacer(modifier = Modifier.height(28.dp))

                YasnoPrimaryButton(
                    text = stringResource(R.string.btn_send_reset_link),
                    onClick = viewModel::onSubmit,
                    modifier =
                        Modifier
                            .fillMaxWidth(),
                    enabled = !uiState.isLoading,
                    isLoading = uiState.isLoading,
                )

                Spacer(modifier = Modifier.height(YasnoSpacing.space8))

                YasnoGhostButton(
                    text = "Вернуться к входу",
                    onClick = onBackClick,
                    fullWidth = true,
                    enabled = !uiState.isLoading,
                )

                Spacer(modifier = Modifier.height(YasnoSpacing.space32))
            }
        }
    }
}
