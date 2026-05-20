package ru.yasno.app.ui.screen.profile

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import ru.yasno.app.R
import ru.yasno.app.ui.components.YasnoNoticeCard
import ru.yasno.app.ui.components.YasnoNoticeTone
import ru.yasno.app.ui.components.YasnoPrimaryButton
import ru.yasno.app.ui.components.YasnoSecondaryButton
import ru.yasno.app.ui.components.YasnoAvatar
import ru.yasno.app.ui.components.YasnoTopAppBar
import ru.yasno.app.ui.components.yasnoFilledTextFieldColors
import ru.yasno.app.ui.theme.YasnoRadius
import ru.yasno.app.ui.theme.YasnoSpacing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditProfileScreen(
    onBackClick: () -> Unit,
    onSaved: (String) -> Unit,
    viewModel: EditProfileViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val avatarPicker =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickVisualMedia(),
        ) { uri ->
            uri?.let { viewModel.onAvatarSelected(it.toString()) }
        }
    val launchAvatarPicker = {
        avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is EditProfileUiEffect.Saved -> onSaved(effect.message)
                is EditProfileUiEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.message)
            }
        }
    }

    Scaffold(
        topBar = {
            YasnoTopAppBar(
                title = stringResource(R.string.profile_edit),
                subtitle = "Аватар и описание профиля",
                onBackClick = onBackClick,
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(YasnoSpacing.space20),
            verticalArrangement = Arrangement.spacedBy(YasnoSpacing.space16),
        ) {
            val user = uiState.user
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                YasnoAvatar(
                    seed = listOfNotNull(user?.lastName, user?.firstName).joinToString(" "),
                    avatarUrl = uiState.avatarUri.ifBlank { user?.avatarUri.orEmpty() },
                    size = 72.dp,
                    modifier = Modifier.clickable(onClick = launchAvatarPicker),
                )
                Column(modifier = Modifier.padding(start = 14.dp)) {
                    Text(
                        text = listOfNotNull(user?.lastName, user?.firstName).joinToString(" "),
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(R.string.profile_avatar_picker_pending),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.58f),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    YasnoSecondaryButton(
                        text = "Обновить аватар",
                        onClick = launchAvatarPicker,
                        enabled = !uiState.isUploadingAvatar && !uiState.isSaving,
                        isLoading = uiState.isUploadingAvatar,
                        fullWidth = false,
                    )
                }
            }

            TextField(
                value = uiState.about,
                onValueChange = viewModel::onAboutChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.profile_about)) },
                minLines = 4,
                maxLines = 8,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                supportingText = {
                    Text("${uiState.about.length}/500")
                },
                isError = uiState.error != null,
                shape = RoundedCornerShape(YasnoRadius.radius12),
                colors = yasnoFilledTextFieldColors(),
            )

            if (uiState.error != null) {
                YasnoNoticeCard(
                    text = uiState.error.orEmpty(),
                    tone = YasnoNoticeTone.Error,
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            YasnoPrimaryButton(
                text = stringResource(R.string.profile_save),
                onClick = viewModel::onSaveProfile,
                enabled = !uiState.isSaving,
                modifier =
                    Modifier
                        .fillMaxWidth(),
                isLoading = uiState.isSaving,
                leadingIcon = Icons.Default.Save,
            )
        }
    }
}
