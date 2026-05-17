package app.yasno.feature.profile.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.yasno.feature.profile.viewmodel.EditProfileFormEvent
import app.yasno.feature.profile.viewmodel.EditProfileUiEvent
import app.yasno.feature.profile.viewmodel.EditProfileUiState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditProfileScreen(
    uiState: EditProfileUiState,
    onEvent: (EditProfileFormEvent) -> Unit,
    onNavigateBack: () -> Unit,
    onSaved: () -> Unit,
    events: Flow<EditProfileUiEvent>,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        events.collect { event ->
            when (event) {
                is EditProfileUiEvent.Saved -> onSaved()
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Редактирование") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
            )
        },
        modifier = modifier,
    ) { padding ->
        if (uiState.isLoading) {
            androidx.compose.foundation.layout.Box(
                Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = androidx.compose.ui.Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 24.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Spacer(Modifier.height(8.dp))

            // ── Last name ──
            OutlinedTextField(
                value = uiState.lastName,
                onValueChange = { onEvent(EditProfileFormEvent.LastNameChanged(it)) },
                label = { Text("Фамилия") },
                isError = uiState.lastNameError != null,
                supportingText = uiState.lastNameError?.let { { Text(it) } },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Next,
                ),
                keyboardActions = KeyboardActions(
                    onNext = { focusManager.moveFocus(FocusDirection.Down) },
                ),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(8.dp))

            // ── First name ──
            OutlinedTextField(
                value = uiState.firstName,
                onValueChange = { onEvent(EditProfileFormEvent.FirstNameChanged(it)) },
                label = { Text("Имя") },
                isError = uiState.firstNameError != null,
                supportingText = uiState.firstNameError?.let { { Text(it) } },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Next,
                ),
                keyboardActions = KeyboardActions(
                    onNext = { focusManager.moveFocus(FocusDirection.Down) },
                ),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(8.dp))

            // ── Middle name ──
            OutlinedTextField(
                value = uiState.middleName,
                onValueChange = { onEvent(EditProfileFormEvent.MiddleNameChanged(it)) },
                label = { Text("Отчество (необязательно)") },
                isError = uiState.middleNameError != null,
                supportingText = uiState.middleNameError?.let { { Text(it) } },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Next,
                ),
                keyboardActions = KeyboardActions(
                    onNext = { focusManager.moveFocus(FocusDirection.Down) },
                ),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(8.dp))

            // ── Email ──
            OutlinedTextField(
                value = uiState.email,
                onValueChange = { onEvent(EditProfileFormEvent.EmailChanged(it)) },
                label = { Text("Email") },
                isError = uiState.emailError != null,
                supportingText = uiState.emailError?.let { { Text(it) } },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Email,
                    imeAction = ImeAction.Next,
                ),
                keyboardActions = KeyboardActions(
                    onNext = { focusManager.moveFocus(FocusDirection.Down) },
                ),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(8.dp))

            // ── Description ──
            OutlinedTextField(
                value = uiState.description,
                onValueChange = { onEvent(EditProfileFormEvent.DescriptionChanged(it)) },
                label = { Text("О себе (необязательно)") },
                isError = uiState.descriptionError != null,
                supportingText = uiState.descriptionError?.let { { Text(it) } },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth(),
            )

            if (uiState.errorMessage != null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = uiState.errorMessage.asString(context),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            Spacer(Modifier.height(16.dp))

            // ── Save ──
            Button(
                onClick = { onEvent(EditProfileFormEvent.Save) },
                enabled = !uiState.isSaving,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (uiState.isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.height(20.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    Text("Сохранить")
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

// ── Preview ──────────────────────────────────────────────────

@Preview(showBackground = true)
@Composable
private fun EditProfileScreenPreview() {
    MaterialTheme {
        EditProfileScreen(
            uiState = EditProfileUiState(
                firstName = "Марина",
                lastName = "Димитренко",
                middleName = "Алексеевна",
                email = "marina@yasno.ru",
                description = "Студентка 3 курса",
            ),
            onEvent = {},
            onNavigateBack = {},
            onSaved = {},
            events = emptyFlow(),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun EditProfileScreenErrorsPreview() {
    MaterialTheme {
        EditProfileScreen(
            uiState = EditProfileUiState(
                firstName = "bad",
                lastName = "",
                email = "invalid",
                firstNameError = "Имя должно начинаться с заглавной буквы",
                lastNameError = "Введите фамилию",
                emailError = "Некорректный формат email",
            ),
            onEvent = {},
            onNavigateBack = {},
            onSaved = {},
            events = emptyFlow(),
        )
    }
}
